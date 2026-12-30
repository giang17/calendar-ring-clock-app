package org.lcarsng.clock.calendar.source

import org.lcarsng.clock.calendar.source.TripText.RawLeg

/**
 * Leser je Anbieter — Port der Leser in lcars_calendar/src/Trip (VrsWebReader.php usw., #96). Jeder erkennt sein Format
 * selbst und gibt sonst null zurück; TripParser fragt sie der Reihe nach. Der Text ist die
 * Beschreibung ohne HTML, Zeilenende \n; start und end sind Beginn und Ende des Termins in
 * Wanduhrzeit.
 */
internal interface TripReader {
    fun read(text: String, start: Long, end: Long): RawTrip?
}

/** Etappen eines Lesers (mit Zeiten) und das Ziel ohne Ort und Steig. */
internal data class RawTrip(val legs: List<RawLeg>, val to: String)

private fun ml(pattern: String, vararg options: RegexOption) = Regex(pattern, setOf(RegexOption.MULTILINE, *options))

/**
 * Auskunft auf vrs.de (.ics): „ab 01:47 … (Linie: N8, Richtung: …)“, „an 02:23 …“, Ziel hinter „»“.
 * Englisch (echter Eintrag vom 01.12.2026): „dep 12:47 …(Line: 606, Direction: …)“, „dep … (Walk)“,
 * „arr 12:49 …“; die Steige bleiben deutsch („(Gleis 5)“).
 */
internal object VrsWebReader : TripReader {
    private val DEPARTURE = ml(
        "^(?:ab|dep) (\\d{1,2}):(\\d{2}) (.+?)\\s*" +
            "(?:\\((Fußweg|Walk)\\)|\\((?:Linie|Line): ([^,)]+), (?:Richtung|Direction): ([^)]+)\\))\\s*$",
    )
    private val ARRIVAL = ml("^(?:an|arr) (\\d{1,2}):(\\d{2})\\b")
    private val TO = ml("» (.+)$")
    private val SIGNS = listOf("(Fußweg)", "(Linie:", "(Walk)", "(Line:")

    override fun read(text: String, start: Long, end: Long): RawTrip? {
        if (SIGNS.none { text.contains(it) }) return null
        val departures = DEPARTURE.findAll(text).toList()
        if (departures.isEmpty()) return null
        val arrivals = ARRIVAL.findAll(text).toList()
        val clock = TripText.Clock(start)
        val legs = mutableListOf<RawLeg>()
        for (d in departures) {
            val arrival = arrivals.firstOrNull { it.range.first > d.range.first } ?: return null
            legs += TripText.leg(
                if (d.groups[4] != null) "walk" else "ride",
                clock.at(d.groupValues[1], d.groupValues[2]),
                clock.at(arrival.groupValues[1], arrival.groupValues[2]),
                d.groupValues[3],
                d.groups[5]?.value ?: "",
                d.groups[6]?.value ?: "",
            )
        }
        val to = TO.find(text)?.let { TripText.stop(it.groupValues[1]).first } ?: ""
        return RawTrip(legs, to)
    }
}

/**
 * VRS-App: nummerierte Blöcke „1) Fussweg (Dauer: 13 min)“, „2) Linie 66, Richtung: …“ mit „20:34 ab …“.
 * Englisch (echter Eintrag vom 29.11.2026): „1) Walk (Duration: 10 min)“, „from …“/„to …“, „2) Line 62,
 * Direction: …“ mit „10:15 from …“/„10:26 to …“, Ziel „To: …“; die Steige bleiben deutsch („(Gleis 1)“).
 * Mit Echtzeit (echter Eintrag vom 30.12.2026) steht der Fahrplan in Klammern hinter der erwarteten
 * Uhrzeit: „17:23 (laut Fahrplan: 17:22) ab …“; es gilt die erwartete.
 */
