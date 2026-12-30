package org.lcarsng.clock.calendar.source

/**
 * Gemeinsames der Leser: Haltestellen, Uhrzeiten, Dauern, Fußwege — Port von
 * lcars_calendar/src/Trip/TripText.php (#96; Plan docs/plaene/2026-11-29_plan-uhr-datenquelle-handykalender.md,
 * Phase 1). Alle Zeiten in Wanduhrzeit (Sekunden, als UTC gelesen) wie in der App.
 */
internal object TripText {

    /** Wörter vor einem Steig: „Bussteig C3“, „Bahnsteig A“, „Gleis Fern 4“; DB englisch „Bus stop D“, „Platform 1“. */
    private const val PLATFORM = "(?:Bussteig|Bahnsteig|Steig|Bstg\\.?|Gleis|Bus stop|Platform)"
    private val PLATFORM_AT_END = Regex(",\\s*$PLATFORM\\s+([^,]+)$")
    private val PLATFORM_IN_BRACKETS = Regex("\\s*\\($PLATFORM\\s*([^)]+)\\)")
    private val DURATION = Regex("(?:(\\d+)\\s*(?:hrs?|h|Std\\.?)\\s*)?(?:(\\d+)\\s*min\\.?)?", RegexOption.IGNORE_CASE)

    /** Längere Dauern (eine Woche) sind keine Fahrt, sondern Unsinn im Text; schützt auch vor Überlauf. */
    private const val MAX_MINUTES = 7 * 24 * 60L

    /** Eine Etappe beim Lesen; Fußwege ohne Uhrzeit tragen zuerst nur minutes (walks() setzt start und end). */
    data class RawLeg(
        var start: Long?,
        var end: Long?,
        val kind: String,
        val line: String,
        val direction: String,
        val from: String,
        val platform: String,
        val minutes: Int,
    )

    fun leg(kind: String, start: Long?, end: Long?, from: String = "", line: String = "", direction: String = "", minutes: Int = 0): RawLeg {
        val (name, platform) = stop(from)
        return RawLeg(start, end, kind, line.trim(), direction.trim(), name, platform, minutes)
    }

    /**
     * Name einer Haltestelle ohne Ort und Steig, und der Steig: „Bonn Hauptbahnhof (ZOB) (Bussteig C3),
     * Bonn“ → („Bonn Hauptbahnhof (ZOB)“, „C3“); „Siegburg/Bonn, Gleis 6“ (DB) → („Siegburg/Bonn“, „6“);
     * „Musterstr. 7, 53111 Bonn“ → („Musterstr. 7“, "").
     */
    fun stop(text: String): Pair<String, String> {
        var rest = text.trim()
        var platform = ""
        // DB: der Steig mit Komma am Ende.
        PLATFORM_AT_END.find(rest)?.let { m ->
            platform = m.groupValues[1].trim()
            rest = rest.substring(0, m.range.first).trim()
        }
        var name = rest.split(", ", limit = 2)[0].trim()
        // vrs.de, VRS-App, Google Maps: der Steig in Klammern hinter dem Namen.
        PLATFORM_IN_BRACKETS.find(name)?.let { m ->
            platform = m.groupValues[1].trim()
            name = name.replace(m.value, "").trim()
        }
        return name to platform
    }

    /**
     * Uhrzeiten eines Texts als Wanduhrzeit am Tag des Termins. Die Zeiten folgen aufeinander; liegt
     * eine weit vor der vorigen, ist sie nach Mitternacht (der nächste Tag).
     */
    class Clock(start: Long) {
        private val day = start - Math.floorMod(start, 86_400L)
        private var previous = start - 3_600

        fun at(hours: String, minutes: String): Long {
            var time = day + hours.toLong() * 3_600 + minutes.toLong() * 60
            while (time < previous - 6 * 3_600) time += 86_400
            previous = time
            return time
        }
    }

    /** Eine Dauer in Minuten: „14 min“, „1 Std. 5 Min.“, „1 h 5 min“, „1 hr 5 min“, „4h 26min“; null ohne Angabe vorn oder bei einer unsinnig großen Zahl. */
    fun minutes(text: String): Int? {
        val m = DURATION.find(text.trim()) ?: return null
        if (m.value.isEmpty()) return null
        val h = m.groups[1]?.let { it.value.toLongOrNull() ?: return null } ?: 0
        val min = m.groups[2]?.let { it.value.toLongOrNull() ?: return null } ?: 0
        if (h > MAX_MINUTES || min > MAX_MINUTES) return null
        return (h * 60 + min).takeIf { it <= MAX_MINUTES }?.toInt()
    }

    /**
     * Zeiten der Fußwege aus ihrer Dauer und den Nachbar-Etappen. Ein Fußweg beginnt mit der Ankunft
     * der Etappe davor; der erste endet mit der Abfahrt der Etappe danach. Gibt es keine Etappe mit
     * Uhrzeit, beginnt er mit dem Termin. Null, wenn eine Etappe offen bleibt.
     */
    fun walks(legs: List<RawLeg>, start: Long): List<RawLeg>? {
        val out = legs.map { it.copy() }
        // Von hinten: der erste Fußweg (und alle davor) bis zur Abfahrt danach.
        for (i in out.indices.reversed()) {
            val leg = out[i]
            val next = out.getOrNull(i + 1)
            if (leg.start == null && leg.end == null && (i == 0 || out[i - 1].end == null) && next?.start != null) {
                leg.end = next.start
                leg.start = next.start!! - leg.minutes * 60L
            }
        }
        // Von vorn: jeder übrige mit der Ankunft davor bzw. dem Termin.
        for (i in out.indices) {
            val leg = out[i]
            if (leg.start == null) leg.start = if (i > 0) out[i - 1].end else start
            val s = leg.start ?: return null
            if (leg.end == null) leg.end = s + leg.minutes * 60L
        }
        return out
    }
}
