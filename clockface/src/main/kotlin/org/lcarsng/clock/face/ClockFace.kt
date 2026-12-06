package org.lcarsng.clock.face

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Farben der Uhr. Vorgaben: das Grundschema des Themes LCARS-NG
 * (css/lcars/tokens.css), Hintergrund schwarz statt --lcars-space für OLED.
 * marks: Farbe je Marke eines Eintrags (der Nutzer wählt die Namen).
 */
@Immutable
data class ClockPalette(
    val background: Color = Color.Black,
    val frame: Color = Color(0xFFA7D4FF),
    val text: Color = Color(0xFFFEFEFE),
    val hand: Color = Color(0xFFFF3B4F),
    val fallbackMark: Color = Color(0xFFA7D4FF),
    val marks: Map<String, Color> = emptyMap(),
    /** Deckkraft des Vergangenen (dimPast), wie --lcars-clock-past-opacity. */
    val pastOpacity: Float = 0.4f,
    /**
     * Schrift in der Farbe eines Kalenders (der Schritt einer Fahrt in der Mitte) aus dieser Farbe;
     * Vorgabe unverändert. Auf heller Fläche gehen helle Kalenderfarben sonst unter.
     */
    val markInk: (Color) -> Color = { it },
) {
    fun mark(name: String): Color = marks[name] ?: fallbackMark
}

/**
 * Fläche der Uhr in beiden Apps: --lcars-card-bg des Themes (8 % --lcars-blue auf --lcars-space),
 * im Web die Fläche der Karten und umrandeten Reiter (Wahl des Users 26.11.2026, erst am Handy
 * #94, dann auch am Handgelenk). Der Ruhemodus der Uhr bleibt schwarz (OLED).
 */
val CardBackground = Color(0xFF07253F)

/** Rahmen der Mitte (centreFrames): Ecken, Abstand seitlich und oben/unten (Einheiten der Zeichnung). */
internal const val FRAME_RADIUS = 8.0
internal const val FRAME_PAD_X = 12.0
internal const val FRAME_PAD_Y = 3.0

/** Punkt vor dem Titel eines ganztägigen Eintrags in der Mitte (in App und Zifferblatt). */
const val ALL_DAY_DOT = "● "

/**
 * Mitte des Datums (mit Rahmen) rechts auf der waagrechten Achse: auf halbem Weg vom
 * Mittelpunkt zum Kreis (R / 2), wie die Marke oben (User 29.11.2026; vom 27.11.2026 an mit dem
 * rechten Rand dicht am Kreis wie das Datumsfenster einer klassischen Analoguhr). Bögen innerer
 * Bahnen laufen unter dem Kasten durch.
 */
private val DATE_X = ClockGeometry.R / 2

/**
 * Innen vor der äußeren Bahn (R − WIDTH / 2) mit RIM_GAP Abstand: so weit reichen die Ecken des
 * Hinweises am Rand (bis 29.11.2026 auch der rechte Rand des Datums).
 */
private const val RIM_GAP = 6.0
private val RIM_INNER = ClockGeometry.R - ClockGeometry.WIDTH / 2 - RIM_GAP

/** Deckkraft des Datumskastens: Bögen darunter scheinen leicht durch (Wahl des Users 27.11.2026). */
private const val DATE_OPACITY = 0.7f

/** Gruppen der Texte der Mitte: Uhrzeit, Datum, Schritt (2), Hinweis. */
private const val TIME = 0
private const val DATE = 1
private const val NOTE = 3