internal object VrsAppReader : TripReader {
    private val SIGN = ml("^\\d+\\) (?:Fu(?:ss|ß)weg|Walk|Linie |Line )")
    private val BLOCK = ml("^(?=\\d+\\) )")
    private val WALK = Regex("^\\d+\\) (?:Fu(?:ss|ß)weg|Walk)(?: \\((?:Dauer|Duration): ([^)]+)\\))?")
    private val WALK_FROM = ml("^(?:ab|from) (?!\\d{1,2}:\\d{2}\\b)(.+)$")
    private val RIDE = ml("^\\d+\\) (?:Linie|Line) (.+?)(?:, (?:Richtung|Direction): (.+))?$")
    private val DEPARTURE = ml("^(\\d{1,2}):(\\d{2})(?: \\([^)]*\\d{1,2}:\\d{2}\\))? (?:ab|from) (.+)$")
    private val ARRIVAL = ml("^(\\d{1,2}):(\\d{2})(?: \\([^)]*\\d{1,2}:\\d{2}\\))? (?:an|to) ")
    private val TO = ml("^(?:Nach|To): (.+)$")

    override fun read(text: String, start: Long, end: Long): RawTrip? {
        if (SIGN.find(text) == null) return null
        val clock = TripText.Clock(start)
        val legs = mutableListOf<RawLeg>()
        for (block in text.split(BLOCK)) {
            val walk = WALK.find(block)
            val ride = if (walk == null) RIDE.find(block) else null
            if (walk != null) {
                val from = WALK_FROM.find(block)?.groupValues?.get(1) ?: ""
                legs += TripText.leg("walk", null, null, from, minutes = TripText.minutes(walk.groups[1]?.value ?: "") ?: 0)
            } else if (ride != null) {
                val departure = DEPARTURE.find(block) ?: return null
                val arrival = ARRIVAL.find(block) ?: return null
                legs += TripText.leg(
                    "ride",
                    clock.at(departure.groupValues[1], departure.groupValues[2]),
                    clock.at(arrival.groupValues[1], arrival.groupValues[2]),
                    departure.groupValues[3],
                    ride.groupValues[1],
                    ride.groups[2]?.value ?: "",
                )
            }
        }
        if (legs.isEmpty()) return null
        val timed = TripText.walks(legs, start) ?: return null
        val to = TO.find(text)?.let { TripText.stop(it.groupValues[1]).first } ?: ""
        return RawTrip(timed, to)
    }
}

/**
 * Google Maps (Route mit ÖPNV → „Add to Calendar“), Oberfläche deutsch oder englisch. Blöcke:
 *
 *   „10 min zu Fuß (650 m)“ / „Walk 10 min (650 m)“
 *   „Linie 16 in Richtung … von … mit Abfahrt um 01:14 nehmen und hier aussteigen: … (9 min, …)“
 *     bzw. „… nehmen (Abfahrt im 15 min-Takt) …“
 *   „Take S12 Köln-Ehrenfeld from Siegburg, departing at 10:01 PM, get off at … (31 min, 9 stops)“
 *     bzw. „Take 62 Bonn Hbf from …, leaves every 15 min, get off at … (11 min, 7 stops)“
 *   „Ankunft bei …“ / „Arrive at …“
 *
 * Englisch steht die Richtung ohne Trennwort hinter der Linie („62 Bonn Hbf“): Linie ist das erste
 * Wort, bei Buchstaben vor einer Nummer die ersten zwei („ICE 129 …“). Uhrzeit im 12-h-Format mit
 * AM/PM (Android setzt davor U+202F, TripParser macht ein Leerzeichen daraus) oder 24 h. Englische
 * Formen aus zwei echten Einträgen vom 29.11.2026 (Bus im Takt, S-Bahn mit Uhrzeit).
 */
