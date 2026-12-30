package org.lcarsng.clock.face

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Geometrie der Uhr ohne Zeichnen: Maße in Einheiten der Zeichnung (die Mitte
 * bei 0, 0; die Zeichnung ist 2 × HALF breit), Anteile des Zifferblatts f von
 * 0 (oben) im Uhrzeigersinn. Dieselben Konstanten und Regeln wie
 * lcars_site/js/clock.js; ändert sich dort etwas, hier nachziehen.
 */
object ClockGeometry {
    /** Außenkreis, erste Bahn. */
    const val R = 190.0

    /** Halbe Breite der Zeichnung (Platz für Striche und Ziffern außen). */
    const val HALF = 235.0

    /** Radius eines Punktes. */
    const val DOT = 7.0

    /** Höchstens so viele Bahnen; darüber teilen sich die Bögen die innerste. */
    const val LANES = 6

    /** Abstand der Bahnen. */
    const val STEP = 14.0

    /** Breite der Bögen. */
    const val WIDTH = 6.0

    /** Abstand der innersten Bahn zum Text der Mitte. */
    const val CLEAR = 8.0

    /** Abstand der drei Punkte „…“ über Mitternacht. */
    const val MORE = 10.0

    /** Ring an einer Haltestelle (Etappen). */
    const val STOP = 3.2

    /** Vorlauf für den nächsten Schritt in Sekunden. */
    const val STEP_LEAD = 3_600L

    const val TAU = 2 * PI

    /** Ort zu einem Anteil des Zifferblatts und einem Radius. */
    fun polar(f: Double, r: Double): Pair<Double, Double> {
        val angle = f * TAU - PI / 2
        return r * cos(angle) to r * sin(angle)
    }

    fun mod(a: Long, b: Long): Long = ((a % b) + b) % b

    fun mod(a: Double, b: Double): Double = ((a % b) + b) % b

    /** Anfang des laufenden Fensters: der Umlauf um jetzt, rollend die volle Minute minus rolling. */
    fun currentFirst(now: Long, view: ClockView): Long =
        if (view.rolling > 0) floor(now / 60.0).toLong() * 60 - view.rolling else now - mod(now, view.length)

    /** Ist ein gewähltes Fenster das laufende? Rollend genügt eine halbe Länge Abstand. */
    fun isCurrent(first: Long?, now: Long, view: ClockView): Boolean {
        if (first == null) return true
        val limit = if (view.rolling > 0) view.length / 2 else 1L
        return abs(first - currentFirst(now, view)) < limit
    }

    /**
     * Ein anderes Fenster n Längen vor (n > 0) oder zurück (n < 0) bzw. heute (0 → null),
     * wie Plus, Minus und Reset im Web.
     */
    fun stepWindow(first: Long?, n: Int, now: Long, view: ClockView): Long? {
        if (n == 0) return null
        val next = (first ?: currentFirst(now, view)) + n * view.length
        return if (isCurrent(next, now, view)) null else next
    }

    /**
     * Bahnen vergeben: Jeder Bogen (nach Beginn sortiert, bei gleichem Beginn der längere
     * zuerst) nimmt die äußerste, die zu seinem Beginn frei ist; ab LANES die innerste.
     * Gibt die Bahn je Bogen und die Zahl der Bahnen.
     */
    fun assignLanes(spans: List<Pair<Long, Long>>): Pair<IntArray, Int> {
        val lanes = mutableListOf<Long>()
        val out = IntArray(spans.size)
        spans.forEachIndexed { i, (from, to) ->
            var lane = lanes.indexOfFirst { it <= from }
            if (lane < 0) {
                lane = min(lanes.size, LANES - 1)
            }
            if (lane == lanes.size) lanes.add(to) else lanes[lane] = max(lanes[lane], to)
            out[i] = lane
        }
        return out to lanes.size
    }

