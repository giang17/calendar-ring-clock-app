package org.lcarsng.clock.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.lcarsng.clock.calendar.DeviceData
import org.lcarsng.clock.calendar.DeviceDataParser
import org.lcarsng.clock.calendar.source.CalendarPayload
import org.lcarsng.clock.calendar.source.PhoneCalendars
import org.lcarsng.clock.trip.StepAlarm
import org.lcarsng.clock.trip.TripLive
import java.io.File
import java.time.Duration
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Wie es um die Daten steht. */
/**
 * Wie es um die Daten steht. NO_PHONE_APP: Uhr ohne Handy-App, Termine aus dem Auszug der Uhr
 * (WatchCalendarSource) mit Hinweis auf die App (Plan Datenquelle, Frage 4). OPEN_PHONE_APP: Uhr, die
 * Handy-App ist da, liefert aber nichts, bis man sie öffnet — ihr fehlt das Recht am Kalender, oder sie
 * wurde nach der Installation noch nie geöffnet.
 */
enum class Status { OK, LOADING, SYNCING, OFFLINE, NO_PERMISSION, NO_CALENDARS, NO_PHONE_APP, OPEN_PHONE_APP }

/**
 * Die zuletzt geholten Termine, wann sie geholt wurden (Unix-Sekunden) und der Stand. blockedAt (Uhr):
 * wann das Handy zuletzt gemeldet hat, dass es den Kalender nicht lesen darf, 0 = seither ein Stand.
 */
data class ClockState(val data: DeviceData?, val fetchedAt: Long, val status: Status, val blockedAt: Long = 0)

/**
 * Uhr: was gilt, wenn auf eine Bitte ans Handy keine Antwort kam. reached: die Bitte ging an ein Handy
 * mit der App. Kam von ihm noch nie ein Stand, hilft nur, die Handy-App zu öffnen; sonst ist es gerade
 * nicht erreichbar oder beschäftigt.
 */
internal fun unanswered(state: ClockState, reached: Boolean): Status =
    if (reached && state.data == null) Status.OPEN_PHONE_APP else Status.OFFLINE

/**
 * Die Termine beider Apps (Plan …-handykalender.md). Das Handy (phoneCalendar) liest den Kalender
 * des Handys (PhoneCalendarSource) beim Öffnen, bei jeder Änderung (CalendarChangeWorker) und alle
 * 30 Minuten (RefreshWorker) und gibt jeden neuen Stand an die Uhr (sendToWatch, WatchLink). Die Uhr
 * (fromPhone) übernimmt ihn (accept()) und bittet das Handy um einen neuen (askPhone()); sie zeigt
 * damit, was das Handy zeigt. Dazwischen gilt der Zwischenspeicher in filesDir; ohne Verbindung
 * bleibt der letzte Stand, die Uhr nennt dann, von wann er ist.
 *
 * Bis Phase 4 konnten beide Apps die Termine auch von der eigenen Site holen
 * (/calendar/device/data mit Geräteschlüssel); das ist entfernt, Reste räumt init auf.
 */
class ClockRepository private constructor(context: Context) {

    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("clock", Context.MODE_PRIVATE)
    private val config = app.clockConfig
    private val settings = CalendarSettings(app)
    private val lock = Mutex()
    private val cache = File(app.filesDir, "phone-data.json")

    private val _state = MutableStateFlow(ClockState(null, 0, initialStatus()))
    val state: StateFlow<ClockState> = _state.asStateFlow()

    /** Ob load() den letzten Stand im Data Layer schon gelesen hat (einmal je Prozess). */
    @Volatile
    private var checkedPhone = false

    init {
        // Reste der Site als Quelle (bis Phase 4): Zwischenspeicher und Einstellungen.
        File(app.filesDir, "device-data.json").delete()
        val old = listOf("fetched", "waitUntil", "linkedToPhone").filter(prefs::contains)
        if (old.isNotEmpty()) prefs.edit().apply { old.forEach(::remove) }.apply()
    }

    private fun initialStatus() =
        if (config.phoneCalendar && !PhoneCalendarSource.permitted(app)) Status.NO_PERMISSION else Status.LOADING

