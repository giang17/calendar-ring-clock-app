package org.lcarsng.clock.calendar.source

import org.junit.Assert.assertEquals
import org.junit.Test
import org.lcarsng.clock.calendar.DeviceDataParser
import org.lcarsng.clock.calendar.Journey
import org.lcarsng.clock.calendar.Leg
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/** Aufbereitung und Antwort einer Quelle wie /calendar/device/data (Plan …-handykalender.md, Phase 1). */
class CalendarPayloadTest {

    private val berlin = ZoneId.of("Europe/Berlin")

    /** Unix-Zeit einer Uhrzeit in Berlin. */
    private fun at(s: String) = LocalDateTime.parse(s).atZone(berlin).toEpochSecond()

    /** Wanduhrzeit (als UTC gelesen). */
    private fun wall(s: String) = LocalDateTime.parse(s).toEpochSecond(ZoneOffset.UTC)

    private val school = SourceCalendar("school", "School holidays", "link", titleCut = " Nordrhein-Westfalen")
    private val moon = SourceCalendar("moon", "Moon phases", "silver", timeFromTitle = true, timeZone = "UTC")

    @Test
    fun titelKuerzen() {
        val e = RawEvent(1, "school", at("2026-12-23T00:00"), at("2027-01-07T00:00"), true, "Weihnachtsferien Nordrhein-Westfalen")
        assertEquals("Weihnachtsferien", CalendarPayload.prepare(e, school, berlin).title)
        // Steht der Text vorn, bleibt der Titel (wie mb_strpos > 0 auf der Site).
        val front = e.copy(title = " Nordrhein-Westfalen")
        assertEquals(" Nordrhein-Westfalen", CalendarPayload.prepare(front, school, berlin).title)
    }

    @Test
    fun uhrzeitAusDemTitelWieAmHandy() {
        // Am Handy liefert Google die Mondphasen in der Sprache des Kontos (gemessen 29.11.2026):
        // „Letztes Viertel um 07:09 Uhr“, Uhrzeit in der Zeitzone des Kalenders (Europe/Berlin).
        val phone = SourceCalendar("cal9", "Mondphasen", "silver", timeFromTitle = true, timeZone = "Europe/Berlin")
        val e = RawEvent(3, "cal9", at("2026-12-01T00:00"), at("2026-12-02T00:00"), true, "Letztes Viertel um 07:09 Uhr")
        assertEquals(RawEvent(3, "cal9", at("2026-12-01T07:09"), at("2026-12-01T07:09"), false, "Letztes Viertel"), CalendarPayload.prepare(e, phone, berlin))
        // Englisch mit Bindewort und 12-Stunden-Zeit, Französisch mit „à“.
        val en = CalendarPayload.prepare(e.copy(title = "Full moon at 3:53 PM"), phone, berlin)
        assertEquals("Full moon" to at("2026-12-01T15:53"), en.title to en.start)
        val fr = CalendarPayload.prepare(e.copy(title = "Pleine lune à 15:53"), phone, berlin)
        assertEquals("Pleine lune" to at("2026-12-01T15:53"), fr.title to fr.start)
        // Ohne Uhrzeit bleibt der Termin ganztägig.
        assertEquals(e.copy(title = "Vollmond"), CalendarPayload.prepare(e.copy(title = "Vollmond"), phone, berlin))
    }

    @Test
    fun uhrzeitAusDemTitel() {
        // Ganztägig am 24.12.2026 (0 Uhr Berlin), Uhrzeit in der Zeitzone des Kalenders (UTC).
        val e = RawEvent(2, "moon", at("2026-12-24T00:00"), at("2026-12-25T00:00"), true, "Vollmond 01:28")
        val got = CalendarPayload.prepare(e, moon, berlin)
        val moment = LocalDateTime.parse("2026-12-24T01:28").toEpochSecond(ZoneOffset.UTC)
        assertEquals(RawEvent(2, "moon", moment, moment, false, "Vollmond"), got)
        assertEquals("Full moon", CalendarPayload.prepare(e.copy(title = "Full moon 9:05 pm"), moon, berlin).title)
        assertEquals(
            LocalDateTime.parse("2026-12-24T21:05").toEpochSecond(ZoneOffset.UTC),
            CalendarPayload.prepare(e.copy(title = "Full moon 9:05 pm"), moon, berlin).start,
        )
        // Ohne gültige Uhrzeit bleibt alles, wie es ist.
        assertEquals(e, CalendarPayload.prepare(e.copy(title = "Vollmond 25:10"), moon, berlin).copy(title = "Vollmond 01:28"))
    }

