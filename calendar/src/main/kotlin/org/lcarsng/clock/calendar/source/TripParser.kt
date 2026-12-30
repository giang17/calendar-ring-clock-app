package org.lcarsng.clock.calendar.source

import org.lcarsng.clock.calendar.Journey
import org.lcarsng.clock.calendar.Leg

/**
 * Etappen einer Fahrt aus der Beschreibung eines Termins — Port von lcars_calendar/src/Trip/Trip.php
 * (#96). Verbindungsauskünfte legen eine Fahrt als Termin an; die Etappen stehen nur als Text in der
 * Beschreibung, je Anbieter anders. Dieser Einstieg macht aus HTML Text, fragt die Leser der Reihe
 * nach (vrs.de, VRS-App, Google Maps, DB Navigator) und prüft das Ergebnis.
 *
 * Die Etappen dürfen über den Termin hinausgehen (VRS-App: Fußwege vor der ersten Abfahrt und nach
 * der letzten Ankunft); wer die Fahrt zeigt, nimmt span() statt Beginn und Ende des Termins. Die
 * Linien selbst müssen zum Termin passen (MAX_OFF): Wer eine Fahrt auf eine andere Uhrzeit kopiert
 * oder verschiebt, behält in der Beschreibung die alten Zeiten; sie ist dann ein gewöhnlicher Termin.
 */
object TripParser {

    /** Größter Abstand in Sekunden zum Termin, den die erste und letzte Etappe an ihn heranrücken. */
    private const val SNAP = 60

    /**
     * So weit (Sekunden) dürfen die Linien vor dem Termin beginnen bzw. nach ihm enden. Google Maps
     * rechnet mit Linien im Takt: ein echter Eintrag vom 29.11.2026 beginnt 8 Minuten nach der ersten
     * Abfahrt.
     */
    private const val MAX_OFF = 30 * 60

    private val READERS = listOf(VrsWebReader, VrsAppReader, GoogleMapsReader, DbNavigatorReader)
    private val BREAKS = Regex("<br\\s*/?>|</p>|</div>", RegexOption.IGNORE_CASE)
    private val TAGS = Regex("<[^>]*>")
    private val ENTITY = Regex("&(#x[0-9a-fA-F]+|#\\d+|[a-zA-Z]+);")
    private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")

    /**
     * Die Fahrt oder null, wenn die Beschreibung keine bekannte Fahrt ist. start und end: Beginn und
     * Ende des Termins in Wanduhrzeit (Sekunden, als UTC gelesen).
     */
    fun parse(description: String, start: Long, end: Long): Journey? {
        if (description.isBlank()) return null
        val text = plainText(description).replace("\r", "").replace(' ', ' ').replace(' ', ' ')
        for (reader in READERS) {
            val trip = reader.read(text, start, end) ?: continue
            return finish(trip, start, end)
        }
        return null
    }

    /** Beginn und Ende der ganzen Fahrt: Termin und Etappen zusammen (Wanduhrzeit). */
    fun span(journey: Journey, start: Long, end: Long): Pair<Long, Long> =
        minOf(start, journey.legs.first().start) to maxOf(end, journey.legs.last().end)

    /** Beschreibung aus Google Kalender (Text oder HTML) als Text, Zeilenende \n. */
    internal fun plainText(html: String): String =
        ENTITY.replace(html.replace(BREAKS, "\n").replace(TAGS, "")) { m ->
            val name = m.groupValues[1]
            when {
                name.startsWith("#x") || name.startsWith("#X") -> name.drop(2).toIntOrNull(16)?.let(::codePoint)
                name.startsWith("#") -> name.drop(1).toIntOrNull()?.let(::codePoint)
                else -> NAMED[name]
            } ?: m.value
        }

    private fun codePoint(cp: Int): String? = if (Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else null

    /** Etappen an den Termin gerückt und geprüft: nach Beginn geordnet, keine endet vor ihrem Beginn. */
    private fun finish(trip: RawTrip, start: Long, end: Long): Journey? {
        val legs = trip.legs.map { it.copy() }
        if (legs.isEmpty()) return null
        if (!fits(legs, start, end)) return null
        val first = legs.first()
        val last = legs.last()
        if (kotlin.math.abs(first.start!! - start) < SNAP) first.start = start
        if (kotlin.math.abs(last.end!! - end) < SNAP) last.end = maxOf(end, last.start!!)
        var previous = Long.MIN_VALUE
        val out = mutableListOf<Leg>()
        for (leg in legs) {
            val s = leg.start ?: return null
            val e = leg.end ?: return null
            if (e < s || s < previous) return null
            previous = s
            out += Leg(s, e, leg.kind, leg.line, leg.direction, leg.from, leg.platform)
        }
        return Journey(out, trip.to)
    }

    /** Liegen die Linien (ohne Linien: die Fußwege) im Termin, bis auf MAX_OFF auf jeder Seite? */
    private fun fits(legs: List<TripText.RawLeg>, start: Long, end: Long): Boolean {
        val rides = legs.filter { it.kind == "ride" }.ifEmpty { legs }
        val from = rides.first().start ?: return false
        val to = rides.last().end ?: return false
        return from >= start - MAX_OFF && to <= end + MAX_OFF
    }
}
