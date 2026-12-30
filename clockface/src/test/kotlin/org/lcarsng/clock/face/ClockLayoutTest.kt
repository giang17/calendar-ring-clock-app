package org.lcarsng.clock.face

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale

/**
 * Fälle aus der Web-Uhr (docs/architektur/kalender-uhr.md, Abschnitte 3 und 4) und dem
 * Plan #80, Abschnitt 4. Zeiten als Wanduhrzeit (UTC-Rechnung).
 */
class ClockLayoutTest {

    private fun t(text: String): Long = LocalDateTime.parse(text).toEpochSecond(ZoneOffset.UTC)
    private val small = 60.0
    private val eps = 1e-9

    @Test
    fun dienstUeberMitternacht() {
        val duty = Entry(t("2026-11-26T13:00"), t("2026-11-27T13:00"), mark = "accent")
        val heute = Clock.layout(listOf(duty), t("2026-11-26T15:20"), ClockView.DAY, null, small)
        val item = heute.items.single()
        assertTrue(item.dot)
        assertTrue(item.span)
        assertEquals(13.0 / 24, item.f0, eps)
        assertEquals(1.0, item.f1, eps)
        assertNotNull("geht weiter: drei Punkte am Ende", item.tail)
        assertNull(item.head)
        assertEquals(15.0 / 24 + 20.0 / 1440, heute.hand!!, eps)

        val morgen = Clock.layout(listOf(duty), t("2026-11-27T10:00"), ClockView.DAY, null, small).items.single()
        assertFalse("Beginn gestern: kein Punkt", morgen.dot)
        assertNotNull("kam von gestern: drei Punkte am Anfang", morgen.head)
        assertNull(morgen.tail)
        assertEquals(0.0, morgen.f0, eps)
        assertEquals(13.0 / 24, morgen.f1, eps)
    }