    /**
     * Den Zwischenspeicher lesen (einmal beim Start, und neu, wenn das Gerät inzwischen in einer
     * anderen Zeitzone ist); die Uhr holt dazu den letzten Stand des Handys aus dem Data Layer, falls
     * sie eine Änderung verpasst hat.
     */
    suspend fun load() = withContext(Dispatchers.IO) {
        lock.withLock { loadCache()?.let { publish(it) } }
        // Nur einmal je Prozess: load() rufen auch Komplikationen und Widget bei jedem Aktualisieren,
        // ein accept() stößt sie wieder an (29.11.2026 lief das als Schleife, bis Android keine
        // Verbindungen mehr zuließ).
        if (config.fromPhone && !checkedPhone) {
            checkedPhone = true
            val latest = WatchLink.latest(app)
            if (latest != null) accept(latest.json, latest.fetchedAt)
            // Noch nie ein Stand vom Handy (frisch installiert): darum bitten, die Antwort kommt
            // über WatchLinkService.
            else if (prefs.getLong(FETCHED, 0) == 0L) WatchLink.requestRefresh(app, sync = false)
            WatchLink.latestBlocked(app)?.let { blocked(it) }
        }
    }

    /**
     * Uhr: einen Stand vom Handy übernehmen (WatchLinkService, load()). Derselbe oder ein älterer
     * als der gespeicherte zählt nicht.
     */
    suspend fun accept(json: String, fetchedAt: Long) = withContext(Dispatchers.IO) {
        lock.withLock {
            val data = runCatching { DeviceDataParser.parse(json) }.getOrNull() ?: return@withLock
            // Derselbe oder ein älterer Stand ändert nichts (kein neues Speichern, keine Komplikationen).
            if (fetchedAt <= prefs.getLong(FETCHED, 0)) return@withLock
            store(json, data, fetchedAt)
        }
    }

    /**
     * Uhr: das Handy darf den Kalender nicht lesen (WatchLinkService, load()). Die Termine bleiben, wie
     * sie sind; zählt nur, wenn seither kein Stand kam.
     */
    suspend fun blocked(at: Long) = withContext(Dispatchers.IO) {
        lock.withLock {
            if (at > prefs.getLong(FETCHED, 0)) _state.update { it.copy(status = Status.OPEN_PHONE_APP, blockedAt = at) }
        }
    }

    /**
     * Liest den Zwischenspeicher, wenn noch nichts da ist oder die Zeiten für eine andere Zeitzone
     * gelten als die des Geräts (der Leser rechnet sie um). Gibt den Stand zurück, wenn sich dadurch
     * Zeiten verschoben haben: Wecker der Fahrt, Komplikationen und Widget müssen dann neu.
     */
    private fun loadCache(): DeviceData? {
        val before = _state.value.data
        if (before != null && before.zone == ZoneId.systemDefault() || !cache.exists()) return null
        val data = runCatching { DeviceDataParser.parse(cache.readText()) }.getOrNull() ?: return null
        _state.value = _state.value.copy(data = data, fetchedAt = prefs.getLong(FETCHED, 0))
        return data.takeIf { before != null || it.rezoned }
    }

    /**
     * Neu holen: das Handy liest seinen Kalender, die Uhr bittet das Handy. Mit sync vorher der
     * Abgleich von Android (langes Drücken bzw. ↺, #93); solange steht SYNCING da.
     */
    suspend fun refresh(force: Boolean = false, sync: Boolean = false): Status = withContext(Dispatchers.IO) {
        // Uhr: außerhalb der Sperre warten, accept() braucht sie.
        if (!config.phoneCalendar) return@withContext askPhone(force, sync)
        lock.withLock { readPhone(sync) }
    }

