package org.lcarsng.clock.phone.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.lcarsng.clock.calendar.CalendarColors
import org.lcarsng.clock.data.ClockRepository
import org.lcarsng.clock.data.ShowcaseDay
import org.lcarsng.clock.data.Wall
import org.lcarsng.clock.face.Clock
import org.lcarsng.clock.face.ClockGeometry
import org.lcarsng.clock.face.ClockImage
import org.lcarsng.clock.face.ClockPalette
import org.lcarsng.clock.face.ClockView
import org.lcarsng.clock.face.Entry
import org.lcarsng.clock.phone.BuildConfig
import org.lcarsng.clock.phone.FONT_SCALE
import org.lcarsng.clock.phone.MainActivity
import org.lcarsng.clock.phone.PhoneColors
import org.lcarsng.clock.phone.R
import org.lcarsng.clock.phone.timeLabel
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Widget auf dem Startbildschirm (#3; Wahl des Users 30.11.2026, Matrix
 * docs/theme/2026-11-30_handy-widget-varianten.png im privaten Repo, Varianten A, B, D): eines in
 * jeder Größe. Klein nur die Uhr (12 h), breit die Uhr links und die nächsten drei Termine rechts,
 * groß die Uhr oben und vier Termine darunter. Tippen öffnet die App.
 *
 * Die Uhr ist ein Bild aus dem Kern (ClockImage), ohne die Uhrzeit der Mitte: das Bild entsteht nur
 * nach jedem Abruf, alle 15 Minuten und beim Wechsel des Schritts einer Fahrt (StepAlarm) neu
 * (WidgetWorker), eine Uhrzeit darin wäre bis dahin falsch; die Liste nennt nur feste Zeiten.
 */
class ClockWidget : GlanceAppWidget() {

    // Exact: LocalSize ist die wirkliche Größe (Responsive meldet nur die Stufe, die Uhr bliebe
    // klein); die Stufen SMALL, WIDE, LARGE wählen die Anordnung.
    override val sizeMode = SizeMode.Exact

    /**
     * Nach dem Zeichnen hält Glance die Sitzung 45 Sekunden offen und ruft provideGlance in dieser Zeit
     * nicht noch einmal auf. Termine, Uhrzeit und Farben liest darum erst der Inhalt, bei jedem redraw()
     * neu; bis 30.12.2026 ging ein Neuzeichnen in dieser Zeit verloren.
     */
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        ClockRepository.get(context).load()
        provideContent {
            val count by redraws.collectAsState()
            val shown = remember(count) { Shown.of(context) }
            Content(shown.entries, shown.now, shown.colors)
        }
    }

    /** Was das Widget gerade zeigt: Termine, Uhrzeit (Wanduhrzeit) und Farben. */
    private class Shown(val entries: List<Entry>, val now: Long, val colors: WidgetColors) {
        companion object {
            fun of(context: Context): Shown {
                val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val showcase = BuildConfig.DEBUG && prefs.getBoolean(SHOWCASE, false)
                val now = prefs.getString(NOW, null)?.takeIf { showcase }
                    ?.let { LocalDateTime.parse(it).toEpochSecond(ZoneOffset.UTC) } ?: Wall.now()
                val entries = if (showcase) ShowcaseDay.of(now).first else ClockRepository.get(context).state.value.data?.entries.orEmpty()
                return Shown(entries, now, WidgetColors.of(context))
            }
        }
    }

    companion object {
        /** Ab hier die Größen (Launcher-Zellen etwa 2 × 2, 4 × 2, 4 × 4). */
        val SMALL = DpSize(110.dp, 110.dp)
        val WIDE = DpSize(250.dp, 110.dp)
        val LARGE = DpSize(250.dp, 250.dp)

        private const val PREFS = "widget"
        private const val SHOWCASE = "showcase"
        private const val NOW = "now"

        /** Zählt redraw(): Eine offene Sitzung zeichnet dann mit neuen Werten. */
        private val redraws = MutableStateFlow(0)

        /** Alle Widgets jetzt neu zeichnen (WidgetWorker, ThemeChangeWorker). */
        suspend fun redraw(context: Context) {
            redraws.update { it + 1 }
            ClockWidget().updateAll(context)
        }

        /** Nur Debug (MainActivity, Extra widget): der ausgedachte Tag statt des Kalenders. */
        fun setShowcase(context: Context, on: Boolean, now: String?) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(SHOWCASE, on).putString(NOW, now).apply()
            requestUpdate(context)
        }

        /** Alle Widgets neu zeichnen (nach einem Abruf und beim Wechsel des Schritts, PhoneApplication). */
        fun requestUpdate(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                WidgetWorker.NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<WidgetWorker>().build(),
            )
        }
    }
}

