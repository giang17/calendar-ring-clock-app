package org.lcarsng.clock.face

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Geometrie der Spirale ohne Zeichnen, in denselben Einheiten wie ClockLayout (Mitte bei 0, 0,
 * Außenkreis ClockGeometry.R, Zeichnung 2 × HALF breit). Vorbild ist die Zeitspirale der Site
 * (lcars_site/js/spiral.js, Ansicht „Tag“ des Kalenders): Eine Stelle u in Umläufen ist
 * (t − start) / turn; ihr Bruchteil ist der Winkel (0 oben, im Uhrzeigersinn), der Radius steigt
 * linear von inner (u = 0, das Älteste) bis outer (u = turns, das Späteste). Jede Windung ist so
 * ein Zifferblatt von turn Sekunden, die Windungen liegen von innen nach außen übereinander.
 *
 * start: Beginn der innersten Windung (Wanduhrzeit, Model.kt), in der Regel eine Mitternacht.
 * inner: Radius der innersten Windung, außen vor dem Kasten der Uhrzeit. legs: Einträge mit
 * Etappen (Fahrten) in Etappen zeigen, sonst als ein Bogen. dotBelow: Einträge kürzer als dieser
 * Bruchteil eines Umlaufs sind Punkte (Site: 1/150, bei 24 h knapp 10 Minuten).
 */
data class SpiralSpec(
    val start: Long,
    val turns: Int,
    val inner: Double,
    val outer: Double = ClockGeometry.R,
    val turn: Long = 86_400,
    val legs: Boolean = false,
    val dotBelow: Double = 1.0 / 150,
) {
    init {
        require(turns > 0 && turn > 0 && outer > inner) { "SpiralSpec: turns, turn > 0 und outer > inner" }
    }

    /** Abstand zweier Windungen. */
    val pitch: Double get() = (outer - inner) / turns

    /** Ende der äußersten Windung (ausschließlich). */
    val end: Long get() = start + turns * turn

    /** Stelle einer Wanduhrzeit in Umläufen ab start. */
    fun turnOf(t: Long): Double = (t - start).toDouble() / turn

    /** Radius an der Stelle u. */
    fun radius(u: Double): Double = inner + pitch * u

    /** Ort an der Stelle u (y nach unten); shift versetzt ihn radial (außen positiv). */
    fun point(u: Double, shift: Double = 0.0): Pair<Double, Double> = ClockGeometry.polar(u, radius(u) + shift)

    /**
     * Die Linie von u0 bis u1 als Folge von Orten, höchstens step Umläufe auseinander; shift
     * versetzt sie radial (± pitch / 2: die Ränder des Streifens einer Windung).
     */
    fun polyline(u0: Double, u1: Double, step: Double = 1.0 / 120, shift: Double = 0.0): List<Pair<Double, Double>> {
        if (u1 <= u0) return listOf(point(u0, shift))
        val n = max(1, ceil((u1 - u0) / step - 1e-9).toInt())
        return (0..n).map { point(u0 + (u1 - u0) * it / n, shift) }
    }
}

/**
 * Zoomstufen der Spirale (Wahl des Users 03.12.2026): FIVE_DAYS (User 13.12.2026, wie die Web-Uhr
 * der Site seit demselben Tag) gestern bis in drei Tagen, 5 Windungen, Fahrten in Etappen; sie
 * ersetzt in den Apps WEEK = Variante A, gestern bis in sieben Tagen (9 Windungen, das Datenfenster
 * der Uhr), Fahrten als ein Bogen, die im Kern für andere Nutzer bleibt; THREE_DAYS = Variante D,
 * gestern, heute, morgen, Fahrten in Etappen. Alle drei 24 h je Umlauf, Mitternacht oben. DAY =
 * Variante H (User 05.12.2026): heute in 4 Windungen zu 6 h (0–6, 6–12, 12–18, 18–24 Uhr), Fahrten
 * in Etappen; eine Stunde ist so viermal so lang wie in THREE_DAYS. turn: Sekunden je Umlauf.
 */
enum class SpiralZoom(val days: Int, val before: Int, val legs: Boolean, val turn: Long = 86_400) {
    WEEK(9, 1, false),
    FIVE_DAYS(5, 1, true),
    THREE_DAYS(3, 1, true),
    DAY(1, 0, true, 6 * 3_600);

