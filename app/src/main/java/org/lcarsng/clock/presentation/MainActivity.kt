package org.lcarsng.clock.presentation

import android.Manifest
import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.wear.ambient.AmbientLifecycleObserver
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.lcarsng.clock.BuildConfig
import org.lcarsng.clock.calendar.CalendarColors
import org.lcarsng.clock.calendar.Journey
import org.lcarsng.clock.calendar.Leg
import org.lcarsng.clock.calendar.Trips
import org.lcarsng.clock.complication.Complications
import org.lcarsng.clock.complication.DemoExtra
import org.lcarsng.clock.data.ClockRepository
import org.lcarsng.clock.data.DemoDay
import org.lcarsng.clock.data.ShowcaseDay
import org.lcarsng.clock.data.Status
import org.lcarsng.clock.data.Wall
import org.lcarsng.clock.data.WatchCalendarSource
import org.lcarsng.clock.data.statusNote
import org.lcarsng.clock.face.CardBackground
import org.lcarsng.clock.face.Clock
import org.lcarsng.clock.face.ClockFace
import org.lcarsng.clock.face.ClockGeometry
import org.lcarsng.clock.face.ClockLogo
import org.lcarsng.clock.face.ClockPalette
import org.lcarsng.clock.face.ClockView
import org.lcarsng.clock.face.Entry
import org.lcarsng.clock.face.LogoTone
import org.lcarsng.clock.face.NotePlace
import org.lcarsng.clock.presentation.theme.CalendarRingClockTheme
import org.lcarsng.clock.trip.TripLive

/**
 * Schrift der Uhr am Handgelenk: das 1,4-Fache der Web-Uhr (Wahl des Users am 26.11.2026,
 * Variante B der Matrix docs/theme/2026-11-26_uhr-wear-varianten.png; A wie im
 * Web war zu klein, C ×1,7 reichte in die Bögen). Der Grund war dort schwarz; seit demselben
 * Abend die Kartenfläche CardBackground wie am Handy (#94), im Ruhemodus weiter schwarz.
 */
const val FONT_SCALE = 1.4f

/** Drehen der Krone: so viele Pixel je Schritt um eine Länge der Ansicht. */
private const val ROTARY_STEP = 120f

/**
 * Die Uhr (Phase 3, #80): Termine vom Handy (ClockRepository, WatchLink); beim Öffnen und alle
 * 30 Minuten bittet sie das Handy um einen neuen Stand, wenn ihrer älter als 20 Minuten ist.
 *
 * Bedienung: Tippen wechselt die Ansicht 24 h → 12 h → 1 h (wie die Taste H im Web), die
 * Krone blättert um die Länge der Ansicht vor und zurück (wie Plus und Minus), lange
 * drücken holt neu und kehrt zu jetzt zurück. Im Ruhemodus (Ambient) ohne Dimmen und mit
 * gedämpften Farben, neu gezeichnet zu jeder Minute.
 *
 * Für Bildschirmfotos lassen sich per Intent setzen: now (Wanduhrzeit, z. B.
 * 2026-11-24T13:20, hält die Zeit an), view (24, 12, 1), scale, numerals (false),
 * bg (space, black statt der Kartenfläche), dim (false); im Debug-Build demo (Beispieltag
 * DemoDay aus shared, zusätzlich zu den Terminen vom Handy), showcase (ShowcaseDay für README und
 * Store, auch in Widget, Komplikationen und Live Update, ohne Hinweis), demoTrip (Fahrt ab jetzt) und probe
 * (ein Termin zur Wanduhrzeit, Titel probeTitle; nur Widget und Komplikationen, bis der Prozess
 * endet: am force-stop).
 */
class MainActivity : ComponentActivity() {

    private val ambient = mutableStateOf(false)
    private val ambientTick = mutableLongStateOf(0)