/**
 * Farben des Widgets: die, die Android aus dem Hintergrundbild ableitet (Material You), wie das
 * Widget von Google Kalender. Fläche system_accent2_800 (dieselbe wie dort), Ziffern, Linien und
 * Zeiten im Akzent system_accent1_200, Titel weiß; Zeiger und Kalenderfarben bleiben. Wahl des
 * Users 30.11.2026, Variante C der Matrix docs/theme/2026-11-30_handy-widget-farben.png im
 * privaten Repo (dort auch Navy wie die App, B nur die Fläche, D dunklere Fläche). Seit 01.12.2026
 * dieselben wie die Kästen der App (PhoneColors), im hellen Modus hell (Fläche system_accent2_50,
 * Akzent accent1_600, Titel neutral1_900). Ein neues Hintergrundbild kommt mit dem nächsten
 * Neuzeichnen an (spätestens 15 Minuten), ein Wechsel hell/dunkel bei laufender App sofort
 * (PhoneApplication.onConfigurationChanged).
 */
data class WidgetColors(val background: Color, val frame: Color, val text: Color, val ink: (Color) -> Color = { it }) {
    companion object {
        fun of(context: Context) = PhoneColors.of(context).let { WidgetColors(background = it.card, frame = it.accent, text = it.text, ink = it.ink) }
    }
}

private val PAD = 8.dp
private val ROW = 44.dp
private const val MAX_ROWS = 6
private val TWO_COLUMNS = 320.dp
private val COLUMN_GAP = 20.dp
private const val MIN_CLOCK = 0.6f

@Composable
private fun Content(entries: List<Entry>, now: Long, colors: WidgetColors) {
    val size = LocalSize.current
    val wide = size.width >= ClockWidget.WIDE.width
    val tall = size.height >= ClockWidget.LARGE.height
    val upcoming = entries.filter { !it.allDay && it.end > now }.sortedBy { it.start }
    val dayStart = now - ClockGeometry.mod(now, 86_400)
    Box(
        GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ColorProvider(colors.background))
            .cornerRadius(android.R.dimen.system_app_widget_background_radius)
            .padding(PAD)
            .clickable(actionStartActivity<MainActivity>()),
        contentAlignment = Alignment.Center,
    ) {
        val inner = DpSize(size.width - PAD * 2, size.height - PAD * 2)
        when {
            wide && tall -> {
                // Je Termin eine Reihe (mindestens zwei), die Uhr nimmt den Rest, behält aber
                // MIN_CLOCK der Breite. Passen die Termine so nicht untereinander, zwei Spalten mit
                // COLUMN_GAP Abstand (User 30.11.2026: die rechte Spalte klebte am gekürzten Titel,
                // lieber untereinander). Der Launcher von Motorola meldet die Höhe zu klein
                // (562 statt etwa 730 dp); was übrig bleibt, verteilt sich oben und unten.
                val n = upcoming.size
                fun clockFor(rows: Int) = min(inner.width.value, (inner.height - ROW * rows - PAD).value).coerceAtLeast(48f).dp
                // So viele Reihen, wie neben einer Uhr von MIN_CLOCK der Breite Platz haben.
                val fit = ((inner.height - PAD - inner.width * MIN_CLOCK) / ROW).toInt().coerceIn(2, MAX_ROWS)
                val columns = if (n > fit && inner.width >= TWO_COLUMNS) 2 else 1
                val rows = ((n + columns - 1) / columns).coerceIn(2, fit)
                val clock = clockFor(rows)
                Column(
                    GlanceModifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ClockImage(entries, now, colors, clock)
                    Spacer(GlanceModifier.height(PAD))
                    val cell = (inner.width - COLUMN_GAP * (columns - 1)) / columns
                    upcoming.take(rows * columns).chunked(columns).forEach { line ->
                        Row(GlanceModifier.fillMaxWidth().height(ROW)) {
                            line.forEachIndexed { i, e -> EntryRow(e, dayStart, colors, cell, if (i > 0) COLUMN_GAP else 0.dp) }
                        }
                    }
                }
            }
            wide -> Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                val clock = min(inner.height.value, inner.width.value / 2).dp
                ClockImage(entries, now, colors, clock)
                Spacer(GlanceModifier.width(PAD * 2))
                Column {
                    upcoming.take(3).forEach { Box(GlanceModifier.height(ROW)) { EntryRow(it, dayStart, colors, inner.width - clock - PAD * 2) } }
                }
            }
            else -> ClockImage(entries, now, colors, min(inner.width.value, inner.height.value).dp)
        }
    }
}