    /**
     * Die Spirale um jetzt: die erste Windung beginnt before Tage vor heute um Mitternacht, mit
     * shift um so viele Tage verschoben (Minus und Plus im Handy, Krone der Uhr, User 05.12.2026; 0 = um
     * heute).
     */
    fun spec(now: Long, inner: Double, shift: Int = 0): SpiralSpec = SpiralSpec(
        start = now - ClockGeometry.mod(now, 86_400L) + (shift - before) * 86_400L,
        turns = (days * 86_400L / turn).toInt(),
        inner = inner,
        turn = turn,
        legs = legs,
    )

    /**
     * Die nächste der angebotenen Stufen im Kreis (Tippen), in den Apps: fünf Tage → drei Tage → Tag →
     * fünf Tage. Eine Stufe, die nicht angeboten wird, führt zur ersten angebotenen.
     */
    fun next(offered: List<SpiralZoom> = OFFERED): SpiralZoom {
        val i = offered.indexOf(this)
        return if (i < 0) offered.first() else offered[(i + 1) % offered.size]
    }

    companion object {
        /** Die Stufen, die Uhr und Handy anbieten (User 13.12.2026: fünf Tage statt der Woche). */
        val OFFERED: List<SpiralZoom> = listOf(FIVE_DAYS, THREE_DAYS, DAY)
    }
}

/** Ein Stück eines Bogens auf der Linie, von u0 bis u1 in Umläufen; dotted = Fußweg. */
data class SpiralPiece(val u0: Double, val u1: Double, val dotted: Boolean)

/**
 * Ein Eintrag auf der Spirale: from und to die Zeiten in der Spirale, u0 und u1 ihre Stellen.
 * dot: Punkt am Beginn (der Eintrag beginnt in der Spirale); span: Bogen aus pieces; stops: Ringe
 * an Haltestellen (Etappen), je als Stelle.
 */
data class SpiralItem(
    val entry: Entry,
    val from: Long,
    val to: Long,
    val u0: Double,
    val u1: Double,
    val dot: Boolean,
    val span: Boolean,
    val pieces: List<SpiralPiece> = emptyList(),
    val stops: List<Double> = emptyList(),
)

/**
 * Kürzel eines Tags oben an seiner Windung („MO 30“, wie Clock.day): mittig zwischen dem Beginn
 * dieser Windung (Radius bei u) und der nächsten; today hebt den laufenden Tag hervor.
 */
data class SpiralLabel(val text: String, val u: Double, val r: Double, val today: Boolean)

/**
 * Ein ganztägiger Eintrag auf der Spirale (Wahl des Users 05.12.2026): über seine Tage auf der Linie,
 * unter den Einträgen mit Uhrzeit. u0 und u1 seine Stellen (am Rand abgeschnitten). Überlappende
 * liegen nebeneinander: lane ist seine Bahn, lanes die Zahl der Bahnen seiner Gruppe (Einträge, die
 * sich über Ketten überlappen); die Bahnen einer Gruppe liegen mittig um die Linie.
 */
data class SpiralDay(val entry: Entry, val u0: Double, val u1: Double, val lane: Int, val lanes: Int) {
    /** Radialer Versatz der Bahn bei step Einheiten von Bahn zu Bahn (außen positiv). */
    fun shift(step: Double): Double = (lane - (lanes - 1) / 2.0) * step
}

/**
 * Alles, was SpiralFace zeichnet. items: Bögen in der Reihenfolge der Zeichnung (lange zuerst,
 * kurze darüber, Punkte zuletzt); days: die ganztägigen, darunter. now: Stelle von jetzt oder null außerhalb der Spirale (dort
 * Speiche und Ring). width: Breite der Bögen, dot: Radius der Punkte, beide nach dem Abstand der
 * Windungen höchstens so groß wie im Ring.
 */
data class SpiralLayout(
    val spec: SpiralSpec,
    val ticks: List<Tick>,
    val items: List<SpiralItem>,
    val labels: List<SpiralLabel>,
    val now: Double?,
    val width: Double,
    val dot: Double,
    val days: List<SpiralDay> = emptyList(),
)

object Spiral {

    /** Anteil des Abstands der Windungen für die Breite der Bögen und den Radius der Punkte. */
    private const val WIDTH_SHARE = 0.4
    private const val DOT_SHARE = 0.35