internal object GoogleMapsReader : TripReader {
    private val SIGN_RIDE = ml("^.+ in Richtung .* (?:mit Abfahrt um \\d{1,2}:\\d{2} nehmen|nehmen \\(Abfahrt im )")
    private val SIGN_WALK = ml("^\\d.* zu Fuß \\(")
    private val SIGN_RIDE_EN = ml("^Take .+ from .+, (?:departing at \\d{1,2}:\\d{2}|leaves every )")
    private val SIGN_WALK_EN = ml("^Walk \\d.* \\(")
    private val BLOCKS = Regex("\\n\\s*\\n")
    private val JOIN = Regex("\\s*\\n\\s*")
    private val WALK = Regex("^(.+?) zu Fuß(?: \\([^)]*\\))?$")
    private val WALK_EN = Regex("^Walk (\\d.*?)(?: \\([^)]*\\))?$")
    private val RIDE = Regex(
        "^(?:(?:Linie|Bus|Zug|Tram|Straßenbahn|Stadtbahn|S-Bahn|U-Bahn) )?(.+?) in Richtung (.*?) von (.+?) " +
            "(?:mit Abfahrt um (\\d{1,2}):(\\d{2}) nehmen|nehmen \\(Abfahrt im [^)]*\\)) und hier aussteigen: (.+?) " +
            "\\(((?:\\d+\\s*(?:h|Std\\.?)\\s*)?\\d+\\s*min\\.?)[,)]",
        RegexOption.IGNORE_CASE,
    )
    private val RIDE_EN = Regex(
        "^Take (.+?) from (.+?), (?:departing at (\\d{1,2}):(\\d{2})\\s*([AP]M)?|leaves every [^,]*), " +
            "get off at (.+?) \\(((?:\\d+\\s*(?:hrs?|h)\\s*)?\\d+\\s*min)[,)]",
        RegexOption.IGNORE_CASE,
    )
    private val ARRIVAL = Regex("^(?:Ankunft bei|Arrive at) (.+)$")
    private val LINK = Regex("^https?://")
    private val WORDS = Regex("\\s+")
    private val PRODUCT = Regex("^\\p{L}+$")

    /** Eine Linie aus einem Block, gleich in beiden Sprachen; hour leer = im Takt, hour in 24 h. */
    private class Ride(
        val line: String,
        val direction: String,
        val from: String,
        val hour: String,
        val minute: String,
        val alight: String,
        val duration: String,
    )

    private fun ride(block: String): Ride? {
        RIDE.find(block)?.let { m ->
            val g = m.groupValues
            return Ride(g[1], g[2], g[3], g[4], g[5], g[6], g[7])
        }
        val m = RIDE_EN.find(block) ?: return null
        val g = m.groupValues
        val words = g[1].trim().split(WORDS)
        val n = if (words.size >= 2 && PRODUCT.matches(words[0]) && words[1].first().isDigit()) 2 else 1
        var hour = g[3]
        if (hour.isNotEmpty() && g[5].isNotEmpty()) {
            hour = (hour.toInt() % 12 + if (g[5].equals("PM", ignoreCase = true)) 12 else 0).toString()
        }
        return Ride(words.take(n).joinToString(" "), words.drop(n).joinToString(" "), g[2], hour, g[4], g[6], g[7])
    }

