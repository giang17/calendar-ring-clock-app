package org.lcarsng.clock.trip

import org.junit.Assert.assertEquals
import org.junit.Test
import org.lcarsng.clock.face.Entry
import org.lcarsng.clock.face.Step

/** Wann der Wecker einer Fahrt klingelt (TripLive.nextEvent). Zeiten als Wanduhrzeit in Sekunden. */
class TripLiveTest {

    /** Eine Fahrt um 10:00: Abfahrt 10:00, Aussteigen 10:20 mit Erinnerung, Ankunft 10:25. */
    private val t = 10 * 3_600L
    private val trip = Entry(
        t, t + 25 * 60, title = "Fahrt",
        steps = listOf(Step(t, "BUS 607 · 10:00", ""), Step(t + 20 * 60, "GET OFF 10:20", "", alert = true), Step(t + 25 * 60, "ARRIVAL 10:25", "")),
    )

    @Test
    fun ereignisseDerReiheNach() {
        val got = generateSequence(TripLive.nextEvent(listOf(trip), 0)) { TripLive.nextEvent(listOf(trip), it) }.toList()
        assertEquals(
            listOf(
                t - TripLive.LEAD, // Live Update erscheint
                t + 60, // nach der Abfahrt gilt der nächste Schritt
                t + 20 * 60 - TripLive.ALERT, // Erinnerung ans Aussteigen
                t + 21 * 60,
                t + 26 * 60,
                t + 25 * 60 + TripLive.TAIL, // Live Update verschwindet
            ),
            got,
        )
    }

    @Test
    fun nachEinemNeustartMittenInDerFahrt() {
        // Neu gestellt um 10:12: als Nächstes die Erinnerung, nicht der Beginn.
        assertEquals(t + 19 * 60, TripLive.nextEvent(listOf(trip), t + 12 * 60))
    }

    @Test
    fun ohneFahrtKeinWecker() {
        assertEquals(null, TripLive.nextEvent(emptyList(), t))
        assertEquals(null, TripLive.nextEvent(listOf(trip), trip.end + TripLive.TAIL))
    }
}
