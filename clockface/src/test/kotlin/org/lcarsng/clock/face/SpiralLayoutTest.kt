package org.lcarsng.clock.face

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.hypot

/**
 * Lage auf der Spirale (Plan der Ansicht vom 03.12.2026): ausgedachte Woche um Montag, 30.11.2026,
 * 13:20. Zeiten als Wanduhrzeit (UTC-Rechnung) wie in ClockLayoutTest.
 */
class SpiralLayoutTest {

    private fun t(text: String): Long = LocalDateTime.parse(text).toEpochSecond(ZoneOffset.UTC)
    private val now = t("2026-11-30T13:20")
    private val inner = 46.0
    private val eps = 1e-9
    private val week = SpiralZoom.WEEK.spec(now, inner)
    private val five = SpiralZoom.FIVE_DAYS.spec(now, inner)
    private val three = SpiralZoom.THREE_DAYS.spec(now, inner)
    private val day = SpiralZoom.DAY.spec(now, inner)

    private fun layout(vararg entries: Entry, spec: SpiralSpec = week) =
        Spiral.layout(entries.toList(), now, spec, Locale.ENGLISH)

    @Test
    fun stufenUmJetzt() {
        assertEquals(t("2026-11-29T00:00"), week.start)
        assertEquals(9, week.turns)
        assertEquals(t("2026-12-08T00:00"), week.end)
        assertFalse(week.legs)
        assertEquals(t("2026-11-29T00:00"), three.start)
        assertEquals(t("2026-12-02T00:00"), three.end)
        assertTrue(three.legs)
        assertEquals(16.0, week.pitch, eps)
        assertEquals(48.0, three.pitch, eps)
        // Tag: heute in 4 Windungen zu 6 h, Mitternacht bis Mitternacht.
        assertEquals(t("2026-11-30T00:00"), day.start)
        assertEquals(4, day.turns)
        assertEquals(21_600L, day.turn)
        assertEquals(t("2026-12-01T00:00"), day.end)
        assertTrue(day.legs)
        assertEquals(36.0, day.pitch, eps)
        // Fünf Tage (User 13.12.2026): gestern bis in drei Tagen, heute in der zweiten Windung, mit Etappen.
        assertEquals(t("2026-11-29T00:00"), five.start)
        assertEquals(5, five.turns)
        assertEquals(t("2026-12-04T00:00"), five.end)
        assertTrue(five.legs)
        assertEquals(1.0 + 800.0 / 1440, five.turnOf(now), eps)
        // Tippen im Kreis durch die angebotenen Stufen; die Woche bietet keine App mehr an.
        assertEquals(listOf(SpiralZoom.FIVE_DAYS, SpiralZoom.THREE_DAYS, SpiralZoom.DAY), SpiralZoom.OFFERED)
        assertEquals(SpiralZoom.THREE_DAYS, SpiralZoom.FIVE_DAYS.next())
        assertEquals(SpiralZoom.DAY, SpiralZoom.THREE_DAYS.next())
        assertEquals(SpiralZoom.FIVE_DAYS, SpiralZoom.DAY.next())
        assertEquals(SpiralZoom.FIVE_DAYS, SpiralZoom.WEEK.next())
        assertEquals(SpiralZoom.FIVE_DAYS, SpiralZoom.WEEK.next(SpiralZoom.entries))
    }

    @Test
    fun tagInSechsStunden() {
        // 13:20 liegt in der dritten Windung (12–18) bei einem Drittel des Umlaufs; 6 Uhr ist wieder oben.
        assertEquals(2.0 + 80.0 / 360, day.turnOf(now), eps)
        val (x6, y6) = day.point(day.turnOf(t("2026-11-30T06:00")))
        assertEquals(0.0, x6, 1e-6)
        assertEquals(-(inner + 36.0), y6, 1e-6)
        val (x9, y9) = day.point(day.turnOf(t("2026-11-30T09:00")))
        assertEquals(0.0, x9, 1e-6)
        assertEquals(inner + 54.0, y9, 1e-6)
        // Gestern und morgen liegen außerhalb, Punkte ab 1/150 von 6 h (2,4 Minuten).
        val l = layout(
            Entry(t("2026-11-29T20:00"), t("2026-11-29T22:00"), mark = "a"),
            Entry(t("2026-11-30T15:00"), t("2026-11-30T15:02"), mark = "b"),
            Entry(t("2026-11-30T15:10"), t("2026-11-30T15:13"), mark = "c"),
            spec = day,
        )
        assertEquals(listOf("c" to false, "b" to true), l.items.map { it.entry.mark to (it.dot && !it.span) })
    }