/**
 * Lage des Hinweises (note, z. B. „OFFLINE · AS OF 03:35“) im Zifferblatt (#97; bis 28.11.2026
 * stand er in der Wear-App außerhalb der Uhr am unteren Rand, auf der Kreislinie über der „6“).
 * RIM_BOX: unten im Zifferblatt, so tief, wie sein Kasten in den Kreis passt, gefüllt wie das
 * Datum (DATE_OPACITY), ohne Rahmen; Bögen laufen darunter durch, zählt nicht für den Platz der
 * Bahnen. RIM_FRAME: ebenso, mit Rahmen wie Datum und Uhrzeit (centreFrames). STACK: in der
 * Mitte unter Uhrzeit bzw. Schritt (STACK_GAP), zählt für den Platz der Bahnen; Vorgabe (Wahl
 * des Users 28.11.2026, Variante B: dass mit Schritt eine Bahn unter dem Hinweis durchläuft, stört
 * nicht). Ohne Marke (seit 29.11.2026) ist der Hinweis im Stapel ein Fenster wie das Datum: gefüllt,
 * Bögen laufen darunter, zählt nicht für den Platz der Bahnen.
 */
enum class NotePlace { RIM_BOX, RIM_FRAME, STACK }

/** Mit Marke: Abstand der Uhrzeit (Oberkante ihres Kastens) unter dem Mittelpunkt des Zeigers. */
private const val PIVOT_CLEAR = 12.0

/** Mit Marke: Abstand zwischen dem Kasten der Uhrzeit und dem Kasten des Schritts darunter. */
private const val STACK_GAP = 8.0

/** Abstand zwischen Bildzeichen und Schriftzug der Marke (Einheiten der Zeichnung). */
private const val LOGO_GAP = 5.0

/** Ein Text der Mitte: Mitte x und Grundlinie in Einheiten der Zeichnung, Gruppe des Rahmens. */
private class CentreText(val layout: TextLayoutResult, val x: Double, val baseline: Double, val group: Int)

/** Schrift der Ziffern und der Mitte: Antonio (OFL, aus dem Theme, mit Vietnamesisch). */
val Antonio = FontFamily(
    Font(R.font.antonio_regular, FontWeight.Normal),
    Font(R.font.antonio_semibold, FontWeight.SemiBold),
)

/**
 * Die Uhr als Bild: Zifferblatt, Bahnen mit den Einträgen, Zeiger, Mitte. Keine eigene
 * Bedienung — Wischen, Krone und Tippen gehören dem Nutzer (die App); mit onTap meldet die
 * Uhr, welcher Eintrag getippt wurde (null: daneben; Clock.hit, 24 dp Spielraum wie im Web),
 * selected hebt einen Eintrag hervor (Bogen voll deckend und breiter, Punkt mit hellem Ring).
 * onLongPress: langes Drücken irgendwo auf der Uhr (Handy: jetzt, Abgleich und neu holen wie ↺, #93).
 *
 * now und alle Zeiten der Einträge sind Wanduhrzeit (siehe Model.kt). first: Anfang
 * eines anderen Fensters oder null (das laufende). dimPast nimmt alles vor jetzt
 * zurück. fontScale: Faktor für die Schrift der Mitte und der Ziffern (Matrix der
 * Gestaltung); numerals = false lässt die Ziffern weg. centreFrames: Datum, Uhrzeit und
 * Schritt je in einem dünnen Rahmen mit runden Ecken (Wahl des Users 27.11.2026, Variante K).
 * logo: Marke oben wie der Name einer Analoguhr (ClockLogo); dann steht die Uhrzeit unter
 * dem Mittelpunkt, über dem Kasten des Schritts. logoSize: Höhe des Bildzeichens in Einheiten der Zeichnung,
 * logoTone: blau wie im Theme oder weiß (LogoTone). note: kurzer Hinweis zum Stand der Daten
 * (statusNote aus shared) an der Stelle notePlace, null: keiner.
 */
