package org.lcarsng.clock.data

import org.lcarsng.clock.calendar.Journey
import org.lcarsng.clock.calendar.Leg
import org.lcarsng.clock.calendar.Trips
import org.lcarsng.clock.face.Entry
import java.util.Locale

/**
 * Ausgedachter Tag für die Bilder in README und Store (Debug-Builds, Intent showcase, 29.11.2026):
 * Frühdienst, eine Fahrt mit Umstieg (Linie 12, S 4), zwei sich überschneidende Termine, Abend,
 * Vollmond und ein Geburtstag als ganztägiger Termin. Alle Namen und Haltestellen sind erfunden
 * (anders als DemoDay, der dem Muster eines echten Tags folgt). Titel auf Englisch, mit deutschem
 * Gerät auf Deutsch; die Uhrzeiten liegen auf dem Tag von now (Wanduhrzeit).
 */
object ShowcaseDay {

    /** Einträge und je Eintrag der Kalender (duty für den Dienst, sonst ""). */
    fun of(now: Long, locale: Locale = Locale.getDefault()): Pair<List<Entry>, List<String>> {
        val de = locale.language == "de"
        fun t(en: String, deText: String) = if (de) deText else en
        val day = now - Math.floorMod(now, 86_400L)
        fun at(h: Int, m: Int) = day + h * 3600L + m * 60
        val home = t("Home", "Zuhause")
        val maple = t("Maple Street", "Ahornstraße")
        val central = t("Central Station", "Hauptbahnhof")
        val riverside = t("Riverside", "Am Fluss")
        val studio = t("Studio", "Atelier")
        val journey = Journey(
            legs = listOf(
                Leg(at(14, 12), at(14, 18), "walk", from = home),
                Leg(at(14, 18), at(14, 31), "ride", "12", t("Harbour", "Hafen"), maple),
                Leg(at(14, 31), at(14, 35), "walk", from = central),
                Leg(at(14, 36), at(14, 47), "ride", "S 4", t("Airport", "Flughafen"), central, "3"),
                Leg(at(14, 47), at(14, 52), "walk", from = riverside),
            ),
            to = studio,
        )
        val entries = listOf(
            Entry(at(6, 0), at(14, 0), mark = "accent", title = t("Early shift", "Frühdienst")),
            Entry(
                at(14, 12), at(14, 52), mark = "frame", title = "$home → $studio",
                segments = Trips.segments(journey), steps = Trips.steps(journey, locale), lines = Trips.lines(journey),
            ),
            Entry(at(15, 0), at(16, 30), mark = "link", title = t("Design review", "Entwurfsbesprechung")),
            Entry(at(16, 0), at(16, 45), mark = "status", title = t("Call with Sam", "Telefonat mit Sam")),
            Entry(at(18, 0), at(19, 15), mark = "warning", title = "Yoga"),
            Entry(at(19, 30), at(22, 0), mark = "button", title = t("Dinner with friends", "Essen mit Freunden")),
            Entry(at(21, 40), at(21, 40), mark = "silver", title = t("Full moon", "Vollmond")),
            Entry(day, day + 86_400, allDay = true, mark = "status", title = t("Sam's birthday", "Geburtstag von Sam")),
        )
        return entries to entries.mapIndexed { i, _ -> if (i == 0) "duty" else "" }
    }
}
