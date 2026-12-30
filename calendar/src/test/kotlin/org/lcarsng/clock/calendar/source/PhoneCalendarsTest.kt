package org.lcarsng.clock.calendar.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lcarsng.clock.calendar.CalendarColors
import org.lcarsng.clock.calendar.DeviceDataParser
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

/** Einstellungen der Kalender des Handys → Kalender der Quelle (Plan …-handykalender.md, Phase 2). */
class PhoneCalendarsTest {

    private fun cal(id: Long, color: Long, name: String = "K$id", zone: String = "Europe/Berlin", visible: Boolean = true, synced: Boolean = true) =
        DeviceCalendar(id, name, "a@example.org", "com.google", color.toInt(), zone, visible, synced)

    @Test
    fun naechstliegendeFarbe() {
        // Die Farben der Tafel selbst treffen sich; übliche Farben von Google Calendar landen plausibel.
        CalendarColors.marks.forEach { (name, argb) ->
            assertEquals(name, PhoneCalendars.nearestColors(listOf(cal(1, argb))).getValue(1))
        }
        val got = PhoneCalendars.nearestColors(
            listOf(cal(1, 0xFF16A765), cal(2, 0xFFFFAD46), cal(3, 0xFFD50000), cal(4, 0xFF616161)),
        )
        assertEquals(mapOf(1L to "status", 2L to "warning", 3L to "alert", 4L to "gray"), got)
    }

    @Test
    fun keineDopplungSolangeFarbenFreiSind() {
        // Zweimal dasselbe Grün: der erste bekommt status, der zweite die nächste freie Farbe.
        val two = PhoneCalendars.nearestColors(listOf(cal(1, 0xFF99D98C), cal(2, 0xFF99D98C)))
        assertEquals("status", two.getValue(1))
        assertTrue(two.getValue(2) != "status" && two.getValue(2) in CalendarColors.marks)
        // Schon vergebene Farben (gespeicherte Kalender) gelten als besetzt.
        assertTrue(PhoneCalendars.nearestColors(listOf(cal(3, 0xFF99D98C)), taken = setOf("status")).getValue(3) != "status")
        // So viele Kalender wie Farben: jede Farbe genau einmal.
        val ten = (1L..10L).map { cal(it, 0xFF4BB0FF) }
        assertEquals(CalendarColors.marks.keys, PhoneCalendars.nearestColors(ten).values.toSet())
        // Mehr Kalender als Farben: die übrigen bekommen die nächstliegende, auch doppelt.
        val twelve = PhoneCalendars.nearestColors((1L..12L).map { cal(it, 0xFF4BB0FF) })
        assertEquals(10, twelve.values.toSet().size)
        assertEquals(3, twelve.values.count { it == "link" })
    }

    @Test
    fun einstellungenZusammenfuehren() {
        val devices = listOf(cal(1, 0xFFA6843F), cal(2, 0xFFA6843F), cal(3, 0xFF4BB0FF), cal(4, 0xFF4BB0FF))
        val stored = mapOf(
            1L to CalendarChoice(1, on = false, color = "link", duty = true, titleCut = " NRW"),
            2L to CalendarChoice(2, color = "accent"),
            9L to CalendarChoice(9, color = "alert"),
        )
        val got = PhoneCalendars.merge(devices, stored)
        // Gespeichertes bleibt, auch aus; der Kalender 9 ist weg.
        assertEquals(listOf(1L, 2L, 3L, 4L), got.map { it.id })
        assertEquals(stored.getValue(1), got[0])
        assertEquals(stored.getValue(2), got[1])
        // Neue sind an. Vergeben ist nur die Farbe des eingeschalteten Kalenders (accent); link gehört
        // einem ausgeschalteten und ist frei: einer der blauen bekommt sie, der andere die nächste.
        assertTrue(got[2].on && got[3].on)
        assertEquals("link", got[2].color)
        assertTrue(got[3].color !in setOf("link", "accent"))
        // Zweimal zusammengeführt ändert nichts (die Vorbelegung springt nicht).
        assertEquals(got, PhoneCalendars.merge(devices, got.associateBy { it.id }))
        // Eine Farbe, die die Tafel nicht kennt, wird ersetzt; der Rest der Einstellung bleibt.
        val odd = PhoneCalendars.merge(listOf(cal(1, 0xFF99D98C)), mapOf(1L to CalendarChoice(1, on = false, color = "pink", titleCut = "x")))
        assertEquals(CalendarChoice(1, on = false, color = "status", titleCut = "x"), odd.single())
    }