@Composable
fun ClockFace(
    entries: List<Entry>,
    now: Long,
    modifier: Modifier = Modifier,
    view: ClockView = ClockView.DAY,
    first: Long? = null,
    palette: ClockPalette = ClockPalette(),
    dimPast: Boolean = true,
    locale: Locale = Locale.getDefault(),
    fontScale: Float = 1f,
    numerals: Boolean = true,
    fontFamily: FontFamily = Antonio,
    selected: Entry? = null,
    onTap: ((Entry?) -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    centreFrames: Boolean = true,
    logo: ClockLogo = ClockLogo.NONE,
    logoSize: Double = 44.0,
    logoTone: LogoTone = LogoTone.BLUE,
    note: String? = null,
    notePlace: NotePlace = NotePlace.STACK,
) {
    val measurer = rememberTextMeasurer()
    // Die zuletzt gezeichnete Lage für die Trefferprüfung (kein State: ändert nichts am Bild).
    val drawn = remember { arrayOfNulls<Any>(2) }
    // Die neuesten Rückrufe, ohne die Geste bei jeder Neuzeichnung neu zu starten (sonst bricht
    // ein langes Drücken ab, wenn die Uhr in der Zeit neu zeichnet).
    val tapped by rememberUpdatedState(onTap)
    val longPressed by rememberUpdatedState(onLongPress)
    val tap = if (onTap == null && onLongPress == null) Modifier else Modifier.pointerInput(onTap != null, onLongPress != null) {
        detectTapGestures(
            onLongPress = if (onLongPress == null) null else { _ -> longPressed?.invoke() },
            onTap = if (onTap == null) null else { p ->
                val layout = drawn[0] as? ClockLayout
                if (layout != null) {
                    val unit = drawn[1] as Float
                    val slack = 24.dp.toPx() / unit
                    tapped?.invoke(Clock.hit(layout, ((p.x - size.width / 2f) / unit).toDouble(), ((p.y - size.height / 2f) / unit).toDouble(), slack.toDouble()))
                }
            },
        )
    }
    val centre = remember(entries, now, view, first, locale) { Clock.centre(entries, now, view, first, locale) }
    Canvas(
        modifier
            .aspectRatio(1f)
            .then(tap),
    ) {
        val (layout, unit) = drawClock(
            measurer, centre, entries, now, view, first, palette, dimPast, fontScale, numerals, fontFamily,
            selected, centreFrames, logo, logoSize, logoTone, note, notePlace,
        )
        drawn[0] = layout
        drawn[1] = unit
    }
}

/**
 * Die Zeichnung von ClockFace in einen beliebigen DrawScope, auch ohne Compose-Oberfläche (Widget
 * am Handy, #3: ClockImage). Gibt die gezeichnete Lage und die Pixel je Einheit zurück
 * (Trefferprüfung). showTime = false lässt die Uhrzeit der Mitte weg (ein Bild, das nicht jede
 * Minute neu entsteht); ihr Platz bleibt, damit die übrigen Texte gleich stehen.
 */
fun DrawScope.drawClock(
    measurer: TextMeasurer,
    centre: Centre,
    entries: List<Entry>,
    now: Long,
    view: ClockView,
    first: Long?,
    palette: ClockPalette,
    dimPast: Boolean,
    fontScale: Float,
    numerals: Boolean,
    fontFamily: FontFamily,
    selected: Entry?,
    centreFrames: Boolean,
    logo: ClockLogo,
    logoSize: Double,
    logoTone: LogoTone,
    note: String?,
    notePlace: NotePlace,
    showTime: Boolean = true,
): Pair<ClockLayout, Float> {
    // Einheiten der Zeichnung → Pixel.
    val unit = size.minDimension / (2 * ClockGeometry.HALF).toFloat()
    fun u(v: Double) = (v * unit).toFloat()
    fun at(f: Double, r: Double): Offset {
        val (x, y) = ClockGeometry.polar(f, r)
        return Offset(u(x), u(y))
    }
    fun style(size: Double, color: Color, weight: FontWeight = FontWeight.Normal, alpha: Float = 1f) = TextStyle(
        color = color.copy(alpha = color.alpha * alpha),
        fontSize = (size * unit * fontScale / density).sp,
        fontFamily = fontFamily,
        fontWeight = weight,
        textAlign = TextAlign.Center,
    )
    fun measure(text: String, style: TextStyle): TextLayoutResult =
        measurer.measure(text, style, constraints = Constraints(maxWidth = (size.width * 0.9f).toInt()))

    // Mitte zuerst: ihr Platz bestimmt, wie weit die Bahnen nach innen dürfen. Lage seit
    // 27.11.2026 (User): oben die Uhrzeit (Grundlinie −34, groß wie bisher das Datum),
    // rechts das Datum wie das Datumsfenster einer Armbanduhr (groß wie bisher die Uhrzeit,
    // seit 29.11.2026 mittig auf R / 2 statt dicht am Kreis; Bögen laufen unter seinem
    // Kasten durch und es zählt nicht für den Platz der Bahnen), darunter der Schritt
    // mit seiner Mitte auf halbem Weg zum Kreis (R / 2). Die Mitte selbst bleibt frei für
    // den Zeiger.
    val stepColor = if (centre.step != null) palette.markInk(palette.mark(centre.stepMark)) else palette.frame
    val k = fontScale.toDouble()
    fun h(t: TextLayoutResult): Double = t.size.height.toDouble() / unit
    fun fb(t: TextLayoutResult): Double = t.firstBaseline.toDouble() / unit
    val time = measure(centre.time, style(22.0, palette.frame))
    val day = measure(centre.day, style(18.0, palette.text))
    // Ohne Schritt stehen dort die ganztägigen Einträge von jetzt (User 06.12.2026, Variante C der
    // Matrix docs/theme/2026-12-06_mitte-ganztaegig-varianten.png): je Zeile ein Punkt in der Farbe
    // des Kalenders und der Titel, höchstens zwei Zeilen, weitere als „+n“ an der zweiten; eine
    // Zeile höchstens R breit, länger mit „…“.
    val days = if (centre.step == null) centre.allDay else emptyList()
    fun dayLine(e: Entry, more: Int): TextLayoutResult = measurer.measure(
        buildAnnotatedString {
            withStyle(SpanStyle(color = palette.mark(e.mark))) { append(ALL_DAY_DOT) }
            append(e.title)
            if (more > 0) append("  +$more")
        },
        style(14.0, palette.text), overflow = TextOverflow.Ellipsis, maxLines = 1,
        constraints = Constraints(maxWidth = u(ClockGeometry.R).toInt()),
    )
    val step = centre.step?.let { measure(it.text, style(16.0, stepColor)) } ?: days.firstOrNull()?.let { dayLine(it, 0) }
    val sub = if (centre.step != null) {
        centre.step.takeIf { it.sub.isNotEmpty() }?.let { measure(it.sub, style(13.0, palette.text, alpha = 0.75f)) }
    } else {
        days.getOrNull(1)?.let { dayLine(it, days.size - 2) }
    }
    // Ganztägiges linksbündig (User 06.12.2026): Punkte untereinander, der Block mittig; ein
    // Schritt bleibt mittig. x ist die Mitte einer Zeile.
    val block = if (days.isEmpty()) 0.0 else listOfNotNull(step, sub).maxOf { it.size.width } / unit.toDouble()
    fun lineX(t: TextLayoutResult?): Double = if (days.isEmpty() || t == null) 0.0 else (t.size.width / unit.toDouble() - block) / 2
    val noteText = note?.let { measure(it, style(13.0, palette.frame, alpha = 0.8f)) }
    val dayHalf = day.size.width / 2.0 / unit
    // Mit Marke steht die Uhrzeit unter dem Mittelpunkt, über dem Kasten des Schritts
    // (User 27.11.2026; zuerst links gegenüber dem Datum, gefiel nicht).
    val lowTime = logo != ClockLogo.NONE
    val rim = notePlace == NotePlace.RIM_BOX || notePlace == NotePlace.RIM_FRAME
    val logoName = if (logo == ClockLogo.MARK_TEXT) {
        measure(LogoMark.NAME, style(10.0, if (logoTone == LogoTone.BLUE) palette.frame else palette.text).copy(letterSpacing = 0.18.em))
    } else null
    // Marke mittig auf halbem Weg zur „12“ (−R / 2), gegenüber dem Schritt unten.
    val logoWidth = logoSize * LogoMark.WIDTH / LogoMark.HEIGHT
    val logoHeight = logoSize + (logoName?.let { LOGO_GAP + h(it) } ?: 0.0)
    val logoTop = -ClockGeometry.R / 2 - logoHeight / 2
    // Schritt und Nebenzeile wie bisher 20 Einheiten (gestreckt) von Grundlinie zu Grundlinie,
    // zusammen mittig um R / 2.
    val stepHeight = when {
        step == null -> 0.0
        sub == null -> h(step)
        else -> fb(step) + 20.0 * k + h(sub) - fb(sub)
    }
    // Mit Marke: Uhrzeit immer an derselben Stelle direkt unter dem Mittelpunkt, der Schritt
    // mit festem Abstand darunter.
    val timeBlock = h(time) + 2 * FRAME_PAD_Y
    // Ohne Marke (Wahl des Users 29.11.2026, Variante A2 der Matrix
    // docs/theme/2026-11-29_uhr-ohne-marke-kaesten-hoeher.png): der Kasten des
    // Schritts so weit unter dem Mittelpunkt wie der Kasten der Uhrzeit darüber (bis dahin mittig
    // um R / 2), der Hinweis mit STACK_GAP darunter bzw. ohne Schritt an seiner Stelle.
    val clear = if (lowTime) null else 34.0 * k + fb(time) - h(time) - FRAME_PAD_Y
    // Hinweis als Fenster (gefüllt, Bögen darunter) statt Platz der Bahnen: am Rand und im
    // Stapel ohne Marke, damit die Bahnen nicht schmaler werden, sobald ein Hinweis erscheint.
    val windows = if (rim || clear != null) setOf(DATE, NOTE) else setOf(DATE)
    val stepTop = if (clear == null) {
        PIVOT_CLEAR + timeBlock + STACK_GAP + FRAME_PAD_Y
    } else {
        clear + FRAME_PAD_Y
    }
    // Hinweis: am Rand so tief, dass die unteren Ecken seines Kastens innen vor der äußeren
    // Bahn bleiben (RIM_INNER); im Stapel unter dem Schritt bzw.
    // der Uhrzeit.
    val noteBaseline = noteText?.let { n ->
        if (rim) {
            val half = n.size.width / 2.0 / unit + FRAME_PAD_X
            val bottom = kotlin.math.sqrt(RIM_INNER * RIM_INNER - half * half)
            bottom - FRAME_PAD_Y - (h(n) - fb(n))
        } else {
            val above = when {
                step != null -> stepTop + stepHeight + FRAME_PAD_Y
                clear == null -> PIVOT_CLEAR + timeBlock
                else -> clear - STACK_GAP
            }
            above + STACK_GAP + FRAME_PAD_Y + fb(n)
        }
    }
    val texts = listOfNotNull(
        when {
            !showTime -> null
            lowTime -> CentreText(time, 0.0, PIVOT_CLEAR + FRAME_PAD_Y + fb(time), TIME)
            else -> CentreText(time, 0.0, -34.0 * k, TIME)
        },
        CentreText(day, DATE_X, fb(day) - h(day) / 2, DATE),
        step?.let { CentreText(it, lineX(it), stepTop + fb(it), 2) },
        sub?.let { CentreText(it, lineX(it), stepTop + (step?.let { st -> fb(st) } ?: 0.0) + 20.0 * k, 2) },
        noteText?.let { CentreText(it, 0.0, noteBaseline!!, NOTE) },
    )
    var reach = 0.0
    // Rahmen je Gruppe (0 Uhrzeit, 1 Datum, 2 Schritt mit Nebenzeile): links, oben, rechts,
    // unten in Einheiten der Zeichnung, um die Texte plus FRAME_PAD_X/_Y.
    val frames = sortedMapOf<Int, DoubleArray>()
    // Kasten des Datums, auch ohne Rahmen gefüllt: deckt die Bögen darunter.
    val boxes = listOfNotNull(
        doubleArrayOf(DATE_X - dayHalf - FRAME_PAD_X, -h(day) / 2 - FRAME_PAD_Y, DATE_X + dayHalf + FRAME_PAD_X, h(day) / 2 + FRAME_PAD_Y),
        noteText?.takeIf { rim || clear != null }?.let { n ->
            val half = n.size.width / 2.0 / unit + FRAME_PAD_X
            val top = noteBaseline!! - fb(n) - FRAME_PAD_Y
            doubleArrayOf(-half, top, half, top + h(n) + 2 * FRAME_PAD_Y)
        },
    )
    if (logo != ClockLogo.NONE) {
        val half = max(logoWidth, (logoName?.size?.width ?: 0) / unit.toDouble()) / 2
        listOf(-half, half).forEach { x -> listOf(logoTop, logoTop + logoHeight).forEach { y -> reach = max(reach, hypot(x, y)) } }
    }
    texts.forEach { t ->
        val halfWidth = t.layout.size.width / 2.0 / unit
        val top = t.baseline - fb(t.layout)
        val bottom = top + h(t.layout)
        if (t.group !in windows) {
            listOf(t.x - halfWidth, t.x + halfWidth).forEach { x -> listOf(top, bottom).forEach { y -> reach = max(reach, hypot(x, y)) } }
        }
        if (centreFrames && !(t.group == NOTE && notePlace == NotePlace.RIM_BOX)) {
            val f = frames.getOrPut(t.group) { doubleArrayOf(Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE) }
            f[0] = min(f[0], t.x - halfWidth - FRAME_PAD_X)
            f[1] = min(f[1], top - FRAME_PAD_Y)
            f[2] = max(f[2], t.x + halfWidth + FRAME_PAD_X)
            f[3] = max(f[3], bottom + FRAME_PAD_Y)
        }
    }
    frames.filterKeys { it !in windows }.values.forEach { f ->
        listOf(f[0], f[2]).forEach { x -> listOf(f[1], f[3]).forEach { y -> reach = max(reach, hypot(x, y)) } }
    }
    if (reach == 0.0) reach = 60.0
    val layout = Clock.layout(entries, now, view, first, reach)

    translate(size.width / 2, size.height / 2) {
        // Nur die eigene Fläche: Canvas schneidet nicht ab, größer übermalte es die Leiste
        // über der Uhr auf dem Handy (#94).
        drawRect(palette.background, topLeft = Offset(-size.width / 2, -size.height / 2), size = size)
        drawFace(layout, palette, unit, fontScale, numerals, ::u, ::at) { text, st -> measure(text, st) }
        drawEntries(layout, palette, dimPast, unit, ::u, ::at, selected)
        // Das Datum wie ein Fenster im Zifferblatt: Fläche über den Bögen, leicht durchsichtig
        // (DATE_OPACITY), Zeiger darüber.
        boxes.forEach { box ->
            drawRoundRect(
                palette.background.copy(alpha = DATE_OPACITY),
                topLeft = Offset(u(box[0]), u(box[1])),
                size = androidx.compose.ui.geometry.Size(u(box[2] - box[0]), u(box[3] - box[1])),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(u(FRAME_RADIUS)),
            )
        }
        if (logo != ClockLogo.NONE) {
            // Bildzeichen in seinen Farben, im Ruhemodus so gedämpft wie der Rahmen.
            val scale = u(logoSize / LogoMark.HEIGHT)
            translate(u(-logoWidth / 2) - (LogoMark.LEFT * scale).toFloat(), u(logoTop) - (LogoMark.TOP * scale).toFloat()) {
                drawContext.transform.scale(scale, scale, Offset.Zero)
                // Blau im Ruhemodus so gedämpft wie der Rahmen, Weiß wie der Text.
                LogoMark.areas(logoTone, palette.text).forEach { (path, color) ->
                    drawPath(path, if (logoTone == LogoTone.BLUE) color.copy(alpha = palette.frame.alpha) else color)
                }
                drawContext.transform.scale(1 / scale, 1 / scale, Offset.Zero)
            }
            logoName?.let { name ->
                drawText(name, topLeft = Offset(-name.size.width / 2f, u(logoTop + logoSize + LOGO_GAP)))
            }
        }
        // Zeiger und Mitte über allem, nie gedimmt.
        layout.hand?.let { f ->
            drawLine(palette.hand, Offset.Zero, at(f, ClockGeometry.R + 4), strokeWidth = u(2.0), cap = StrokeCap.Round)
            drawCircle(palette.hand, radius = u(4.0), center = Offset.Zero)
        }
        frames.values.forEach { f ->
            drawRoundRect(
                palette.frame.copy(alpha = 0.18f),
                topLeft = Offset(u(f[0]), u(f[1])),
                size = androidx.compose.ui.geometry.Size(u(f[2] - f[0]), u(f[3] - f[1])),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(u(FRAME_RADIUS)),
                style = Stroke(u(1.0)),
            )
        }
        texts.forEach { t ->
            drawText(t.layout, topLeft = Offset(u(t.x) - t.layout.size.width / 2f, u(t.baseline) - t.layout.firstBaseline))
        }
    }
    return layout to unit
}

private fun DrawScope.drawFace(
    layout: ClockLayout,
    palette: ClockPalette,
    unit: Float,
    fontScale: Float,
    numerals: Boolean,
    u: (Double) -> Float,
    at: (Double, Double) -> Offset,
    measure: (String, TextStyle) -> TextLayoutResult,
) {
    val r = ClockGeometry.R
    drawDial(layout.ticks, palette, unit, fontScale, numerals, u, at, measure)
    layout.seam?.let { f ->
        drawLine(
            palette.frame.copy(alpha = 0.9f), at(f, r + 3), at(f, r + 18), strokeWidth = u(2.0),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(u(2.0), u(3.0))),
        )
    }
}

