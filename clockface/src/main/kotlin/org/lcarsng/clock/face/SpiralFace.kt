package org.lcarsng.clock.face

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Größe der Kürzel der Tage: so hoch wie Antonio in höchstens LABEL_SIZE (Einheiten der Zeichnung)
 * und höchstens LABEL_SHARE des Abstands der Windungen.
 */
/**
 * Ganztägige Einträge in der Spirale (Wahl des Users 05.12.2026): LINE dünne Linien (Uhr), ARC
 * Bögen gut halb so breit wie die der Einträge (Handy, mehr Platz). Beide auf der Linie unter den
 * übrigen Einträgen, mehrere nebeneinander.
 */
enum class SpiralAllDay { LINE, ARC }

/** Breite der Linien von SpiralAllDay.LINE und Abstand zwischen zwei Bahnen, in Einheiten. */
private const val ALL_DAY_LINE = 1.6
private const val ALL_DAY_GAP = 1.6

/** Breite der Bögen von SpiralAllDay.ARC als Anteil der Breite der Bögen, Abstand in Einheiten. */
private const val ALL_DAY_ARC_SHARE = 0.55
private const val ALL_DAY_ARC_GAP = 1.8

/** So viel Rand bleibt um das Kürzel eines Tags frei von ganztägigen Linien, in Einheiten. */
private const val ALL_DAY_LABEL_PAD = 3.0

private const val LABEL_SIZE = 14.0
private const val LABEL_SHARE = 0.68

/** Höhe der Versalien und Ziffern von Antonio als Anteil der Schriftgröße (sCapHeight 1760 / 2048). */
private const val ANTONIO_CAP_HEIGHT = 0.86

/**
 * Die Kürzel der Tage stehen in der Schrift des Systems, Medium, heute Bold (Wahl des Users
 * 04.12.2026, Variante D der Matrix auf der Uhr): Antonio ist in der Woche auf der Uhr zu schmal
 * und zu dünn. LABEL_CAP_HEIGHT: Höhe ihrer Versalien als Anteil der Schriftgröße (Roboto 0,71,
 * gerundet); damit sind die Kürzel so hoch, wie sie in Antonio wären.
 */
private val LABEL_FONT = FontFamily.Default
private const val LABEL_CAP_HEIGHT = 0.72

/** Deckkraft der Kürzel der übrigen Tage; heute steht in palette.text. */
private const val LABEL_OPACITY = 0.6f

/** So weit vor dem Beginn der Linie reicht die Maske des Vergangenen (runde Enden der Bögen), in Umläufen. */
private const val PAST_LEAD = 1.0 / 48

/**
 * Die Spirale als Bild (Plan der Ansicht vom 03.12.2026, Vorbild /calendar/spiral der Site): die
 * Tage als Windungen von innen (gestern) nach außen, je 24 h mit Mitternacht oben, die Einträge als
 * Bögen und Punkte auf der Linie, jetzt als rote Speiche mit Ring, in der Mitte die Uhrzeit (verschoben
 * der Tag, um den sie steht, Spiral.centreText), oben an
 * jeder Windung das Kürzel ihres Tags (in der Schrift des Systems, LABEL_FONT). Rand, Farben und
 * Schrift sonst wie ClockFace. Keine eigene Bedienung: Wischen und Krone gehören dem Nutzer (die App
 * wechselt zoom); mit onTap meldet die Spirale den getippten Eintrag (null: daneben; Spiral.hit,
 * 24 dp Spielraum), selected hebt einen hervor, onLongPress wie bei ClockFace. onCentreTap: ein
 * Tippen in die Mitte (innerhalb der innersten Windung, Spiral.inCentre) geht dorthin statt an onTap
 * (Handy: wechselt fünf Tage, drei Tage und Tag, User 05. und 13.12.2026).
 *
 * now und alle Zeiten der Einträge sind Wanduhrzeit (Model.kt). zoom: FIVE_DAYS (gestern bis in
 * drei Tagen, mit Etappen), WEEK (9 Tage, Fahrten als ein Bogen; in den Apps nicht mehr angeboten),
 * THREE_DAYS (mit Etappen) oder DAY (heute in 6-h-Windungen, mit Etappen); shift verschiebt die Windungen um so viele Tage (0: um
 * heute; Speiche und Dimmen bleiben bei jetzt). Ganztägige Einträge liegen als Ebene 0 unter den übrigen
 * auf der Linie ihrer Tage (allDay: dünne Linien oder Bögen), mehrere nebeneinander; oben an jeder
 * Windung lassen sie dem Kürzel Platz. Einen Ruhemodus
 * hat die Spirale nicht (dort bleibt der Ring in 24 h, Wahl des Users 03.12.2026).
 */