    @Test
    fun mitteNenntDenVerschobenenTag() {
        // Verschoben in jeder Stufe der Tag, um den die Spirale steht, statt der Uhrzeit.
        assertEquals("13:20", Spiral.centreText(now, 0, Locale.ENGLISH))
        assertEquals("SUN 29", Spiral.centreText(now, -1, Locale.ENGLISH))
        assertEquals("MI 2", Spiral.centreText(now, 2, Locale.GERMAN))
    }

    @Test
    fun tagRandUndKuerzel() {
        // Rand: ein Strich je halbe Stunde, Ziffern je Stunde für die Windung von jetzt (12–18).
        val l = Spiral.layout(emptyList(), now, day, Locale.ENGLISH)
        assertEquals(12, l.ticks.size)
        assertEquals(listOf("12", "13", "14", "15", "16", "17"), l.ticks.mapNotNull { it.numeral })
        assertEquals((0 until 6).map { it / 6.0 }, l.ticks.filter { it.major }.map { it.f })
        assertEquals(listOf("00–06", "06–12", "12–18", "18–24"), l.labels.map { it.text })
        assertEquals(listOf(false, false, true, false), l.labels.map { it.today })
        // Um Mitternacht oben 24 wie im Ring; an einem anderen Tag (verschoben) gilt die innerste Windung.
        val night = Spiral.layout(emptyList(), t("2026-11-30T03:00"), SpiralZoom.DAY.spec(t("2026-11-30T03:00"), inner), Locale.ENGLISH)
        assertEquals(listOf("24", "1", "2", "3", "4", "5"), night.ticks.mapNotNull { it.numeral })
        val other = Spiral.layout(emptyList(), now, SpiralZoom.DAY.spec(now, inner, shift = 1), Locale.ENGLISH)
        assertNull(other.now)
        assertEquals("24", other.ticks.first().numeral)
        assertTrue(other.labels.none { it.today })
    }

    @Test
    fun winkelUndRadius() {
        // Mitternacht oben, 6 Uhr rechts, 12 Uhr unten, 18 Uhr links; je Tag eine Windung weiter außen.
        val midnight = week.turnOf(t("2026-11-30T00:00"))
        assertEquals(1.0, midnight, eps)
        assertEquals(inner + 16.0, week.radius(midnight), eps)
        val (x0, y0) = week.point(midnight)
        assertEquals(0.0, x0, 1e-6)
        assertEquals(-(inner + 16.0), y0, 1e-6)

        val six = week.turnOf(t("2026-11-30T06:00"))
        assertEquals(1.25, six, eps)
        val (x6, y6) = week.point(six)
        assertEquals(inner + 20.0, x6, 1e-6)
        assertEquals(0.0, y6, 1e-6)

        val noon = week.turnOf(t("2026-11-30T12:00"))
        val (x12, y12) = week.point(noon)
        assertEquals(0.0, x12, 1e-6)
        assertEquals(inner + 24.0, y12, 1e-6)

        val (x18, y18) = week.point(week.turnOf(t("2026-11-30T18:00")))
        assertEquals(-(inner + 28.0), x18, 1e-6)
        assertEquals(0.0, y18, 1e-6)

        // Anfang innen, Ende am Außenkreis.
        assertEquals(inner, week.radius(0.0), eps)
        assertEquals(ClockGeometry.R, week.radius(week.turns.toDouble()), eps)
    }

    @Test
    fun radiusWaechstMitDerZeit() {
        val radii = (0..week.turns * 24).map { week.radius(week.turnOf(week.start + it * 3_600L)) }
        assertTrue(radii.zipWithNext().all { (a, b) -> b > a })
        // Die Linie als Folge von Orten: lückenlos von Anfang bis Ende, nach außen.
        val line = week.polyline(0.0, week.turns.toDouble())
        assertEquals(week.turns * 120 + 1, line.size)
        assertEquals(inner, hypot(line.first().first, line.first().second), 1e-6)
        assertEquals(ClockGeometry.R, hypot(line.last().first, line.last().second), 1e-6)
        assertTrue(line.zipWithNext().all { (a, b) -> hypot(b.first, b.second) > hypot(a.first, a.second) })
        // Rand des Streifens: derselbe Winkel, radial versetzt.
        val (sx, sy) = week.point(1.25, shift = 8.0)
        assertEquals(inner + 28.0, sx, 1e-6)
        assertEquals(0.0, sy, 1e-6)
    }

