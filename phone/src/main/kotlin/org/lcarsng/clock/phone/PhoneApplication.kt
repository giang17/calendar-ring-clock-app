package org.lcarsng.clock.phone

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import org.lcarsng.clock.data.ClockConfig
import org.lcarsng.clock.data.ClockHost
import org.lcarsng.clock.data.ClockRepository
import org.lcarsng.clock.data.WatchLink
import org.lcarsng.clock.phone.widget.ClockWidget

/**
 * Einstellungen des Handys für das Modul shared (#94). Die Termine kommen aus dem Kalender des
 * Handys (phoneCalendar). Das Live Update einer Fahrt zeigt das Handy nur ohne Uhr (#2 Phase 4,
 * User 30.11.2026): mit gekoppelter Uhr begleitet sie die Fahrt, und Android 16 reicht Live Updates
 * des Handys an die Uhr weiter, es käme doppelt.
 */
class PhoneApplication : Application(), ClockHost {
    override fun onCreate() {
        super.onCreate()
        // Auch ohne geöffnete App: alle 30 Minuten und bei jeder Änderung im Kalender des Systems
        // neu lesen und an die Uhr geben (Plan Datenquelle, Phase 3). Bleibt bestehen, wenn schon geplant.
        ClockRepository.schedule(this)
        night = isNight(resources.configuration)
    }

    /** Zuletzt gesehener Modus (hell/dunkel) des Systems. */
    private var night = false

    // Wechselt das System zwischen hell und dunkel, das Widget gleich neu zeichnen (seine Uhr ist ein
    // fertiges Bild in den Farben von PhoneColors); ruht die App, tut es ThemeChangeWorker.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val now = isNight(newConfig)
        if (now != night) {
            night = now
            ClockWidget.requestUpdate(this)
        }
    }

    private fun isNight(c: Configuration) = c.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    override val clockConfig by lazy {
        ClockConfig(
            activity = MainActivity::class.java,
            liveTrips = ::liveTrips,
            // Widget am Startbildschirm (#3) mit jedem neuen Stand neu.
            onRefreshed = { context, _ -> ClockWidget.requestUpdate(context) },
            // Auch ohne Live Update (mit gekoppelter Uhr) den richtigen Schritt in der Mitte.
            onStep = { context -> ClockWidget.requestUpdate(context) },
            phoneCalendar = true,
            // Jeden Stand an die Uhr (Plan Datenquelle, Phase 3).
            sendToWatch = true,
        )
    }
}

/**
 * Live Update am Handy, wenn keine Uhr mit der App gekoppelt ist. Antwortet der Data Layer nicht
 * (Handy ohne die App der Uhr), gibt es auch keine Uhr.
 */
suspend fun liveTrips(context: Context): Boolean = WatchLink.watchAppKnown(context) != true
