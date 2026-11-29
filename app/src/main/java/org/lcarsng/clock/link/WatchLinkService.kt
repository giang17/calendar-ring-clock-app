package org.lcarsng.clock.link

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.runBlocking
import org.lcarsng.clock.data.ClockRepository
import org.lcarsng.clock.data.WatchLink

/**
 * Ein neuer Stand vom Handy (WatchLink.DATA; Plan Datenquelle, Phase 3): übernehmen — Zwischenspeicher,
 * Live Update, Komplikationen —, auch wenn die App nicht offen ist. Der Dienst läuft auf einem
 * eigenen Faden des Systems, darum hier blockierend.
 */
class WatchLinkService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        val deliveries = events
            .filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == WatchLink.DATA }
            .mapNotNull { WatchLink.delivery(it.dataItem) }
        val newest = deliveries.maxByOrNull { it.fetchedAt } ?: return
        runBlocking { ClockRepository.get(this@WatchLinkService).accept(newest.json, newest.fetchedAt) }
    }
}
