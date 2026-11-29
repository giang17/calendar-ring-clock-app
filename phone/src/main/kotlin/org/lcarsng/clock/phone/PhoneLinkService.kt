package org.lcarsng.clock.phone

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import org.lcarsng.clock.data.ClockRepository
import org.lcarsng.clock.data.WatchLink

/**
 * Bitte der Uhr um einen neuen Stand (WatchLink.REFRESH; Plan Datenquelle, Phase 3): neu lesen —
 * mit Abgleich von Android, wenn die Uhr lange gedrückt wurde — und an die Uhr geben. Die Arbeit
 * macht ein eiliger RefreshWorker, der Dienst lebt nur für die Nachricht.
 */
class PhoneLinkService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path == WatchLink.REFRESH) ClockRepository.refreshNow(this, WatchLink.wantsSync(event.data))
    }
}
