package org.lcarsng.clock.complication

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.WeightedElementsComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.ComplicationDataTimeline
import androidx.wear.watchface.complications.datasource.SuspendingTimelineComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.TimeInterval
import androidx.wear.watchface.complications.datasource.TimelineEntry
import org.lcarsng.clock.calendar.CalendarColors
import org.lcarsng.clock.data.ClockRepository
import org.lcarsng.clock.data.Wall
import org.lcarsng.clock.face.Clock
import org.lcarsng.clock.face.ClockGeometry
import org.lcarsng.clock.face.ClockTexts
import org.lcarsng.clock.face.ClockView
import org.lcarsng.clock.face.Entry
import org.lcarsng.clock.face.Item
import org.lcarsng.clock.presentation.MainActivity
import java.time.Instant

/**
 * Bahnen für das eigene Zifferblatt im Watch Face Format (Phase 5, #93; Plan
 * docs/plaene/2026-11-27_plan-zifferblatt-wff.md, Weg B). WFF kann Bögen nicht aus Daten
 * zeichnen, aber eine Folge von Farben mit Gewichten als Bogen (WeightedStroke): Je Bahn liefert
 * eine Datenquelle die laufende Hälfte des Tages (0–12 bzw. 12–24 Uhr) als Lücken (durchsichtig)
 * und Termine (Farbe des Kalenders), gewichtet nach Sekunden. Fenster und Termine kommen aus dem
 * Kern wie in der App (Clock.layout, Ansicht 12 h wie die Startansicht der App, seit 28.11.2026;
 * vorher 24 h); Bahn 1 ist die äußere.
 */
object Lanes {
    private const val TAG = "Lanes"

    /**
     * Farbe der Lücken: fast durchsichtig statt 0 — das Zifferblatt liest die Farben als Hex-Text,
     * ein ganz durchsichtiges Schwarz (0) scheitert dort mit „Unknown color“ (Emulator, 27.11.2026).
     * Bis 03.12.2026 die Kartenfläche mit 6 % (#1007253F); auf dem schwarzen Zifferblatt zeigte das
     * navyblaue Ringe, darum Schwarz mit 6 %. Mit #01000000 blieb das Zifferblatt auf der Pixel
     * Watch 5 ganz schwarz, mit #10000000 nicht (03.12.2026).
     */
    const val GAP = 0x10000000

    /** Deckkraft der Bögen wie in der App (ClockFace: nicht gewählt 0,85). */
    private const val ALPHA = 0.85f

    /** Plätze für Bahnen im Zifferblatt (watchface/tools/watchface.py, LANES). */
    const val COUNT = 3

    /** Ansicht des Zifferblatts (watchface/tools/watchface.py, HOURS). */
    val VIEW = ClockView.HALF

    /** Bahnen des laufenden Umlaufs: Fenster und Termine je Bahn. */
    class Turn(val start: Long, val end: Long, val lanes: List<List<Item>>)

    /**
     * Verteilt die Termine des laufenden Umlaufs (12 h) auf COUNT Bahnen.
     *
     * Eine Komplikation trägt höchstens getMaxElements() Elemente (im Emulator Wear OS 7 gemessen:
     * 7). Zwischen Terminen liegen durchsichtige Lücken, also passen höchstens (max − 1) / 2
     * Termine auf eine Bahn. Darum verteilt das Zifferblatt selbst: der Reihe nach auf die erste
     * Bahn, auf der sich nichts überschneidet und noch Platz ist (anders als die App, die nur bei
     * Überschneidung nach innen rückt); was auf keine Bahn passt, fällt weg (Log). Punkte am
     * Beginn der Termine gab es kurz (27.11.2026, zweite Spur), sie wirkten nur halb gezeichnet und
     * sind wieder raus (Wunsch des Users).
     */
    fun turn(entries: List<Entry>, now: Long, max: Int = maxElements()): Turn {
        val layout = Clock.layout(entries, now, VIEW, null, 0.0)
        val start = layout.first
        val end = layout.end
        val perLane = maxOf(1, (max - 1) / 2)
        val spans = layout.items.filter { it.span && minOf(it.to, end) > maxOf(it.from, start) }
            .sortedWith(compareBy({ it.from }, { -it.to }))
        val lanes = List(COUNT) { mutableListOf<Item>() }
        for (item in spans) {
            val target = lanes.firstOrNull { l -> l.size < perLane && l.none { it.to > item.from && it.from < item.to } }
            if (target == null) Log.w(TAG, "no lane for ${item.entry.title.take(30)} (${Clock.hhmm(item.from)})") else target += item
        }
        return Turn(start, end, lanes)
    }

    private fun color(item: Item): Int =
        (CalendarColors.marks[item.entry.mark] ?: CalendarColors.marks.values.first()).toInt()

    /** Elemente einer Bahn: (Gewicht in Sekunden, Farbe ARGB); leer, wenn im Umlauf nichts auf ihr liegt. */
    fun elements(entries: List<Entry>, now: Long, lane: Int): List<Pair<Float, Int>> {
        val w = turn(entries, now)
        val items = w.lanes.getOrNull(lane) ?: return emptyList()
        if (items.isEmpty()) return emptyList()
        val out = mutableListOf<Pair<Float, Int>>()
        var at = w.start
        for (item in items) {
            val from = maxOf(item.from, at)
            val to = minOf(item.to, w.end)
            if (to <= from) continue
            if (from > at) out += (from - at).toFloat() to GAP
            out += (to - from).toFloat() to withAlpha(color(item), ALPHA)
            at = to
        }
        if (w.end > at) out += (w.end - at).toFloat() to GAP
        return out
    }

