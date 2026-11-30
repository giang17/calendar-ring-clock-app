package org.lcarsng.clock.phone.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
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
import org.lcarsng.clock.calendar.CalendarColors
import org.lcarsng.clock.data.ClockRepository
import org.lcarsng.clock.data.ShowcaseDay
import org.lcarsng.clock.data.Wall
import org.lcarsng.clock.face.ClockGeometry
import org.lcarsng.clock.face.ClockImage
import org.lcarsng.clock.face.ClockPalette
import org.lcarsng.clock.face.ClockView
import org.lcarsng.clock.face.Entry
import org.lcarsng.clock.phone.BuildConfig
import org.lcarsng.clock.phone.FONT_SCALE
import org.lcarsng.clock.phone.MainActivity
import org.lcarsng.clock.phone.R
import org.lcarsng.clock.phone.timeLabel
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Widget auf dem Startbildschirm (#3; Wahl des Users 30.11.2026, Matrix
 * docs/theme/2026-11-30_handy-widget-varianten.png im privaten Repo, Varianten A, B, D): eines in
 * jeder Größe. Klein nur die Uhr (12 h), breit die Uhr links und die nächsten drei Termine rechts,
 * groß die Uhr oben und vier Termine darunter. Tippen öffnet die App.
 *
 * Die Uhr ist ein Bild aus dem Kern (ClockImage), ohne die Uhrzeit der Mitte: das Bild entsteht nur
 * nach jedem Abruf und alle 15 Minuten neu (WidgetWorker), eine Uhrzeit darin wäre bis dahin
 * falsch; die Liste nennt nur feste Zeiten.
 */
class ClockWidget : GlanceAppWidget() {

    // Exact: LocalSize ist die wirkliche Größe (Responsive meldet nur die Stufe, die Uhr bliebe
    // klein); die Stufen SMALL, WIDE, LARGE wählen die Anordnung.
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val showcase = BuildConfig.DEBUG && prefs.getBoolean(SHOWCASE, false)
        val now = prefs.getString(NOW, null)?.takeIf { showcase }
            ?.let { LocalDateTime.parse(it).toEpochSecond(ZoneOffset.UTC) } ?: Wall.now()
        val entries = if (showcase) {
            ShowcaseDay.of(now).first
        } else {
            val repository = ClockRepository.get(context)
            repository.load()
            repository.state.value.data?.entries ?: emptyList()
        }
        provideContent { Content(entries, now) }
    }

    companion object {
        /** Ab hier die Größen (Launcher-Zellen etwa 2 × 2, 4 × 2, 4 × 4). */
        val SMALL = DpSize(110.dp, 110.dp)
        val WIDE = DpSize(250.dp, 110.dp)
        val LARGE = DpSize(250.dp, 250.dp)

        private const val PREFS = "widget"
        private const val SHOWCASE = "showcase"
        private const val NOW = "now"

        /** Nur Debug (MainActivity, Extra widget): der ausgedachte Tag statt des Kalenders. */
        fun setShowcase(context: Context, on: Boolean, now: String?) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean(SHOWCASE, on).putString(NOW, now).apply()
            requestUpdate(context)
        }

        /** Alle Widgets neu zeichnen (nach einem Abruf, PhoneApplication.onRefreshed). */
        fun requestUpdate(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                WidgetWorker.NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<WidgetWorker>().build(),
            )
        }
    }
}

private val CARD = Color(0xFF07253F)
private val FRAME = Color(0xFFA7D4FF)
private val TEXT = Color(0xFFFEFEFE)
private val PAD = 8.dp
private val ROW = 44.dp

@Composable
private fun Content(entries: List<Entry>, now: Long) {
    val size = LocalSize.current
    val wide = size.width >= ClockWidget.WIDE.width
    val tall = size.height >= ClockWidget.LARGE.height
    val upcoming = entries.filter { !it.allDay && it.end > now }.sortedBy { it.start }
    val dayStart = now - ClockGeometry.mod(now, 86_400)
    Box(
        GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ImageProvider(R.drawable.widget_background))
            .cornerRadius(android.R.dimen.system_app_widget_background_radius)
            .padding(PAD)
            .clickable(actionStartActivity<MainActivity>()),
        contentAlignment = Alignment.Center,
    ) {
        val inner = DpSize(size.width - PAD * 2, size.height - PAD * 2)
        when {
            wide && tall -> {
                val rows = 2
                val clock = min(inner.width.value, (inner.height - ROW * rows - PAD).value).dp
                Column(GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    ClockImage(entries, now, clock)
                    Spacer(GlanceModifier.height(PAD))
                    val half = (inner.width - PAD) / 2
                    upcoming.take(rows * 2).chunked(2).forEach { pair ->
                        Row(GlanceModifier.fillMaxWidth().height(ROW)) {
                            pair.forEach { EntryRow(it, dayStart, half) }
                        }
                    }
                }
            }
            wide -> Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                val clock = min(inner.height.value, inner.width.value / 2).dp
                ClockImage(entries, now, clock)
                Spacer(GlanceModifier.width(PAD * 2))
                Column {
                    upcoming.take(3).forEach { Box(GlanceModifier.height(ROW)) { EntryRow(it, dayStart, inner.width - clock - PAD * 2) } }
                }
            }
            else -> ClockImage(entries, now, min(inner.width.value, inner.height.value).dp)
        }
    }
}

@Composable
private fun ClockImage(entries: List<Entry>, now: Long, size: Dp) {
    val context = LocalContext.current
    val px = (size.value * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
    val palette = ClockPalette(background = CARD, marks = CalendarColors.marks.mapValues { Color(it.value) })
    val bitmap = ClockImage.render(context, px, entries, now, ClockView.HALF, palette, fontScale = FONT_SCALE, showTime = false)
    Image(ImageProvider(bitmap), contentDescription = null, modifier = GlanceModifier.size(size))
}

/** Eine Zeile wie in der Liste der App: Balken in der Farbe des Kalenders, Zeit, Titel. */
@Composable
private fun EntryRow(e: Entry, dayStart: Long, width: Dp) {
    val mark = CalendarColors.marks[e.mark]?.let { Color(it) } ?: FRAME
    Row(GlanceModifier.width(width), verticalAlignment = Alignment.CenterVertically) {
        Image(
            ImageProvider(R.drawable.widget_bar), contentDescription = null,
            colorFilter = ColorFilter.tint(ColorProvider(mark)),
            modifier = GlanceModifier.width(4.dp).height(34.dp),
        )
        Spacer(GlanceModifier.width(8.dp))
        Column {
            Text(
                timeLabel(e, dayStart), maxLines = 1,
                style = TextStyle(color = ColorProvider(FRAME), fontSize = 15.sp, fontFamily = FontFamily("sans-serif-condensed")),
            )
            Text(e.title, maxLines = 1, style = TextStyle(color = ColorProvider(TEXT), fontSize = 14.sp))
        }
    }
}

class ClockWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ClockWidget()

    /** Das erste Widget: alle 15 Minuten neu zeichnen (der Zeiger rückt, Vergangenes dimmt). */
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WidgetWorker.PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WidgetWorker>(15, TimeUnit.MINUTES).build(),
        )
    }

    /** Das letzte Widget entfernt: nichts mehr planen. */
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WorkManager.getInstance(context).cancelUniqueWork(WidgetWorker.PERIODIC)
    }
}

/** Zeichnet alle Widgets neu (alle 15 Minuten und nach jedem Abruf). */
class WidgetWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        ClockWidget().updateAll(applicationContext)
        return Result.success()
    }

    companion object {
        const val PERIODIC = "widget"
        const val NOW = "widget-now"
    }
}