    /**
     * Radien der Bahnen vom Außenkreis nach innen im Abstand STEP. Reicht die innerste
     * unter inner (Text der Mitte), rücken alle zwischen R und inner zusammen; scale < 1
     * macht dann auch die Bögen schmaler.
     */
    fun rings(lanes: Int, inner: Double): Pair<List<Double>, Double> {
        val radii = (0 until lanes).map { R - it * STEP }
        val lowest = radii.minOrNull() ?: R
        if (lowest >= inner || inner >= R) return radii to 1.0
        val scale = (R - inner) / (R - lowest)
        return radii.map { R - (R - it) * scale } to scale
    }
}

/** Strich und Ziffer des Zifferblatts. */
data class Tick(val f: Double, val major: Boolean, val numeral: String?)

/** Ein Stück eines Bogens, von f0 bis f1; dotted = Fußweg. */
data class Piece(val f0: Double, val f1: Double, val dotted: Boolean)

/**
 * Ein Eintrag im Fenster. from und to sind die Zeiten im Fenster, f0 und f1 Anteile
 * (ein rollendes Fenster reicht über 1 hinaus). head und tail: drei Punkte am Anfang
 * (kam von vorher) bzw. am Ende (geht weiter), je von moreF0 bis moreF1.
 */
data class Item(
    val entry: Entry,
    val from: Long,
    val to: Long,
    val f0: Double,
    val f1: Double,
    val dot: Boolean,
    val span: Boolean,
    val lane: Int = 0,
    val r: Double = ClockGeometry.R,
    val pieces: List<Piece> = emptyList(),
    val head: Piece? = null,
    val tail: Piece? = null,
    val stops: List<Double> = emptyList(),
)

/**
 * Die Texte der Mitte; ihr Platz bestimmt, wie weit die Bahnen nach innen dürfen. allDay: die
 * ganztägigen Einträge, die jetzt gelten (nur am laufenden Tag); gezeigt, solange kein Schritt
 * einer Fahrt dort steht.
 */
data class Centre(
    val day: String,
    val time: String,
    val step: Step?,
    val stepMark: String,
    val today: Boolean,
    val allDay: List<Entry> = emptyList(),
)

/** Alles, was ClockFace zeichnet. */
data class ClockLayout(
    val view: ClockView,
    val first: Long,
    val end: Long,
    val today: Boolean,
    val ticks: List<Tick>,
    val items: List<Item>,
    val widthScale: Double,
    /** Anteil des Zeigers oder null an einem anderen Fenster. */
    val hand: Double?,
    /** Gedimmter Sektor (Vergangenes) von past.first bis past.second, sonst null. */
    val past: Pair<Double, Double>?,
    /** Naht eines rollenden Fensters oder null. */
    val seam: Double?,
)

object Clock {

    /** Anfang der Minute, in der t liegt. */
    fun minute(t: Long): Long = t - ClockGeometry.mod(t, 60)

    /**
     * Der Schritt, der zu now gilt: Jeder gilt, bis seine Minute vorbei ist („BUS 607 · 13:26“ bis
     * 13:26:59), danach der nächste; null nach dem letzten. Diese Regel haben Mitte, Zifferblatt
     * (StepTimeline), „Coming up“ und Live Update gemeinsam. Die Web-Uhr (clock.js) vergleicht
     * sekundengenau, zeichnet eine offene Seite aber nur zur vollen Minute neu.
     */
    fun stepAt(steps: List<Step>, now: Long): Step? = steps.sortedBy { it.at }.firstOrNull { it.at >= minute(now) }

    /**
     * Der Eintrag mit Schritten, dessen Schritt zu now gilt: der früheste, der läuft oder in lead
     * Sekunden beginnt, sonst der eben beendete, bis die Minute seines Endes vorbei ist (der letzte
     * Schritt, die Ankunft) und mindestens tail Sekunden lang.
     */
    fun stepping(entries: List<Entry>, now: Long, lead: Long = ClockGeometry.STEP_LEAD, tail: Long = 0): Entry? {
        val begun = entries.filter { it.steps.isNotEmpty() && !it.allDay && now >= it.start - lead }.sortedBy { it.start }
        return begun.firstOrNull { now < it.end } ?: begun.firstOrNull { minute(now) <= it.end || now < it.end + tail }
    }

