package org.lcarsng.clock.calendar

import org.lcarsng.clock.face.ClockGeometry
import org.lcarsng.clock.face.Entry
import org.lcarsng.clock.face.Step

/**
 * Was als Nächstes kommt — Inhalt des Widgets „Coming up“ (#93, Wunsch des Users 28.11.2026:
 * nur Kommendes, nichts Vergangenes; wie die Kachel der Herzfrequenz ein schneller Blick).
 *
 * current: was gerade läuft und dabei als Nächstes kommt — eine Fahrt mit ihrem nächsten Schritt
 * (ab STEP_LEAD vor Beginn, wie die Mitte der Uhr), sonst ein laufender Dienst mit seinem Ende;
 * null, wenn nichts davon läuft. next: die nächsten Termine mit Uhrzeit, die noch nicht begonnen
 * haben (ohne die Fahrt aus current), höchstens count. allDay: ganztägige Einträge, die heute oder
 * morgen gelten und noch nicht vorbei sind, höchstens allDayCount.
 *
 * Alle Zeiten als Wanduhrzeit wie im Rest der App (Model.kt).
 */
data class Upcoming(
    val current: Current?,
    val next: List<Entry>,
    val allDay: List<Entry>,
) {
    sealed interface Current {
        val entry: Entry

        /** Laufender Dienst (Kalender duty): bis entry.end. */
        data class Duty(override val entry: Entry) : Current

        /** Fahrt, die läuft oder gleich beginnt: step ist der nächste Schritt (null: keiner mehr). */
        data class Trip(override val entry: Entry, val step: Step?) : Current
    }

    companion object {
        /** Maschinenname des Dienstplans auf der Site (lcars_calendar.settings). */
        const val DUTY = "duty"

        fun of(
            entries: List<Entry>,
            calendarOf: List<String>,
            now: Long,
            count: Int = 3,
            allDayCount: Int = 2,
            lead: Long = ClockGeometry.STEP_LEAD,
        ): Upcoming {
            val trip = entries
                .filter { it.steps.isNotEmpty() && !it.allDay && now >= it.start - lead && now < it.end }
                .minByOrNull { it.start }
            val current: Current? = if (trip != null) {
                Current.Trip(trip, trip.steps.sortedBy { it.at }.firstOrNull { it.at >= now })
            } else {
                entries.indices
                    .filter { calendarOf.getOrNull(it) == DUTY && !entries[it].allDay && entries[it].start <= now && now < entries[it].end }
                    .map { entries[it] }
                    .minByOrNull { it.end }
                    ?.let { Current.Duty(it) }
            }
            val next = entries
                .filter { !it.allDay && it.start > now && it != trip }
                .sortedWith(compareBy({ it.start }, { it.end }))
                .take(count)
            val today = now - ClockGeometry.mod(now, 86_400)
            val allDay = entries
                .filter { it.allDay && it.start < today + 2 * 86_400 && it.end > now }
                .sortedBy { it.start }
                .take(allDayCount)
            return Upcoming(current, next, allDay)
        }
    }
}