/** Außenkreis, Striche und Ziffern am Rand; gemeinsam für Ring (ClockFace) und Spirale (SpiralFace). */
internal fun DrawScope.drawDial(
    ticks: List<Tick>,
    palette: ClockPalette,
    unit: Float,
    fontScale: Float,
    numerals: Boolean,
    u: (Double) -> Float,
    at: (Double, Double) -> Offset,
    measure: (String, TextStyle) -> TextLayoutResult,
) {
    val r = ClockGeometry.R
    drawCircle(palette.frame.copy(alpha = 0.18f), radius = u(r), center = Offset.Zero, style = Stroke(u(1.0)))
    ticks.forEach { tick ->
        drawLine(
            palette.frame.copy(alpha = if (tick.major) 0.9f else 0.4f),
            at(tick.f, r + 5), at(tick.f, r + if (tick.major) 15 else 10),
            strokeWidth = u(if (tick.major) 2.5 else 1.2), cap = StrokeCap.Round,
        )
        val numeral = tick.numeral
        if (numerals && numeral != null) {
            val text = measure(numeral, TextStyle(color = palette.frame, fontSize = (20 * unit * fontScale / density).sp, fontFamily = Antonio, textAlign = TextAlign.Center))
            val c = at(tick.f, r + 30)
            // dominant-baseline: central — die Mitte des Kastens auf den Punkt.
            drawText(text, topLeft = Offset(c.x - text.size.width / 2f, c.y - text.size.height / 2f))
        }
    }
}