    @Test
    fun punktOderBogen() {
        val duty = Entry(t("2026-11-30T06:00"), t("2026-11-30T14:00"), mark = "duty")
        val moon = Entry(t("2026-12-01T09:00"), t("2026-12-01T09:00"), mark = "moon")
        val brief = Entry(t("2026-12-02T10:00"), t("2026-12-02T10:09"), mark = "brief")
        val tenMinutes = Entry(t("2026-12-02T15:00"), t("2026-12-02T15:10"), mark = "ten")
        val items = layout(moon, brief, duty, tenMinutes).items
        // Lange zuerst (unten), Punkte zuletzt.
        assertEquals(listOf(duty, tenMinutes, moon, brief), items.map { it.entry })

        val arc = items[0]
        assertTrue(arc.span)
        assertTrue(arc.dot)
        assertEquals(1.25, arc.u0, eps)
        assertEquals(1.0 + 14.0 / 24, arc.u1, eps)
        assertEquals(listOf(SpiralPiece(arc.u0, arc.u1, false)), arc.pieces)

        // 10 Minuten sind mehr als 1/150 des Tags (9,6 Minuten): noch ein Bogen.
        assertTrue(items[1].span)
        listOf(items[2], items[3]).forEach { point ->
            assertTrue(point.dot)
            assertFalse(point.span)
            assertTrue(point.pieces.isEmpty())
            assertEquals(point.u0, point.u1, eps)
        }
        assertEquals(2.0 + 9.0 / 24, items[2].u0, eps)
    }

    @Test
    fun ganztaegigeGetrennt() {
        val birthday = Entry(t("2026-12-01T00:00"), t("2026-12-02T00:00"), allDay = true, mark = "birthday")
        val duty = Entry(t("2026-12-01T13:00"), t("2026-12-01T21:00"), mark = "duty")
        val l = layout(birthday, duty)
        assertEquals(listOf(duty), l.items.map { it.entry })
        assertEquals(listOf(birthday), l.days.map { it.entry })
        // Di 01.12. ist die dritte Windung (Spirale ab So 29.11.): von 2 bis 3 Umläufen, allein mittig.
        val day = l.days.single()
        assertEquals(2.0, day.u0, eps)
        assertEquals(3.0, day.u1, eps)
        assertEquals(0, day.lane)
        assertEquals(1, day.lanes)
        assertEquals(0.0, day.shift(3.2), eps)
        assertTrue(layout(birthday).items.isEmpty())
    }

    @Test
    fun ganztaegigeNebeneinander() {
        // Zwei am selben Tag teilen sich zwei Bahnen mittig um die Linie, der Urlaub danach überlappt
        // keinen und liegt allein auf der Linie; was über das Ende der Woche reicht, wird abgeschnitten.
        val nicholas = Entry(t("2026-12-06T00:00"), t("2026-12-07T00:00"), allDay = true, mark = "silver")
        val advent = Entry(t("2026-12-06T00:00"), t("2026-12-07T00:00"), allDay = true, mark = "link")
        val holiday = Entry(t("2026-12-07T00:00"), t("2026-12-10T00:00"), allDay = true, mark = "button")
        val outside = Entry(t("2026-11-20T00:00"), t("2026-11-21T00:00"), allDay = true)
        val days = layout(nicholas, advent, holiday, outside).days
        assertEquals(listOf(nicholas, advent, holiday), days.map { it.entry })
        assertEquals(listOf(0, 1, 0), days.map { it.lane })
        assertEquals(listOf(2, 2, 1), days.map { it.lanes })
        assertEquals(-1.6, days[0].shift(3.2), eps)
        assertEquals(1.6, days[1].shift(3.2), eps)
        assertEquals(0.0, days[2].shift(3.2), eps)
        assertEquals(week.turns.toDouble(), days[2].u1, eps)
    }