    /**
     * Die Texte der Mitte: Wochentag und Tag („DO 26“), die Uhrzeit („19:40“); an einem
     * anderen Fenster statt der Uhrzeit Monat und Jahr bzw. die Stunden des Fensters;
     * dazu am laufenden Tag der Schritt, der gerade gilt (stepping, stepAt), und die ganztägigen
     * Einträge, die jetzt gelten (nach Beginn, dann Titel).
     */
    fun centre(
        entries: List<Entry>,
        now: Long,
        view: ClockView,
        first: Long?,
        locale: Locale,
        lead: Long = ClockGeometry.STEP_LEAD,
    ): Centre {
        val start = first ?: ClockGeometry.currentFirst(now, view)
        val end = start + view.length
        val today = now in start until end
        val day = day(if (today) now else start, locale)
        val time = when {
            today -> hhmm(now)
            view != ClockView.DAY -> span(start, end)
            else -> monthYear(start, locale)
        }
        val stepping = if (today) stepping(entries, now, lead) else null
        val step = stepping?.let { stepAt(it.steps, now) }
        val allDay = if (!today) emptyList() else entries
            .filter { it.allDay && it.start <= now && now < it.end }
            .sortedWith(compareBy<Entry> { it.start }.thenBy { it.title })
        return Centre(day, time, step, if (step != null) stepping.mark else "", today, allDay)
    }

