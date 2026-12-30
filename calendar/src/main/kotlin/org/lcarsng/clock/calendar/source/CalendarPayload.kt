package org.lcarsng.clock.calendar.source

import org.json.JSONArray
import org.json.JSONObject
import org.lcarsng.clock.calendar.Journey
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Ein Kalender einer Quelle mit seinen Einstellungen (wie lcars_calendar.settings:calendars der Site).
 *
 * - key: Maschinenname bzw. Rolle („duty“ für den Dienst, Widget und Komplikation fragen danach).
 * - color: Farbname der Farbtafel (CalendarColors, z. B. accent, frame, status).
 * - titleCut: Text, ab dem der Titel abgeschnitten wird (Schulferien: „ Nordrhein-Westfalen“).
 * - timeFromTitle: Uhrzeit aus dem Titel („Vollmond 14:30“ → Punkt um 14:30; Mondphasen).
 * - timeZone: Zeitzone des Kalenders (für timeFromTitle), leer = UTC.
 */
data class SourceCalendar(
    val key: String,
    val label: String,
    val color: String,
    val titleCut: String = "",
    val timeFromTitle: Boolean = false,
    val timeZone: String = "",
)

/**
 * Ein Termin wie in der Tabelle lcars_calendar_event der Site: Beginn und Ende als Unix-Zeit;
 * ganztägige auf 0 Uhr der Zeitzone, in der die Uhr rechnet (allDayStart()).
 */
data class RawEvent(
    val id: Long,
    val calendar: String,
    val start: Long,
    val end: Long,
    val allDay: Boolean,
    val title: String,
    val location: String = "",
    val description: String = "",
    /** Zeitzone des Termins (EVENT_TIMEZONE), leer = unbekannt; für die Uhrzeiten einer Fahrt. */
    val timeZone: String = "",
)

/**
 * Termine einer Quelle als Antwort im Format von /calendar/device/data — Port von
 * CalendarSync::prepare() und CalendarData::payload() der Site (Plan
 * docs/plaene/2026-11-29_plan-uhr-datenquelle-handykalender.md, Phase 1). DeviceDataParser liest
 * das Ergebnis wie die Antwort der Site; so bleibt der Rest der App gleich, welche Quelle auch liefert.
 */
object CalendarPayload {

    /**
     * Uhrzeit am Ende des Titels. Die Site bekommt die Mondphasen von Google als „Vollmond 01:28“
     * (auch „3:53pm“); am Handy kommt derselbe Kalender in der Sprache des Kontos, auf Deutsch
     * „Vollmond um 15:53 Uhr“ (gemessen 29.11.2026, moto g85). Darum darf hier — anders als im
     * Muster der Site — nach der Uhrzeit ein kurzes Wort stehen („Uhr“, „h“) und davor ein
     * Bindewort (CONNECTOR), beides fällt aus dem Titel. Was das Muster der Site trifft, ergibt
     * dasselbe.
     */
    private val TIME_IN_TITLE = Regex("^(.*\\S)\\s+(\\d{1,2}):(\\d{2})\\s*([ap]\\.?m\\.?)?(?:\\s+\\p{L}{1,4}\\.?)?$", RegexOption.IGNORE_CASE)
    private val CONNECTOR = Regex("\\s+(?:um|at|à|a las|a la|às|alle|om|kl\\.?|vào lúc|lúc|o)$", RegexOption.IGNORE_CASE)

    /** Wie viele Tage nach heute die Uhr bekommt (DEVICE_DAYS_AHEAD der Site). */
    const val DAYS_AHEAD = 7

    /** Unix-Zeit als Wanduhrzeit (Sekunden, als UTC gelesen) der Zeitzone zone. */
    fun wall(time: Long, zone: ZoneId): Long = time + zone.rules.getOffset(Instant.ofEpochSecond(time)).totalSeconds

    /** Eine Wanduhrzeit der Zone from als Wanduhrzeit der Zone to: derselbe Augenblick. */
    fun rezone(wall: Long, from: ZoneId, to: ZoneId): Long =
        wall(LocalDateTime.ofEpochSecond(wall, 0, ZoneOffset.UTC).atZone(from).toEpochSecond(), to)

    /** Die Zeitzone zu einem Namen („Europe/Berlin“); null, wenn er leer oder unbekannt ist. */
    fun zoneOf(name: String): ZoneId? = name.takeIf { it.isNotEmpty() }?.let { runCatching { ZoneId.of(it) }.getOrNull() }

    /** Gestern 0 Uhr bis Ende des DAYS_AHEAD. Tags nach heute, als Unix-Zeit, Ende ausschließlich. */
    fun deviceWindow(now: Long, zone: ZoneId): Pair<Long, Long> {
        val today = Instant.ofEpochSecond(now).atZone(zone).toLocalDate()
        return today.minusDays(1).atStartOfDay(zone).toEpochSecond() to
            today.plusDays(DAYS_AHEAD + 1L).atStartOfDay(zone).toEpochSecond()
    }

    /**
     * Beginn eines ganztägigen Termins aus einem Kalender, der ihn auf 0 Uhr UTC legt (Android
     * CalendarContract): 0 Uhr desselben Datums in zone, wie die Site ihn speichert.
     */
    fun allDayStart(utcSeconds: Long, zone: ZoneId): Long =
        LocalDate.ofEpochDay(Math.floorDiv(utcSeconds, 86_400L)).atStartOfDay(zone).toEpochSecond()

