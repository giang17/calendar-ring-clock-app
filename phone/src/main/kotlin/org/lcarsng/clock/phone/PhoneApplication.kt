package org.lcarsng.clock.phone

import android.app.Application
import android.content.Context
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
    }

    override val clockConfig by lazy {
        ClockConfig(
            activity = MainActivity::class.java,
            liveTrips = ::liveTrips,
            // Widget am Startbildschirm (#3) mit jedem neuen Stand neu.
            onRefreshed = { context, _ -> ClockWidget.requestUpdate(context) },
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
