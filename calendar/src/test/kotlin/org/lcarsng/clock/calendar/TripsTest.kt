package org.lcarsng.clock.calendar

import org.junit.Assert.assertEquals
import org.lcarsng.clock.face.Clock
import org.lcarsng.clock.face.ClockView
import org.lcarsng.clock.face.Entry
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale

/**
 * Die Fahrt vom 24.11.2026 13:14–13:43 (Bus 607) wie auf der Site, Haltestellen der
 * Wohnung und des Ziels durch Platzhalter ersetzt; erwartete Schritte wie im Bild
 * docs/theme/2026-11-24_kalender-uhr-1h.png.
 */
class TripsTest {

    private fun t(text: String): Long = LocalDateTime.parse(text).toEpochSecond(ZoneOffset.UTC)

    private val journey = Journey(
        legs = listOf(
            Leg(1795526077, 1795526760, "walk", from = "Home"),
            Leg(1795526760, 1795527720, "ride", "607", "Ramersdorf", "Bonn Hauptbahnhof (ZOB)", "C3"),
            Leg(1795527720, 1795527811, "walk", from = "Destination stop"),
        ),
        to = "Destination",
    )

    @Test
    fun linien() {
        assertEquals("Bus 607", Trips.lineName("607", TripTexts.EN))
        assertEquals("S 23", Trips.lineName("S 23"))
        assertEquals("RE5", Trips.lineName("RE5"))
        assertEquals("Line 16", Trips.lineName("16", TripTexts.EN))
    }

    @Test
    fun schritte() {
        val steps = Trips.steps(journey, Locale.ENGLISH)
        assertEquals(
            listOf(
                "WALK 13:14" to "→ BONN HAUPTBAHNHOF (ZOB)",
                "BUS 607 · 13:26" to "C3 → RAMERSDORF",
                "GET OFF 13:42" to "DESTINATION STOP",
                "WALK 13:42" to "→ DESTINATION",
                "ARRIVAL 13:43" to "DESTINATION",
            ),
            steps.map { it.text to it.sub },
        )
        assertEquals("nur vor dem Aussteigen erinnern", listOf(false, false, true, false, false), steps.map { it.alert })
    }

    @Test
    fun schritteZurZeit() {
        val entry = Entry(1795526077, 1795527811, steps = Trips.steps(journey, Locale.ENGLISH), segments = Trips.segments(journey))
        fun at(time: String) = Clock.centre(listOf(entry), t(time), ClockView.HOUR, null, Locale.ENGLISH).step
        assertEquals("WALK 13:14", at("2026-11-24T13:05")?.text)
        assertEquals("BUS 607 · 13:26", at("2026-11-24T13:20")?.text)
        assertEquals("C3 → RAMERSDORF", at("2026-11-24T13:20")?.sub)
        assertEquals("GET OFF 13:42", at("2026-11-24T13:30")?.text)
        assertEquals("ARRIVAL 13:43", at("2026-11-24T13:43")?.text)
    }

    @Test
    fun zeilen() {
        assertEquals(
            listOf(
                "13:14" to "Walk to Bonn Hauptbahnhof (ZOB)",
                "13:26" to "Bus 607 to Ramersdorf · C3",
                "13:42" to "Walk to Destination",
                "13:43" to "Arrival · Destination",
            ),
            Trips.lines(journey, TripTexts.EN),
        )
    }

    @Test
    fun etappen() {
        assertEquals(listOf(true, false, true), Trips.segments(journey).map { it.dotted })
    }

    @Test
    fun titelStartZiel() {
        assertEquals("Home → Destination", Trips.heading(journey))
        // Google Maps: der erste Fußweg ohne Haltestelle, Start aus dem Ort des Termins.
        val google = Journey(listOf(Leg(0, 600, "walk"), Leg(600, 1140, "ride", "N8", "Bonn Hbf", "Stop A")), to = "Target")
        assertEquals("Stop B → Target", Trips.heading(google, "Stop B, 53111 Bonn"))
        assertEquals(null, Trips.heading(google))
        assertEquals(null, Trips.heading(journey.copy(to = "")))
    }

