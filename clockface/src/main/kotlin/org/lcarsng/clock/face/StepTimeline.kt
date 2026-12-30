package org.lcarsng.clock.face

/**
 * Zeitleiste für den Kasten unter der Uhrzeit des Zifferblatts (NextStep in app): Das Zifferblatt
 * wechselt selbst von Abschnitt zu Abschnitt, ohne neu nachzufragen. Hier nur die Rechnung, ohne
 * Android; alle Zeiten als Wanduhrzeit (Model.kt).
 */
object StepTimeline {
    /** So weit voraus rechnet die Zeitleiste (danach fragt das System ohnehin neu). */
    const val HORIZON = 24 * 3_600L

    /** Von from bis until (ausschließlich) gilt step; null: der Kasten fehlt. */
    data class Span(val from: Long, val until: Long, val step: Step?)

    /** Zeitpunkte, an denen sich der Schritt ändern kann (sortiert, ab now, vor now + HORIZON). */
    fun changes(entries: List<Entry>, now: Long): List<Long> {
        val lead = ClockGeometry.STEP_LEAD
        val out = sortedSetOf(now)
        for (e in entries) {
            if (e.allDay) {
                out += e.start
                out += e.end
                continue
            }
            if (e.steps.isEmpty()) continue
            out += e.start - lead
            out += e.end // ab hier gilt die nächste Fahrt, sonst noch die Ankunft
            // Ein Schritt gilt, bis seine Minute vorbei ist (Clock.stepAt), ebenso die Ankunft.
            (e.steps.map { it.at } + e.end).forEach { out += Clock.minute(it) + 60 }
        }
        var day = now - ClockGeometry.mod(now, 86_400) + 86_400
        while (day < now + HORIZON) { out += day; day += 86_400 }
        return out.filter { it in now until now + HORIZON }
    }

    /**
     * Die Abschnitte von now bis now + HORIZON ohne Lücke: Jeder reicht bis zum nächsten Wechsel, der
     * letzte bis zum Ende (bis 30.12.2026 nur eine Stunde; danach zeigte das Zifferblatt den
     * Vorgabewert, also wieder den ersten Schritt). content: was zu einem Zeitpunkt gilt.
     */
    fun spans(entries: List<Entry>, now: Long, content: (List<Entry>, Long) -> Step?): List<Span> {
        val points = changes(entries, now)
        return points.mapIndexed { i, from -> Span(from, points.getOrNull(i + 1) ?: (now + HORIZON), content(entries, from)) }
    }
}