private fun DrawScope.drawEntries(
    layout: ClockLayout,
    palette: ClockPalette,
    dimPast: Boolean,
    unit: Float,
    u: (Double) -> Float,
    at: (Double, Double) -> Offset,
    selected: Entry?,
) {
    val width = ClockGeometry.WIDTH * layout.widthScale
    // Eigene Ebene für Bögen und Punkte: die Maske des Vergangenen wirkt nur auf sie,
    // Zifferblatt und Hintergrund darunter bleiben voll (wie die SVG-Maske im Web).
    val half = u(ClockGeometry.HALF)
    drawContext.canvas.saveLayer(Rect(-half, -half, half, half), Paint())
    // Bögen, dann Punkte und Ringe darüber; der gewählte erst nach der Maske des
    // Vergangenen, damit er auch dort voll zu sehen ist.
    val others = layout.items.filter { it.entry != selected }
    drawItems(others, palette, width, u, at, chosen = false)
    // Vergangenes gedimmt: im Sektor von 0 bis jetzt nur pastOpacity (DstIn wirkt nur
    // unter dem Sektor); Zeiger und Mitte kommen erst danach.
    val past = layout.past
    if (dimPast && past != null) {
        val sector = Path().apply {
            moveTo(0f, 0f)
            arcTo(Rect(-half, -half, half, half), (past.first * 360 - 90).toFloat(), ((past.second - past.first) * 360).toFloat(), false)
            close()
        }
        drawPath(sector, Color.Black.copy(alpha = palette.pastOpacity), blendMode = BlendMode.DstIn)
    }
    drawContext.canvas.restore()
    drawItems(layout.items.filter { it.entry == selected }, palette, width, u, at, chosen = true)
}

