package org.lcarsng.clock.trip

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import org.lcarsng.clock.shared.R
import org.lcarsng.clock.calendar.CalendarColors
import org.lcarsng.clock.data.Wall
import org.lcarsng.clock.data.clockConfig
import org.lcarsng.clock.face.Clock
import org.lcarsng.clock.face.ClockTexts
import org.lcarsng.clock.face.Entry
import org.lcarsng.clock.face.Segment
import org.lcarsng.clock.face.Step
import java.io.File

/**
 * Live Update während einer Fahrt (Phase 4, #80; Wear OS 7: Live Updates statt Ongoing
 * Activities, dieselbe API wie am Handy): ab LEAD vor der Abfahrt bis kurz nach der Ankunft
 * ein laufender, hervorgehobener Hinweis mit dem nächsten Schritt („BUS 607 · 13:26“, dann
 * „GET OFF 13:42“), der Zeit des nächsten Schritts als kurzem Text und den Etappen als
 * Fortschrittsbalken (Fußwege und Wartezeiten grau, Fahrten in der Farbe des Kalenders,
 * Haltestellen als Punkte). ALERT vor einem Schritt mit alert (Aussteigen) vibriert das Gerät.
 *
 * Ein einziger genauer Wecker (USE_EXACT_ALARM) springt von Ereignis zu Ereignis; plan()
 * speichert alle kommenden Fahrten des Stands (bis 7 Tage) in filesDir/trips.json (nach jedem Abruf),
 * update() zeigt, vibriert und stellt den nächsten Wecker. Android löscht Wecker beim Neustart;
 * TripAlarmReceiver stellt ihn danach aus trips.json neu, auch ohne Verbindung zum Handy.
 */
object TripLive {

    /** So lange vor der Abfahrt erscheint das Live Update. */
    const val LEAD = 15 * 60L

    /** So lange vor dem Aussteigen vibriert das Gerät. */
    const val ALERT = 60L

    /** So lange nach der Ankunft bleibt es stehen. */
    const val TAIL = 120L

    private const val CHANNEL = "trip"
    private const val NOTIFICATION = 1
    private const val PREFS = "trip"

    /**
     * Die kommenden Fahrten (Einträge mit Schritten) merken und anzeigen — alle, nicht nur die der
     * nächsten 24 Stunden: Ist das Handy länger weg, kommt kein neuer Stand, und spätere Fahrten
     * hätten sonst keinen Wecker (bis 30.12.2026). demo: eine ausgedachte Fahrt (Debug-Build) in
     * einer eigenen Datei, die der nächste Abruf nicht überschreibt.
     */
    fun plan(context: Context, entries: List<Entry>, now: Long = Wall.now(), demo: Boolean = false) {
        val trips = upcoming(entries, now)
        File(context.filesDir, if (demo) "trips-demo.json" else "trips.json").writeText(JSONArray(trips.map(::toJson)).toString())
        update(context)
    }

    /** Die Fahrten, die laufen oder noch kommen, nach Beginn. */
    internal fun upcoming(entries: List<Entry>, now: Long): List<Entry> =
        entries.filter { it.steps.isNotEmpty() && it.end + TAIL > now }.sortedBy { it.start }

    /**
     * Welche Fahrt das Live Update zeigt: die früheste, die noch nicht angekommen ist (wie die Mitte
     * der Uhr, Clock.stepping), sonst die eben angekommene (TAIL); null, wenn keine gilt.
     */
    internal fun shown(trips: List<Entry>, now: Long): Entry? = Clock.stepping(trips, now, LEAD, TAIL)

    /** Welchen Schritt der Fahrt es zeigt: wie die Uhr (Clock.stepAt), nach dem letzten weiter diesen. */
    internal fun step(trip: Entry, now: Long): Step = Clock.stepAt(trip.steps, now) ?: trip.steps.sortedBy { it.at }.last()

