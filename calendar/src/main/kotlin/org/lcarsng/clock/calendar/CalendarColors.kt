package org.lcarsng.clock.calendar

/**
 * Farben der Kalender nach ihrem Farbnamen auf der Site (lcars_calendar.settings,
 * calendars.*.color), als ARGB. Werte aus dem Grundschema des Themes
 * (css/lcars/tokens.css) wie lcars_calendar/css/clock.css; silver ist --lcars-text zu
 * 78 % über --lcars-space gemischt. Die Marke eines Eintrags ist der Farbname.
 */
object CalendarColors {
    val marks: Map<String, Long> = mapOf(
        "accent" to 0xFFA6843F,
        "frame" to 0xFFA7D4FF,
        "sidebar" to 0xFF3469AA,
        "button" to 0xFF5280B7,
        "link" to 0xFF4BB0FF,
        "status" to 0xFF99D98C,
        "warning" to 0xFFFFB366,
        "alert" to 0xFFFF3B4F,
        "gray" to 0xFF636872,
        "silver" to 0xFFC6CCD1,
    )
}
