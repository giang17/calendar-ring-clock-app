package org.lcarsng.clock.data

import android.app.Activity
import android.content.Context
import org.lcarsng.clock.calendar.DeviceData
import org.lcarsng.clock.face.Entry

/**
 * Was je App verschieden ist (Uhr, Handy; #94). Die Application der App stellt es bereit
 * (ClockHost), damit es auch der RefreshWorker im Hintergrund ohne Activity findet.
 *
 * - activity: öffnet das Live Update einer Fahrt (mit Extra view = 1).
 * - liveTrips: Live Update der Fahrten an (TripLive.plan nach jedem Abruf); wird bei jedem Abruf
 *   gefragt, weil es am Handy davon abhängt, ob eine Uhr mit der App gekoppelt ist (#2 Phase 4).
 * - onRefreshed: nach jedem erfolgreichen Abruf, z. B. Komplikationen der Uhr neu.
 * - onStep: der Schritt einer Fahrt wechselt (StepAlarm), Widget neu zeichnen.
 * - extraEntries: was das Widget zusätzlich zu den Terminen zeigt (Debug-Build der Uhr, Probefahrt).
 * - phoneCalendar: die App liest den Kalender des Geräts (Handy, Recht READ_CALENDAR).
 * - sendToWatch: jeden neuen Stand per Data Layer an die Uhr geben (Handy; WatchLink, Phase 3).
 * - fromPhone: Stände vom Handy übernehmen und das Handy um neue bitten (Uhr; WatchLink).
 */
class ClockConfig(
    val activity: Class<out Activity>,
    val liveTrips: suspend (Context) -> Boolean = { true },
    val onRefreshed: (Context, DeviceData) -> Unit = { _, _ -> },
    val onStep: suspend (Context) -> Unit = {},
    val extraEntries: () -> List<Entry> = { emptyList() },
    val phoneCalendar: Boolean = false,
    val sendToWatch: Boolean = false,
    val fromPhone: Boolean = false,
)

/** Von der Application jeder App umgesetzt. */
interface ClockHost {
    val clockConfig: ClockConfig
}

/** Die Einstellungen der App, zu der dieser Context gehört. */
val Context.clockConfig: ClockConfig
    get() = (applicationContext as? ClockHost)?.clockConfig
        ?: error("Application der App muss ClockHost umsetzen (android:name im Manifest)")
