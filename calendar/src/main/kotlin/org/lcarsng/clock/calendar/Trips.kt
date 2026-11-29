package org.lcarsng.clock.calendar

import org.lcarsng.clock.face.Clock
import org.lcarsng.clock.face.Segment
import org.lcarsng.clock.face.Step
import java.util.Locale

/**
 * Fahrten (achtes Feld einer Zeile von /calendar/device/data, Trip::parse() auf der Site:
 * vrs.de, VRS-App, Google Maps, DB Navigator, giang17/drupal-workspace#96): Etappen, Zeilen
 * für Einzelheiten, die Schritte für die Mitte der Uhr und ein kurzer Titel.
 * Port von lcars_calendar/js/calendar-clock.js (trip()) und js/trip.js; ändert sich dort
 * etwas, hier nachziehen.
 */
data class Leg(
    val start: Long,
    val end: Long,
    /** walk oder ride. */
    val kind: String,
    val line: String = "",
    val direction: String = "",
    /** Wo die Etappe beginnt (Haltestelle). */
    val from: String = "",
    val platform: String = "",
) {
    val walk: Boolean get() = kind == "walk"
}

data class Journey(val legs: List<Leg>, val to: String = "")

/**
 * Texte der Schritte und Zeilen; die Vorgabe ist Englisch. Seit 29.11.2026 in der Sprache des
 * Geräts (of, #98, wie ClockTexts), mit denselben Wörtern wie die Web-Uhr (Drupal.t in
 * lcars_calendar/js/trip.js und calendar-clock.js, Übersetzung in lcars_calendar/translations).
 */
data class TripTexts(
    val walk: String = "Walk",
    val walkTo: String = "Walk to %s",
    val getOff: String = "Get off",
    val arrival: String = "Arrival",
    val bus: String = "Bus %s",
    val line: String = "Line %s",
    val to: String = "to %s",
) {
    companion object {
        val EN = TripTexts()
        val DE = TripTexts("Fußweg", "Fußweg zu %s", "Aussteigen", "Ankunft", "Bus %s", "Linie %s", "Richtung %s")
        val VI = TripTexts("Đi bộ", "Đi bộ đến %s", "Xuống xe", "Đến nơi", "Buýt %s", "Tuyến %s", "hướng %s")
        val ZH = TripTexts("步行", "步行至 %s", "下车", "到达", "公交 %s", "线路 %s", "开往 %s")
        val JA = TripTexts("徒歩", "%sまで徒歩", "降車", "到着", "バス %s", "路線 %s", "%s行き")

        /** Texte zur Sprache von locale (de, vi, zh, ja), sonst Englisch. */
        fun of(locale: Locale = Locale.getDefault()): TripTexts = when (locale.language) {
            "de" -> DE
            "vi" -> VI
            "zh" -> ZH
            "ja" -> JA
            else -> EN
        }
    }
}

object Trips {

    /** Bus bei dreistelligen Linien, S-Bahn und Züge mit ihrem Kürzel, sonst Linie. */
    fun lineName(line: String, texts: TripTexts = TripTexts.of()): String = when {
        Regex("^\\d{3,}$").matches(line) -> texts.bus.format(line)
        Regex("^[A-Z]{1,3}\\s*\\d.*").matches(line) -> line
        else -> texts.line.format(line)
    }

    /**
     * Kurzer Titel „Start → Ziel“ statt des Titels des Termins, der je Anbieter anders und
     * meist länger als eine Zeile ist (User 27.11.2026, #96). Start ist die Haltestelle der
     * ersten Etappe, ohne sie der Ort des Termins ohne Zusatz („Musterstr. 7, 53113 …“ →
     * „Musterstr. 7“); null, wenn Start oder Ziel fehlt.
     */
    fun heading(journey: Journey, location: String = ""): String? {
        val from = journey.legs.firstOrNull()?.from.orEmpty().ifEmpty { location.substringBefore(", ").trim() }
        return if (from.isNotEmpty() && journey.to.isNotEmpty()) "$from → ${journey.to}" else null
    }