@Composable
fun SpiralFace(
    entries: List<Entry>,
    now: Long,
    modifier: Modifier = Modifier,
    zoom: SpiralZoom = SpiralZoom.FIVE_DAYS,
    shift: Int = 0,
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
    allDay: SpiralAllDay = SpiralAllDay.LINE,
    onCentreTap: (() -> Unit)? = null,
) {
    val measurer = rememberTextMeasurer()
    // Die zuletzt gezeichnete Lage für die Trefferprüfung (kein State: ändert nichts am Bild).
    val drawn = remember { arrayOfNulls<Any>(2) }
    val tapped by rememberUpdatedState(onTap)
    val longPressed by rememberUpdatedState(onLongPress)
    val centreTapped by rememberUpdatedState(onCentreTap)
    val tap = if (onTap == null && onLongPress == null && onCentreTap == null) Modifier else Modifier.pointerInput(onTap != null, onLongPress != null, onCentreTap != null) {
        detectTapGestures(
            onLongPress = if (onLongPress == null) null else { _ -> longPressed?.invoke() },
            onTap = if (onTap == null && onCentreTap == null) null else { p ->
                val layout = drawn[0] as? SpiralLayout
                if (layout != null) {
                    val unit = drawn[1] as Float
                    val x = ((p.x - size.width / 2f) / unit).toDouble()
                    val y = ((p.y - size.height / 2f) / unit).toDouble()
                    val centre = centreTapped
                    if (centre != null && Spiral.inCentre(layout, x, y)) {
                        centre()
                    } else {
                        val slack = 24.dp.toPx() / unit
                        tapped?.invoke(Spiral.hit(layout, x, y, slack.toDouble()))
                    }
                }
            },
        )
    }
    Canvas(
        modifier
            .aspectRatio(1f)
            .then(tap),
    ) {
        val (layout, unit) = drawSpiral(
            measurer, entries, now, zoom, palette, dimPast, locale, fontScale, numerals, fontFamily, selected, centreFrames,
            allDay = allDay,
            shift = shift,
        )
        drawn[0] = layout
        drawn[1] = unit
    }
}

/**
 * Die Zeichnung von SpiralFace in einen beliebigen DrawScope, auch ohne Compose-Oberfläche (wie
 * drawClock). Gibt die gezeichnete Lage und die Pixel je Einheit zurück (Trefferprüfung).
 * showTime = false lässt die Uhrzeit der Mitte weg; ihr Platz bleibt.
 */
