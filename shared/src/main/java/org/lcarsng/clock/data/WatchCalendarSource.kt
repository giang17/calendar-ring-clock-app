package org.lcarsng.clock.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import org.lcarsng.clock.calendar.source.CalendarPayload
import org.lcarsng.clock.calendar.source.DeviceCalendar
import org.lcarsng.clock.calendar.source.PhoneCalendars
import org.lcarsng.clock.calendar.source.RawEvent
import java.time.ZoneId

/**
 * Rückfall der Uhr ohne Handy-App (Plan docs/plaene/2026-11-29_plan-uhr-datenquelle-handykalender.md,
 * Frage 4): der Auszug des Handy-Kalenders, den Wear OS selbst auf die Uhr legt
 * (WearableCalendarContract; gemessen 29.11.2026 auf der Pixel Watch 5: rund 24 Stunden voraus, mit
 * Beginn, Ende, Titel, Beschreibung, Kalender und Kalenderfarbe, ohne Namen des Kalenders). Ohne
 * Einstellungen: Farben vorbelegt wie am Handy (PhoneCalendars.merge), kein Dienst, keine
 * Sonderregeln; Fahrten erkennt CalendarPayload an der Beschreibung wie sonst. Ergebnis im Format
 * von /calendar/device/data. Blockiert — nur außerhalb des Hauptthreads.
 */
object WatchCalendarSource {
    /** WearableCalendarContract.Instances (androidx.wear), hier ohne die Bibliothek. */
    private val INSTANCES: Uri = Uri.parse("content://com.google.android.wearable.provider.calendar/instances/when")

    fun permitted(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun read(context: Context, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val window = CalendarPayload.deviceWindow(now, zone)
        // Ganztägige stehen auf 0 Uhr UTC: einen Tag Rand auf beiden Seiten, build() schneidet genau.
        val uri = INSTANCES.buildUpon().also {
            ContentUris.appendId(it, (window.first - 86_400) * 1000)
            ContentUris.appendId(it, (window.second + 86_400) * 1000)
        }.build()
        val projection = arrayOf(
            CalendarContract.Instances._ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.CALENDAR_COLOR,
        )
        data class Row(val id: Long, val calendar: Long, val begin: Long, val end: Long, val allDay: Boolean, val title: String, val location: String, val description: String)
        val rows = mutableListOf<Row>()
        val colors = linkedMapOf<Long, Int>()
        PhoneCalendarSource.answered(context.contentResolver.query(uri, projection, null, null, null)).use { c ->
            while (c.moveToNext()) {
                val calendar = c.getLong(1)
                colors.putIfAbsent(calendar, c.getInt(8))
                rows += Row(c.getLong(0), calendar, c.getLong(2) / 1000, c.getLong(3) / 1000, c.getInt(4) == 1, c.getString(5).orEmpty(), c.getString(6).orEmpty(), c.getString(7).orEmpty())
            }
        }
        val devices = colors.map { (id, color) -> DeviceCalendar(id = id, name = "", account = "", accountType = "", color = color) }
        val choices = PhoneCalendars.merge(devices, emptyMap())
        val calendars = PhoneCalendars.sourceCalendars(devices, choices)
        val keyOf = choices.associate { it.id to PhoneCalendars.key(it) }
        val events = rows.map { r ->
            var start = r.begin
            var end = r.end
            if (r.allDay) {
                start = CalendarPayload.allDayStart(start, zone)
                end = CalendarPayload.allDayStart(end, zone)
            }
            RawEvent(r.id, keyOf.getValue(r.calendar), start, maxOf(end, start), r.allDay, r.title, r.location, r.description)
        }
        return CalendarPayload.build(calendars, events, zone, now, window).toString()
    }
}
