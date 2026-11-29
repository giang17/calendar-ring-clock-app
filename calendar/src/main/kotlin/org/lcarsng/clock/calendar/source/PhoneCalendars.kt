package org.lcarsng.clock.calendar.source

import org.json.JSONArray
import org.json.JSONObject
import org.lcarsng.clock.calendar.CalendarColors
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Ein Kalender des Handys, wie ihn das System meldet (CalendarContract.Calendars): Kennung, Name,
 * Konto, Farbe als ARGB (CALENDAR_COLOR) und Zeitzone (CALENDAR_TIME_ZONE, leer = unbekannt).
 * visible: in der Kalender-App angehakt (VISIBLE); synced: Android gleicht ihn ab (SYNC_EVENTS) —
 * ohne Abgleich liegen keine Termine auf dem Handy (bei Google Calendar die Vorgabe für abonnierte
 * und öffentliche Kalender), die App zeigt ihn dann nur mit Hinweis.
 */
data class DeviceCalendar(
    val id: Long,
    val name: String,
    val account: String,
    val accountType: String,
    val color: Int,
    val timeZone: String = "",
    val visible: Boolean = true,
    val synced: Boolean = true,
)

/**
 * Was der User je Kalender eingestellt hat (Handy-App, Plan …-handykalender.md Abschnitt 4 und 8):
 * an/aus, Farbname der Farbtafel (CalendarColors), Dienst (höchstens einer), Titel kürzen und
 * Uhrzeit aus dem Titel wie die Einstellungen der Site je Kalender.
 */
data class CalendarChoice(
    val id: Long,
    val on: Boolean = true,
    val color: String,
    val duty: Boolean = false,
    val titleCut: String = "",
    val timeFromTitle: Boolean = false,
)

/**
 * Einstellungen der Kalender des Handys → Kalender einer Quelle (SourceCalendar), reines Kotlin
 * (JVM-Tests). Entscheidungen des Users vom 29.11.2026: Farben aus der LCARS-Farbtafel, vorbelegt
 * mit der nächstliegenden zur Farbe des Kalenders, zwei Kalender möglichst nicht gleich (Frage 1);
 * ein Kalender als Dienst markierbar, seine Termine tragen die Rolle duty (Frage 3).
 */
object PhoneCalendars {

    /** Schlüssel des Dienstes (Complications.DUTY, Upcoming.DUTY). */
    const val DUTY = "duty"

    /** Schlüssel eines Kalenders in der Antwort: duty für den Dienst, sonst cal + Kennung. */
    fun key(choice: CalendarChoice): String = if (choice.duty) DUTY else "cal${choice.id}"

    /**
     * Einstellungen für die Kalender in devices: gespeicherte bleiben; neue, die Android abgleicht,
     * kommen mit der nächstliegenden noch freien Farbe dazu — an, wenn sie in der Kalender-App
     * sichtbar sind, sonst aus. Als vergeben gelten die Farben der eingeschalteten Kalender. Ein
     * Kalender ohne Abgleich bekommt erst Einstellungen, wenn er abgeglichen wird (gespeicherte
     * behält er). Reihenfolge wie devices; gespeicherte Einstellungen zu Kalendern, die es nicht
     * mehr gibt, fallen weg. Höchstens ein Dienst (der erste).
     */
    fun merge(
        devices: List<DeviceCalendar>,
        stored: Map<Long, CalendarChoice>,
        palette: Map<String, Long> = CalendarColors.marks,
    ): List<CalendarChoice> {
        val fresh = devices.filter { it.synced && stored[it.id]?.color !in palette }
        val taken = devices.mapNotNull { stored[it.id] }.filter { it.on && it.color in palette }.map { it.color }.toSet()
        val colors = nearestColors(fresh, taken, palette)
        var dutySeen = false
        return devices.mapNotNull { d ->
            val s = stored[d.id]
            val c = when {
                s != null && s.color in palette -> s
                !d.synced -> s
                // Gespeichert mit einer Farbe, die die Tafel nicht (mehr) hat: nur die Farbe neu.
                s != null -> s.copy(color = colors.getValue(d.id))
                else -> CalendarChoice(d.id, on = d.visible, color = colors.getValue(d.id))
            } ?: return@mapNotNull null
            val duty = c.duty && !dutySeen
            if (duty) dutySeen = true
            c.copy(duty = duty)
        }
    }