    /**
     * Die Spirale für jetzt. Ganztägige Einträge stehen getrennt in days (unter den übrigen, Wahl
     * des Users 05.12.2026; die Tagesansicht der Site lässt sie weg), Einträge kürzer als
     * spec.dotBelow sind Punkte, alle übrigen Bögen auf der Linie, an den Enden der
     * Spirale abgeschnitten (ohne „…“). Mit spec.legs verlaufen Einträge mit Etappen in ihren
     * Etappen wie im Ring. Überlappende Einträge liegen auf derselben Linie übereinander, kurze oben.
     */
    fun layout(entries: List<Entry>, now: Long, spec: SpiralSpec, locale: Locale): SpiralLayout {
        val start = spec.start
        val end = spec.end
        val items = mutableListOf<SpiralItem>()
        for (entry in entries) {
            if (entry.allDay) continue  // in days()
            val s = entry.start
            val stop = max(entry.end, s)
            if ((stop - s).toDouble() / spec.turn < spec.dotBelow) {
                if (s in start until end) items += SpiralItem(entry, s, s, spec.turnOf(s), spec.turnOf(s), dot = true, span = false)
                continue
            }
            if (stop <= start || s >= end) continue
            val from = max(s, start)
            val to = min(stop, end)
            val u0 = spec.turnOf(from)
            val u1 = spec.turnOf(to)
            val dot = s >= start
            val segments = if (!spec.legs) emptyList() else
                entry.segments.filter { it.end > it.start && it.end > start && it.start < end }
            items += if (segments.isNotEmpty()) {
                // Etappen: je Etappe ein Stück der Linie; volle mit Ringen an Anfang und Ende
                // (Haltestellen), am Beginn des Eintrags sitzt schon sein Punkt.
                val stops = linkedSetOf<Long>()
                val pieces = segments.map { seg ->
                    if (!seg.dotted) {
                        listOf(seg.start, seg.end).filter { it in start..end && it != s }.forEach { stops += it }
                    }
                    SpiralPiece(spec.turnOf(max(seg.start, start)), spec.turnOf(min(seg.end, end)), seg.dotted)
                }
                SpiralItem(entry, from, to, u0, u1, dot, span = true, pieces = pieces, stops = stops.map(spec::turnOf))
            } else {
                SpiralItem(entry, from, to, u0, u1, dot, span = true, pieces = listOf(SpiralPiece(u0, u1, false)))
            }
        }
        items.sortWith(compareByDescending<SpiralItem> { it.to - it.from }.thenBy { it.from })

        val ticks = if (spec.turn < 86_400) hourTicks(spec, now) else dayTicks(spec)

        val labels = (0 until spec.turns).map { k ->
            val t = start + k * spec.turn
            SpiralLabel(label(t, spec.turn, locale), k.toDouble(), spec.radius(k + 0.5), now in t until t + spec.turn)
        }

        return SpiralLayout(
            spec = spec,
            ticks = ticks,
            items = items,
            labels = labels,
            now = if (now in start until end) spec.turnOf(now) else null,
            width = min(ClockGeometry.WIDTH, spec.pitch * WIDTH_SHARE),
            dot = min(ClockGeometry.DOT, spec.pitch * DOT_SHARE),
            days = days(entries, spec),
        )
    }

    /** Striche und Ziffern am Rand wie der Ring in 24 h: 24 Striche, Ziffern 24, 6, 12, 18. */
    private fun dayTicks(spec: SpiralSpec): List<Tick> {
        val count = 24
        val offset = ClockGeometry.mod(spec.start, 86_400L)
        return (0 until count).map { i ->
            val major = i % (count / 4) == 0
            val numeral = if (!major) null else ((offset + if (i == 0) spec.turn else i * spec.turn / count) / 3_600).toString()
            Tick(i.toDouble() / count, major, numeral)
        }
    }

    /**
     * Rand der Stufe DAY (weniger als 24 h je Umlauf): ein Strich je halbe Stunde, lang und mit
     * Ziffer zu jeder Stunde. Die Ziffern gelten für die Windung von jetzt (sonst die innerste),
     * oben deren Beginn (0 Uhr als 24 wie im Ring).
     */
    private fun hourTicks(spec: SpiralSpec, now: Long): List<Tick> {
        val count = (spec.turn / 1_800).toInt()
        val k = if (now in spec.start until spec.end) floor(spec.turnOf(now)).toLong() else 0L
        val first = ClockGeometry.mod(spec.start + k * spec.turn, 86_400L) / 3_600
        return (0 until count).map { i ->
            val major = i % 2 == 0
            val hour = (first + i / 2) % 24
            Tick(i.toDouble() / count, major, if (major) (if (hour == 0L) 24 else hour).toString() else null)
        }
    }