    @Test
    fun steigwechsel() {
        // vrs.de 27.11.2026: N8 bis Bussteig D2, zu Fuß nach B2, N10 ab B2.
        val change = Journey(
            legs = listOf(
                Leg(0, 2160, "ride", "N8", "Oberkassel", "Stop A"),
                Leg(2760, 2880, "walk", from = "Bonn Hauptbahnhof (ZOB)", platform = "D2"),
                Leg(2880, 2940, "ride", "N10", "Heiderhof", "Bonn Hauptbahnhof (ZOB)", "B2"),
            ),
            to = "Target",
        )
        assertEquals("B2", Trips.transfer(change.legs, 1))
        assertEquals("", Trips.transfer(journey.legs, 0))
        assertEquals("Walk to Bonn Hauptbahnhof (ZOB) · B2", Trips.lines(change, TripTexts.EN)[1].second)
        assertEquals("→ B2 · BONN HAUPTBAHNHOF (Z…", Trips.steps(change, Locale.ENGLISH)[2].sub)
        assertEquals("Walk to Bonn Hauptbahnhof (ZOB)", Trips.lines(journey, TripTexts.EN)[0].second)
        // VRS-App: derselbe Halt mit anderen Leerzeichen.
        val app = listOf(Leg(0, 120, "walk", from = "Bertha-von-Suttner-Pl./Beethovenhaus", platform = "C-BE"), Leg(300, 660, "ride", "66", "Bonn Hbf", "Bertha-von-Suttner-Pl. / Beethovenhaus", "A"))
        assertEquals("A", Trips.transfer(app, 0))
    }

    /** #98: Schritte und Zeilen in der Sprache des Geräts (Deutsch, Vietnamesisch). */
    @Test
    fun sprachen() {
        val de = Locale.GERMAN
        assertEquals(
            listOf("FUSSWEG 13:14", "BUS 607 · 13:26", "AUSSTEIGEN 13:42", "FUSSWEG 13:42", "ANKUNFT 13:43"),
            Trips.steps(journey, de).map { it.text },
        )
        assertEquals("Bus 607 Richtung Ramersdorf · C3", Trips.lines(journey, TripTexts.of(de))[1].second)
        assertEquals("Ankunft · Destination", Trips.lines(journey, TripTexts.of(de)).last().second)
        val vi = Locale.forLanguageTag("vi")
        assertEquals(
            listOf("ĐI BỘ 13:14", "BUÝT 607 · 13:26", "XUỐNG XE 13:42", "ĐI BỘ 13:42", "ĐẾN NƠI 13:43"),
            Trips.steps(journey, vi).map { it.text },
        )
        assertEquals("Tuyến 16", Trips.lineName("16", TripTexts.of(vi)))
        val zh = Locale.SIMPLIFIED_CHINESE
        assertEquals(
            listOf("步行 13:14", "公交 607 · 13:26", "下车 13:42", "步行 13:42", "到达 13:43"),
            Trips.steps(journey, zh).map { it.text },
        )
        assertEquals("公交 607 开往 Ramersdorf · C3", Trips.lines(journey, TripTexts.of(zh))[1].second)
        val ja = Locale.JAPANESE
        assertEquals(
            listOf("徒歩 13:14", "バス 607 · 13:26", "降車 13:42", "徒歩 13:42", "到着 13:43"),
            Trips.steps(journey, ja).map { it.text },
        )
        assertEquals("バス 607 Ramersdorf行き · C3", Trips.lines(journey, TripTexts.of(ja))[1].second)
        assertEquals(TripTexts.ZH, TripTexts.of(Locale.TRADITIONAL_CHINESE))
        assertEquals(TripTexts.EN, TripTexts.of(Locale.FRENCH))
    }
}
