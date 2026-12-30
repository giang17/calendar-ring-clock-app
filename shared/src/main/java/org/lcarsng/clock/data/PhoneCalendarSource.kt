package org.lcarsng.clock.data

import android.Manifest
import android.accounts.Account
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.database.Cursor
import android.os.Bundle
import android.provider.CalendarContract
import kotlinx.coroutines.delay
import org.lcarsng.clock.calendar.source.CalendarChoice
import org.lcarsng.clock.calendar.source.CalendarPayload
import org.lcarsng.clock.calendar.source.DeviceCalendar
import org.lcarsng.clock.calendar.source.PhoneCalendars
import org.lcarsng.clock.calendar.source.RawEvent
import java.time.ZoneId

/**
 * Was der User in der Handy-App eingestellt hat: die Kalender (PhoneCalendars.encode), dauerhaft
 * in SharedPreferences „calendars“.
 */
class CalendarSettings internal constructor(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.applicationContext.getSharedPreferences("calendars", Context.MODE_PRIVATE))

    init {
        // Bis Phase 4 (Plan …-handykalender.md) stand hier die Quelle (Handy oder Site).
        if (prefs.contains(OLD_SOURCE)) prefs.edit().remove(OLD_SOURCE).apply()
    }

    /** Gespeicherte Einstellungen je Kalender (Kennung des Systems). */
    fun stored(): Map<Long, CalendarChoice> = PhoneCalendars.decode(prefs.getString(CHOICES, null))

    /**
     * Speichern; eine leere Liste nie: Jeder Kalender des Geräts hat einen Eintrag, leer heißt also,
     * dass gerade keiner zu sehen ist (Provider, Recht oder Konto fehlt) — nicht, dass der User seine
     * Einstellungen verwirft (30.12.2026: ein ausgefallener Provider löschte Farben und Dienst).
     */
    fun save(choices: List<CalendarChoice>) {
        if (choices.isEmpty()) return
        val json = PhoneCalendars.encode(choices)
        if (json != prefs.getString(CHOICES, null)) prefs.edit().putString(CHOICES, json).apply()
    }

    /** Einstellungen für die Kalender des Geräts, neue mit Vorbelegung (PhoneCalendars.merge), gleich gespeichert. */
    fun choices(devices: List<DeviceCalendar>): List<CalendarChoice> =
        PhoneCalendars.merge(devices, stored()).also(::save)

    private companion object {
        const val OLD_SOURCE = "source"
        const val CHOICES = "choices"
    }
}

/**
 * Termine aus dem Kalender des Handys (CalendarContract; Google Calendar und alles, was Android
 * abgleicht), aufbereitet wie die Site (CalendarPayload) — Plan …-handykalender.md, Phase 2. Das
 * Ergebnis ist ein Stand im Format von /calendar/device/data; ClockRepository speichert ihn und gibt
 * ihn an die Uhr. Zeitzone ist die des Geräts. Blockiert — nur außerhalb des Hauptthreads.
 */
object PhoneCalendarSource {

    fun permitted(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /**
     * query() mit Zeilen, auch keinen; ein Fehler, wenn der Provider nicht antwortet (null). Der
     * Aufrufer behält dann den alten Stand, statt „keine Termine“ zu speichern und an die Uhr zu geben.
     */
    internal fun answered(cursor: Cursor?): Cursor = cursor ?: error("Kalender-Provider antwortet nicht")

    /**
     * Alle Kalender des Systems nach Konto und Name, mit VISIBLE und SYNC_EVENTS: ausgeblendete
     * sind wählbar (Vorgabe aus), nicht abgeglichene zeigt die App nur mit Hinweis. Scheitert, wenn
     * der Provider nicht antwortet (answered()).
     */
    fun calendars(context: Context): List<DeviceCalendar> {
        if (!permitted(context)) return emptyList()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.CALENDAR_TIME_ZONE,
            CalendarContract.Calendars.VISIBLE,
            CalendarContract.Calendars.SYNC_EVENTS,
        )
        val list = mutableListOf<DeviceCalendar>()
        answered(
            context.contentResolver.query(
                CalendarContract.Calendars.CONTENT_URI, projection,
                null, null,
                "${CalendarContract.Calendars.ACCOUNT_NAME}, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME}",
            ),
        ).use { c ->
            while (c.moveToNext()) {
                list += DeviceCalendar(
                    id = c.getLong(0),
                    name = c.getString(1).orEmpty(),
                    account = c.getString(2).orEmpty(),
                    accountType = c.getString(3).orEmpty(),
                    color = c.getInt(4),
                    timeZone = c.getString(5).orEmpty(),
                    visible = c.getInt(6) == 1,
                    synced = c.getInt(7) == 1,
                )
            }
        }
        return list
    }