    /**
     * Die Zeichnung für jetzt. first: Anfang eines anderen Fensters oder null (das
     * laufende). inner: wie weit der Text der Mitte reicht (Einheiten der Zeichnung,
     * gemessen nach centre()); die Bahnen bleiben CLEAR davor.
     */
    fun layout(entries: List<Entry>, now: Long, view: ClockView, first: Long?, inner: Double): ClockLayout {
        val g = ClockGeometry
        val length = view.length
        val start = first ?: g.currentFirst(now, view)
        val end = start + length
        val base = start - g.mod(start, length)
        fun dial(t: Long) = (t - base).toDouble() / length

        val offset = if (view.rolling > 0) 0L else g.mod(start, 86_400)
        val ticks = (0 until view.ticks).map { i ->
            val major = i % (view.ticks / 4) == 0
            val numeral = if (!major) null else if (i == 0) ((offset + length) / view.unit).toString()
            else ((offset + i * length / view.ticks) / view.unit).toString()
            Tick(i.toDouble() / view.ticks, major, numeral)
        }

        data class Raw(val entry: Entry, val from: Long, val to: Long, val dot: Boolean, val span: Boolean, val more: Boolean, val before: Boolean)
        val timed = mutableListOf<Raw>()
        val days = mutableListOf<Raw>()
        for (entry in entries) {
            val s = entry.start
            val stop = max(entry.end, s)
            val from = max(s, start)
            val to = min(stop, end)
            if (entry.allDay) {
                if (stop > start && s < end) days += Raw(entry, from, to, false, true, stop > end, s < start)
                continue
            }
            val point = stop == s
            if (if (point) s in start until end else stop > start && s < end) {
                timed += Raw(entry, from, to, s >= start, to > from, stop > end, s < start)
            }
        }
        val byTime = compareBy<Raw> { it.from }.thenByDescending { it.to }
        val items = timed.sortedWith(byTime) + days.sortedWith(byTime)

        // Alle Bögen, ganztägige und mit Uhrzeit, auf gemeinsamen Bahnen (nach Stelle in
        // items, nicht nach Gleichheit: zwei gleiche Termine sind zwei Bögen).
        val arcs = items.indices.filter { items[it].span }.sortedWith(compareBy<Int> { items[it].from }.thenByDescending { items[it].to })
        val (laneOf, laneCount) = g.assignLanes(arcs.map { items[it].from to items[it].to })
        val lane = IntArray(items.size)
        arcs.forEachIndexed { i, index -> lane[index] = laneOf[i] }
        val (radii, scale) = g.rings(laneCount, inner + g.CLEAR)

        val laid = items.mapIndexed { index, raw ->
            val f0 = dial(raw.from)
            val f1 = dial(raw.to)
            if (!raw.span) {
                return@mapIndexed Item(raw.entry, raw.from, raw.to, f0, f1, raw.dot, false)
            }
            val l = lane[index]
            val r = radii[l]
            val gap = g.MORE / (g.TAU * r)
            val ends = (if (raw.more) 1 else 0) + (if (raw.before) 1 else 0)
            val room = f1 - f0 > (2 + 3 * ends) * gap
            val tail = raw.more && room
            val head = raw.before && room
            val segments = if (raw.entry.allDay) emptyList() else
                raw.entry.segments.filter { it.end > it.start && it.end > start && it.start < end }
            if (segments.isNotEmpty()) {
                // Etappen: je Etappe ein Stück desselben Bogens; volle mit Ringen an Anfang
                // und Ende (Haltestellen), am Beginn des Eintrags sitzt schon sein Punkt.
                // Ohne „…“: die Etappen enden am Rand des Fensters.
                val stops = linkedSetOf<Long>()
                val pieces = segments.map { s ->
                    if (!s.dotted) {
                        listOf(s.start, s.end).filter { it in start..end && it != raw.entry.start }.forEach { stops += it }
                    }
                    Piece(dial(max(s.start, start)), dial(min(s.end, end)), s.dotted)
                }
                Item(raw.entry, raw.from, raw.to, f0, f1, raw.dot, true, l, r, pieces, stops = stops.map { dial(it) })
            } else {
                Item(
                    raw.entry, raw.from, raw.to, f0, f1, raw.dot, true, l, r,
                    pieces = listOf(Piece(if (head) f0 + 3 * gap else f0, if (tail) f1 - 3 * gap else f1, false)),
                    head = if (head) Piece(f0 - gap / 50, f0 + 2 * gap, true) else null,
                    tail = if (tail) Piece(f1 - 2 * gap, f1 + gap / 50, true) else null,
                )
            }
        }

        val today = now in start until end
        val fPast = min(dial(end), max(dial(start), dial(now)))
        return ClockLayout(
            view = view,
            first = start,
            end = end,
            today = today,
            ticks = ticks,
            items = laid,
            widthScale = min(1.0, scale * 1.2),
            hand = if (today) g.mod(now, length).toDouble() / length else null,
            past = if (fPast > dial(start)) dial(start) to fPast else null,
            seam = if (g.mod(start, length) != 0L) dial(start) else null,
        )
    }

    private fun utc(seconds: Long) = Instant.ofEpochSecond(seconds).atZone(ZoneOffset.UTC)

    /**
     * Welcher Eintrag liegt an der Stelle (x, y) der Zeichnung (Einheiten, Mitte = 0, y nach
     * unten)? Wie im Web: Punkte vor Bögen, sonst der nächste; slack = Spielraum (Finger).
     * Ein Bogen trifft, wenn die Stelle auf seiner Bahn liegt (± halbe Breite + slack) und
     * zwischen Anfang und Ende; ein rollendes Fenster reicht über 1 hinaus.
     */
    fun hit(layout: ClockLayout, x: Double, y: Double, slack: Double): Entry? {
        val g = ClockGeometry
        val r = kotlin.math.hypot(x, y)
        val f = g.mod(kotlin.math.atan2(y, x) + PI / 2, g.TAU) / g.TAU
        val width = g.WIDTH * layout.widthScale
        var best: Pair<Entry, Double>? = null
        for (item in layout.items) {
            if (!item.dot) continue
            val (px, py) = g.polar(item.f0, if (item.span) item.r else g.R)
            val d = kotlin.math.hypot(x - px, y - py)
            if (d <= g.DOT + slack && (best == null || d < best.second)) best = item.entry to d
        }
        best?.let { return it.first }
        for (item in layout.items) {
            if (!item.span) continue
            val d = abs(r - item.r)
            val inside = listOf(f, f + 1).any { it >= item.f0 && it <= item.f1 }
            if (inside && d <= width / 2 + slack && (best == null || d < best.second)) best = item.entry to d
        }
        return best?.first
    }