    /**
     * Uhr: das Handy um einen neuen Stand bitten und auf ihn warten. Ohne sync nur, wenn der Stand
     * älter als ASK_AFTER ist (das Handy schickt Änderungen von selbst); mit sync (langes Drücken)
     * immer, solange steht SYNCING da. Eine Antwort ist auch, dass es den Kalender nicht lesen darf
     * (blocked()). Antwortet das Handy nicht, OFFLINE mit dem letzten Stand (unanswered()).
     */
    private suspend fun askPhone(force: Boolean, sync: Boolean): Status {
        val now = System.currentTimeMillis() / 1000
        val before = _state.value.fetchedAt
        val blockedBefore = _state.value.blockedAt
        if (!sync && now - before < ASK_AFTER) return _state.value.status
        if (!force && !sync && now - prefs.getLong(TRIED, 0) < 60) return _state.value.status
        prefs.edit().putLong(TRIED, now).apply()
        if (sync) _state.value = _state.value.copy(status = Status.SYNCING)
        val sent = WatchLink.requestRefresh(app, sync)
        // Kein gekoppeltes Gerät hat die Handy-App: der Auszug der Uhr mit Hinweis (Frage 4). Ist
        // die App da, das Handy aber gerade nicht erreichbar, bleibt der letzte Stand (OFFLINE).
        if (!sent && WatchLink.phoneAppKnown(app) == false) return lock.withLock { readWatch() }
        val answered = sent && withTimeoutOrNull(if (sync) 60_000L else 20_000L) {
            state.first { it.fetchedAt > before || it.blockedAt > blockedBefore }
        } != null
        if (!answered) _state.update { it.copy(status = unanswered(it, reached = sent)) }
        return _state.value.status
    }

    /** Nur für den Debug-Build der Uhr (Extra fallback): den Rückfall ohne Handy-App erzwingen. */
    suspend fun fallbackForDebug(): Status = withContext(Dispatchers.IO) { lock.withLock { readWatch() } }

    /**
     * Uhr ohne Handy-App: den Auszug der Uhr lesen (WatchCalendarSource, rund 24 Stunden voraus).
     * Ohne Recht READ_CALENDAR bleibt die Uhr leer; die App fragt dann (Status NO_PHONE_APP).
     */
    private suspend fun readWatch(): Status {
        if (WatchCalendarSource.permitted(app)) {
            val now = System.currentTimeMillis() / 1000
            runCatching {
                val json = WatchCalendarSource.read(app, now)
                store(json, DeviceDataParser.parse(json), now)
            }.onFailure { if (it is CancellationException) throw it }
        }
        _state.value = _state.value.copy(status = Status.NO_PHONE_APP)
        return Status.NO_PHONE_APP
    }

    /** Neue Termine übernehmen: Zwischenspeicher, Zustand, Live Update, was die App noch will. */
    private suspend fun store(json: String, data: DeviceData, now: Long) {
        cache.writeText(json)
        prefs.edit().putLong(FETCHED, now).apply()
        _state.value = ClockState(data, now, Status.OK)
        publish(data)
        // Handy: derselbe Stand an die Uhr (Phase 3).
        if (config.sendToWatch) WatchLink.send(app, json, now)
    }

    /**
     * Fahrten für das Live Update und den Wecker der Widgets, dann was die App noch will (Uhr: Komplikationen neu). Ohne Live
     * Update eine leere Liste: das nimmt ein schon gezeigtes zurück (Handy, Uhr neu gekoppelt).
     */
    private suspend fun publish(data: DeviceData) {
        TripLive.plan(app, if (config.liveTrips(app)) data.entries else emptyList())
        StepAlarm.plan(app, data.entries)
        config.onRefreshed(app, data)
    }

    /**
     * Kalender des Handys lesen (PhoneCalendarSource); mit sync vorher der Abgleich von Android für
     * die Konten der gewählten Kalender, solange steht SYNCING da. Ohne Recht NO_PERMISSION, ohne
     * eingeschalteten Kalender NO_CALENDARS (die Uhr ist dann leer).
     */
    private suspend fun readPhone(sync: Boolean): Status {
        if (!PhoneCalendarSource.permitted(app)) {
            _state.value = _state.value.copy(status = Status.NO_PERMISSION)
            tellBlocked()
            return Status.NO_PERMISSION
        }
        val status = runCatching {
            val devices = PhoneCalendarSource.calendars(app)
            val choices = settings.choices(devices)
            if (sync) {
                _state.value = _state.value.copy(status = Status.SYNCING)
                PhoneCalendarSource.sync(app, devices, choices)
            }
            val now = System.currentTimeMillis() / 1000
            val json = PhoneCalendarSource.read(app, devices, choices, now)
                ?: CalendarPayload.build(emptyList(), emptyList(), ZoneId.systemDefault(), now).toString()
            store(json, DeviceDataParser.parse(json), now)
            if (PhoneCalendars.sourceCalendars(devices, choices).isEmpty()) Status.NO_CALENDARS else Status.OK
        }.getOrElse {
            if (it is CancellationException) throw it
            if (it is SecurityException) Status.NO_PERMISSION else Status.OFFLINE
        }
        _state.value = _state.value.copy(status = status)
        if (status == Status.NO_PERMISSION) tellBlocked()
        return status
    }