    @Test
    fun amRandAbgeschnitten() {
        val night = Entry(t("2026-11-28T22:00"), t("2026-11-29T06:00"), mark = "night")
        val last = Entry(t("2026-12-07T20:00"), t("2026-12-08T04:00"), mark = "last")
        val before = Entry(t("2026-11-28T10:00"), t("2026-11-28T12:00"))
        val after = Entry(t("2026-12-08T00:00"), t("2026-12-08T01:00"))
        val pointAfter = Entry(t("2026-12-08T00:00"), t("2026-12-08T00:00"))
        val items = layout(night, last, before, after, pointAfter).items
        assertEquals(setOf(night, last), items.map { it.entry }.toSet())
        val head = items.first { it.entry == night }
        assertFalse("Beginn vor der Spirale: kein Punkt", head.dot)
        assertEquals(0.0, head.u0, eps)
        assertEquals(0.25, head.u1, eps)
        val tail = items.first { it.entry == last }
        assertTrue(tail.dot)
        assertEquals(9.0, tail.u1, eps)
        assertEquals(week.end, tail.to)
    }

    @Test
    fun jetzt() {
        val l = layout()
        assertEquals(1.0 + (13 * 60 + 20) / 1440.0, l.now!!, eps)
        // Der Ring von jetzt liegt auf der Linie, die Speiche im selben Winkel.
        val (x, y) = week.point(l.now!!)
        assertEquals(week.radius(l.now!!), hypot(x, y), 1e-6)
        assertTrue("13:20: links unten", x < 0 && y > 0)
        // Außerhalb der Spirale: keine Speiche.
        assertNull(Spiral.layout(emptyList(), t("2026-12-08T00:00"), week, Locale.ENGLISH).now)
        assertNull(Spiral.layout(emptyList(), t("2026-11-28T23:59"), week, Locale.ENGLISH).now)
    }

    @Test
    fun kuerzelJeWindung() {
        val labels = layout().labels
        assertEquals(listOf("SUN 29", "MON 30", "TUE 1", "WED 2", "THU 3", "FRI 4", "SAT 5", "SUN 6", "MON 7"), labels.map { it.text })
        assertEquals(listOf(1), labels.indices.filter { labels[it].today })
        labels.forEachIndexed { k, label ->
            assertEquals(k.toDouble(), label.u, eps)
            // Oben, mittig zwischen dem Beginn dieser und der nächsten Windung.
            assertEquals((week.radius(k.toDouble()) + week.radius(k + 1.0)) / 2, label.r, eps)
        }
        val german = Spiral.layout(emptyList(), now, three, Locale.GERMAN).labels
        assertEquals(listOf("SO 29", "MO 30", "DI 1"), german.map { it.text })
        assertEquals(listOf(false, true, false), german.map { it.today })
    }

    @Test
    fun zifferblatt() {
        val ticks = layout().ticks
        assertEquals(24, ticks.size)
        assertEquals(listOf("24", "6", "12", "18"), ticks.mapNotNull { it.numeral })
        assertEquals(listOf(0.0, 0.25, 0.5, 0.75), ticks.filter { it.major }.map { it.f })
    }

    @Test
    fun etappenNurInDerNahenStufe() {
        val s = t("2026-11-30T12:40")
        val trip = Entry(
            s, s + 3_000, mark = "trip",
            segments = listOf(
                Segment(s, s + 600, dotted = true),
                Segment(s + 600, s + 2_400, dotted = false),
                Segment(s + 2_400, s + 3_000, dotted = true),
            ),
        )
        val far = layout(trip).items.single()
        assertEquals(listOf(SpiralPiece(far.u0, far.u1, false)), far.pieces)
        assertTrue(far.stops.isEmpty())

        val near = layout(trip, spec = three).items.single()
        assertTrue(near.dot)
        assertEquals(listOf(true, false, true), near.pieces.map { it.dotted })
        assertEquals(near.u0, near.pieces.first().u0, eps)
        assertEquals(near.u1, near.pieces.last().u1, eps)
        // Ringe an den Haltestellen der vollen Etappe.
        assertEquals(listOf(three.turnOf(s + 600), three.turnOf(s + 2_400)), near.stops)
    }

