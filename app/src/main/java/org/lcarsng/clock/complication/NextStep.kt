package org.lcarsng.clock.complication

import android.app.PendingIntent
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.datasource.ComplicationDataTimeline
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingTimelineComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.TimeInterval
import androidx.wear.watchface.complications.datasource.TimelineEntry
import org.lcarsng.clock.calendar.TripTexts
import org.lcarsng.clock.data.ClockRepository
import org.lcarsng.clock.data.Wall
import org.lcarsng.clock.face.ALL_DAY_DOT
import org.lcarsng.clock.face.Clock
import org.lcarsng.clock.face.ClockGeometry
import org.lcarsng.clock.face.ClockView
import org.lcarsng.clock.face.Entry
import org.lcarsng.clock.face.Step
import org.lcarsng.clock.presentation.MainActivity
import java.time.Instant
import java.util.Locale

/**
 * Der nächste Schritt einer Fahrt für den Kasten unter der Uhrzeit des eigenen Zifferblatts
 * (Phase 5, #93): Text „BUS 607 · 17:25“, Titel „C3 → RAMERSDORF“ — dieselben Texte wie die Mitte
 * der App (Clock.centre). Ohne Schritt die ganztägigen Einträge von jetzt wie in der App (User
 * 06.12.2026): „● Titel“ je Zeile, weitere als „+n“ an der zweiten; die Farben gibt das
 * Zifferblatt fest vor (erste Zeile wie ein Schritt, zweite weiß), der Punkt hat keine eigene.
 * Damit der Kasten auf die Sekunde wechselt, ohne dass die Uhr zur richtigen Zeit nachfragt,
 * liefert die Datenquelle eine Zeitleiste: für jeden Abschnitt der nächsten 24 Stunden, was dann
 * gilt; ohne Schritt und Ganztägiges nichts (der Kasten fehlt).
 */
object NextStep {
    /** So weit voraus rechnet die Zeitleiste (danach fragt das System ohnehin neu). */
    private const val HORIZON = 24 * 3_600L

    /** Zeitpunkte, an denen sich der Schritt ändern kann (Wanduhrzeit, sortiert, ab now). */
    fun changes(entries: List<Entry>, now: Long): List<Long> {
        val lead = ClockGeometry.STEP_LEAD
        val out = sortedSetOf(now)
        for (e in entries) {
            if (e.allDay) {
                out += e.start
                out += e.end
                continue
            }
            if (e.steps.isEmpty()) continue
            out += e.start - lead
            out += e.end
            e.steps.forEach { out += it.at + 1 } // ein Schritt gilt bis einschließlich at
        }
        var day = now - ClockGeometry.mod(now, 86_400) + 86_400
        while (day < now + HORIZON) { out += day; day += 86_400 }
        return out.filter { it in now until now + HORIZON }
    }

    /**
     * Inhalt des Kastens zu einem Zeitpunkt wie in der App (Ansicht 24 h, laufender Tag): der
     * Schritt, sonst die ganztägigen Einträge als Text und Nebenzeile.
     */
    fun at(entries: List<Entry>, t: Long): Step? {
        val centre = Clock.centre(entries, t, ClockView.DAY, null, Locale.getDefault())
        centre.step?.let { return it }
        val days = centre.allDay.takeIf { it.isNotEmpty() } ?: return null
        val second = days.getOrNull(1)?.let { ALL_DAY_DOT + it.title + if (days.size > 2) "  +${days.size - 2}" else "" }
        return Step(t, ALL_DAY_DOT + days[0].title, second.orEmpty())
    }

    fun data(service: SuspendingTimelineComplicationDataSourceService, step: Step): ComplicationData {
        val open = PendingIntent.getActivity(
            service, 0, Intent(service, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = LongTextComplicationData.Builder(
            PlainComplicationText.Builder(step.text).build(),
            PlainComplicationText.Builder(listOf(step.text, step.sub).filter { it.isNotEmpty() }.joinToString(", ")).build(),
        ).setTapAction(open)
        if (step.sub.isNotEmpty()) builder.setTitle(PlainComplicationText.Builder(step.sub).build())
        return builder.build()
    }
}

/** Datenquelle *Next step*: Zeitleiste der Schritte (LONG_TEXT). */
class NextStepComplicationService : SuspendingTimelineComplicationDataSourceService() {

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationDataTimeline? {
        if (request.complicationType != ComplicationType.LONG_TEXT) return null
        val repository = ClockRepository.get(this)
        repository.load()
        val entries = (repository.state.value.data?.entries ?: emptyList()) + DemoExtra.entries
        val now = Wall.now()
        val points = NextStep.changes(entries, now)
        val timeline = mutableListOf<TimelineEntry>()
        var fallback: Step? = null
        points.forEachIndexed { i, t ->
            val step = NextStep.at(entries, t)
            val data = step?.let { NextStep.data(this, it) } ?: NoDataComplicationData()
            if (step != null && fallback == null) fallback = step
            val until = points.getOrNull(i + 1) ?: (t + 3_600)
            timeline += TimelineEntry(
                TimeInterval(Instant.ofEpochMilli(Wall.toMillis(t)), Instant.ofEpochMilli(Wall.toMillis(until))),
                data,
            )
        }
        // Die Einträge müssen den Typ des Vorgabewerts haben oder „keine Daten“ sein
        // (ComplicationDataTimeline.validate). Darum deckt die Zeitleiste die nächsten 24 Stunden
        // lückenlos ab (ohne Inhalt: keine Daten) und der Vorgabewert ist der erste Schritt — er
        // erschiene erst, wenn 24 Stunden lang niemand neu fragt (UPDATE_PERIOD_SECONDS 900).
        // Ein eigenes Objekt: dasselbe wie in einem Eintrag verweist beim Verpacken auf sich selbst
        // (StackOverflowError in ComplicationData.toBundle, Emulator 27.11.2026).
        val first = fallback ?: return ComplicationDataTimeline(NoDataComplicationData(), emptyList())
        return ComplicationDataTimeline(NextStep.data(this, first), timeline)
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        if (type != ComplicationType.LONG_TEXT) null
        else NextStep.data(this, Step(0, "${TripTexts.of().bus.format("607").uppercase()} · 17:25", "C3 → RAMERSDORF"))
}