    /**
     * Der Steig, zu dem der Fußweg i führt, wenn er im selben Bahnhof bleibt (Steigwechsel,
     * #96: „Walk to Bonn Hauptbahnhof (ZOB) · B2“), sonst "". Wie transfer() in js/trip.js;
     * Namen ohne Leerzeichen verglichen (VRS-App: „…-Pl./Beethovenhaus“, „…-Pl. / Beethovenhaus“).
     */
    fun transfer(legs: List<Leg>, i: Int): String {
        val leg = legs[i]
        val next = legs.getOrNull(i + 1) ?: return ""
        return if (leg.walk && same(next.from, leg.from) && next.platform.isNotEmpty() && next.platform != leg.platform) next.platform else ""
    }

    /** Etappen für den Bogen: Fußwege gepunktet. */
    fun segments(journey: Journey): List<Segment> = journey.legs.map { Segment(it.start, it.end, it.walk) }

    /**
     * Schritte für die Mitte: je Fußweg „WALK 13:14“ mit dem nächsten Halt, je Fahrt die
     * Linie mit Abfahrt und „GET OFF“ an ihrem Ende, zuletzt „ARRIVAL“; Großbuchstaben,
     * Nebenzeile höchstens 28 Zeichen.
     */
    fun steps(journey: Journey, locale: Locale = Locale.getDefault(), texts: TripTexts = TripTexts.of(locale)): List<Step> {
        val legs = journey.legs
        if (legs.isEmpty()) return emptyList()
        fun up(text: String) = text.uppercase(locale)
        val out = mutableListOf<Step>()
        legs.forEachIndexed { i, leg ->
            val next = if (i + 1 < legs.size) legs[i + 1].from else journey.to
            if (leg.walk) {
                // Steigwechsel: der Steig zuerst, sonst fiele er dem Kürzen zum Opfer.
                val change = transfer(legs, i)
                val sub = if (change.isNotEmpty()) "→ $change · $next" else if (next.isNotEmpty()) "→ $next" else ""
                out += Step(leg.start, up("${texts.walk} ${Clock.hhmm(leg.start)}"), if (sub.isNotEmpty()) up(short(sub)) else "")
            } else {
                val where = listOf(leg.platform, if (leg.direction.isNotEmpty()) "→ ${leg.direction}" else "").filter { it.isNotEmpty() }.joinToString(" ")
                out += Step(leg.start, up("${lineName(leg.line, texts)} · ${Clock.hhmm(leg.start)}"), up(short(where)))
                out += Step(leg.end, up("${texts.getOff} ${Clock.hhmm(leg.end)}"), if (next.isNotEmpty()) up(short(next)) else "", alert = true)
            }
        }
        val last = legs.last().end
        out += Step(last, up("${texts.arrival} ${Clock.hhmm(last)}"), if (journey.to.isNotEmpty()) up(short(journey.to)) else "")
        return out
    }

    /** Zeilen [Zeit, Text] je Etappe und die Ankunft, wie im Tipp der Web-Uhr. */
    fun lines(journey: Journey, texts: TripTexts = TripTexts.of()): List<Pair<String, String>> {
        val legs = journey.legs
        if (legs.isEmpty()) return emptyList()
        val out = legs.mapIndexed { i, leg ->
            val next = if (i + 1 < legs.size) legs[i + 1].from else journey.to
            if (leg.walk) {
                val walk = if (next.isNotEmpty()) texts.walkTo.format(next) else texts.walk
                Clock.hhmm(leg.start) to listOf(walk, transfer(legs, i)).filter { it.isNotEmpty() }.joinToString(" · ")
            } else {
                val where = listOf(if (leg.direction.isNotEmpty()) texts.to.format(leg.direction) else "", leg.platform).filter { it.isNotEmpty() }.joinToString(" · ")
                Clock.hhmm(leg.start) to listOf(lineName(leg.line, texts), where).filter { it.isNotEmpty() }.joinToString(" ")
            }
        }
        val last = legs.last().end
        return out + (Clock.hhmm(last) to (if (journey.to.isNotEmpty()) "${texts.arrival} · ${journey.to}" else texts.arrival))
    }

    private fun same(a: String, b: String): Boolean =
        a.filterNot { it.isWhitespace() }.equals(b.filterNot { it.isWhitespace() }, ignoreCase = true)

    private fun short(text: String, max: Int = 28): String =
        if (text.length > max) text.take(max - 1) + "…" else text
}