    @Test
    fun breiteNachAbstand() {
        // 9 Windungen: Abstand 16, Bögen und Punkte wie im Ring bzw. kleiner; 3 Windungen: wie im Ring.
        val far = layout()
        assertEquals(ClockGeometry.WIDTH, far.width, eps)
        assertEquals(16.0 * 0.35, far.dot, eps)
        val near = layout(spec = three)
        assertEquals(ClockGeometry.WIDTH, near.width, eps)
        assertEquals(ClockGeometry.DOT, near.dot, eps)
    }

    @Test
    fun treffer() {
        val duty = Entry(t("2026-11-30T06:00"), t("2026-11-30T14:00"), mark = "duty")
        val next = Entry(t("2026-12-01T06:00"), t("2026-12-01T14:00"), mark = "next")
        val moon = Entry(t("2026-12-03T18:00"), t("2026-12-03T18:00"), mark = "moon")
        val l = layout(duty, next, moon)
        fun at(time: String, shift: Double = 0.0) = week.point(week.turnOf(t(time)), shift)

        // Auf dem Bogen, auch mit dem Finger daneben; die Nachbarwindung gehört dem nächsten Tag.
        at("2026-11-30T10:00").let { (x, y) -> assertSame(duty, Spiral.hit(l, x, y, 0.0)) }
        at("2026-11-30T10:00", shift = 7.0).let { (x, y) ->
            assertNull(Spiral.hit(l, x, y, 0.0))
            assertSame(duty, Spiral.hit(l, x, y, 40.0))
        }
        at("2026-12-01T10:00", shift = -7.0).let { (x, y) -> assertSame(next, Spiral.hit(l, x, y, 40.0)) }
        // Derselbe Winkel zwei Windungen weiter außen: leer, auch mit großem Spielraum.
        at("2026-12-02T10:00").let { (x, y) -> assertNull(Spiral.hit(l, x, y, 40.0)) }
        // Hinter dem Ende des Bogens.
        at("2026-11-30T16:00").let { (x, y) -> assertNull(Spiral.hit(l, x, y, 2.0)) }
        // Punkt ohne Dauer, und der Punkt am Beginn eines Bogens.
        at("2026-12-03T18:00").let { (x, y) -> assertSame(moon, Spiral.hit(l, x, y, 0.0)) }
        at("2026-11-30T06:00").let { (x, y) -> assertSame(duty, Spiral.hit(l, x, y, 0.0)) }
        // Mitte (Kasten der Uhrzeit): nichts.
        assertNull(Spiral.hit(l, 0.0, 0.0, 40.0))
    }

    @Test
    fun verschoben() {
        // Zwei Tage vor: die Woche beginnt am Di 01.12. statt am So 29.11.; jetzt liegt weiter innen.
        val moved = SpiralZoom.WEEK.spec(now, inner, shift = 2)
        assertEquals(t("2026-12-01T00:00"), moved.start)
        assertEquals(week.turnOf(now) - 2, moved.turnOf(now), eps)
        assertNull(Spiral.layout(emptyList(), now, SpiralZoom.THREE_DAYS.spec(now, inner, shift = 2), Locale.ENGLISH).now)
    }

    @Test
    fun mitte() {
        val l = layout()
        assertTrue(Spiral.inCentre(l, 0.0, 0.0))
        assertTrue(Spiral.inCentre(l, inner - 1, 0.0))
        assertFalse(Spiral.inCentre(l, 0.0, -(inner + 1)))
    }

    @Test
    fun trefferKurzVorLang() {
        // Zwei Einträge auf derselben Linie: der kürzere liegt oben und gewinnt.
        val duty = Entry(t("2026-11-30T06:00"), t("2026-11-30T14:00"), mark = "duty")
        val break1 = Entry(t("2026-11-30T09:00"), t("2026-11-30T10:00"), mark = "break")
        val l = layout(break1, duty)
        assertEquals(listOf(duty, break1), l.items.map { it.entry })
        val (x, y) = week.point(week.turnOf(t("2026-11-30T09:30")))
        assertSame(break1, Spiral.hit(l, x, y, 4.0))
        val (x2, y2) = week.point(week.turnOf(t("2026-11-30T12:00")))
        assertSame(duty, Spiral.hit(l, x2, y2, 4.0))
    }
}