    @Test
    fun ganztaegigAusAndroid() {
        // CalendarContract legt Ganztägige auf 0 Uhr UTC; die Uhr rechnet mit 0 Uhr in ihrer Zone.
        val utc = LocalDateTime.parse("2026-11-29T00:00").toEpochSecond(ZoneOffset.UTC)
        assertEquals(at("2026-11-29T00:00"), CalendarPayload.allDayStart(utc, berlin))
        assertEquals(wall("2026-11-29T00:00"), CalendarPayload.wall(CalendarPayload.allDayStart(utc, berlin), berlin))
    }

    @Test
    fun fensterUndAntwort() {
        val now = at("2026-11-29T13:30")
        val (from, to) = CalendarPayload.deviceWindow(now, berlin)
        assertEquals(at("2026-11-28T00:00"), from)
        assertEquals(at("2026-12-07T00:00"), to)
        val duty = SourceCalendar("duty", "Duty roster", "accent")
        val personal = SourceCalendar("personal", "Personal", "frame")
        val events = listOf(
            RawEvent(10, "personal", at("2026-11-29T15:00"), at("2026-11-29T16:00"), false, "Kaffee", "Café"),
            RawEvent(11, "duty", at("2026-11-28T13:00"), at("2026-11-29T12:59"), false, "Early shift"),
            RawEvent(12, "personal", at("2026-11-20T10:00"), at("2026-11-20T11:00"), false, "Vorbei"),
            RawEvent(13, "other", at("2026-11-29T10:00"), at("2026-11-29T11:00"), false, "Kalender nicht gewählt"),
            RawEvent(
                14, "personal", at("2026-11-30T09:05"), at("2026-11-30T09:15"), false, "Fahrt", "",
                "Linie 62 in Richtung Bonn Hbf von Musterdorf Rathaus mit Abfahrt um 09:05 nehmen und hier aussteigen: " +
                    "Bertha-von-Suttner-Platz (6 min, 3 Haltestellen)\n\n4 min zu Fuß (300 m)\n\nAnkunft bei Markt",
            ),
        )
        val json = CalendarPayload.build(listOf(duty, personal), events, berlin, now, synced = at("2026-11-29T13:25"))
        assertEquals(wall("2026-11-29T13:30"), json.getLong("now"))
        assertEquals(wall("2026-11-28T00:00"), json.getLong("from"))
        assertEquals(wall("2026-12-07T00:00"), json.getLong("to"))
        assertEquals(wall("2026-11-29T13:25"), json.getLong("synced"))
        val rows = json.getJSONArray("rows")
        assertEquals(listOf(11L, 10L, 14L), (0 until rows.length()).map { rows.getJSONArray(it).getLong(0) })

        // Der Rest der App liest es wie die Antwort der Site.
        val data = DeviceDataParser.parse(json.toString(), Locale.GERMAN, zone = berlin)
        assertEquals(listOf("duty", "personal", "personal"), data.calendarOf)
        assertEquals("Early shift", data.entries[0].title)
        assertEquals("Kaffee · Café", data.entries[1].title)
        assertEquals("Musterdorf Rathaus → Markt", data.entries[2].title)
        assertEquals(wall("2026-11-30T09:05"), data.entries[2].start)
        assertEquals(wall("2026-11-30T09:15"), data.entries[2].end)
        assertEquals(2, data.entries[2].segments.size)
    }

    /** Titel und ob es eine Fahrt ist, je Zeile der Antwort. */
    private fun titlesAndTrips(events: List<RawEvent>, readTrip: ((String, Long, Long) -> Journey?)? = null): List<Pair<String, Boolean>> {
        val calendars = listOf(SourceCalendar("personal", "Personal", "frame"))
        val now = at("2026-11-29T13:30")
        val json = if (readTrip == null) CalendarPayload.build(calendars, events, berlin, now)
        else CalendarPayload.build(calendars, events, berlin, now, readTrip = readTrip)
        val rows = json.getJSONArray("rows")
        return (0 until rows.length()).map { rows.getJSONArray(it).let { r -> r.getString(5) to (r.length() > 7) } }
    }