    @Test
    fun ausgeblendetUndNichtAbgeglichen() {
        // Ausgeblendet in der Kalender-App: wählbar, aber aus. Ohne Abgleich: keine Einstellung, bis
        // Android ihn abgleicht; eine gespeicherte bleibt, zählt aber nicht zur Quelle.
        val devices = listOf(
            cal(1, 0xFF99D98C),
            cal(2, 0xFF99D98C, visible = false),
            cal(3, 0xFF99D98C, visible = false, synced = false),
            cal(4, 0xFFA6843F, synced = false),
        )
        val got = PhoneCalendars.merge(devices, mapOf(4L to CalendarChoice(4, color = "accent", duty = true)))
        assertEquals(listOf(1L, 2L, 4L), got.map { it.id })
        assertEquals(listOf(true, false, true), got.map { it.on })
        assertEquals(listOf("K1"), PhoneCalendars.sourceCalendars(devices, got).map { it.label })
        // Wird der dritte abgeglichen und sichtbar, kommt er an dazu; der Dienst gilt wieder.
        val later = devices.map { it.copy(visible = true, synced = true) }
        val then = PhoneCalendars.merge(later, got.associateBy { it.id })
        assertEquals(listOf(1L, 2L, 3L, 4L), then.map { it.id })
        assertTrue(then[2].on)
        assertEquals("duty", PhoneCalendars.sourceCalendars(later, then).first().key)
    }

    @Test
    fun hoechstensEinDienst() {
        val choices = listOf(CalendarChoice(1, color = "accent", duty = true), CalendarChoice(2, color = "frame"), CalendarChoice(3, color = "link"))
        val moved = PhoneCalendars.setDuty(choices, 2, true)
        assertEquals(listOf(false, true, false), moved.map { it.duty })
        assertEquals(listOf(false, false, false), PhoneCalendars.setDuty(moved, 2, false).map { it.duty })
        // Zwei gespeicherte Dienste (sollte nicht vorkommen): nur der erste gilt.
        val both = PhoneCalendars.merge(
            listOf(cal(1, 0xFF000000), cal(2, 0xFF000000)),
            mapOf(1L to CalendarChoice(1, color = "accent", duty = true), 2L to CalendarChoice(2, color = "frame", duty = true)),
        )
        assertEquals(listOf(true, false), both.map { it.duty })
    }

    @Test
    fun kalenderDerQuelle() {
        val devices = listOf(cal(1, 0, "Personal"), cal(2, 0, "Roster"), cal(3, 0, "Moon", zone = "UTC"), cal(4, 0, "Off"))
        val choices = listOf(
            CalendarChoice(1, color = "frame"),
            CalendarChoice(2, color = "accent", duty = true),
            CalendarChoice(3, color = "silver", titleCut = " x", timeFromTitle = true),
            CalendarChoice(4, on = false, color = "gray"),
            CalendarChoice(5, color = "link"),
        )
        val got = PhoneCalendars.sourceCalendars(devices, choices)
        // Der Dienst zuerst mit dem Schlüssel duty; ausgeschaltete und unbekannte fehlen.
        assertEquals(
            listOf(
                SourceCalendar("duty", "Roster", "accent", timeZone = "Europe/Berlin"),
                SourceCalendar("cal1", "Personal", "frame", timeZone = "Europe/Berlin"),
                SourceCalendar("cal3", "Moon", "silver", titleCut = " x", timeFromTitle = true, timeZone = "UTC"),
            ),
            got,
        )
        // Ohne Markierung gibt es keinen Dienst.
        assertFalse(PhoneCalendars.sourceCalendars(devices, PhoneCalendars.setDuty(choices, 2, false)).any { it.key == PhoneCalendars.DUTY })
    }

    @Test
    fun dienstInDerAntwort() {
        // Termine des markierten Kalenders tragen in der Antwort die Rolle duty (calendarOf).
        val berlin = ZoneId.of("Europe/Berlin")
        fun at(s: String) = LocalDateTime.parse(s).atZone(berlin).toEpochSecond()
        val devices = listOf(cal(7, 0, "Personal"), cal(8, 0, "Roster"))
        val choices = listOf(CalendarChoice(7, color = "frame"), CalendarChoice(8, color = "accent", duty = true))
        val keys = choices.associate { it.id to PhoneCalendars.key(it) }
        val events = listOf(
            RawEvent(1, keys.getValue(8), at("2026-11-29T06:00"), at("2026-11-29T14:00"), false, "Early"),
            RawEvent(2, keys.getValue(7), at("2026-11-29T16:00"), at("2026-11-29T17:00"), false, "Tea"),
        )
        val json = CalendarPayload.build(PhoneCalendars.sourceCalendars(devices, choices), events, berlin, at("2026-11-29T12:00")).toString()
        val data = DeviceDataParser.parse(json, Locale.ENGLISH, zone = berlin)
        assertEquals(listOf("duty", "cal7"), data.calendarOf)
        assertEquals(listOf("accent", "frame"), data.entries.map { it.mark })
    }

    @Test
    fun speichernUndLesen() {
        val choices = listOf(
            CalendarChoice(1, on = false, color = "accent", duty = true, titleCut = " „NRW“", timeFromTitle = true),
            CalendarChoice(22, color = "frame"),
        )
        assertEquals(choices.associateBy { it.id }, PhoneCalendars.decode(PhoneCalendars.encode(choices)))
        assertEquals(emptyMap<Long, CalendarChoice>(), PhoneCalendars.decode(null))
        assertEquals(emptyMap<Long, CalendarChoice>(), PhoneCalendars.decode("kaputt"))
    }
}
