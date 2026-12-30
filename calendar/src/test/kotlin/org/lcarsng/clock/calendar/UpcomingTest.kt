package org.lcarsng.clock.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lcarsng.clock.face.Entry
import org.lcarsng.clock.face.Step

class UpcomingTest {

    // Samstag, 28.11.2026, 00:00 als Wanduhrzeit (UTC-Rechnung wie in der App).
    private val day = 1_795_824_000L
    private fun at(h: Int, m: Int = 0) = day + h * 3_600L + m * 60

    @Test
    fun onlyComingEntriesInOrder() {
        val entries = listOf(
            Entry(at(7), at(8), title = "Past"),
            Entry(at(13), at(14), title = "B"),
            Entry(at(9), at(10), title = "A"),
            Entry(at(16), at(17), title = "C"),
            Entry(at(18), at(19), title = "D"),
        )
        val u = Upcoming.of(entries, entries.map { "personal" }, at(8, 30))
        assertNull(u.current)
        assertEquals(listOf("A", "B", "C"), u.next.map { it.title })
    }

    @Test
    fun runningAppointmentIsNotNext() {
        val entries = listOf(Entry(at(8), at(10), title = "Running"), Entry(at(11), at(12), title = "Later"))
        val u = Upcoming.of(entries, listOf("personal", "personal"), at(9))
        assertEquals(listOf("Later"), u.next.map { it.title })
        assertNull(u.current)
    }

    @Test
    fun dutyIsCurrent() {
        val duty = Entry(at(13) - 86_400, at(13), title = "DM")
        val u = Upcoming.of(listOf(duty, Entry(at(16), at(17), title = "X")), listOf("duty", "personal"), at(9))
        assertTrue(u.current is Upcoming.Current.Duty)
        assertEquals(at(13), u.current!!.entry.end)
        assertEquals(listOf("X"), u.next.map { it.title })
    }

    @Test
    fun tripBeatsDutyAndLeavesNext() {
        val duty = Entry(at(6), at(20), title = "DM")
        val trip = Entry(
            at(10), at(11), title = "Trip",
            steps = listOf(Step(at(10, 5), "BUS 607 · 10:05"), Step(at(10, 50), "GET OFF 10:50")),
        )
        // 40 Minuten vor Beginn: innerhalb von STEP_LEAD, die Fahrt ist das Jetzt.
        val u = Upcoming.of(listOf(duty, trip, Entry(at(12), at(13), title = "Lunch")), listOf("duty", "personal", "personal"), at(9, 20))
        val current = u.current as Upcoming.Current.Trip
        assertEquals("BUS 607 · 10:05", current.step!!.text)
        assertEquals(listOf("Lunch"), u.next.map { it.title })
        // Während der Fahrt der nächste Schritt.
        val later = Upcoming.of(listOf(duty, trip), listOf("duty", "personal"), at(10, 20)).current as Upcoming.Current.Trip
        assertEquals("GET OFF 10:50", later.step!!.text)
        // Eine Sekunde nach der Abfahrt gilt noch der Bus, eine Minute danach das Aussteigen.
        fun stepAt(now: Long) = (Upcoming.of(listOf(duty, trip), listOf("duty", "personal"), now).current as Upcoming.Current.Trip).step?.text
        assertEquals("BUS 607 · 10:05", stepAt(at(10, 5) + 1))
        assertEquals("GET OFF 10:50", stepAt(at(10, 6)))
    }

    @Test
    fun tripFarAheadIsJustNext() {
        val trip = Entry(at(15), at(16), title = "Trip", steps = listOf(Step(at(15), "WALK")))
        val u = Upcoming.of(listOf(trip), listOf("personal"), at(9))
        assertNull(u.current)
        assertEquals(listOf("Trip"), u.next.map { it.title })
    }

    @Test
    fun allDayTodayAndTomorrowOnly() {
        val entries = listOf(
            Entry(day - 86_400, day, allDay = true, title = "Yesterday"),
            Entry(day, day + 86_400, allDay = true, title = "Today"),
            Entry(day + 86_400, day + 2 * 86_400, allDay = true, title = "Tomorrow"),
            Entry(day + 2 * 86_400, day + 3 * 86_400, allDay = true, title = "Later"),
        )
        val u = Upcoming.of(entries, entries.map { "holidays" }, at(9))
        assertEquals(listOf("Today", "Tomorrow"), u.allDay.map { it.title })
        assertTrue(u.next.isEmpty())
    }

    @Test
    fun nextReachesIntoComingDays() {
        val entries = listOf(Entry(at(9) + 2 * 86_400, at(10) + 2 * 86_400, title = "Monday"))
        val u = Upcoming.of(entries, listOf("personal"), at(22))
        assertEquals(listOf("Monday"), u.next.map { it.title })
    }
}
