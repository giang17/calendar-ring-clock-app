package org.lcarsng.clock.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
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
}