/** Bögen, dann Punkte und Haltestellen; chosen: voll deckend, 2 breiter, Punkt mit Ring. */
private fun DrawScope.drawItems(
    items: List<Item>,
    palette: ClockPalette,
    width: Double,
    u: (Double) -> Float,
    at: (Double, Double) -> Offset,
    chosen: Boolean,
) {
    items.filter { it.span }.forEach { item ->
        val color = palette.mark(item.entry.mark)
        item.pieces.forEach { piece ->
            val dotted = piece.dotted
            drawArcPiece(
                piece, item.r, u, color.copy(alpha = if (dotted || chosen) 1f else 0.85f),
                width = (if (dotted) width / 2 else width) + if (chosen) 2.0 else 0.0,
                effect = if (dotted) PathEffect.dashPathEffect(floatArrayOf(0.01f, u(5.0))) else null,
            )
        }
        listOfNotNull(item.head, item.tail).forEach { more ->
            drawArcPiece(
                more, item.r, u, color.copy(alpha = if (chosen) 1f else 0.85f), width = width,
                effect = PathEffect.dashPathEffect(floatArrayOf(0.01f, u(ClockGeometry.MORE))),
            )
        }
    }
    items.forEach { item ->
        val color = palette.mark(item.entry.mark)
        item.stops.forEach { f ->
            val c = at(f, item.r)
            drawCircle(palette.background, radius = u(ClockGeometry.STOP), center = c)
            drawCircle(color, radius = u(ClockGeometry.STOP), center = c, style = Stroke(u(1.6)))
        }
        if (item.dot) {
            val c = at(item.f0, if (item.span) item.r else ClockGeometry.R)
            drawCircle(color, radius = u(ClockGeometry.DOT), center = c)
            if (chosen) drawCircle(palette.text, radius = u(ClockGeometry.DOT + 3), center = c, style = Stroke(u(2.0)))
        }
    }
}

/** Ein Bogen auf dem Kreis mit Radius r von piece.f0 bis piece.f1, runde Enden. */
private fun DrawScope.drawArcPiece(piece: Piece, r: Double, u: (Double) -> Float, color: Color, width: Double, effect: PathEffect?) {
    if (piece.f1 <= piece.f0) return
    val rr = u(r)
    drawArc(
        color,
        startAngle = (piece.f0 * 360 - 90).toFloat(),
        sweepAngle = (min(piece.f1 - piece.f0, 1.0) * 360).toFloat(),
        useCenter = false,
        topLeft = Offset(-rr, -rr),
        size = androidx.compose.ui.geometry.Size(2 * rr, 2 * rr),
        style = Stroke(width = u(width), cap = StrokeCap.Round, pathEffect = effect),
    )
}