    private val ambientObserver = AmbientLifecycleObserver(
        this,
        object : AmbientLifecycleObserver.AmbientLifecycleCallback {
            override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
                ambient.value = true
            }

            override fun onUpdateAmbient() {
                ambientTick.longValue = wallNow()
            }

            override fun onExitAmbient() {
                ambient.value = false
            }
        },
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(ambientObserver)
        ClockRepository.schedule(this)
        // Für das Live Update einer Fahrt (Phase 4); einmal fragen, die Uhr merkt sich die Antwort.
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { TripLive.update(this) }
            .launch(Manifest.permission.POST_NOTIFICATIONS)
        val extras = intent.extras
        // Nur im Debug-Build: eine ausgedachte Fahrt ab jetzt + 1 Minute (Live Update prüfen).
        // Sie geht an das Live Update und an die Uhr (zusätzlich zu den Terminen vom Handy).
        val demo = if (BuildConfig.DEBUG && extras?.getBoolean("demoTrip", false) == true) {
            demoTrip(Wall.now()).also { TripLive.plan(this, listOf(it), demo = true) }
        } else null
        // Nur im Debug-Build: ein ausgedachter Termin einer Stunde zur Wanduhrzeit probe
        // („2026-11-29T07:10“, Titel probeTitle) für Widget und Komplikationen — Zeilen prüfen, die
        // die echten Termine gerade nicht zeigen (28.11.2026: Datum mit „in 11 h 58“ im Widget).
        val probe = if (BuildConfig.DEBUG) extras?.getString("probe")?.let {
            val start = LocalDateTime.parse(it).toEpochSecond(ZoneOffset.UTC)
            Entry(start, start + 3600, mark = "frame", title = extras.getString("probeTitle") ?: "Probe appointment")
        } else null
        // Nur im Debug-Build: der ausgedachte Tag für die Bilder in README und Store (ShowcaseDay)
        // in der App, im Widget, in den Komplikationen und im Live Update der Fahrt. Auf einer Uhr
        // ohne Termine nehmen (Emulator), sonst stehen die echten mit im Bild.
        val showcase = BuildConfig.DEBUG && extras?.getBoolean("showcase", false) == true
        val showcaseLive = if (showcase) ShowcaseDay.of(Wall.now()) else null
        if (demo != null || probe != null || showcaseLive != null) {
            DemoExtra.entries = listOfNotNull(demo, probe) + showcaseLive?.first.orEmpty()
            DemoExtra.calendarOf = listOfNotNull(demo, probe).map { "" } + showcaseLive?.second.orEmpty()
            showcaseLive?.let { TripLive.plan(this, it.first, demo = true) }
            Complications.requestUpdates(this)
        }
        // Nur im Debug-Build: den Rückfall ohne Handy-App erzwingen (Auszug der Uhr mit Hinweis), um
        // ihn auf einer Uhr mit Handy-App zu prüfen; der nächste Stand vom Handy löst ihn wieder ab.
        if (BuildConfig.DEBUG && extras?.getBoolean("fallback", false) == true) {
            lifecycleScope.launch { ClockRepository.get(this@MainActivity).fallbackForDebug() }
        }
        val fixedNow = extras?.getString("now")?.let { LocalDateTime.parse(it).toEpochSecond(ZoneOffset.UTC) }
        val demoDay = if (showcase) {
            ShowcaseDay.of(fixedNow ?: Wall.now()).first
        } else if (BuildConfig.DEBUG && extras?.getBoolean("demo", false) == true) {
            DemoDay.entries(fixedNow ?: Wall.now())
        } else emptyList()
        // Startansicht 12 h (User 27.11.2026, überall in der Uhr; bis dahin 24 h).
        val startView = when (extras?.getInt("view", 12)) {
            24 -> ClockView.DAY
            1 -> ClockView.HOUR
            else -> ClockView.HALF
        }
        val look = Look(
            scale = extras?.getFloat("scale", FONT_SCALE) ?: FONT_SCALE,
            numerals = extras?.getBoolean("numerals", true) ?: true,
            background = when (extras?.getString("bg")) {
                "space" -> Color(0xFF001B33)
                "black" -> Color.Black
                else -> CardBackground
            },
            dim = extras?.getBoolean("dim", true) ?: true,
            // Ohne Marke seit 29.11.2026 (User, Variante A2: Uhrzeit über dem Mittelpunkt, Kästen
            // unten höher); bis dahin Bildzeichen mit Schriftzug (27.11.2026, Variante E). Für
            // Vergleiche per Intent logo = mark | marktext.
            logo = when (extras?.getString("logo")) {
                "mark" -> ClockLogo.MARK
                "marktext" -> ClockLogo.MARK_TEXT
                else -> ClockLogo.NONE
            },
            logoSize = extras?.getFloat("logoSize", LOGO_SIZE) ?: LOGO_SIZE,
            logoTone = when (extras?.getString("logoTone")) {
                "blue" -> LogoTone.BLUE
                "white" -> LogoTone.WHITE
                else -> LogoTone.WHITE_SHADED
            },
            // Nur im Debug-Build: Hinweis erzwingen (Matrix, #97), sonst statusNote.
            note = if (BuildConfig.DEBUG) extras?.getString("note") else null,
            quiet = showcase,
            // Im Stapel unter Uhrzeit bzw. Schritt (Wahl des Users 28.11.2026, Variante B der
            // Matrix docs/theme/2026-11-28_uhr-offline-hinweis-varianten.png, #97).
            notePlace = when (extras?.getString("notePlace")) {
                "a" -> NotePlace.RIM_BOX
                "c" -> NotePlace.RIM_FRAME
                else -> NotePlace.STACK
            },
        )
        setContent {
            CalendarRingClockTheme {
                ClockScreen(fixedNow, startView, look, ambient.value, ambientTick.longValue, listOfNotNull(demo) + demoDay)
            }
        }
    }
}

