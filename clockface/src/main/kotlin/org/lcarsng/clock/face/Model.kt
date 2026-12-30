package org.lcarsng.clock.face

/**
 * Eingaben des Kerns (Port von lcars_site/js/clock.js, Web-Uhr #79; Doku
 * docs/architektur/kalender-uhr.md im Drupal-Workspace).
 *
 * Alle Zeiten sind Wanduhrzeit in Sekunden: Unix-Zeit plus Abstand der
 * Zeitzone zu UTC, wie /calendar/device/data sie liefert. Der Kern rechnet
 * damit in UTC; so hat jeder Tag 24 Stunden, und die Zeitzone des Geräts
 * verschiebt keinen Tag.
 */

/** Eine Etappe eines Eintrags; dotted = Fußweg (gepunktet, schmaler). */
data class Segment(val start: Long, val end: Long, val dotted: Boolean)

/**
 * Ein Schritt für die Mitte („Bus 607 · 13:26“), fällig um at; wie lange er gilt, sagt
 * Clock.stepAt. alert: vorher erinnern (die App vibriert kurz davor, etwa vor dem Aussteigen).
 */
data class Step(val at: Long, val text: String, val sub: String = "", val alert: Boolean = false)

/**
 * Ein Eintrag: end ausschließlich, gleich start = Zeitpunkt (nur ein Punkt).
 * mark wählt die Farbe aus der Palette (ClockPalette.marks), sonst
 * ClockPalette.fallbackMark.
 */
data class Entry(
    val start: Long,
    val end: Long,
    val allDay: Boolean = false,
    val mark: String = "",
    val title: String = "",
    val segments: List<Segment> = emptyList(),
    val steps: List<Step> = emptyList(),
    /** Zeilen [Zeit, Text] der Einzelheiten (Etappen einer Fahrt), wie lines im Web. */
    val lines: List<Pair<String, String>> = emptyList(),
)

/**
 * Ansichten wie im Web: Länge des Umlaufs, Zahl der Striche, Einheit der
 * Ziffern; rolling = das Fenster beginnt so viele Sekunden vor jetzt und
 * wandert mit (1 h: 15 Minuten zurück, 45 voraus), sonst der laufende Umlauf.
 */
enum class ClockView(val hours: Int, val length: Long, val ticks: Int, val unit: Long, val rolling: Long) {
    DAY(24, 86_400, 24, 3_600, 0),
    HALF(12, 43_200, 12, 3_600, 0),
    HOUR(1, 3_600, 12, 60, 900);

    /** Die nächste Ansicht (24 → 12 → 1 → 24), wie die Taste H im Web. */
    fun next(): ClockView = entries[(ordinal + 1) % entries.size]
}
