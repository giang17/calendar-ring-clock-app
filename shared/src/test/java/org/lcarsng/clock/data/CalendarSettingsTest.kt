package org.lcarsng.clock.data

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.lcarsng.clock.calendar.source.CalendarChoice
import org.lcarsng.clock.calendar.source.DeviceCalendar

/** Die Einstellungen je Kalender überstehen es, wenn gerade kein Kalender zu sehen ist. */
class CalendarSettingsTest {

    private val prefs = MemoryPreferences()
    private val settings = CalendarSettings(prefs)

    private val work = DeviceCalendar(1, "Dienst", "a@example.org", "com.google", 0xFFFBE983.toInt())
    private val home = DeviceCalendar(2, "Privat", "a@example.org", "com.google", 0xFF9A9CFF.toInt())
    private val chosen = listOf(
        CalendarChoice(1, on = true, color = "warning", duty = true, titleCut = " Köln"),
        CalendarChoice(2, on = false, color = "link"),
    )

    @Test
    fun ohneKalenderBleibenDieEinstellungen() {
        settings.save(chosen)
        // Provider, Recht oder Konto fehlt: nichts zu wählen, aber auch nichts zu löschen.
        assertEquals(emptyList<CalendarChoice>(), settings.choices(emptyList()))
        settings.save(emptyList())
        assertEquals(chosen, settings.choices(listOf(work, home)))
    }

    @Test
    fun neueKalenderKommenDazu() {
        settings.save(chosen)
        val got = settings.choices(listOf(work, home, DeviceCalendar(3, "Urlaub", "a@example.org", "com.google", 0xFFFFAD46.toInt())))
        assertEquals(chosen, got.take(2))
        assertEquals(setOf(1L, 2L, 3L), settings.stored().keys)
    }

    @Test
    fun keineAntwortIstKeinLeererKalender() {
        assertThrows(IllegalStateException::class.java) { PhoneCalendarSource.answered(null) }
    }
}

/** SharedPreferences im Speicher, so viel davon, wie CalendarSettings braucht. */
private class MemoryPreferences : SharedPreferences, SharedPreferences.Editor {
    private val map = mutableMapOf<String, Any?>()

    override fun contains(key: String) = key in map
    override fun getString(key: String, defValue: String?) = map[key] as String? ?: defValue
    override fun edit(): SharedPreferences.Editor = this
    override fun putString(key: String, value: String?) = apply { map[key] = value }
    override fun remove(key: String) = apply { map.remove(key) }
    override fun apply() = Unit
    override fun commit() = true

    override fun getAll() = map
    override fun getStringSet(key: String, defValues: MutableSet<String>?) = throw UnsupportedOperationException()
    override fun getInt(key: String, defValue: Int) = throw UnsupportedOperationException()
    override fun getLong(key: String, defValue: Long) = throw UnsupportedOperationException()
    override fun getFloat(key: String, defValue: Float) = throw UnsupportedOperationException()
    override fun getBoolean(key: String, defValue: Boolean) = throw UnsupportedOperationException()
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) = Unit
    override fun putStringSet(key: String, values: MutableSet<String>?) = throw UnsupportedOperationException()
    override fun putInt(key: String, value: Int) = throw UnsupportedOperationException()
    override fun putLong(key: String, value: Long) = throw UnsupportedOperationException()
    override fun putFloat(key: String, value: Float) = throw UnsupportedOperationException()
    override fun putBoolean(key: String, value: Boolean) = throw UnsupportedOperationException()
    override fun clear() = apply { map.clear() }
}