    override fun read(text: String, start: Long, end: Long): RawTrip? {
        if (listOf(SIGN_RIDE, SIGN_WALK, SIGN_RIDE_EN, SIGN_WALK_EN).none { it.find(text) != null }) return null
        val clock = TripText.Clock(start)
        val legs = mutableListOf<RawLeg>()
        var to = ""
        var alight = ""
        var timed = false
        for (raw in text.trim().split(BLOCKS)) {
            val block = raw.replace(JOIN, " ").trim()
            if (block.isEmpty()) continue
            val walk = WALK.find(block) ?: WALK_EN.find(block)
            val ride = if (walk == null) ride(block) else null
            val arrival = if (walk == null && ride == null) ARRIVAL.find(block) else null
            when {
                walk != null -> legs += TripText.leg("walk", null, null, alight, minutes = TripText.minutes(walk.groupValues[1]) ?: 0)
                ride != null -> {
                    val minutes = TripText.minutes(ride.duration) ?: return null
                    if (ride.hour.isNotEmpty()) {
                        val departure = clock.at(ride.hour, ride.minute)
                        legs += TripText.leg("ride", departure, departure + minutes * 60L, ride.from, ride.line, ride.direction)
                        timed = true
                    } else {
                        // Im Takt: Zeiten erst aus dem Termin (unten).
                        legs += TripText.leg("ride", null, null, ride.from, ride.line, ride.direction, minutes)
                    }
                    alight = ride.alight
                }
                arrival != null -> to = TripText.stop(arrival.groupValues[1]).first
                // Unbekannte Zeile: lieber ein einfacher Bogen als falsche Etappen.
                LINK.find(block) == null -> return null
            }
        }
        if (legs.isEmpty()) return null
        val timedLegs = if (timed) TripText.walks(legs, start) else fit(legs, start, end)
        return timedLegs?.takeIf { it.isNotEmpty() }?.let { RawTrip(it, to) }
    }

    /**
     * Etappen ohne eine Uhrzeit in den Termin legen (Linien im Takt): vor der letzten Linie vorwärts ab
     * dem Beginn, ab ihr rückwärts ab dem Ende; die übrige Zeit ist Warten vor der letzten Linie.
     * Reichen die Dauern nicht in den Termin, alles vorwärts ab dem Beginn.
     */
    private fun fit(legs: List<RawLeg>, start: Long, end: Long): List<RawLeg> {
        val out = legs.map { it.copy() }
        val total = out.sumOf { it.minutes } * 60L
        var split = out.size
        if (total <= end - start) {
            out.forEachIndexed { i, leg -> if (leg.kind == "ride") split = i }
        }
        var at = start
        for (i in 0 until split) {
            out[i].start = at
            at += out[i].minutes * 60L
            out[i].end = at
        }
        at = end
        for (i in out.indices.reversed()) {
            if (i < split) break
            out[i].end = at
            at -= out[i].minutes * 60L
            out[i].start = at
        }
        return out
    }
}

/**
 * DB Navigator: Blöcke „STR 66“, „Nach …“, „Ab 12:14 …, Bussteig A“, „An 12:32 …“; Ziel hinter „→“.
 * Englisch (echter Eintrag vom 29.11.2026): „Bus 607“, „To Ramersdorf, Bonn“, „From 22:08 …“,
 * „To 22:16 …, Bus stop D“ — Richtung und Ankunft beide „To“, die Ankunft mit Uhrzeit.
 */
internal object DbNavigatorReader : TripReader {
    private val RIDE = ml("^(.+)\\n(?:(?:Nach|To) (.+)\\n)?(?:Ab|From) (\\d{1,2}):(\\d{2}) (.+)\\n(?:An|To) (\\d{1,2}):(\\d{2}) ")
    private val TRAIN_NUMBER = Regex("\\s*\\(\\d+\\)$")
    private val TO = ml("^.+? → (.+)$")

    override fun read(text: String, start: Long, end: Long): RawTrip? {
        val rides = RIDE.findAll(text).toList()
        if (rides.isEmpty()) return null
        val clock = TripText.Clock(start)
        val legs = rides.map { r ->
            val line = r.groupValues[1].replace(TRAIN_NUMBER, "").trim()
            TripText.leg(
                "ride",
                clock.at(r.groupValues[3], r.groupValues[4]),
                clock.at(r.groupValues[6], r.groupValues[7]),
                r.groupValues[5],
                line,
                r.groups[2]?.value ?: "",
            )
        }
        val to = TO.find(text)?.let { TripText.stop(it.groupValues[1]).first } ?: ""
        return RawTrip(legs, to)
    }
}