    /** Höchstzahl der Elemente je Komplikation (auf dem Gerät). */
    fun maxElements(): Int = WeightedElementsComplicationData.getMaxElements()

    private fun withAlpha(argb: Int, alpha: Float): Int =
        (Math.round(((argb ushr 24) and 0xFF) * alpha) shl 24) or (argb and 0x00FFFFFF)

    /** Daten für das Zifferblatt; zu viele Elemente: die kürzesten Termine fallen in die Lücken. */
    fun data(context: Context, elements: List<Pair<Float, Int>>, lane: Int, what: String = "lane"): ComplicationData {
        val max = maxElements()
        var list = if (elements.isEmpty()) listOf(VIEW.length.toFloat() to GAP) else elements
        while (list.size > max) {
            // Kürzesten farbigen Abschnitt durchsichtig machen und mit den Nachbarn verschmelzen.
            val i = list.indices.filter { list[it].second != GAP }.minByOrNull { list[it].first } ?: break
            Log.w(TAG, "$what $lane: ${list.size} > $max elements, dropping one of ${list[i].first} s")
            val merged = list.toMutableList().also { it[i] = it[i].first to GAP }
            list = merged.fold(mutableListOf()) { acc, e ->
                if (acc.isNotEmpty() && acc.last().second == GAP && e.second == GAP) acc[acc.size - 1] = acc.last().first + e.first to GAP else acc += e
                acc
            }
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return WeightedElementsComplicationData.Builder(
            list.map { (weight, color) -> WeightedElementsComplicationData.Element(weight, color) },
            PlainComplicationText.Builder(ClockTexts.of().laneDescription.format(lane)).build(),
        ).setText(PlainComplicationText.Builder("${what.first().uppercaseChar()}$lane").build())
            .setTapAction(open)
            .build()
    }
}

/**
 * Gemeinsamer Teil der drei Datenquellen; lane 1 = äußere Bahn.
 *
 * Die Bahnen ändern sich nur mit neuen Daten (nach jedem Abruf stößt die App sie an,
 * Complications.requestUpdates) und zum Wechsel des Umlaufs um 12 und 24 Uhr. Darum fragt die Uhr
 * nur alle 30 Minuten (UPDATE_PERIOD_SECONDS 1800, bis 27.11.2026 alle 5 Minuten), und die
 * Datenquelle liefert eine Zeitleiste: bis zum Ende der Hälfte die laufende, danach 12 Stunden
 * lang die nächste — so wechselt das Zifferblatt ohne Nachfrage. Das Dimmen des Vergangenen
 * rechnet das Zifferblatt selbst.
 */
abstract class LaneComplicationService(private val lane: Int) : SuspendingTimelineComplicationDataSourceService() {

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationDataTimeline? {
        if (request.complicationType != ComplicationType.WEIGHTED_ELEMENTS) return null
        val repository = ClockRepository.get(this)
        repository.load()
        val data = repository.state.value.data
        if (data == null && DemoExtra.entries.isEmpty()) return null
        val entries = (data?.entries ?: emptyList()) + DemoExtra.entries
        val now = Wall.now()
        val length = Lanes.VIEW.length
        val next = now - ClockGeometry.mod(now, length) + length
        fun on(t: Long) = Lanes.data(this, Lanes.elements(entries, t, lane - 1), lane)
        fun span(from: Long, to: Long) = TimeInterval(Instant.ofEpochMilli(Wall.toMillis(from)), Instant.ofEpochMilli(Wall.toMillis(to)))
        // Vorgabewert und Einträge je eigene Objekte (dasselbe Objekt verweist beim Verpacken auf
        // sich selbst, StackOverflowError; siehe NextStep).
        return ComplicationDataTimeline(
            on(now),
            listOf(
                TimelineEntry(span(now, next), on(now)),
                TimelineEntry(span(next, next + length), on(next)),
            ),
        )
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        if (type != ComplicationType.WEIGHTED_ELEMENTS) return null
        // Beispiel für 12–24 Uhr (Vorschau um 17:20, PREVIEW_TIME im Zifferblatt): Dienst 14–22 Uhr
        // auf Bahn 1, ein Termin 17–18 Uhr auf Bahn 2.
        val sample = when (lane) {
            1 -> listOf(2 * 3600f to Lanes.GAP, 8 * 3600f to 0xD9A6843F.toInt(), 2 * 3600f to Lanes.GAP)
            2 -> listOf(5 * 3600f to Lanes.GAP, 3600f to 0xD9A7D4FF.toInt(), 6 * 3600f to Lanes.GAP)
            else -> emptyList()
        }
        return Lanes.data(this, sample, lane)
    }
}

class Lane1ComplicationService : LaneComplicationService(1)
class Lane2ComplicationService : LaneComplicationService(2)
class Lane3ComplicationService : LaneComplicationService(3)