    /**
     * Die Erinnerungen ans Aussteigen, die jetzt fällig sind — aus allen Fahrten, auch wenn das Live
     * Update gerade eine andere zeigt (zwei Verbindungen gespeichert, Anschluss in einem eigenen Termin).
     */
    internal fun dueAlerts(trips: List<Entry>, now: Long): List<Pair<Entry, Step>> =
        trips.flatMap { trip -> trip.steps.filter { it.alert && now >= it.at - ALERT && now < it.at + 60 }.map { trip to it } }

    /** Ein Abschnitt des Fortschrittsbalkens; ride: Fahrt (farbig), sonst Fußweg oder Warten (grau). */
    internal data class Part(val seconds: Int, val ride: Boolean)

    /**
     * Die Abschnitte des Balkens von Beginn bis Ende der Fahrt, zusammen so lang wie sie: die Etappen
     * und dazwischen, davor und danach das Warten. Fortschritt und Haltepunkte zählen ab dem Beginn
     * der Fahrt, und das Maximum des Balkens ist die Summe der Abschnitte — ohne die Wartezeiten war er
     * zu früh voll (bis 30.12.2026). Etappen können über den Termin hinausreichen (TripParser.MAX_OFF);
     * gezeichnet wird, was darin liegt.
     */
    internal fun bar(trip: Entry): List<Part> {
        val out = mutableListOf<Part>()
        var at = trip.start
        for (s in trip.segments.sortedBy { it.start }) {
            val from = maxOf(s.start, at)
            val to = minOf(s.end, trip.end)
            if (to <= from) continue
            if (from > at) out += Part((from - at).toInt(), ride = false)
            out += Part((to - from).toInt(), ride = !s.dotted)
            at = to
        }
        val total = (trip.end - trip.start).toInt().coerceAtLeast(1)
        if (out.isEmpty()) return listOf(Part(total, ride = true))
        if (trip.end > at) out += Part((trip.end - at).toInt(), ride = false)
        return out
    }

    /** Zeigen, was gerade gilt, vibrieren, wenn fällig, und den nächsten Wecker stellen. */
    fun update(context: Context) {
        val now = Wall.now()
        val trips = load(context)
        val manager = NotificationManagerCompat.from(context)
        vibrateIfDue(context, trips, now)
        val active = shown(trips, now)
        if (active == null) manager.cancel(NOTIFICATION) else show(context, active, now)
        schedule(context, nextEvent(trips, now))
    }

    /**
     * Nächstes Ereignis nach now, zu dem der Wecker klingeln muss: Beginn eines Live Updates, die
     * Minute nach jedem Schritt (dann gilt der nächste, wie in der Uhr), jede Erinnerung, die Ankunft
     * (dann gilt eine Fahrt, die schon wartet) und das Ende; null, wenn nichts mehr kommt.
     */
    internal fun nextEvent(trips: List<Entry>, now: Long): Long? = trips.flatMap { trip ->
        listOf(trip.start - LEAD, trip.end, trip.end + TAIL) + trip.steps.map { Clock.minute(it.at) + 60 } +
            trip.steps.filter { it.alert }.map { it.at - ALERT }
    }.filter { it > now }.minOrNull()

