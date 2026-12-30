package org.lcarsng.clock.trip

import org.junit.Assert.assertEquals
import org.junit.Test
import org.lcarsng.clock.calendar.Upcoming
import org.lcarsng.clock.data.DemoDay
import org.lcarsng.clock.face.Clock
import org.lcarsng.clock.face.ClockView
import org.lcarsng.clock.face.Entry
import org.lcarsng.clock.face.Step
import org.lcarsng.clock.face.StepTimeline
import java.util.Locale

/**
 * App (Clock.centre), Zifferblatt (StepTimeline), Widget und Liste „Coming up“ (Upcoming) und Live
 * Update (TripLive) zeigen in jeder Sekunde einer Fahrt denselben Schritt. Zeiten als Wanduhrzeit.
 */
class SameStepTest {

    private fun centre(entries: List<Entry>, now: Long): Step? = Clock.centre(entries, now, ClockView.DAY, null, Locale.ENGLISH).step

    /** Vergleicht jede Sekunde von from bis until (ausschließlich); gibt die Schritte der Reihe nach. */
    private fun compare(entries: List<Entry>, from: Long, until: Long): List<String?> {
        val spans = StepTimeline.spans(entries, from, ::centre)
        val seen = mutableListOf<String?>()
        // Das Live Update zeichnet nur, wenn sein Wecker klingelt; dazwischen steht der letzte Stand.
        var drawn = from
        // Ebenso die Widgets; ihr Wecker (StepAlarm) klingelt eine Sekunde nach dem Wechsel.
        var widget = from
        for (now in from until until) {
            if (TripLive.nextEvent(entries, drawn) == now) drawn = now
            if (StepTimeline.nextChange(entries, widget) == now) widget = now
            val text = centre(entries, now)?.text
            assertEquals("Zifferblatt ${Clock.hhmm(now)} + ${now % 60} s", text, spans.single { now in it.from until it.until }.step?.text)
            assertEquals("Coming up ${Clock.hhmm(now)} + ${now % 60} s", text, (Upcoming.of(entries, entries.map { "" }, widget).current as? Upcoming.Current.Trip)?.step?.text)
            assertEquals("Live Update ${Clock.hhmm(now)} + ${now % 60} s", text, TripLive.shown(entries, drawn)?.let { TripLive.step(it, drawn) }?.text)
            if (seen.isEmpty() || seen.last() != text) seen += text
        }
        return seen
    }

    @Test
    fun fahrtMitSekunden() {
        // Beginn 13:14:37, Ankunft 13:43:31.
        val trip = DemoDay.entries(1_795_478_400L).single { it.steps.isNotEmpty() }
        val seen = compare(listOf(trip), trip.start - TripLive.LEAD, Clock.minute(trip.end) + 60)
        assertEquals(trip.steps.map { it.at }.distinct().size, seen.size)
    }

    @Test
    fun fahrtAufVolleMinuten() {
        val trip = DemoDay.trip(1_795_478_400L)
        val seen = compare(listOf(trip), trip.start - TripLive.LEAD, trip.end + 60)
        assertEquals(trip.steps.last().text, seen.last())
    }

    @Test
    fun anschlussInEigenemTermin() {
        // Ankunft 13:43:31, die nächste Fahrt beginnt 13:44: Ab der Ankunft zeigen alle ihren ersten Schritt.
        val first = DemoDay.entries(1_795_478_400L).single { it.steps.isNotEmpty() }
        val second = DemoDay.trip(first.end)
        compare(listOf(first, second), first.start - TripLive.LEAD, second.end + 60)
    }
}