    private val coffee = RawEvent(20, "personal", at("2026-11-29T15:00"), at("2026-11-29T16:00"), false, "Kaffee")
    private val invitation = RawEvent(21, "personal", at("2026-11-29T17:00"), at("2026-11-29T18:00"), false, "Einladung", description = "x")

    @Test
    fun unlesbareBeschreibungHaeltDieAnderenNichtAuf() {
        // Eine Dauer jenseits von Int brach bis 30.12.2026 das Lesen aller Termine ab.
        val huge = invitation.copy(description = "Walk 99999999999 min (650 m)")
        assertEquals(listOf("Kaffee", "Einladung"), titlesAndTrips(listOf(huge, coffee)).map { it.first })
    }

    @Test
    fun gescheiterterLeserErgibtGewoehnlichenTermin() {
        val got = titlesAndTrips(listOf(invitation, coffee.copy(description = "ok"))) { text, start, end ->
            if (text == "x") error("Leser gescheitert") else Journey(listOf(Leg(start, end, "walk")))
        }
        assertEquals(listOf("Kaffee" to true, "Einladung" to false), got)
    }

    private val london = ZoneId.of("Europe/London")

    /** Fahrt mit der 66 am 30.11.2026 von 12:14 bis 12:50 Ortszeit Bonn. */
    private val tram = RawEvent(
        30, "personal", at("2026-11-30T12:14"), at("2026-11-30T12:50"), false, "Fahrt",
        description = "STR 66\nNach Siegburg\nAb 12:14 Bonn Hbf\nAn 12:50 Siegburg/Bonn\n",
    )

    /** Etappen einer Fahrt als „Beginn–Ende“, gelesen auf einem Gerät in zone; leer = keine Fahrt. */
    private fun legs(event: RawEvent, zone: ZoneId, calendarZone: String = ""): List<String> {
        val json = CalendarPayload.build(listOf(SourceCalendar("personal", "Personal", "frame", timeZone = calendarZone)), listOf(event), zone, at("2026-11-30T08:00"))
        val legs = json.getJSONArray("rows").getJSONArray(0).optJSONObject(7)?.getJSONArray("legs") ?: return emptyList()
        return (0 until legs.length()).map { i -> legs.getJSONArray(i).let { hhmm(it.getLong(0)) + "–" + hhmm(it.getLong(1)) } }
    }

    private fun hhmm(wall: Long) = LocalDateTime.ofEpochSecond(wall, 0, ZoneOffset.UTC).toLocalTime().toString()

    @Test
    fun fahrtAufEinemGeraetInAndererZeitzone() {
        // Das Handy ist in London, die Uhrzeiten im Text sind Ortszeit in Bonn (Termin oder Kalender).
        assertEquals(listOf("12:14–12:50"), legs(tram, berlin))
        assertEquals(listOf("11:14–11:50"), legs(tram.copy(timeZone = "Europe/Berlin"), london))
        assertEquals(listOf("11:14–11:50"), legs(tram.copy(timeZone = "UTC"), london, calendarZone = "Europe/Berlin"))
        // Kennt niemand die Zone der Fahrt, passen die Zeiten nicht: ein gewöhnlicher Termin.
        assertEquals(emptyList<String>(), legs(tram, london))
    }

    @Test
    fun utcIstKeineOrtszeitEinerFahrt() {
        // Um eine Stunde verschoben, Termin aus einer .ics-Datei (UTC): 13:14 ist zufällig 12:14 UTC.
        val moved = tram.copy(start = tram.start + 3_600, end = tram.end + 3_600, timeZone = "UTC")
        assertEquals(emptyList<String>(), legs(moved, berlin, calendarZone = "Europe/Berlin"))
    }

    @Test
    fun standNenntSeineZeitzone() {
        assertEquals("Europe/Berlin", CalendarPayload.build(emptyList(), emptyList(), berlin, at("2026-11-29T13:30")).getString("zone"))
    }
}