    /**
     * Je Kalender der Farbname der Tafel, der seiner Farbe am nächsten liegt (Abstand in CIELAB),
     * ohne Dopplung, solange freie Farben da sind: die Paare mit dem kleinsten Abstand zuerst, taken
     * gilt als schon vergeben. Gibt es mehr Kalender als freie Farben, bekommen die übrigen die
     * nächstliegende überhaupt.
     */
    fun nearestColors(
        calendars: List<DeviceCalendar>,
        taken: Set<String> = emptySet(),
        palette: Map<String, Long> = CalendarColors.marks,
    ): Map<Long, String> {
        val labs = palette.mapValues { lab(it.value.toInt()) }
        val pairs = calendars.flatMap { c ->
            val own = lab(c.color)
            labs.map { (name, l) -> Triple(c.id, name, distance(own, l)) }
        }.sortedWith(compareBy<Triple<Long, String, Double>> { it.third }.thenBy { it.first }.thenBy { it.second })
        val result = linkedMapOf<Long, String>()
        val used = taken.toMutableSet()
        for ((id, name, _) in pairs) {
            if (id in result || name in used) continue
            result[id] = name
            used += name
        }
        for ((id, name, _) in pairs) if (id !in result) result[id] = name
        return result
    }

    /** Den Dienst auf den Kalender id setzen (on) oder dort aufheben; höchstens einer. */
    fun setDuty(choices: List<CalendarChoice>, id: Long, on: Boolean): List<CalendarChoice> =
        choices.map { c -> if (c.id == id) c.copy(duty = on) else if (on) c.copy(duty = false) else c }

    /**
     * Die eingeschalteten Kalender, die Android abgleicht, als Kalender einer Quelle, der Dienst
     * zuerst (wie auf der Site), sonst in der Reihenfolge von choices. Zeitzone für die Uhrzeit aus dem Titel: die des Kalenders.
     */
    fun sourceCalendars(devices: List<DeviceCalendar>, choices: List<CalendarChoice>): List<SourceCalendar> {
        val byId = devices.filter { it.synced }.associateBy { it.id }
        return choices
            .filter { it.on && it.id in byId }
            .sortedBy { !it.duty }
            .map { c ->
                val d = byId.getValue(c.id)
                SourceCalendar(
                    key = key(c),
                    label = d.name,
                    color = c.color,
                    titleCut = c.titleCut,
                    timeFromTitle = c.timeFromTitle,
                    timeZone = d.timeZone,
                )
            }
    }

    /** Einstellungen als JSON (SharedPreferences der Handy-App). */
    fun encode(choices: List<CalendarChoice>): String = JSONArray(
        choices.map {
            JSONObject()
                .put("id", it.id)
                .put("on", it.on)
                .put("color", it.color)
                .put("duty", it.duty)
                .put("titleCut", it.titleCut)
                .put("timeFromTitle", it.timeFromTitle)
        },
    ).toString()

    /** Gegenstück zu encode(); Unlesbares ergibt keine Einstellungen. */
    fun decode(json: String?): Map<Long, CalendarChoice> {
        if (json.isNullOrEmpty()) return emptyMap()
        val list = runCatching { JSONArray(json) }.getOrNull() ?: return emptyMap()
        return (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            if (!o.has("id")) return@mapNotNull null
            CalendarChoice(
                id = o.getLong("id"),
                on = o.optBoolean("on", true),
                color = o.optString("color"),
                duty = o.optBoolean("duty"),
                titleCut = o.optString("titleCut"),
                timeFromTitle = o.optBoolean("timeFromTitle"),
            )
        }.associateBy { it.id }
    }

    /** sRGB (ARGB) → CIELAB mit Weißpunkt D65. */
    internal fun lab(argb: Int): DoubleArray {
        fun lin(c: Int): Double {
            val v = c / 255.0
            return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        val r = lin(argb shr 16 and 0xFF)
        val g = lin(argb shr 8 and 0xFF)
        val b = lin(argb and 0xFF)
        val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
        val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
        val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
        fun f(t: Double) = if (t > 216.0 / 24389) cbrt(t) else (24389.0 / 27 * t + 16) / 116
        val fx = f(x)
        val fy = f(y)
        val fz = f(z)
        return doubleArrayOf(116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz))
    }

    private fun distance(a: DoubleArray, b: DoubleArray): Double =
        sqrt((a[0] - b[0]).pow(2) + (a[1] - b[1]).pow(2) + (a[2] - b[2]).pow(2))
}