/**
 * Eine ausgedachte Fahrt wie die vom 24.11.2026, gestaucht: 1 Minute bis zur Abfahrt, Fußweg
 * 1 Minute, Bus 3 Minuten (Vibration 1 Minute vor dem Aussteigen), Fußweg 1 Minute.
 */
private fun demoTrip(now: Long): Entry {
    val t0 = now - now % 60 + 60
    val journey = Journey(
        legs = listOf(
            Leg(t0, t0 + 60, "walk", from = "Home"),
            Leg(t0 + 60, t0 + 240, "ride", "607", "Ramersdorf", "Bonn Hauptbahnhof (ZOB)", "C3"),
            Leg(t0 + 240, t0 + 300, "walk", from = "Destination stop"),
        ),
        to = "Destination",
    )
    return Entry(t0, t0 + 300, mark = "frame", title = "Home » Destination (Bus 607)", segments = Trips.segments(journey), steps = Trips.steps(journey))
}

/** Gestaltung, für die Matrix per Intent änderbar. */
data class Look(
    val scale: Float,
    val numerals: Boolean,
    val background: Color,
    val dim: Boolean,
    /** Marke oben wie bei einer Analoguhr (seit 29.11.2026 aus): Intent logo = mark | marktext, logoSize, logoTone = blue | white. */
    val logo: ClockLogo = ClockLogo.NONE,
    val logoSize: Float = LOGO_SIZE,
    val logoTone: LogoTone = LogoTone.WHITE_SHADED,
    /** Nur Debug: Hinweis erzwingen (Intent note), sonst der aus statusNote. */
    val note: String? = null,
    /** Lage des Hinweises: Intent notePlace = a (RIM_BOX) | b (STACK, Vorgabe) | c (RIM_FRAME). */
    val notePlace: NotePlace = NotePlace.STACK,
    /** Nur Debug (showcase): kein Hinweis zum Stand der Daten. */
    val quiet: Boolean = false,
)

/** Höhe des Bildzeichens in Einheiten der Zeichnung (Kreis R = 190), Wahl des Users 27.11.2026. */
const val LOGO_SIZE = 60f

/** Wanduhrzeit des Geräts: Unix-Zeit plus Abstand der Zeitzone. */
fun wallNow(): Long = Wall.now()

