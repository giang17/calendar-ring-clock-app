package org.lcarsng.clock

import android.app.Application
import org.lcarsng.clock.complication.Complications
import org.lcarsng.clock.data.ClockConfig
import org.lcarsng.clock.data.ClockHost
import org.lcarsng.clock.presentation.MainActivity

/** Einstellungen der Uhr für das Modul shared (#94): Termine vom Handy, Komplikationen. */
class ClockApplication : Application(), ClockHost {
    override val clockConfig by lazy {
        ClockConfig(
            activity = MainActivity::class.java,
            onRefreshed = { context, _ -> Complications.requestUpdates(context) },
            // Stände vom Handy übernehmen und das Handy um neue bitten (Plan Datenquelle, Phase 3).
            fromPhone = true,
        )
    }
}
