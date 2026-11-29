package org.lcarsng.clock.calendar

import org.json.JSONArray
import org.json.JSONObject
import org.lcarsng.clock.face.Entry
import java.util.Locale

/** Ein Kalender der Site: Name, Farbname (Marke der Einträge), Maschinenname. */
data class SiteCalendar(val label: String, val color: String, val key: String)

/**
 * Die Termine eines Stands im Format von /calendar/device/data der Site (Modul lcars_calendar,
 * DeviceDataController, #80), seit Phase 4 des Plans …-handykalender.md gebaut von der Handy-App
 * (CalendarPayload.build) und so per Data Layer an die Uhr gegeben: Termine des Zeitraums from bis
 * to (gestern bis 7 Tage voraus), alle Zeiten als Wanduhrzeit.
 */
data class DeviceData(
    val calendars: List<SiteCalendar>,
    val entries: List<Entry>,
    /** Kalender (Maschinenname) je Eintrag, in derselben Reihenfolge. */
    val calendarOf: List<String>,
    val now: Long,
    val from: Long,
    val to: Long,
    /** Letzter Abgleich der Site mit Google, 0 = nie. */
    val synced: Long,
)

object DeviceDataParser {

    /**
     * Liest die JSON-Antwort. Je Zeile [ID, Kalender, Beginn, Ende, ganztägig, Titel, Ort]
     * und bei einer Fahrt als achtes Feld {legs, to}; je Etappe [Beginn, Ende, walk|ride,
     * Linie, Richtung, Abfahrt, Steig]. Die Marke eines Eintrags ist der Farbname seines
     * Kalenders (CalendarColors); der Titel ist Titel · Ort, bei einer Fahrt „Start → Ziel“
     * (Trips.heading()).
     */
    fun parse(json: String, locale: Locale = Locale.getDefault(), texts: TripTexts = TripTexts.of(locale)): DeviceData {
        val root = JSONObject(json)
        val calendars = root.getJSONArray("calendars").let { list ->
            (0 until list.length()).map { i ->
                val c = list.getJSONArray(i)
                SiteCalendar(c.optString(0), c.optString(1), c.optString(2))
            }
        }
        val rows = root.getJSONArray("rows")
        val entries = mutableListOf<Entry>()
        val calendarOf = mutableListOf<String>()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONArray(i)
            val calendar = calendars.getOrNull(row.optInt(1, -1)) ?: continue
            val start = row.getLong(2)
            val end = maxOf(row.getLong(3), start)
            val journey = row.optJSONObject(7)?.let(::journey)
            val location = row.optString(6)
            entries += Entry(
                start = start,
                end = end,
                allDay = row.optInt(4) == 1,
                mark = calendar.color,
                // Eine Fahrt heißt „Start → Ziel“ (#96), andere Termine Titel · Ort.
                title = journey?.let { Trips.heading(it, location) }
                    ?: (row.optString(5) + if (location.isNotEmpty()) " · $location" else ""),
                segments = journey?.let(Trips::segments) ?: emptyList(),
                steps = journey?.let { Trips.steps(it, locale, texts) } ?: emptyList(),
                lines = journey?.let { Trips.lines(it, texts) } ?: emptyList(),
            )
            calendarOf += calendar.key
        }
        return DeviceData(
            calendars = calendars,
            entries = entries,
            calendarOf = calendarOf,
            now = root.optLong("now"),
            from = root.optLong("from"),
            to = root.optLong("to"),
            synced = root.optLong("synced"),
        )
    }

    private fun journey(o: JSONObject): Journey? {
        val legs = o.optJSONArray("legs") ?: return null
        if (legs.length() == 0) return null
        return Journey(
            legs = (0 until legs.length()).map { i ->
                val l: JSONArray = legs.getJSONArray(i)
                Leg(l.getLong(0), l.getLong(1), l.optString(2), l.optString(3), l.optString(4), l.optString(5), l.optString(6))
            },
            to = o.optString("to"),
        )
    }
}