    /** Handy: der Uhr sagen, dass es den Kalender nicht lesen darf; sonst hielte sie es für nicht erreichbar. */
    private suspend fun tellBlocked() {
        if (config.sendToWatch) WatchLink.sendBlocked(app, System.currentTimeMillis() / 1000)
    }

    companion object {
        /** Wann der Stand im Zwischenspeicher gelesen wurde (Name noch aus der Zeit mit zwei Quellen). */
        private const val FETCHED = "phoneFetched"
        private const val TRIED = "tried"
        private const val WORK = "refresh"
        private const val WORK_NOW = "refresh-now"
        private const val WORK_CHANGE = "calendar-change"

        /** Uhr: ab diesem Alter des Stands (Sekunden) bittet sie das Handy beim Öffnen um einen neuen. */
        private const val ASK_AFTER = 20 * 60L

        @Volatile
        private var instance: ClockRepository? = null

        fun get(context: Context): ClockRepository =
            instance ?: synchronized(this) { instance ?: ClockRepository(context).also { instance = it } }

        /**
         * Abruf im Hintergrund alle 30 Minuten, ohne Bedingung (Handy: Kalender lesen; Uhr: das Handy
         * bitten, wenn der Stand älter als ASK_AFTER ist). Das Handy liest dazu neu, sobald sich der
         * Kalender des Systems ändert (CalendarChangeWorker).
         */
        fun schedule(context: Context) {
            val config = context.clockConfig
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(30, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
            if (config.phoneCalendar) CalendarChangeWorker.enqueue(context, ExistingWorkPolicy.KEEP)
        }

        /**
         * Sofort neu. Handy: lesen und an die Uhr geben (Bitte der Uhr, WatchLink.REFRESH); beide nach
         * einem Wechsel der Zeitzone (ZoneChangeReceiver).
         */
        fun refreshNow(context: Context, sync: Boolean) {
            val request = OneTimeWorkRequestBuilder<RefreshWorker>()
                .setInputData(workDataOf(RefreshWorker.SYNC to sync))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NOW, ExistingWorkPolicy.REPLACE, request)
        }

        internal const val CHANGE_WORK = WORK_CHANGE
    }
}

/** Holt die Termine im Hintergrund (ClockRepository.schedule, refreshNow mit SYNC). */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repository = ClockRepository.get(applicationContext)
        repository.load()
        val sync = inputData.getBoolean(SYNC, false)
        return when (repository.refresh(force = true, sync = sync)) {
            Status.OFFLINE -> if (sync) Result.success() else Result.retry()
            else -> Result.success()
        }
    }

    companion object {
        const val SYNC = "sync"
    }
}

/**
 * Handy: liest neu, sobald sich der Kalender des Systems ändert (WorkManager mit Auslöser auf
 * CalendarContract, auch ohne offene App), und gibt den Stand an die Uhr; danach wartet er auf die
 * nächste Änderung. Ein Abgleich von Google löst ihn ebenso aus.
 */
class CalendarChangeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repository = ClockRepository.get(applicationContext)
        repository.load()
        repository.refresh(force = true)
        enqueue(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }

    companion object {
        fun enqueue(context: Context, policy: ExistingWorkPolicy) {
            val constraints = Constraints.Builder()
                .addContentUriTrigger(CalendarContract.CONTENT_URI, true)
                .setTriggerContentUpdateDelay(Duration.ofSeconds(5))
                .setTriggerContentMaxDelay(Duration.ofSeconds(30))
                .build()
            val request = OneTimeWorkRequestBuilder<CalendarChangeWorker>().setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniqueWork(ClockRepository.CHANGE_WORK, policy, request)
        }
    }
}

/**
 * Das Gerät ist in einer anderen Zeitzone (beide Apps, Manifest): RefreshWorker rechnet den
 * Zwischenspeicher um (ClockRepository.load()), das Handy liest danach neu und gibt den Stand an die
 * Uhr. Android meldet den Wechsel nicht als Änderung des Kalenders (Emulator, 30.12.2026); ohne das
 * hier standen alle Termine bis zum nächsten Abruf um den Zeitunterschied falsch.
 */
class ZoneChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_TIMEZONE_CHANGED) ClockRepository.refreshNow(context, sync = false)
    }
}