@Composable
fun ClockScreen(fixedNow: Long?, startView: ClockView, look: Look, ambient: Boolean, ambientTick: Long, extra: List<Entry> = emptyList()) {
    val context = LocalView.current.context
    val repository = remember { ClockRepository.get(context) }
    val state by repository.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    var now by remember { mutableLongStateOf(fixedNow ?: wallNow()) }
    var clockView by rememberSaveable { mutableStateOf(startView) }
    var first by rememberSaveable { mutableStateOf<Long?>(null) }
    var rotary by remember { mutableFloatStateOf(0f) }
    val focus = remember { FocusRequester() }

    // Ohne Handy-App liest die Uhr den Auszug des Systems (Plan Datenquelle, Frage 4) und braucht
    // dafür das Recht READ_CALENDAR. Gefragt wird bei jeder Rückkehr, bis eine Antwort kam: läuft
    // gerade ein anderer Dialog (Mitteilungen beim ersten Start), verwirft Android die Frage
    // (Emulator 29.11.2026). Nach einer Antwort, auch Nein, erst beim nächsten Start wieder.
    var calendarAnswered by remember { mutableStateOf(false) }
    val calendarAccess = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Ein verworfener Dialog meldet sich ebenfalls mit „nein“; als Antwort zählt nur ein Ja oder
        // ein Nein, nach dem Android eine Begründung erwartet.
        calendarAnswered = granted ||
            (context as? android.app.Activity)?.shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR) == true
        if (granted) scope.launch { repository.refresh(force = true) }
    }
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumes++
        onPauseOrDispose { }
    }
    LaunchedEffect(state.status, resumes) {
        if (state.status == Status.NO_PHONE_APP && !calendarAnswered && !WatchCalendarSource.permitted(context)) {
            calendarAccess.launch(Manifest.permission.READ_CALENDAR)
        }
    }

    // Beim Öffnen und Zurückkommen: Zwischenspeicher, dann neu holen; offen alle 30 Minuten.
    LifecycleResumeEffect(Unit) {
        val job = scope.launch {
            repository.load()
            while (true) {
                repository.refresh()
                delay(30 * 60 * 1000L)
            }
        }
        onPauseOrDispose { job.cancel() }
    }
    // Die Zeit läuft: zu jeder vollen Minute neu (im Ruhemodus über onUpdateAmbient).
    if (fixedNow == null) {
        LaunchedEffect(ambient) {
            while (!ambient) {
                now = wallNow()
                delay((60 - now % 60) * 1000)
            }
        }
        LaunchedEffect(ambientTick) { if (ambientTick > 0) now = ambientTick }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun step(n: Int) {
        first = ClockGeometry.stepWindow(first, n, now, clockView)
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    // Ansicht wechseln wie setHours() im Web: ein gewähltes Fenster bleibt (in einer festen
    // Ansicht der Umlauf, in dem es beginnt); ist es das laufende, gilt wieder jetzt.
    fun nextView() {
        val next = clockView.next()
        val start = first?.let { if (next.rolling > 0) it else it - ClockGeometry.mod(it, next.length) }
        clockView = next
        first = if (ClockGeometry.isCurrent(start, now, next)) null else start
    }

    val palette = remember(look.background, ambient) {
        val marks = CalendarColors.marks.mapValues { Color(it.value) }
        if (ambient) {
            // Ruhemodus: gedämpft, schwarz, nichts gedimmt (OLED, Einbrennen).
            ClockPalette(
                background = Color.Black,
                frame = Color(0xFFA7D4FF).copy(alpha = 0.6f),
                text = Color(0xFFFEFEFE).copy(alpha = 0.7f),
                hand = Color(0xFFFF3B4F).copy(alpha = 0.8f),
                marks = marks.mapValues { it.value.copy(alpha = 0.55f) },
            )
        } else {
            ClockPalette(background = look.background, marks = marks)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(palette.background)
            .onRotaryScrollEvent { event ->
                if (ambient) return@onRotaryScrollEvent false
                rotary += event.verticalScrollPixels
                while (rotary >= ROTARY_STEP) { step(1); rotary -= ROTARY_STEP }
                while (rotary <= -ROTARY_STEP) { step(-1); rotary += ROTARY_STEP }
                true
            }
            .focusRequester(focus)
            .focusable()
            .pointerInput(ambient) {
                if (!ambient) {
                    detectTapGestures(
                        onTap = { nextView() },
                        onLongPress = {
                            first = null
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            scope.launch { repository.refresh(force = true, sync = true) }
                        },
                    )
                }
            },
    ) {
        ClockFace(
            entries = (state.data?.entries ?: emptyList()) + extra,
            now = now,
            view = if (ambient) ClockView.DAY else clockView,
            first = if (ambient) null else first,
            palette = palette,
            dimPast = look.dim && !ambient,
            fontScale = look.scale,
            numerals = look.numerals,
            modifier = Modifier.fillMaxSize(),
            // Rahmen der Mitte nur wach; im Ruhemodus möglichst wenig Leuchtendes (OLED).
            centreFrames = !ambient,
            logo = look.logo,
            logoSize = look.logoSize.toDouble(),
            logoTone = look.logoTone,
            // Hinweis zum Stand der Daten im Zifferblatt (#97), nur wach.
            note = if (ambient) null else look.note ?: if (look.quiet) null else statusNote(state, now),
            notePlace = look.notePlace,
        )
    }
}
