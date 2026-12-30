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
                t + 25 * 60, // Ankunft: wartet schon eine Fahrt, gilt sie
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

    /** Eine Fahrt mit einem Aussteigen am Ende, Zeiten in Minuten ab 10:00. */
    private fun ride(from: Int, to: Int, title: String) =
        Entry(t + from * 60, t + to * 60, title = title, steps = listOf(Step(t + from * 60, "BUS", ""), Step(t + to * 60, "GET OFF", "", alert = true)))

    @Test
    fun jedeFahrtErinnertAnsAussteigen() {
        // Zwei Verbindungen gespeichert: A 10:00–11:00, B 10:05–10:30. Um 10:29 muss B vibrieren, auch
        // wenn das Live Update A zeigt (bis 30.12.2026 blieb B stumm).
        val trips = listOf(ride(0, 60, "A"), ride(5, 30, "B"))
        val now = t + 29 * 60
        assertEquals("A", TripLive.shown(trips, now)?.title)
        assertEquals(listOf("B"), TripLive.dueAlerts(trips, now).map { it.first.title })
        assertEquals(now, TripLive.nextEvent(trips, now - 1))
        // Eine Minute vorher und nach der Minute des Aussteigens nicht.
        assertEquals(0, TripLive.dueAlerts(trips, now - 1).size)
        assertEquals(0, TripLive.dueAlerts(trips, t + 31 * 60).size)
    }

    @Test
    fun anschlussInEigenemTermin() {
        // A kommt um 10:20 an, B fährt um 10:20 ab und hält um 10:22: ab der Ankunft gilt B.
        val trips = listOf(ride(0, 20, "A"), ride(20, 22, "B"))
        assertEquals("A", TripLive.shown(trips, t + 20 * 60 - 1)?.title)
        assertEquals("B", TripLive.shown(trips, t + 20 * 60)?.title)
        assertEquals(listOf("B"), TripLive.dueAlerts(trips, t + 21 * 60).map { it.first.title })
        // Danach bleibt die letzte Ankunft noch TAIL stehen.
        assertEquals("B", TripLive.shown(trips, t + 23 * 60)?.title)
        assertEquals(null, TripLive.shown(trips, t + 22 * 60 + TripLive.TAIL))
    }

    @Test
    fun auchFahrtenInDenNaechstenTagen() {
        // Das Handy ist seit dem letzten Stand weg: die Fahrt in drei Tagen braucht trotzdem ihren Wecker.
        val later = ride(3 * 24 * 60, 3 * 24 * 60 + 30, "in drei Tagen")
        val past = ride(-60, -30, "vorbei")
        val meeting = Entry(t, t + 3_600, title = "ohne Schritte")
        val trips = TripLive.upcoming(listOf(later, past, trip, meeting), t)
        assertEquals(listOf("Fahrt", "in drei Tagen"), trips.map { it.title })
        assertEquals(later.start - TripLive.LEAD, TripLive.nextEvent(trips, trip.end + TripLive.TAIL))
    }
}
