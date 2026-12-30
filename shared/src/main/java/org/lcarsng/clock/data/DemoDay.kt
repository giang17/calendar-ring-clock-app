package org.lcarsng.clock.data

import org.lcarsng.clock.calendar.Journey
import org.lcarsng.clock.calendar.Leg
import org.lcarsng.clock.calendar.Trips
import org.lcarsng.clock.face.Entry

/**
 * Beispieltag für Bildschirmfotos und die Matrix der Gestaltung (Debug-Builds, Intent demo):
 * nach dem Muster des 24.11.2026 — Dienst von gestern bis 13:00, Fahrt mit Bus 607 um 13:14,
 * ein Termin am Nachmittag, Vollmond, Schulferien —, verschoben auf den Tag von now
 * (Wanduhrzeit); Haltestellen durch Platzhalter ersetzt. Derselbe Tag wie in der Matrix der
 * Uhr (#80, docs/theme/2026-11-26_uhr-wear-varianten.png).
 */
object DemoDay {
    fun entries(now: Long): List<Entry> {
        val day = now - Math.floorMod(now, 86_400L)
        fun at(h: Int, m: Int, s: Int = 0) = day + h * 3600L + m * 60 + s
        val journey = Journey(
            legs = listOf(
                Leg(at(13, 14, 37), at(13, 26), "walk", from = "Home"),
                Leg(at(13, 26), at(13, 42), "ride", "607", "Ramersdorf", "Bonn Hauptbahnhof (ZOB)", "C3"),
                Leg(at(13, 42), at(13, 43, 31), "walk", from = "Destination stop"),
            ),
            to = "Destination",
        )
        return listOf(
            Entry(at(13, 0) - 86_400, at(13, 0), mark = "accent", title = "Duty"),
            Entry(
                at(13, 14, 37), at(13, 43, 31), mark = "frame", title = "Home » Destination (Bus 607)",
                segments = Trips.segments(journey), steps = Trips.steps(journey), lines = Trips.lines(journey),
            ),
            Entry(at(16, 0), at(17, 0), mark = "frame", title = "Appointment"),
            Entry(at(20, 30), at(20, 30), mark = "silver", title = "Full moon"),
            Entry(day, day + 86_400, allDay = true, mark = "link", title = "School holidays"),
        )
    }

    /**
     * Eine ausgedachte Fahrt wie die vom 24.11.2026, gestaucht (Debug-Builds, Intent demoTrip in Uhr
     * und Handy): 1 Minute bis zum Beginn, Fußweg 1 Minute, Warten 1 Minute, Bus 3 Minuten (Vibration
     * 1 Minute vor dem Aussteigen), Fußweg 1 Minute.
     */
    fun trip(now: Long): Entry {
        val t0 = now - now % 60 + 60
        val journey = Journey(
            legs = listOf(
                Leg(t0, t0 + 60, "walk", from = "Home"),
                Leg(t0 + 120, t0 + 300, "ride", "607", "Ramersdorf", "Bonn Hauptbahnhof (ZOB)", "C3"),
                Leg(t0 + 300, t0 + 360, "walk", from = "Destination stop"),
            ),
            to = "Destination",
        )
        return Entry(t0, t0 + 360, mark = "frame", title = "Home » Destination (Bus 607)", segments = Trips.segments(journey), steps = Trips.steps(journey))
    }
}