    @Test
    fun sechsBahnenUndMehr() {
        val start = t("2026-11-26T10:00")
        val entries = (0 until 8).map { Entry(start + it * 60, start + 7_200 + it * 60, mark = "m$it") }
        val layout = Clock.layout(entries, start, ClockView.DAY, null, small)
        val lanes = layout.items.map { it.lane }
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 5, 5), lanes)
        assertEquals(listOf(190.0, 176.0, 162.0, 148.0, 134.0, 120.0, 120.0, 120.0), layout.items.map { it.r })
        assertEquals(1.0, layout.widthScale, eps)
    }

    @Test
    fun bahnenRueckenZusammen() {
        val (radii, scale) = ClockGeometry.rings(6, 150.0)
        assertEquals(40.0 / 70.0, scale, eps)
        assertEquals(190.0, radii.first(), eps)
        assertEquals(150.0, radii.last(), eps)
        assertEquals(listOf(190.0), ClockGeometry.rings(1, 150.0).first)
    }

    @Test
    fun zeitpunktOhneDauer() {
        val at = t("2026-11-26T18:00")
        val item = Clock.layout(listOf(Entry(at, at)), t("2026-11-26T09:00"), ClockView.DAY, null, small).items.single()
        assertTrue(item.dot)
        assertFalse(item.span)
        assertTrue(item.pieces.isEmpty())
    }

    @Test
    fun feiertagAussenDienstInnen() {
        val holiday = Entry(t("2026-12-25T00:00"), t("2026-12-26T00:00"), allDay = true, mark = "status")
        val duty = Entry(t("2026-12-25T13:00"), t("2026-12-26T13:00"), mark = "accent")
        val layout = Clock.layout(listOf(duty, holiday), t("2026-12-25T15:00"), ClockView.DAY, null, small)
        // Mit Uhrzeit zuerst, dann ganztägige; die Bahnen nach Beginn.
        assertEquals(listOf(duty, holiday), layout.items.map { it.entry })
        val (d, h) = layout.items
        assertEquals(0, h.lane)
        assertEquals(1, d.lane)
        assertFalse(h.dot)
        assertNull("endet genau um 0 Uhr: keine drei Punkte", h.tail)
        assertEquals(0.0, h.f0, eps)
        assertEquals(1.0, h.f1, eps)
    }

    @Test
    fun ansichtenZiffern() {
        val now = t("2026-11-26T15:20")
        fun numerals(view: ClockView, at: Long = now) = Clock.layout(emptyList(), at, view, null, small).ticks.mapNotNull { it.numeral }
        assertEquals(listOf("24", "6", "12", "18"), numerals(ClockView.DAY))
        assertEquals(listOf("24", "15", "18", "21"), numerals(ClockView.HALF))
        assertEquals(listOf("12", "3", "6", "9"), numerals(ClockView.HALF, t("2026-11-26T09:00")))
        assertEquals(listOf("60", "15", "30", "45"), numerals(ClockView.HOUR))
        assertEquals(24, Clock.layout(emptyList(), now, ClockView.DAY, null, small).ticks.size)
        assertEquals(12, Clock.layout(emptyList(), now, ClockView.HOUR, null, small).ticks.size)
    }

    @Test
    fun stundeRollend() {
        val now = t("2026-11-24T13:50")
        val layout = Clock.layout(emptyList(), now, ClockView.HOUR, null, small)
        assertEquals(t("2026-11-24T13:35"), layout.first)
        assertEquals(t("2026-11-24T14:35"), layout.end)
        assertEquals(35.0 / 60, layout.seam!!, eps)
        assertEquals(50.0 / 60, layout.hand!!, eps)
        assertEquals("gedimmt von der Naht bis zum Zeiger", 35.0 / 60 to 50.0 / 60, layout.past)
    }

    @Test
    fun stundeUeberMitternacht() {
        val now = t("2026-11-27T00:05")
        val entry = Entry(t("2026-11-26T23:40"), t("2026-11-27T00:20"))
        val layout = Clock.layout(listOf(entry), now, ClockView.HOUR, null, small)
        assertEquals(t("2026-11-26T23:50"), layout.first)
        assertEquals(50.0 / 60, layout.seam!!, eps)
        val item = layout.items.single()
        assertFalse(item.dot)
        assertNotNull(item.head)
        assertEquals(50.0 / 60, item.f0, eps)
        assertEquals(80.0 / 60, item.f1, eps)
        assertEquals(5.0 / 60, layout.hand!!, eps)
    }

    @Test
    fun etappenMitRingen() {
        val start = t("2026-11-24T13:14:37")
        val entry = Entry(
            start, t("2026-11-24T13:43:31"),
            segments = listOf(
                Segment(start, t("2026-11-24T13:26"), true),
                Segment(t("2026-11-24T13:26"), t("2026-11-24T13:42"), false),
                Segment(t("2026-11-24T13:42"), t("2026-11-24T13:43:31"), true),
            ),
        )
        val item = Clock.layout(listOf(entry), t("2026-11-24T13:20"), ClockView.HOUR, null, small).items.single()
        assertEquals(listOf(true, false, true), item.pieces.map { it.dotted })
        // Ringe an Abfahrt und Ausstieg der Fahrt, nicht am Beginn des Eintrags.
        assertEquals(2, item.stops.size)
        assertNull(item.head)
        assertNull(item.tail)
    }

    @Test
    fun mitteHeuteUndAndererTag() {
        val now = t("2026-11-26T19:40")
        val heute = Clock.centre(emptyList(), now, ClockView.DAY, null, Locale.GERMAN)
        assertEquals("DO 26", heute.day)
        assertEquals("19:40", heute.time)
        assertTrue(heute.today)
        val en = Clock.centre(emptyList(), now, ClockView.DAY, null, Locale.ENGLISH)
        assertEquals("THU 26", en.day)
        val morgen = Clock.centre(emptyList(), now, ClockView.DAY, t("2026-11-27T00:00"), Locale.ENGLISH)
        assertFalse(morgen.today)
        assertEquals("FRI 27", morgen.day)
        assertEquals("NOV 2026", morgen.time)
        val halbtag = Clock.centre(emptyList(), now, ClockView.HALF, t("2026-11-27T12:00"), Locale.ENGLISH)
        assertEquals("12:00–24:00", halbtag.time)
    }

    @Test
    fun beginnMitTag() {
        val now = t("2026-11-28T18:50")
        assertEquals("19:30", Clock.startText(t("2026-11-28T19:30"), now, Locale.ENGLISH))
        assertEquals("SUN 29 NOV 2026 08:00", Clock.startText(t("2026-11-29T08:00"), now, Locale.ENGLISH))
        assertEquals("MO 30 NOV 2026 06:00", Clock.startText(t("2026-11-30T06:00"), now, Locale.GERMAN))
        assertEquals("TUE 1 DEC 2026 13:00", Clock.startText(t("2026-12-01T13:00"), now, Locale.ENGLISH))
        assertEquals("FR 1 JAN 2027 00:00", Clock.startText(t("2027-01-01T00:00"), now, Locale.GERMAN))
        assertEquals("SAT 28", Clock.day(now, Locale.ENGLISH))
    }

    /** #98: Vietnamesisch T2 … T7, CN und Datum mit Schrägstrichen; Texte je Sprache. */
    @Test
    fun sprachen() {
        val vi = Locale.forLanguageTag("vi")
        val now = t("2026-11-28T18:50")
        assertEquals("T7 28", Clock.day(now, vi))
        assertEquals("CN", Clock.weekday(t("2026-11-29T08:00"), vi))
        assertEquals("T2", Clock.weekday(t("2026-11-30T08:00"), vi))
        assertEquals("11/2026", Clock.monthYear(now, vi))
        assertEquals("T2 30/11/2026 06:00", Clock.startText(t("2026-11-30T06:00"), now, vi))
        assertEquals("T3 1/12/2026 13:00", Clock.startText(t("2026-12-01T13:00"), now, vi))
        assertEquals("SA", Clock.weekday(now, Locale.GERMAN))
        assertEquals(ClockTexts.DE, ClockTexts.of(Locale.GERMANY))
        assertEquals(ClockTexts.VI, ClockTexts.of(vi))
        assertEquals(ClockTexts.EN, ClockTexts.of(Locale.FRENCH))
        assertEquals("noch 5 h 20", ClockTexts.DE.left.format("5 h 20"))
    }

    /** Chinesisch (Kurzzeichen, auch für zh-TW) und Japanisch, Datum mit dem Tag zuerst (29.11.2026). */
    @Test
    fun chinesischJapanisch() {
        val now = t("2026-11-28T18:50")
        val zh = Locale.SIMPLIFIED_CHINESE
        val ja = Locale.JAPANESE
        assertEquals("28日 周六", Clock.day(now, zh))
        assertEquals("29日 周日", Clock.day(t("2026-11-29T08:00"), zh))
        assertEquals("2026年11月", Clock.monthYear(now, zh))
        assertEquals("2026年11月30日 周一 06:00", Clock.startText(t("2026-11-30T06:00"), now, zh))
        assertEquals("28日(土)", Clock.day(now, ja))
        assertEquals("29日(日)", Clock.day(t("2026-11-29T08:00"), ja))
        assertEquals("2027年1月1日(金) 00:00", Clock.startText(t("2027-01-01T00:00"), now, ja))
        assertEquals("19:30", Clock.startText(t("2026-11-28T19:30"), now, ja))
        assertEquals(ClockTexts.ZH, ClockTexts.of(zh))
        assertEquals(ClockTexts.ZH, ClockTexts.of(Locale.TRADITIONAL_CHINESE))
        assertEquals(ClockTexts.JA, ClockTexts.of(Locale.JAPAN))
        assertEquals("剩余 5 h 20", ClockTexts.ZH.left.format("5 h 20"))
        assertEquals("勤務 12:59まで", ClockTexts.JA.dutyUntil.format("12:59"))
    }

    @Test
    fun naechsterSchritt() {
        val start = t("2026-11-24T13:14:37")
        val entry = Entry(
            start, t("2026-11-24T13:43:31"), mark = "frame",
            steps = listOf(Step(start, "WALK 13:14"), Step(t("2026-11-24T13:26"), "BUS 607 · 13:26"), Step(t("2026-11-24T13:43:31"), "ARRIVAL 13:43")),
        )
        fun at(time: String) = Clock.centre(listOf(entry), t(time), ClockView.DAY, null, Locale.ENGLISH).step?.text
        assertNull("mehr als eine Stunde vorher", at("2026-11-24T12:10"))
        assertEquals("WALK 13:14", at("2026-11-24T13:05"))
        assertEquals("BUS 607 · 13:26", at("2026-11-24T13:20"))
        assertEquals("ARRIVAL 13:43", at("2026-11-24T13:43"))
        assertNull("vorbei", at("2026-11-24T13:45"))
    }

    @Test
    fun schrittGiltBisSeineMinuteVorbeiIst() {
        val start = t("2026-11-24T13:14:37")
        val end = t("2026-11-24T13:43")
        val entry = Entry(
            start, end,
            steps = listOf(Step(start, "WALK 13:14"), Step(t("2026-11-24T13:26"), "BUS 607 · 13:26"), Step(end, "ARRIVAL 13:43")),
        )
        fun at(time: String) = Clock.centre(listOf(entry), t(time), ClockView.DAY, null, Locale.ENGLISH).step?.text
        assertEquals("WALK 13:14", at("2026-11-24T13:14:59"))
        assertEquals("BUS 607 · 13:26", at("2026-11-24T13:15:00"))
        assertEquals("eine Sekunde nach der Abfahrt", "BUS 607 · 13:26", at("2026-11-24T13:26:01"))
        assertEquals("BUS 607 · 13:26", at("2026-11-24T13:26:59"))
        assertEquals("ARRIVAL 13:43", at("2026-11-24T13:27:00"))
        assertEquals("auch die Ankunft gilt ihre Minute", "ARRIVAL 13:43", at("2026-11-24T13:43:59"))
        assertNull(at("2026-11-24T13:44:00"))
    }

    @Test
    fun anschlussGiltAbDerAnkunft() {
        val change = t("2026-11-24T13:43")
        val first = Entry(change - 600, change, steps = listOf(Step(change, "GET OFF 13:43")))
        val second = Entry(change + 300, change + 900, steps = listOf(Step(change + 300, "BUS 640 · 13:48")))
        fun at(now: Long) = Clock.centre(listOf(second, first), now, ClockView.DAY, null, Locale.ENGLISH).step?.text
        assertEquals("GET OFF 13:43", at(change - 1))
        assertEquals("wer schon da ist, braucht die nächste Fahrt", "BUS 640 · 13:48", at(change))
    }

    @Test
    fun ganztaegigesInDerMitte() {
        val day = t("2026-12-06T00:00")
        val b = Entry(day, day + 86_400, allDay = true, mark = "link", title = "Bank holiday")
        val a = Entry(day, day + 86_400, allDay = true, mark = "status", title = "Birthday")
        val gestern = Entry(day - 86_400, day, allDay = true, title = "Gestern")
        val termin = Entry(t("2026-12-06T09:00"), t("2026-12-06T11:00"), title = "Termin")
        val entries = listOf(b, gestern, termin, a)
        val now = t("2026-12-06T10:00")
        val heute = Clock.centre(entries, now, ClockView.DAY, null, Locale.ENGLISH)
        assertEquals("gleicher Beginn: nach Titel, ohne Termine mit Uhrzeit und Vergangenes", listOf(b, a), heute.allDay)
        assertNull(heute.step)
        val morgen = Clock.centre(entries, now, ClockView.DAY, t("2026-12-07T00:00"), Locale.ENGLISH)
        assertEquals("nur am laufenden Tag", emptyList<Entry>(), morgen.allDay)
    }

    @Test
    fun blaettern() {
        val now = t("2026-11-26T15:20")
        val morgen = ClockGeometry.stepWindow(null, 1, now, ClockView.DAY)
        assertEquals(t("2026-11-27T00:00"), morgen)
        assertNull("zurück auf heute", ClockGeometry.stepWindow(morgen, -1, now, ClockView.DAY))
        assertNull(ClockGeometry.stepWindow(morgen, 0, now, ClockView.DAY))
        val stunde = ClockGeometry.stepWindow(null, 1, now, ClockView.HOUR)
        assertEquals(t("2026-11-26T16:05"), stunde)
    }

    @Test
    fun trefferPunktVorBogenUndDaneben() {
        val duty = Entry(t("2026-11-24T13:00") - 86_400, t("2026-11-24T13:00"), mark = "accent", title = "Duty")
        val termin = Entry(t("2026-11-24T16:00"), t("2026-11-24T17:00"), mark = "frame", title = "Appointment")
        val mond = Entry(t("2026-11-24T20:30"), t("2026-11-24T20:30"), mark = "silver", title = "Full moon")
        val layout = Clock.layout(listOf(duty, termin, mond), t("2026-11-24T13:20"), ClockView.DAY, null, small)
        val item = layout.items.first { it.entry == termin }
        // Punkt des Termins um 16:00 auf seiner Bahn.
        val (px, py) = ClockGeometry.polar(item.f0, item.r)
        assertEquals(termin, Clock.hit(layout, px + 3, py, 10.0))
        // Mitte des Bogens (16:30), knapp neben der Bahn.
        val (mx, my) = ClockGeometry.polar((item.f0 + item.f1) / 2, item.r + 6)
        assertEquals(termin, Clock.hit(layout, mx, my, 10.0))
        // Vollmond: Punkt am Außenkreis.
        val (vx, vy) = ClockGeometry.polar(20.5 / 24, ClockGeometry.R)
        assertEquals(mond, Clock.hit(layout, vx, vy, 10.0))
        // Mitte und leere Stelle (3 Uhr außen): nichts.
        assertNull(Clock.hit(layout, 0.0, 0.0, 10.0))
        val (ex, ey) = ClockGeometry.polar(3.0 / 24, ClockGeometry.R + 30)
        assertNull(Clock.hit(layout, ex, ey, 10.0))
    }
}
