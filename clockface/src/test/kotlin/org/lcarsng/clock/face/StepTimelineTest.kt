package org.lcarsng.clock.face

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale

/** Die Zeitleiste des Kastens im Zifferblatt (StepTimeline). */
class StepTimelineTest {

    private fun t(text: String) = LocalDateTime.parse(text).toEpochSecond(ZoneOffset.UTC)

    /** Fahrt von 22:20 bis 23:10. */
    private val trip = Entry(
        t("2026-12-30T22:20"), t("2026-12-30T23:10"), title = "Trip",
        steps = listOf(
            Step(t("2026-12-30T22:20"), "BUS 607 · 22:20"),
            Step(t("2026-12-30T23:05"), "GET OFF 23:05"),
            Step(t("2026-12-30T23:10"), "ARRIVAL 23:10"),
        ),
    )

    private fun step(entries: List<Entry>, now: Long) = Clock.centre(entries, now, ClockView.DAY, null, Locale.ENGLISH).step

    private fun lueckenlos(entries: List<Entry>, now: Long): List<StepTimeline.Span> {
        val spans = StepTimeline.spans(entries, now, ::step)
        assertEquals("beginnt jetzt", now, spans.first().from)
        assertEquals("reicht bis zum Horizont", now + StepTimeline.HORIZON, spans.last().until)
        spans.zipWithNext { a, b -> assertEquals("ohne Lücke", a.until, b.from) }
        spans.forEach { assertEquals("nicht leer", true, it.until > it.from) }
        return spans
    }

    @Test
    fun ohneLueckeBisZumHorizont() {
        // Während der Fahrt, letzter Wechsel um Mitternacht: um 01:00 endete die Zeitleiste und der
        // erste Schritt erschien wieder.
        val now = t("2026-12-30T22:30")
        val spans = lueckenlos(listOf(trip), now)
        assertEquals("GET OFF 23:05", spans.first().step?.text)
        val spaet = spans.single { t("2026-12-31T01:00") in it.from until it.until }
        assertNull(spaet.step)
        assertEquals(t("2026-12-31T22:30"), spaet.until)
    }

    @Test
    fun ohneTermineUndUmMitternacht() {
        lueckenlos(emptyList(), t("2026-12-30T22:30"))
        // Genau um Mitternacht liegt der nächste Tageswechsel auf dem Horizont.
        val spans = lueckenlos(emptyList(), t("2026-12-30T00:00"))
        assertEquals(1, spans.size)
    }

    /** Alle Wechsel ab now, wie ein Wecker sie der Reihe nach findet. */
    private fun changes(entries: List<Entry>, now: Long) =
        generateSequence(StepTimeline.nextChange(entries, now)) { StepTimeline.nextChange(entries, it) }.toList()

    @Test
    fun widgetNurBeimWechselNeu() {
        // Vorlauf, nach Bus, nach Aussteigen, nach der Ankunft; das Ende selbst ändert nichts.
        val meeting = Entry(t("2026-12-30T22:00"), t("2026-12-30T22:30"), title = "ohne Schritte")
        assertEquals(
            listOf("2026-12-30T21:20", "2026-12-30T22:21", "2026-12-30T23:06", "2026-12-30T23:11").map(::t),
            changes(listOf(meeting, trip), t("2026-12-30T08:00")),
        )
        assertNull(StepTimeline.nextChange(listOf(trip), t("2026-12-30T23:11")))
        assertNull(StepTimeline.nextChange(listOf(meeting), t("2026-12-30T08:00")))
        // Über den Horizont der Zeitleiste hinaus: die Fahrt in drei Tagen bekommt ihren Wecker.
        assertEquals(t("2026-12-30T21:20"), StepTimeline.nextChange(listOf(trip), t("2026-12-27T08:00")))
    }

    @Test
    fun wechselZurNaechstenFahrt() {
        // Die zweite Fahrt wartet schon: Sie gilt ab der Ankunft der ersten, nicht erst eine Minute später.
        val start = t("2026-12-30T23:30")
        val second = Entry(start, start + 600, steps = listOf(Step(start, "BUS 640 · 23:30"), Step(start + 600, "ARRIVAL 23:40")))
        assertEquals(
            listOf("2026-12-30T23:06", "2026-12-30T23:10", "2026-12-30T23:31", "2026-12-30T23:41").map(::t),
            changes(listOf(trip, second), t("2026-12-30T22:30")),
        )
        // Ist der letzte Schritt vorbei, der Termin aber länger, verschwindet die Fahrt mit seinem Ende.
        val long = trip.copy(end = t("2026-12-30T23:20"))
        assertEquals(listOf("2026-12-30T23:11", "2026-12-30T23:21").map(::t), changes(listOf(long), t("2026-12-30T23:06")))
    }

    @Test
    fun wechselHinterDemHorizontZaehltNicht() {
        val now = t("2026-12-29T22:10")
        // Die Fahrt beginnt nach 24 h und 10 min; ihr Vorlauf liegt noch im Horizont.
        val spans = lueckenlos(listOf(trip), now)
        assertEquals("BUS 607 · 22:20", spans.last().step?.text)
        assertEquals(t("2026-12-30T21:20"), spans.last().from)
    }
}
