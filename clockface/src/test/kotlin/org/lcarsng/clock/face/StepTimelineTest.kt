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

    @Test
    fun wechselHinterDemHorizontZaehltNicht() {
        val now = t("2026-12-29T22:10")
        // Die Fahrt beginnt nach 24 h und 10 min; ihr Vorlauf liegt noch im Horizont.
        val spans = lueckenlos(listOf(trip), now)
        assertEquals("BUS 607 · 22:20", spans.last().step?.text)
        assertEquals(t("2026-12-30T21:20"), spans.last().from)
    }
}
