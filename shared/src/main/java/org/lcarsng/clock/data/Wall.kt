package org.lcarsng.clock.data

import java.util.TimeZone

/**
 * Wanduhrzeit (Unix-Sekunden plus Abstand der Zeitzone, wie die Site sie liefert) ↔ echte
 * Zeit. Die Uhr nimmt die Zeitzone des Geräts; sie ist die der Site (Europe/Berlin).
 */
object Wall {
    /** Wanduhrzeit jetzt. */
    fun now(): Long {
        val ms = System.currentTimeMillis()
        return (ms + TimeZone.getDefault().getOffset(ms)) / 1000
    }

    /** Echte Zeit in Millisekunden zu einer Wanduhrzeit (an der Umstellung auf die Stunde genau). */
    fun toMillis(wall: Long): Long {
        val zone = TimeZone.getDefault()
        val guess = wall * 1000 - zone.rawOffset
        return wall * 1000 - zone.getOffset(guess)
    }
}
