package org.lcarsng.clock.trip

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.lcarsng.clock.data.ClockRepository
import org.lcarsng.clock.data.Wall
import org.lcarsng.clock.data.clockConfig
import org.lcarsng.clock.face.Entry
import org.lcarsng.clock.face.StepTimeline

/**
 * Zeichnet die Widgets neu, wenn der Schritt einer Fahrt wechselt (ClockConfig.onStep). Sonst geschieht
 * das nur im festen Takt (Uhr nach jedem Abruf, Handy alle 15 Minuten), und sie zeigten bis dahin einen
 * alten Schritt. Anders als das Zifferblatt kennen sie keine Zeitleiste.
 *
 * Ein eigener Wecker neben dem des Live Updates (TripLive): Er gilt auch am Handy mit gekoppelter Uhr,
 * wo es kein Live Update gibt, und beginnt mit dem Vorlauf der Uhr (eine Stunde statt 15 Minuten). Er
 * weckt das Gerät nicht (RTC): Schläft es, sieht niemand das Widget, und er kommt beim Aufwachen. Je
 * Fahrt klingelt er nur, wenn sich etwas ändert (StepTimeline.nextChange), bei Fußweg, Bus, Fußweg
 * fünfmal.
 */
object StepAlarm {
    internal const val ACTION = "org.lcarsng.clock.STEP"

    /**
     * So viele Millisekunden nach dem Wechsel klingelt der Wecker. Kommt er einen Moment zu früh (im
     * Emulator 0,3 s, nachdem die Uhr gestellt war), gälte noch der alte Schritt, und ein zweites
     * Neuzeichnen kurz darauf bremst Wear OS (gemessen 20 s).
     */
    private const val AFTER_MS = 1_000L

    /** Nach jedem neuen Stand: den Wecker auf den nächsten Wechsel stellen; kommt keiner, löschen. */
    fun plan(context: Context, entries: List<Entry>, now: Long = Wall.now()) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, TripAlarmReceiver::class.java).setAction(ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        alarms.cancel(intent)
        val next = StepTimeline.nextChange(entries + context.clockConfig.extraEntries(), now) ?: return
        val at = Wall.toMillis(next) + AFTER_MS
        if (alarms.canScheduleExactAlarms()) alarms.setExact(AlarmManager.RTC, at, intent) else alarms.set(AlarmManager.RTC, at, intent)
    }

    /** Dasselbe mit den Terminen aus dem Zwischenspeicher. */
    suspend fun plan(context: Context) {
        val repository = ClockRepository.get(context)
        repository.load()
        plan(context, repository.state.value.data?.entries ?: emptyList())
    }

    /** Der Wecker klingelt, oder das Gerät ist neu gestartet: Widget neu, nächsten Wecker stellen. */
    internal fun run(context: Context, pending: BroadcastReceiver.PendingResult) {
        CoroutineScope(Dispatchers.Default).launch {
            try {
                plan(context)
                context.clockConfig.onStep(context)
            } finally {
                pending.finish()
            }
        }
    }
}
