package org.lcarsng.clock.calendar

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.util.Locale

/** Ein Stand im Format von /calendar/device/data (Haltestellen als Platzhalter). */
class DeviceDataTest {

    private val json = """
        {"calendars":[["Duty roster","accent","duty"],["Personal","frame","personal"],["Public holidays","status","holidays"]],
         "rows":[
           [11,0,1795435200,1795521600,0,"Duty","Station 1"],
           [12,1,1795526077,1795527811,0,"Home » Destination (Bus 607)","",
             {"legs":[[1795526077,1795526760,"walk","","","Home",""],[1795526760,1795527720,"ride","607","Ramersdorf","Bonn Hauptbahnhof (ZOB)","C3"],[1795527720,1795527811,"walk","","","Destination stop",""]],"to":"Destination"}],
           [13,2,1795478400,1795564800,1,"Holiday",""],
           [14,9,1795478400,1795478400,0,"Unknown calendar",""]
         ],
         "now":1795526400,"from":1795392000,"to":1795737600,"synced":1795522860}
    """.trimIndent()

    @Test
    fun liest() {
        val data = DeviceDataParser.parse(json, Locale.ENGLISH)
        assertEquals(listOf("duty", "personal", "holidays"), data.calendars.map { it.key })
        assertEquals("eine Zeile mit unbekanntem Kalender fällt weg", 3, data.entries.size)
        assertEquals(listOf("duty", "personal", "holidays"), data.calendarOf)
        val (duty, trip, holiday) = data.entries
        assertEquals("accent", duty.mark)
        assertEquals("Duty · Station 1", duty.title)
        assertFalse(duty.allDay)
        assertTrue(holiday.allDay)
        assertEquals(3, trip.segments.size)
        assertEquals("eine Fahrt heißt Start → Ziel", "Home → Destination", trip.title)
        assertEquals("BUS 607 · 13:26", trip.steps[1].text)
        assertEquals(1795526400, data.now)
        assertEquals(1795522860, data.synced)
    }

    /** Derselbe Stand, geschrieben in Berlin, gelesen auf einem Gerät in zone. */
    private fun read(zone: String, written: String = "Europe/Berlin") = DeviceDataParser.parse(
        JSONObject(json).put("zone", written).toString(), Locale.ENGLISH, zone = ZoneId.of(zone),
    )

    @Test
    fun andereZeitzoneDesGeraets() {
        val home = read("Europe/Berlin")
        val london = read("Europe/London")
        assertFalse(home.rezoned)
        assertTrue(london.rezoned)
        assertEquals(ZoneId.of("Europe/London"), london.zone)
        val (duty, trip, holiday) = london.entries
        // Derselbe Augenblick, eine Stunde früher auf der Uhr; auch jede Etappe und ihr Text.
        assertEquals(home.entries[0].start - 3_600, duty.start)
        assertEquals(home.entries[0].end - 3_600, duty.end)
        assertEquals(home.entries[1].segments.map { it.start - 3_600 to it.end - 3_600 }, trip.segments.map { it.start to it.end })
        assertEquals("BUS 607 · 12:26", trip.steps[1].text)
        assertEquals(home.now - 3_600, london.now)
        // Ganztägiges und der geladene Zeitraum behalten ihr Datum.
        assertEquals(home.entries[2].start to home.entries[2].end, holiday.start to holiday.end)
        assertEquals(home.from to home.to, london.from to london.to)
    }

    @Test
    fun andereZeitzoneMitAnderemDatum() {
        // Dienst ab 23.11.2026 12:00 in Berlin: in Auckland (12 Stunden weiter, dort Sommerzeit) 0 Uhr am Tag danach.
        val home = read("Europe/Berlin").entries[0]
        assertEquals(home.start + 12 * 3_600, read("Pacific/Auckland").entries[0].start)
    }

    @Test
    fun standOhneZeitzoneBleibt() {
        // Eine ältere Handy-App nennt keine Zone, eine unbekannte zählt nicht.
        val plain = DeviceDataParser.parse(json, Locale.ENGLISH, zone = ZoneId.of("Europe/London"))
        assertFalse(plain.rezoned)
        assertEquals(1795435200L, plain.entries[0].start)
        assertEquals(1795435200L, read("Europe/London", written = "Nirgendwo/Stadt").entries[0].start)
    }
}
