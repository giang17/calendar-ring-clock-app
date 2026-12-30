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
import org.lcarsng.clock.face.ClockTexts
import org.lcarsng.clock.face.ClockView
import org.lcarsng.clock.face.Entry
import org.lcarsng.clock.face.Step
import org.lcarsng.clock.face.StepTimeline
import org.lcarsng.clock.presentation.MainActivity
import java.time.Instant
import java.util.Locale

/**
 * Der nächste Schritt einer Fahrt für den Kasten unter der Uhrzeit des eigenen Zifferblatts
 * (Phase 5, #93): Text „BUS 607 · 17:25“, Titel „C3 → RAMERSDORF“ — dieselben Texte wie die Mitte
 * der App (Clock.centre). Ohne Schritt liefert die eigene Datenquelle *All-day* (User 06.12.2026)
 * an derselben Stelle die ganztägigen Einträge von jetzt wie in der App: „● Titel“ je Zeile,
 * weitere als „+n“ an der zweiten; das Zifferblatt setzt sie linksbündig in seinen festen Farben,
 * der Punkt hat keine eigene. Damit der Kasten auf die Sekunde wechselt, ohne dass die Uhr zur
 * richtigen Zeit nachfragt, liefern beide eine Zeitleiste: für jeden Abschnitt der nächsten
 * 24 Stunden, was dann gilt; sonst nichts (der Kasten fehlt). Die Abschnitte rechnet StepTimeline
 * in clockface.
 */
object NextStep {
    /** Schritt zu einem Zeitpunkt wie in der App (Ansicht 24 h, laufender Tag). */
    fun at(entries: List<Entry>, t: Long): Step? =
        Clock.centre(entries, t, ClockView.DAY, null, Locale.getDefault()).step

    /**
     * Die ganztägigen Einträge zu einem Zeitpunkt als Text und Nebenzeile, wie in der App nur
     * ohne Schritt; sonst null.
     */
    fun allDayAt(entries: List<Entry>, t: Long): Step? {
        val centre = Clock.centre(entries, t, ClockView.DAY, null, Locale.getDefault())
        if (centre.step != null) return null
        val days = centre.allDay.takeIf { it.isNotEmpty() } ?: return null
        val second = days.getOrNull(1)?.let { ALL_DAY_DOT + it.title + if (days.size > 2) "  +${days.size - 2}" else "" }
        return Step(t, ALL_DAY_DOT + days[0].title, second.orEmpty())
    }

    /**
     * Zeitleiste der nächsten 24 Stunden aus content (null: keine Daten). Die Einträge müssen den
     * Typ des Vorgabewerts haben oder „keine Daten“ sein (ComplicationDataTimeline.validate).
     * Darum deckt die Zeitleiste die nächsten 24 Stunden lückenlos ab (ohne Inhalt: keine Daten)
     * und der Vorgabewert ist der erste Inhalt — er erschiene erst, wenn 24 Stunden lang niemand
     * neu fragt (UPDATE_PERIOD_SECONDS 900). Ein eigenes Objekt: dasselbe wie in einem Eintrag
     * verweist beim Verpacken auf sich selbst (StackOverflowError in ComplicationData.toBundle,
     * Emulator 27.11.2026).
     */
    suspend fun timeline(
        service: SuspendingTimelineComplicationDataSourceService,
        content: (List<Entry>, Long) -> Step?,
    ): ComplicationDataTimeline {
        val repository = ClockRepository.get(service)
        repository.load()
        val entries = (repository.state.value.data?.entries ?: emptyList()) + DemoExtra.entries
        val spans = StepTimeline.spans(entries, Wall.now(), content)
        val timeline = spans.map { span ->
            TimelineEntry(
                TimeInterval(Instant.ofEpochMilli(Wall.toMillis(span.from)), Instant.ofEpochMilli(Wall.toMillis(span.until))),
                span.step?.let { data(service, it) } ?: NoDataComplicationData(),
            )
        }
        val first = spans.firstNotNullOfOrNull { it.step } ?: return ComplicationDataTimeline(NoDataComplicationData(), emptyList())
        return ComplicationDataTimeline(data(service, first), timeline)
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

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationDataTimeline? =
        if (request.complicationType != ComplicationType.LONG_TEXT) null
        else NextStep.timeline(this, NextStep::at)

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        if (type != ComplicationType.LONG_TEXT) null
        else NextStep.data(this, Step(0, "${TripTexts.of().bus.format("607").uppercase()} · 17:25", "C3 → RAMERSDORF"))
}

/** Datenquelle *All-day*: Zeitleiste der ganztägigen Einträge, solange kein Schritt gilt (LONG_TEXT). */
class AllDayComplicationService : SuspendingTimelineComplicationDataSourceService() {

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationDataTimeline? =
        if (request.complicationType != ComplicationType.LONG_TEXT) null
        else NextStep.timeline(this, NextStep::allDayAt)

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        if (type != ComplicationType.LONG_TEXT) null
        else NextStep.data(this, Step(0, ALL_DAY_DOT + ClockTexts.of().allDay, ""))
}