fun DrawScope.drawSpiral(
    measurer: TextMeasurer,
    entries: List<Entry>,
    now: Long,
    zoom: SpiralZoom,
    palette: ClockPalette,
    dimPast: Boolean,
    locale: Locale,
    fontScale: Float,
    numerals: Boolean,
    fontFamily: FontFamily,
    selected: Entry?,
    centreFrames: Boolean,
    showTime: Boolean = true,
    allDay: SpiralAllDay = SpiralAllDay.LINE,
    shift: Int = 0,
): Pair<SpiralLayout, Float> {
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

    // Mitte zuerst: der Kasten der Uhrzeit bestimmt, wo die innerste Windung beginnt. Sein Platz
    // aus festen Ziffern („00:00“), damit die Spirale nicht mit jeder Minute ihre Weite ändert.
    val timeStyle = style(22.0, palette.frame)
    val time = measure(Spiral.centreText(now, shift, locale), timeStyle)
    val room = measure("00:00", timeStyle)
    val halfWidth = maxOf(room.size.width, time.size.width) / 2.0 / unit + FRAME_PAD_X
    val halfHeight = room.size.height / 2.0 / unit + FRAME_PAD_Y
    val corner = hypot(halfWidth, halfHeight)
    val layout = Spiral.layout(entries, now, zoom.spec(now, corner + ClockGeometry.CLEAR, shift), locale)
    val spec = layout.spec

    fun line(u0: Double, u1: Double, shift: Double = 0.0) = Path().apply {
        spec.polyline(u0, u1, shift = shift).forEachIndexed { i, (x, y) -> if (i == 0) moveTo(u(x), u(y)) else lineTo(u(x), u(y)) }
    }

    // Kürzel der Tage, höchstens LABEL_SHARE des Abstands der Windungen, auch mit größerer Schrift
    // (fontScale). Schon hier gemessen: ihre Breite hält die ganztägigen Linien von ihnen fern.
    val labelSize = min(LABEL_SIZE, spec.pitch * LABEL_SHARE / fontScale) * ANTONIO_CAP_HEIGHT / LABEL_CAP_HEIGHT
    val labelTexts = layout.labels.map { label ->
        measure(
            label.text,
            (if (label.today) style(labelSize, palette.text, FontWeight.Bold) else style(labelSize, palette.frame, FontWeight.Medium, alpha = LABEL_OPACITY))
                .copy(fontFamily = LABEL_FONT),
        )
    }
    val widestLabel = labelTexts.maxOfOrNull { it.size.width } ?: 0

    /**
     * Ganztägige Einträge (Ebene 0): je Bahn ein Strich auf der Linie, um Mitternacht oben (ganze
     * Stellen) unterbrochen, so weit das breiteste Kürzel und ALL_DAY_LABEL_PAD reichen.
     */
    fun drawDays() {
        val width = if (allDay == SpiralAllDay.LINE) ALL_DAY_LINE else layout.width * ALL_DAY_ARC_SHARE
        val step = width + if (allDay == SpiralAllDay.LINE) ALL_DAY_GAP else ALL_DAY_ARC_GAP
        val alpha = if (allDay == SpiralAllDay.LINE) 0.9f else 0.6f
        layout.days.forEach { day ->
            val shift = day.shift(step)
            fun gap(at: Double) = (widestLabel / 2.0 / unit + ALL_DAY_LABEL_PAD) / (ClockGeometry.TAU * (spec.radius(at) + shift))
            var a = day.u0
            while (a < day.u1) {
                val k = floor(a + 0.5)
                val from = max(a, k + gap(k))
                val to = min(day.u1, k + 1 - gap(k + 1))
                if (to > from) {
                    drawPath(
                        line(from, to, shift),
                        palette.mark(day.entry.mark).copy(alpha = alpha),
                        style = Stroke(u(width), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
                a = k + 1
            }
        }
    }

    /** Bögen, dann Haltestellen und Punkte; chosen: voll deckend, 2 breiter, Punkt mit Ring. */
    fun drawItems(items: List<SpiralItem>, chosen: Boolean) {
        items.filter { it.span }.forEach { item ->
            val color = palette.mark(item.entry.mark)
            item.pieces.forEach { piece ->
                if (piece.u1 <= piece.u0) return@forEach
                val width = (if (piece.dotted) layout.width / 2 else layout.width) + if (chosen) 2.0 else 0.0
                drawPath(
                    line(piece.u0, piece.u1),
                    color.copy(alpha = if (piece.dotted || chosen) 1f else 0.85f),
                    style = Stroke(
                        width = u(width), cap = StrokeCap.Round, join = StrokeJoin.Round,
                        pathEffect = if (piece.dotted) PathEffect.dashPathEffect(floatArrayOf(0.01f, u(5.0))) else null,
                    ),
                )
            }
        }
        items.forEach { item ->
            val color = palette.mark(item.entry.mark)
            item.stops.forEach { stop ->
                val (x, y) = spec.point(stop)
                val c = Offset(u(x), u(y))
                drawCircle(palette.background, radius = u(ClockGeometry.STOP), center = c)
                drawCircle(color, radius = u(ClockGeometry.STOP), center = c, style = Stroke(u(1.6)))
            }
            if (item.dot) {
                val (x, y) = spec.point(item.u0)
                val c = Offset(u(x), u(y))
                drawCircle(color, radius = u(layout.dot), center = c)
                if (chosen) drawCircle(palette.text, radius = u(layout.dot + 3), center = c, style = Stroke(u(2.0)))
            }
        }
    }

    translate(size.width / 2, size.height / 2) {
        // Nur die eigene Fläche (wie drawClock).
        drawRect(palette.background, topLeft = Offset(-size.width / 2, -size.height / 2), size = size)
        drawDial(layout.ticks, palette, unit, fontScale, numerals, ::u, ::at) { text, st -> measure(text, st) }
        // Die Linie der Spirale, dünn wie der Außenkreis.
        drawPath(line(0.0, spec.turns.toDouble()), palette.frame.copy(alpha = 0.18f), style = Stroke(u(1.0), cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Eigene Ebene für Bögen und Punkte wie in drawClock: die Maske des Vergangenen wirkt nur
        // auf sie. Vergangen ist der Streifen um die Linie (± halber Abstand der Windungen) vom
        // Beginn bis jetzt; der gewählte Eintrag kommt erst danach, damit er voll zu sehen ist.
        val half = u(ClockGeometry.HALF)
        drawContext.canvas.saveLayer(Rect(-half, -half, half, half), Paint())
        drawDays()
        drawItems(layout.items.filter { it.entry != selected }, chosen = false)
        val pastTo = min(spec.turnOf(now), spec.turns.toDouble())
        if (dimPast && pastTo > 0) {
            val edge = spec.pitch / 2
            val strip = Path().apply {
                spec.polyline(-PAST_LEAD, pastTo, shift = -edge).forEachIndexed { i, (x, y) -> if (i == 0) moveTo(u(x), u(y)) else lineTo(u(x), u(y)) }
                spec.polyline(-PAST_LEAD, pastTo, shift = edge).asReversed().forEach { (x, y) -> lineTo(u(x), u(y)) }
                close()
            }
            drawPath(strip, Color.Black.copy(alpha = palette.pastOpacity), blendMode = BlendMode.DstIn)
        }
        drawContext.canvas.restore()
        drawItems(layout.items.filter { it.entry == selected }, chosen = true)

        // Kürzel der Tage oben zwischen den Windungen, heute hell (gemessen oben bei labelTexts).
        layout.labels.zip(labelTexts).forEach { (label, text) ->
            // Die Mitte der Großbuchstaben und Ziffern auf die Mitte zwischen den Windungen (der Kasten
            // der Zeile läge tiefer: über den Versalien ist mehr Raum als darunter).
            val capCentre = text.firstBaseline - (LABEL_CAP_HEIGHT / 2 * labelSize * unit * fontScale).toFloat()
            drawText(text, topLeft = Offset(-text.size.width / 2f, u(-label.r) - capCentre))
        }

        // Jetzt über allem, nie gedimmt: Speiche vom Kasten der Uhrzeit zum Rand, Ring auf der Linie.
        layout.now?.let { n ->
            drawLine(palette.hand, at(n, corner), at(n, ClockGeometry.R + 4), strokeWidth = u(2.0), cap = StrokeCap.Round)
            val (x, y) = spec.point(n)
            val c = Offset(u(x), u(y))
            drawCircle(palette.background, radius = u(layout.dot), center = c)
            drawCircle(palette.hand, radius = u(layout.dot), center = c, style = Stroke(u(2.0)))
        }
        if (centreFrames) {
            drawRoundRect(
                palette.frame.copy(alpha = 0.18f),
                topLeft = Offset(u(-halfWidth), u(-halfHeight)),
                size = Size(u(2 * halfWidth), u(2 * halfHeight)),
                cornerRadius = CornerRadius(u(FRAME_RADIUS)),
                style = Stroke(u(1.0)),
            )
        }
        if (showTime) {
            drawText(time, topLeft = Offset(-time.size.width / 2f, -time.size.height / 2f))
        }
    }
    return layout to unit
}