    /**
     * Titel kürzen und Uhrzeit aus dem Titel (CalendarSync::prepare()). Ganztägige stehen auf 0 Uhr in
     * zone; deren Datum ist das Datum beim Kalender, die Uhrzeit gilt in dessen Zeitzone.
     */
    fun prepare(event: RawEvent, calendar: SourceCalendar, zone: ZoneId): RawEvent {
        var title = event.title
        if (calendar.titleCut.isNotEmpty()) {
            val cut = title.indexOf(calendar.titleCut)
            if (cut > 0) title = title.substring(0, cut).trimEnd()
        }
        if (calendar.timeFromTitle) {
            val m = TIME_IN_TITLE.find(title)
            if (m != null) {
                var hour = m.groupValues[2].toInt()
                val minute = m.groupValues[3].toInt()
                val ampm = m.groupValues[4].lowercase().replace(".", "")
                if (ampm.isNotEmpty()) hour = hour % 12 + if (ampm == "pm") 12 else 0
                if (hour < 24 && minute < 60) {
                    val own = zoneOf(calendar.timeZone) ?: ZoneOffset.UTC
                    val date = Instant.ofEpochSecond(event.start).atZone(zone).toLocalDate()
                    val moment = date.atTime(LocalTime.of(hour, minute)).atZone(own).toEpochSecond()
                    return event.copy(start = moment, end = moment, allDay = false, title = m.groupValues[1].replace(CONNECTOR, ""))
                }
            }
        }
        return event.copy(title = title)
    }

    /**
     * Die Antwort wie /calendar/device/data: calendars [Name, Farbe, Schlüssel], rows je Termin
     * [ID, Kalender, Beginn, Ende, ganztägig, Titel, Ort] und bei einer Fahrt {legs, to} als achtes
     * Feld, dazu now, from, to und synced — alle Zeiten als Wanduhrzeit von zone — und zone selbst
     * (ihr Name), damit ein Gerät in einer anderen Zeitzone umrechnen kann. events sind schon
     * aufbereitet (prepare()); nur die, die das Fenster berühren, geordnet wie die Site (Beginn,
     * ganztägige zuerst, Titel). readTrip liest die Fahrt aus einer Beschreibung (für Tests ersetzbar).
     */
    fun build(
        calendars: List<SourceCalendar>,
        events: List<RawEvent>,
        zone: ZoneId,
        now: Long,
        window: Pair<Long, Long>? = deviceWindow(now, zone),
        synced: Long = now,
        readTrip: (String, Long, Long) -> Journey? = TripParser::parse,
    ): JSONObject {
        val index = calendars.withIndex().associate { (i, c) -> c.key to i }
        val rows = JSONArray()
        events
            .filter { it.calendar in index && (window == null || (it.end > window.first && it.start < window.second)) }
            .sortedWith(compareBy<RawEvent> { it.start }.thenByDescending { it.allDay }.thenBy { it.title.lowercase() })
            .forEach { e ->
                val i = index.getValue(e.calendar)
                rows.put(row(e, i, zone, listOf(e.timeZone, calendars[i].timeZone), readTrip))
            }
        return JSONObject()
            .put("calendars", JSONArray(calendars.map { JSONArray(listOf(it.label, it.color, it.key)) }))
            .put("rows", rows)
            .put("now", wall(now, zone))
            .apply {
                if (window != null) {
                    put("from", wall(window.first, zone))
                    put("to", wall(window.second, zone))
                }
            }
            .put("synced", if (synced > 0) wall(synced, zone) else 0)
            .put("zone", zone.id)
    }

    /**
     * Die Fahrt aus der Beschreibung eines Termins in Wanduhrzeit von zone, oder null. Die Uhrzeiten im
     * Text sind Ortszeit; steht das Gerät in einer anderen Zeitzone als die Fahrt (Reise), passen sie
     * dort nicht zum Termin. Darum der Reihe nach in der Zone des Geräts, dann in denen des Termins und
     * seines Kalenders (others) lesen — welche stimmt, entscheidet TripParser (MAX_OFF). UTC zählt dabei
     * nicht: so kommen Termine aus .ics-Dateien, Ortszeit einer Fahrt ist es nie.
     *
     * Beschreibungen kommen auch aus fremden Einladungen: Scheitert ein Leser an einer, bleibt sie ein
     * gewöhnlicher Termin und hält die übrigen nicht auf (30.12.2026).
     */
    private fun trip(e: RawEvent, zone: ZoneId, others: List<String>, readTrip: (String, Long, Long) -> Journey?): Journey? {
        if (e.description.isEmpty() || e.allDay) return null
        val zones = (listOf(zone) + others.mapNotNull(::zoneOf).filter { !it.rules.isFixedOffset }).distinctBy { wall(e.start, it) }
        for (z in zones) {
            val trip = runCatching { readTrip(e.description, wall(e.start, z), wall(e.end, z)) }.getOrNull() ?: continue
            if (z == zone) return trip
            return trip.copy(legs = trip.legs.map { it.copy(start = rezone(it.start, z, zone), end = rezone(it.end, z, zone)) })
        }
        return null
    }

    private fun row(e: RawEvent, calendar: Int, zone: ZoneId, others: List<String>, readTrip: (String, Long, Long) -> Journey?): JSONArray {
        var start = wall(e.start, zone)
        var end = wall(e.end, zone)
        // Eine Fahrt: ihre Etappen als achtes Feld; Beginn und Ende umfassen die ganze Fahrt.
        val trip = trip(e, zone, others, readTrip)
        if (trip != null) {
            val (s, t) = TripParser.span(trip, start, end)
            start = s
            end = t
        }
        val row = JSONArray(listOf(e.id, calendar, start, end, if (e.allDay) 1 else 0, e.title, e.location))
        if (trip != null) {
            row.put(
                JSONObject()
                    .put("legs", JSONArray(trip.legs.map { JSONArray(listOf(it.start, it.end, it.kind, it.line, it.direction, it.from, it.platform)) }))
                    .put("to", trip.to),
            )
        }
        return row
    }
}