    /**
     * Kürzel einer Windung ab t: der Tag („MO 30“) bei 24 h je Umlauf, sonst die Stunden der Windung
     * („06–12“).
     */
    private fun label(t: Long, turn: Long, locale: Locale): String {
        if (turn >= 86_400) return Clock.day(t, locale)
        val from = ClockGeometry.mod(t, 86_400L) / 3_600
        return "%02d–%02d".format(from, from + turn / 3_600)
    }

    /** Die ganztägigen Einträge in der Spirale mit Bahnen (SpiralDay), nach Beginn. */
    private fun days(entries: List<Entry>, spec: SpiralSpec): List<SpiralDay> {
        val list = entries.filter { it.allDay && it.end > spec.start && it.start < spec.end }
            .sortedWith(compareBy<Entry> { it.start }.thenByDescending { it.end })
        val result = mutableListOf<SpiralDay>()
        var group = mutableListOf<Pair<Entry, Int>>()
        var groupEnd = Long.MIN_VALUE
        val laneEnd = mutableListOf<Long>()
        fun close() {
            val lanes = (group.maxOfOrNull { it.second } ?: -1) + 1
            group.forEach { (e, lane) ->
                result += SpiralDay(e, spec.turnOf(max(e.start, spec.start)), spec.turnOf(min(e.end, spec.end)), lane, lanes)
            }
            group = mutableListOf()
            laneEnd.clear()
        }
        for (e in list) {
            if (e.start >= groupEnd) close()
            var lane = laneEnd.indexOfFirst { it <= e.start }
            if (lane < 0) { laneEnd += e.end; lane = laneEnd.size - 1 } else laneEnd[lane] = e.end
            group += e to lane
            groupEnd = max(groupEnd, e.end)
        }
        close()
        return result
    }

    /**
     * Text im Kasten der Mitte: die Uhrzeit; um shift Tage verschoben stattdessen der Tag, um den die
     * Spirale steht („SUN 29“, heute + shift): in der Stufe DAY seit Variante B, in fünf und drei Tagen
     * ebenso (User 05.12.2026).
     */
    fun centreText(now: Long, shift: Int, locale: Locale): String =
        if (shift != 0) Clock.day(now - ClockGeometry.mod(now, 86_400L) + shift * 86_400L, locale)
        else Clock.hhmm(now)

    /**
     * Liegt die Stelle (x, y) der Zeichnung (Einheiten, Mitte = 0) in der Mitte, innerhalb der
     * innersten Windung (dort steht der Kasten der Uhrzeit)?
     */
    fun inCentre(layout: SpiralLayout, x: Double, y: Double): Boolean = hypot(x, y) < layout.spec.inner

    /**
     * Welcher Eintrag liegt an der Stelle (x, y) der Zeichnung (Einheiten, Mitte = 0, y nach unten)?
     * Wie Clock.hit: Punkte vor Bögen, sonst der nächste, bei Gleichstand der oben gezeichnete.
     * Ein Bogen trifft, wenn die Stelle auf einer seiner Windungen liegt (± halbe Breite + Spielraum)
     * und zwischen Anfang und Ende. Der Spielraum slack (Finger) reicht höchstens bis zur halben
     * Strecke zur Nachbarwindung: ein Tipp gehört zur nächsten Windung.
     */
    fun hit(layout: SpiralLayout, x: Double, y: Double, slack: Double): Entry? {
        val spec = layout.spec
        val reach = min(slack, spec.pitch / 2)
        var best: Pair<Entry, Double>? = null
        for (item in layout.items) {
            if (!item.dot) continue
            val (px, py) = spec.point(item.u0)
            val d = hypot(x - px, y - py)
            if (d <= layout.dot + reach && (best == null || d <= best.second)) best = item.entry to d
        }
        best?.let { return it.first }
        val r = hypot(x, y)
        val f = ClockGeometry.mod(atan2(y, x) + PI / 2, ClockGeometry.TAU) / ClockGeometry.TAU
        for (item in layout.items) {
            if (!item.span) continue
            for (piece in item.pieces) {
                var k = floor(piece.u0)
                while (k <= piece.u1) {
                    val u = k + f
                    if (u >= piece.u0 && u <= piece.u1) {
                        val d = abs(r - spec.radius(u))
                        if (d <= layout.width / 2 + reach && (best == null || d <= best.second)) best = item.entry to d
                    }
                    k += 1.0
                }
            }
        }
        return best?.first
    }
}
