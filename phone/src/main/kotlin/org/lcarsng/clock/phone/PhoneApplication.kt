package org.lcarsng.clock.phone

import android.app.Application
import org.lcarsng.clock.data.ClockConfig
import org.lcarsng.clock.data.ClockHost
import org.lcarsng.clock.data.ClockRepository
import org.lcarsng.clock.phone.widget.ClockWidget

/**
 * Einstellungen des Handys für das Modul shared (#94). Das Live Update der Fahrten bleibt aus, bis
 * Phase 4 klärt, wie Uhr und Handy nicht beide vibrieren. Die Termine kommen aus dem Kalender des
 * Handys (phoneCalendar).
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
            liveTrips = false,
            // Widget am Startbildschirm (#3) mit jedem neuen Stand neu.
            onRefreshed = { context, _ -> ClockWidget.requestUpdate(context) },
            phoneCalendar = true,
            // Jeden Stand an die Uhr (Plan Datenquelle, Phase 3).
            sendToWatch = true,
        )
    }
}