    /** Je Aussteigen einmal vibrieren; sind mehrere zugleich neu fällig, genügt eine Vibration. */
    private fun vibrateIfDue(context: Context, trips: List<Entry>, now: Long) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val fresh = dueAlerts(trips, now).map { (trip, step) -> "alert:${trip.start}:${step.at}" }.filter { !prefs.getBoolean(it, false) }
        if (fresh.isEmpty()) return
        prefs.edit().apply { fresh.forEach { putBoolean(it, true) } }.apply()
        val vibrator = (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        // Als Wecker: im Hintergrund nimmt das System nur Vibrationen mit erklärtem Zweck an
        // (sonst „ignored_background“, gemessen im Emulator 26.11.2026), und die
        // Erinnerung ans Aussteigen soll auch bei „Bitte nicht stören“ kommen.
        vibrator.vibrate(
            VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 700), -1),
            VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM),
        )
    }

    private fun show(context: Context, trip: Entry, now: Long) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val notifications = context.getSystemService(NotificationManager::class.java)
        // Immer anlegen: bei einem bestehenden Kanal ändert das nur Name und Beschreibung, so
        // folgen sie der Sprache des Geräts (#98); Ton und Vibration bleiben, wie sie sind.
        val texts = ClockTexts.of()
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, texts.tripsChannel, NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = texts.tripsChannelDescription
                setSound(null, null)
                enableVibration(false)
            },
        )
        val step = step(trip, now)
        val bar = bar(trip)
        val color = CalendarColors.marks[trip.mark]?.toInt() ?: Color.WHITE
        val style = NotificationCompat.ProgressStyle()
            .setStyledByProgress(true)
            .setProgressSegments(
                bar.map { NotificationCompat.ProgressStyle.Segment(it.seconds).setColor(if (it.ride) color else Color.GRAY) },
            )
            .setProgressPoints(
                trip.segments.filter { !it.dotted }.flatMap { listOf(it.start, it.end) }.distinct()
                    .filter { it > trip.start && it < trip.end }
                    .map { NotificationCompat.ProgressStyle.Point((it - trip.start).toInt()).setColor(color) },
            )
            .setProgress((now - trip.start).toInt().coerceIn(0, bar.sumOf { it.seconds }))
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, context.clockConfig.activity).putExtra("view", 1).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_trip)
            .setContentTitle(step.text)
            .setContentText(step.sub.ifEmpty { trip.title })
            .setShortCriticalText(Clock.hhmm(step.at))
            .setStyle(style)
            .setOngoing(true)
            .setRequestPromotedOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setContentIntent(open)
            .setWhen(Wall.toMillis(step.at))
            .setShowWhen(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION, notification)
    }

    private fun schedule(context: Context, wall: Long?) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, TripAlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        alarms.cancel(intent)
        if (wall == null) return
        val at = Wall.toMillis(wall)
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    private fun toJson(e: Entry) = JSONObject()
        .put("start", e.start).put("end", e.end).put("mark", e.mark).put("title", e.title)
        .put("segments", JSONArray(e.segments.map { JSONArray().put(it.start).put(it.end).put(it.dotted) }))
        .put("steps", JSONArray(e.steps.map { JSONArray().put(it.at).put(it.text).put(it.sub).put(it.alert) }))

    private fun load(context: Context): List<Entry> =
        listOf("trips.json", "trips-demo.json").flatMap { load(File(context.filesDir, it)) }.sortedBy { it.start }

    private fun load(file: File): List<Entry> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val list = JSONArray(file.readText())
            (0 until list.length()).map { i ->
                val o = list.getJSONObject(i)
                val segments = o.getJSONArray("segments")
                val steps = o.getJSONArray("steps")
                Entry(
                    start = o.getLong("start"), end = o.getLong("end"), mark = o.optString("mark"), title = o.optString("title"),
                    segments = (0 until segments.length()).map { j -> segments.getJSONArray(j).let { Segment(it.getLong(0), it.getLong(1), it.getBoolean(2)) } },
                    steps = (0 until steps.length()).map { j -> steps.getJSONArray(j).let { Step(it.getLong(0), it.getString(1), it.getString(2), it.getBoolean(3)) } },
                )
            }
        }.getOrDefault(emptyList())
    }
}

/**
 * Die Wecker der Fahrten (TripLive, StepAlarm): zeigt den Stand und stellt den nächsten. Läuft auch
 * nach einem Neustart des Geräts (BOOT_COMPLETED im Manifest beider Apps), weil Android dabei alle
 * Wecker löscht.
 */
class TripAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != StepAlarm.ACTION) TripLive.update(context)
        if (intent.action != null) StepAlarm.run(context.applicationContext, goAsync())
    }
}