@Composable
private fun ClockImage(entries: List<Entry>, now: Long, colors: WidgetColors, size: Dp) {
    val context = LocalContext.current
    val px = (size.value * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
    val palette = ClockPalette(background = colors.background, frame = colors.frame, text = colors.text, marks = CalendarColors.marks.mapValues { Color(it.value) }, markInk = colors.ink)
    val bitmap = ClockImage.render(context, px, entries, now, ClockView.HALF, palette, fontScale = FONT_SCALE, showTime = false)
    Image(ImageProvider(bitmap), contentDescription = null, modifier = GlanceModifier.size(size))
}

/** Eine Zeile wie in der Liste der App: Balken in der Farbe des Kalenders, Zeit, Titel. */
@Composable
private fun EntryRow(e: Entry, dayStart: Long, colors: WidgetColors, width: Dp, gap: Dp = 0.dp) {
    val mark = CalendarColors.marks[e.mark]?.let { Color(it) } ?: colors.frame
    // Jede Zeile gleich gebaut, Abstände als padding statt Spacer: mit einem Spacer nur vor der
    // zweiten Spalte verlor am Handy (Launcher von Motorola) der Balken der ersten seine Höhe und
    // Farbe, der Abstand danach fehlte (30.11.2026, im Ansichtsbaum per uiautomator gesehen).
    Row(GlanceModifier.width(width + gap).padding(start = gap), verticalAlignment = Alignment.CenterVertically) {
        Box(GlanceModifier.width(4.dp).height(34.dp).cornerRadius(2.dp).background(ColorProvider(mark))) {}
        Column(GlanceModifier.padding(start = 8.dp)) {
            Text(
                label(e, dayStart), maxLines = 1,
                style = TextStyle(color = ColorProvider(colors.frame), fontSize = 15.sp, fontFamily = FontFamily("sans-serif-condensed")),
            )
            Text(e.title, maxLines = 1, style = TextStyle(color = ColorProvider(colors.text), fontSize = 14.sp))
        }
    }
}

/**
 * Zeit einer Zeile: heute wie in der Liste der App (timeLabel), an späteren Tagen mit Wochentag und
 * Tag davor wie die Mitte der Uhr („DI 1 07:09“). Sonst sähe Morgen aus wie Heute und der Montag
 * der nächsten Woche wie dieser (30.11.2026 gesehen).
 */
private fun label(e: Entry, dayStart: Long, locale: Locale = Locale.getDefault()): String =
    if (!e.allDay && e.start >= dayStart + 86_400) "${Clock.day(e.start, locale)} ${Clock.hhmm(e.start)}" else timeLabel(e, dayStart)

class ClockWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ClockWidget()

    /** Das erste Widget: alle 15 Minuten neu zeichnen (der Zeiger rückt, Vergangenes dimmt). */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WidgetWorker.PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WidgetWorker>(15, TimeUnit.MINUTES).build(),
        )
        ThemeChangeWorker.enqueue(context, ExistingWorkPolicy.KEEP)
    }

    /** Das letzte Widget entfernt: nichts mehr planen. */
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WorkManager.getInstance(context).cancelUniqueWork(WidgetWorker.PERIODIC)
        WorkManager.getInstance(context).cancelUniqueWork(ThemeChangeWorker.WORK)
    }
}

/** Zeichnet alle Widgets neu (alle 15 Minuten, nach jedem Abruf und beim Wechsel des Schritts). */
class WidgetWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        ClockWidget.redraw(applicationContext)
        // Widgets von vor dem 01.12.2026 haben den Auslöser für hell/dunkel noch nicht.
        ThemeChangeWorker.enqueue(applicationContext, ExistingWorkPolicy.KEEP)
        return Result.success()
    }

    companion object {
        const val PERIODIC = "widget"
        const val NOW = "widget-now"
    }
}

/**
 * Zeichnet die Widgets neu, sobald das System zwischen hell und dunkel wechselt oder neue Farben aus
 * dem Hintergrundbild nimmt (WorkManager mit Auslöser auf die Einstellungen ui_night_mode und
 * theme_customization_overlay_packages), auch wenn die App ruht: Motorola friert sie ein
 * (moto_freezer), onConfigurationChanged kam dann nicht an (gemessen 01.12.2026). Danach wartet er
 * auf den nächsten Wechsel. Ein Wechsel nach Zeitplan (Modus AUTO) ändert die Einstellung nicht,
 * dann zieht WidgetWorker binnen 15 Minuten nach.
 */
class ThemeChangeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        ClockWidget.redraw(applicationContext)
        enqueue(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }

    companion object {
        const val WORK = "widget-theme"

        fun enqueue(context: Context, policy: ExistingWorkPolicy) {
            val constraints = androidx.work.Constraints.Builder()
                .addContentUriTrigger(android.provider.Settings.Secure.getUriFor("ui_night_mode"), false)
                .addContentUriTrigger(android.provider.Settings.Secure.getUriFor("theme_customization_overlay_packages"), false)
                .setTriggerContentUpdateDelay(java.time.Duration.ofSeconds(1))
                .setTriggerContentMaxDelay(java.time.Duration.ofSeconds(5))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK, policy, OneTimeWorkRequestBuilder<ThemeChangeWorker>().setConstraints(constraints).build(),
            )
        }
    }
}