    /**
     * Die Termine der eingeschalteten Kalender im Fenster der Uhr (gestern bis 7 Tage voraus) als
     * Antwort wie /calendar/device/data; null, wenn kein Kalender eingeschaltet ist. Scheitert, wenn
     * der Provider nicht antwortet (answered()).
     */
    fun read(context: Context, devices: List<DeviceCalendar>, choices: List<CalendarChoice>, now: Long, zone: ZoneId = ZoneId.systemDefault()): String? {
        val calendars = PhoneCalendars.sourceCalendars(devices, choices)
        if (calendars.isEmpty()) return null
        val usable = devices.filter { it.synced }.map { it.id }.toSet()
        val keyOf = choices.filter { it.on && it.id in usable }.associate { it.id to PhoneCalendars.key(it) }
        val byKey = calendars.associateBy { it.key }
        val window = CalendarPayload.deviceWindow(now, zone)
        // Ganztägige stehen auf 0 Uhr UTC: einen Tag Rand auf beiden Seiten, build() schneidet genau.
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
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
            CalendarContract.Instances.EVENT_TIMEZONE,
        )
        val ids = keyOf.keys.joinToString(",")
        // Abgesagte nicht, wie die Google Calendar API für die Site (showDeleted = false).
        val selection = "${CalendarContract.Instances.CALENDAR_ID} IN ($ids) AND " +
            "(${CalendarContract.Instances.STATUS} IS NULL OR ${CalendarContract.Instances.STATUS} != ${CalendarContract.Events.STATUS_CANCELED})"
        val events = mutableListOf<RawEvent>()
        answered(context.contentResolver.query(uri, projection, selection, null, null)).use { c ->
            while (c.moveToNext()) {
                val key = keyOf[c.getLong(1)] ?: continue
                val allDay = c.getInt(4) == 1
                var start = c.getLong(2) / 1000
                var end = c.getLong(3) / 1000
                if (allDay) {
                    start = CalendarPayload.allDayStart(start, zone)
                    end = CalendarPayload.allDayStart(end, zone)
                }
                val raw = RawEvent(
                    id = c.getLong(0),
                    calendar = key,
                    start = start,
                    end = maxOf(end, start),
                    allDay = allDay,
                    title = c.getString(5).orEmpty(),
                    location = c.getString(6).orEmpty(),
                    description = c.getString(7).orEmpty(),
                    timeZone = c.getString(8).orEmpty(),
                )
                events += CalendarPayload.prepare(raw, byKey.getValue(key), zone)
            }
        }
        return CalendarPayload.build(calendars, events, zone, now, window).toString()
    }

    fun canWrite(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /**
     * Den Abgleich eines Kalenders einschalten (SYNC_EVENTS = 1) und gleich anstoßen — die einzige
     * Stelle, an der die App etwas am Kalender ändert (Recht WRITE_CALENDAR; Plan Abschnitt 8,
     * Frage 5: Google Kalender bietet für abonnierte Kalender keinen Weg dazu). VISIBLE bleibt, wie
     * es ist: was andere Apps anzeigen, ändert sich nicht. Wahr, wenn der Kalender umgestellt ist.
     */
    fun enableSync(context: Context, calendar: DeviceCalendar): Boolean {
        if (!canWrite(context)) return false
        val values = ContentValues().apply { put(CalendarContract.Calendars.SYNC_EVENTS, 1) }
        val uri = ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI, calendar.id)
        val changed = runCatching { context.contentResolver.update(uri, values, null, null) }.getOrDefault(0) > 0
        if (changed && calendar.account.isNotEmpty() && calendar.accountType.isNotEmpty() && calendar.accountType != CalendarContract.ACCOUNT_TYPE_LOCAL) {
            runCatching { ContentResolver.requestSync(Account(calendar.account, calendar.accountType), CalendarContract.AUTHORITY, manualSync()) }
        }
        return changed
    }

    private fun manualSync() = Bundle().apply {
        putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true)
        putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true)
    }

    /**
     * Abgleich auf Wunsch (langes Drücken, ↺; Plan Abschnitt 8 Frage 2): Android gleicht die Konten
     * der eingeschalteten Kalender jetzt ab; wartet, bis der Abgleich durch ist (höchstens timeout).
     */
    suspend fun sync(context: Context, devices: List<DeviceCalendar>, choices: List<CalendarChoice>, timeoutMs: Long = 30_000) {
        val on = choices.filter { it.on }.map { it.id }.toSet()
        // Lokale Kalender (ohne Konto beim Anbieter) gleicht niemand ab.
        val accounts = devices
            .filter { it.id in on && it.account.isNotEmpty() && it.accountType.isNotEmpty() && it.accountType != CalendarContract.ACCOUNT_TYPE_LOCAL }
            .map { Account(it.account, it.accountType) }.distinct()
        if (accounts.isEmpty()) return
        val extras = manualSync()
        accounts.forEach { runCatching { ContentResolver.requestSync(it, CalendarContract.AUTHORITY, extras) } }
        val started = System.currentTimeMillis()
        delay(1_500)
        while (System.currentTimeMillis() - started < timeoutMs) {
            val busy = runCatching {
                accounts.any { ContentResolver.isSyncActive(it, CalendarContract.AUTHORITY) || ContentResolver.isSyncPending(it, CalendarContract.AUTHORITY) }
            }.getOrDefault(false)
            if (!busy) return
            delay(1_000)
        }
    }
}
