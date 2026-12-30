package org.lcarsng.clock.data

import android.content.Context
import android.net.Uri
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Handy → Uhr über den Data Layer (Plan docs/plaene/2026-11-29_plan-uhr-datenquelle-handykalender.md,
 * Phase 3). Beide Apps haben dieselbe applicationId und Signatur, sonst sehen sie sich nicht.
 *
 * - Das Handy legt nach jedem Lesen die fertige Antwort (JSON wie /calendar/device/data) als
 *   DataItem DATA ab, mit dem Zeitpunkt des Lesens; der Data Layer bringt sie zur Uhr, auch später,
 *   wenn die Uhr gerade nicht verbunden ist (send()).
 * - Die Uhr übernimmt sie in WatchLinkService bzw. beim Start (latest()) und bittet das Handy mit
 *   der Nachricht REFRESH um einen neuen Stand, mit Abgleich bei langem Drücken (requestRefresh()).
 * - Fehlt dem Handy das Recht am Kalender, legt es statt eines Stands DataItem BLOCKED mit dem Zeitpunkt
 *   ab (sendBlocked()); die Uhr bittet dann, die Handy-App zu öffnen, statt „OFFLINE“ zu melden.
 * - Die Handy-App meldet sich mit der Fähigkeit CAPABILITY (res/values/wear.xml des Moduls phone),
 *   die Uhr-App mit WATCH_CAPABILITY (res/values/wear.xml des Moduls app); daran sieht das Handy,
 *   ob es das Live Update einer Fahrt selbst zeigt (watchAppKnown()).
 */
object WatchLink {
    const val DATA = "/calendar/data"
    const val BLOCKED = "/calendar/blocked"
    const val REFRESH = "/calendar/refresh"
    const val CAPABILITY = "calendar_clock_phone"
    const val WATCH_CAPABILITY = "calendar_clock_watch"
    private const val JSON = "json"
    private const val FETCHED = "fetched"
    private const val AT = "at"
    private const val TIMEOUT_S = 15L

    /** Ein Stand vom Handy: die Antwort und wann das Handy sie gelesen hat (Unix-Sekunden). */
    data class Delivery(val json: String, val fetchedAt: Long)

    /** Handy: den Stand an die Uhr geben (dringend, damit er nicht erst gebündelt wartet). */
    suspend fun send(context: Context, json: String, fetchedAt: Long): Boolean = put(context, DATA) {
        putString(JSON, json)
        putLong(FETCHED, fetchedAt)
    }

    /** Handy: es darf den Kalender nicht lesen (at: Unix-Sekunden, damit jede Meldung ankommt). */
    suspend fun sendBlocked(context: Context, at: Long): Boolean = put(context, BLOCKED) { putLong(AT, at) }

    private suspend fun put(context: Context, path: String, fill: DataMap.() -> Unit): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val request = PutDataMapRequest.create(path).apply { dataMap.fill() }.asPutDataRequest().setUrgent()
            Tasks.await(Wearable.getDataClient(context).putDataItem(request), TIMEOUT_S, TimeUnit.SECONDS)
            true
        }.getOrDefault(false)
    }

    /** Ein DataItem lesen (Uhr: WatchLinkService, latest()). */
    fun delivery(item: com.google.android.gms.wearable.DataItem): Delivery? = runCatching {
        val map = DataMapItem.fromDataItem(item).dataMap
        Delivery(map.getString(JSON) ?: return null, map.getLong(FETCHED))
    }.getOrNull()

    /** Uhr: wann das Handy gemeldet hat, dass es den Kalender nicht lesen darf (BLOCKED). */
    fun blockedAt(item: com.google.android.gms.wearable.DataItem): Long? =
        runCatching { DataMapItem.fromDataItem(item).dataMap.getLong(AT) }.getOrNull()?.takeIf { it > 0 }

    /** Uhr: der zuletzt abgelegte Stand des Handys, falls die Uhr eine Änderung verpasst hat. */
    suspend fun latest(context: Context): Delivery? = items(context, DATA, ::delivery).maxByOrNull { it.fetchedAt }

    /** Uhr: die letzte Meldung BLOCKED, falls die Uhr sie verpasst hat. */
    suspend fun latestBlocked(context: Context): Long? = items(context, BLOCKED, ::blockedAt).maxOrNull()

    private suspend fun <T : Any> items(context: Context, path: String, read: (com.google.android.gms.wearable.DataItem) -> T?): List<T> =
        withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.Builder().scheme("wear").path(path).build()
                val buffer = Tasks.await(Wearable.getDataClient(context).getDataItems(uri), TIMEOUT_S, TimeUnit.SECONDS)
                try {
                    buffer.mapNotNull { read(it) }
                } finally {
                    buffer.release()
                }
            }.getOrDefault(emptyList())
        }

    /**
     * Uhr: das Handy um einen neuen Stand bitten (mit sync vorher der Abgleich von Android). False,
     * wenn kein Handy mit der App erreichbar ist.
     */
    suspend fun requestRefresh(context: Context, sync: Boolean): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val capability = Tasks.await(
                Wearable.getCapabilityClient(context).getCapability(CAPABILITY, CapabilityClient.FILTER_REACHABLE),
                TIMEOUT_S, TimeUnit.SECONDS,
            )
            val nodes = capability.nodes
            nodes.forEach { node ->
                Tasks.await(
                    Wearable.getMessageClient(context).sendMessage(node.id, REFRESH, byteArrayOf(if (sync) 1 else 0)),
                    TIMEOUT_S, TimeUnit.SECONDS,
                )
            }
            nodes.isNotEmpty()
        }.getOrDefault(false)
    }

    /**
     * Uhr: hat irgendein gekoppeltes Gerät die Handy-App (auch wenn es gerade nicht erreichbar ist)?
     * Null, wenn der Data Layer nicht antwortet (dann nicht auf den Rückfall wechseln).
     */
    suspend fun phoneAppKnown(context: Context): Boolean? = withContext(Dispatchers.IO) {
        runCatching {
            Tasks.await(
                Wearable.getCapabilityClient(context).getCapability(CAPABILITY, CapabilityClient.FILTER_ALL),
                TIMEOUT_S, TimeUnit.SECONDS,
            ).nodes.isNotEmpty()
        }.getOrNull()
    }

    /**
     * Handy: ist eine Uhr mit der Uhr-App gekoppelt, auch wenn sie gerade nicht erreichbar ist
     * (FILTER_ALL)? Null, wenn der Data Layer nicht antwortet — so auf einem Handy ohne die App der
     * Uhr (Wear OS, Pixel Watch), wo die Schnittstelle fehlt.
     */
    suspend fun watchAppKnown(context: Context): Boolean? = withContext(Dispatchers.IO) {
        runCatching {
            Tasks.await(
                Wearable.getCapabilityClient(context).getCapability(WATCH_CAPABILITY, CapabilityClient.FILTER_ALL),
                TIMEOUT_S, TimeUnit.SECONDS,
            ).nodes.isNotEmpty()
        }.getOrNull()
    }

    /** Handy: was die Uhr mit REFRESH will (true = mit Abgleich). */
    fun wantsSync(data: ByteArray?): Boolean = data?.firstOrNull() == 1.toByte()
}