    /** Uhrzeit „HH:MM“ einer Wanduhrzeit. */
    fun hhmm(seconds: Long): String {
        val t = utc(seconds)
        return "%02d:%02d".format(t.hour, t.minute)
    }

    /**
     * Wochentag einer Wanduhrzeit, kurz, groß und ohne Punkt („THU“, „DO“, „T5“). Vietnamesisch
     * T2 … T7 und CN wie in Kalendern üblich (#98, 29.11.2026); das Kürzel aus Java („Th 5“) hat
     * eine Zahl mit Leerzeichen und läse sich neben dem Tag des Monats wie zwei Zahlen.
     */
    fun weekday(seconds: Long, locale: Locale): String {
        val d = utc(seconds).dayOfWeek
        if (locale.language == "vi") return if (d.value == 7) "CN" else "T${d.value + 1}"
        return d.getDisplayName(TextStyle.SHORT, locale).trimEnd('.').uppercase(locale)
    }

    /**
     * Wochentag und Tag des Monats einer Wanduhrzeit („THU 26“, „DO 26“, „T5 26“) wie die Mitte;
     * Chinesisch und Japanisch wie dort üblich, Tag zuerst („26日 周四“, „26日(木)“, Wahl des Users
     * 29.11.2026).
     */
    fun day(seconds: Long, locale: Locale): String {
        val d = utc(seconds).dayOfMonth
        return when (locale.language) {
            "zh" -> "${d}日 ${weekday(seconds, locale)}"
            "ja" -> "${d}日(${weekday(seconds, locale)})"
            else -> "${weekday(seconds, locale)} $d"
        }
    }

    /**
     * Monat (kurz) und Jahr einer Wanduhrzeit, groß und ohne Punkt („NOV 2026“) wie die Mitte;
     * Vietnamesisch „11/2026“ (das Kürzel aus Java, „THÁNG 11 2026“, ist zu lang, #98).
     */
    fun monthYear(seconds: Long, locale: Locale): String {
        val t = utc(seconds)
        if (locale.language == "vi") return "${t.monthValue}/${t.year}"
        if (locale.language == "zh" || locale.language == "ja") return "${t.year}年${t.monthValue}月"
        return DateTimeFormatter.ofPattern("LLL yyyy", locale).format(t).replace(".", "").uppercase(locale)
    }

    /**
     * Wann ein Termin beginnt, für Listen und Komplikationen: heute nur die Uhrzeit („13:00“),
     * an anderen Tagen mit Datum („SAT 28 NOV 2026 13:00“; Wunsch des Users 28.11.2026: in der
     * Liste des Widgets fehlte das Datum, erst mit Tag, dann mit Monat und Jahr). Vietnamesisch
     * mit Schrägstrichen wie im Land üblich („T7 28/11/2026 13:00“, #98), Chinesisch und Japanisch
     * „2026年11月28日 周六 13:00“ bzw. „2026年11月28日(土) 13:00“.
     */
    fun startText(start: Long, now: Long, locale: Locale): String = when {
        start / 86_400 == now / 86_400 -> hhmm(start)
        locale.language == "vi" -> "${day(start, locale)}/${monthYear(start, locale)} ${hhmm(start)}"
        locale.language == "zh" || locale.language == "ja" -> "${monthYear(start, locale)}${day(start, locale)} ${hhmm(start)}"
        else -> "${day(start, locale)} ${monthYear(start, locale)} ${hhmm(start)}"
    }

    /** Stunden eines Fensters, das Ende eines Tags als 24:00 (ISO 8601). */
    fun span(from: Long, to: Long): String =
        "${hhmm(from)}–${if (ClockGeometry.mod(to, 86_400) == 0L) "24:00" else hhmm(to)}"
}
