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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.VerticalPager
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.compose.material3.PagerScaffoldDefaults
import androidx.wear.compose.material3.VerticalPagerScaffold
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.lcarsng.clock.BuildConfig
import org.lcarsng.clock.calendar.CalendarColors
import org.lcarsng.clock.complication.Complications
import org.lcarsng.clock.complication.DemoExtra
import org.lcarsng.clock.data.ClockRepository
import org.lcarsng.clock.data.DemoDay
import org.lcarsng.clock.data.ShowcaseDay
import org.lcarsng.clock.data.Status
import org.lcarsng.clock.data.Wall
import org.lcarsng.clock.data.WatchCalendarSource
import org.lcarsng.clock.data.statusNote
import org.lcarsng.clock.face.Clock
import org.lcarsng.clock.face.ClockFace
import org.lcarsng.clock.face.ClockGeometry
import org.lcarsng.clock.face.ClockLogo
import org.lcarsng.clock.face.ClockPalette
import org.lcarsng.clock.face.ClockView
import org.lcarsng.clock.face.Entry
import org.lcarsng.clock.face.LogoTone
import org.lcarsng.clock.face.NotePlace
import org.lcarsng.clock.face.SpiralFace
import org.lcarsng.clock.face.SpiralZoom
import org.lcarsng.clock.presentation.theme.CalendarRingClockTheme
import org.lcarsng.clock.presentation.theme.WatchColors
import org.lcarsng.clock.trip.StepAlarm
import org.lcarsng.clock.trip.TripLive

/**
 * Schrift der Uhr am Handgelenk: das 1,4-Fache der Web-Uhr (Wahl des Users am 26.11.2026,
 * Variante B der Matrix docs/theme/2026-11-26_uhr-wear-varianten.png; A wie im
 * Web war zu klein, C ×1,7 reichte in die Bögen). Der Grund war dort schwarz; seit demselben
 * Abend die Kartenfläche CardBackground wie am Handy (#94), seit 03.12.2026 der Grund aus dem
 * Farbthema der Uhr (WatchColors), im Ruhemodus weiter schwarz.
 */
const val FONT_SCALE = 1.4f

/** Drehen der Krone: so viele Pixel je Schritt um eine Länge der Ansicht. */
private const val ROTARY_STEP = 120f

/** Seiten der Uhr: der Ring (Startansicht) und, nach links gewischt, die Spirale. */
private const val RING_PAGE = 0
private const val SPIRAL_PAGE = 1

/** Seiten übereinander: Ring und Spirale, darunter die Liste „Coming up“. */
private const val FACE_PAGE = 0
private const val LIST_PAGE = 1

/**
 * Die Uhr (Phase 3, #80): Termine vom Handy (ClockRepository, WatchLink); beim Öffnen und alle
 * 30 Minuten bittet sie das Handy um einen neuen Stand, wenn ihrer älter als 20 Minuten ist.
 *
 * Bedienung: Tippen wechselt die Ansicht 24 h → 12 h → 1 h (wie die Taste H im Web), die
 * Krone blättert um die Länge der Ansicht vor und zurück (wie Plus und Minus), lange
 * drücken holt neu und kehrt zu jetzt zurück. Wischen nach links führt zur Spirale (fünf Tage um heute)
 * (SpiralFace, seit 03.12.2026), Wischen nach rechts zurück zum Ring und vom Ring aus der App. In
 * der Spirale wechselt ein Tippen irgendwo die Stufe im Kreis (fünf Tage, drei Tage, der Tag in
 * 6-h-Windungen), die Krone schiebt sie einen Tag zurück oder vor wie den Ring in 24 h (User 04. und
 * 05.12.2026; Termine sind auf der Uhr nicht wählbar), lange drücken holt neu. Im Ruhemodus (Ambient) immer der Ring in 24 h, ohne Dimmen und mit gedämpften
 * Farben, neu gezeichnet zu jeder Minute; danach wieder die Seite, die offen war.
 *
 * Für Bildschirmfotos lassen sich per Intent setzen: now (Wanduhrzeit, z. B.
 * 2026-11-24T13:20, hält die Zeit an), view (24, 12, 1), page (spiral: mit der Spirale
 * beginnen), zoom (3: drei Tage, 1: der Tag in 6-h-Windungen statt der fünf Tage), scale, numerals (false),
 * bg (space, black statt des Grunds aus dem Farbthema), dim (false); im Debug-Build colors
 * (fixed, phone, black: andere Farben zum Vergleich, WatchColors), demo (Beispieltag
 * DemoDay aus shared, zusätzlich zu den Terminen vom Handy), showcase (ShowcaseDay für README und
 * Store, in der App mit der Woche darum, der Tag auch in Widget, Komplikationen und Live Update,
 * ohne Hinweis), demoTrip (Fahrt ab jetzt) und probe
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
            DemoDay.trip(Wall.now()).also { TripLive.plan(this, listOf(it), demo = true) }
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
            lifecycleScope.launch { StepAlarm.plan(applicationContext) }
        }
        // Nur im Debug-Build: den Rückfall ohne Handy-App erzwingen (Auszug der Uhr mit Hinweis), um
        // ihn auf einer Uhr mit Handy-App zu prüfen; der nächste Stand vom Handy löst ihn wieder ab.
        if (BuildConfig.DEBUG && extras?.getBoolean("fallback", false) == true) {
            lifecycleScope.launch { ClockRepository.get(this@MainActivity).fallbackForDebug() }
        }
        val fixedNow = extras?.getString("now")?.let { LocalDateTime.parse(it).toEpochSecond(ZoneOffset.UTC) }
        // In der App die ganze ausgedachte Woche (Spirale); der Ring zeigt an seinem Tag dasselbe wie of().
        val showcaseWeek = if (showcase) ShowcaseDay.week(fixedNow ?: Wall.now()) else null
        val demoDay = if (showcaseWeek != null) {
            showcaseWeek.first
        } else if (BuildConfig.DEBUG && extras?.getBoolean("demo", false) == true) {
            DemoDay.entries(fixedNow ?: Wall.now())
        } else emptyList()
        // Startansicht 12 h (User 27.11.2026, überall in der Uhr; bis dahin 24 h).
        val startView = when (extras?.getInt("view", 12)) {
            24 -> ClockView.DAY
            1 -> ClockView.HOUR
            else -> ClockView.HALF
        }
        val startPage = if (extras?.getString("page") == "spiral") SPIRAL_PAGE else RING_PAGE
        val startZoom = when (extras?.getInt("zoom", 5)) {
            3 -> SpiralZoom.THREE_DAYS
            1 -> SpiralZoom.DAY
            else -> SpiralZoom.FIVE_DAYS
        }
        // Farben aus dem Farbthema der Uhr (User 03.12.2026, Variante C); nur Debug colors = fixed,
        // phone, black zum Vergleich (WatchColors.of).
        val tones = WatchColors.of(this, if (BuildConfig.DEBUG) extras?.getString("colors") else null)
        val look = Look(
            scale = extras?.getFloat("scale", FONT_SCALE) ?: FONT_SCALE,
            numerals = extras?.getBoolean("numerals", true) ?: true,
            background = when (extras?.getString("bg")) {
                "space" -> Color(0xFF001B33)
                "black" -> Color.Black
                else -> tones.background
            },
            frame = tones.frame,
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
                ClockScreen(
                    fixedNow, startView, look, ambient.value, ambientTick.longValue, listOfNotNull(demo) + demoDay, startPage, startZoom,
                    extraCalendars = listOfNotNull(demo).map { "" } + (showcaseWeek?.second ?: demoDay.map { "" }),
                    startList = extras?.getBoolean("list", false) == true,
                )
            }
        }
    }
}

/** Gestaltung, für die Matrix per Intent änderbar. */
data class Look(
    val scale: Float,
    val numerals: Boolean,
    val background: Color,
    val dim: Boolean,
    /** Rahmen, Ziffern und Zeiten (aus dem Farbthema, WatchColors). */
    val frame: Color = WatchColors.Fixed.frame,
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
fun ClockScreen(
    fixedNow: Long?,
    startView: ClockView,
    look: Look,
    ambient: Boolean,
    ambientTick: Long,
    extra: List<Entry> = emptyList(),
    startPage: Int = RING_PAGE,
    startZoom: SpiralZoom = SpiralZoom.FIVE_DAYS,
    extraCalendars: List<String> = emptyList(),
    startList: Boolean = false,
) {
    val context = LocalView.current.context
    val repository = remember { ClockRepository.get(context) }
    val state by repository.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    var now by remember { mutableLongStateOf(fixedNow ?: wallNow()) }
    var clockView by rememberSaveable { mutableStateOf(startView) }
    var first by rememberSaveable { mutableStateOf<Long?>(null) }
    var rotary by remember { mutableFloatStateOf(0f) }
    // Der Zustand der Seiten lebt außerhalb des Pagers: im Ruhemodus steht nur der Ring da, danach
    // öffnet der Pager wieder auf der Seite, die offen war.
    val pager = rememberPagerState(initialPage = startPage) { 2 }
    // Darunter die Liste „Coming up“ (Wischen nach oben, User 06.12.2026).
    val vertical = rememberPagerState(initialPage = if (startList) LIST_PAGE else FACE_PAGE) { 2 }
    var zoom by rememberSaveable { mutableStateOf(startZoom) }
    // Spirale: um so viele Tage verschoben (Krone, User 05.12.2026; 0 = um heute).
    var shift by rememberSaveable { mutableIntStateOf(0) }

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
    fun step(n: Int) {
        first = ClockGeometry.stepWindow(first, n, now, clockView)
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    // Spirale: Tippen wechselt die Stufe im Kreis (fünf Tage → drei Tage → Tag), die Krone schiebt sie
    // einen Tag zurück oder vor wie den Ring in 24 h (User 05.12.2026); ein Tick je Schritt.
    fun nextZoom() {
        zoom = zoom.next()
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun shiftDays(n: Int) {
        shift += n
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun refreshNow() {
        first = null
        shift = 0
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        scope.launch { repository.refresh(force = true, sync = true) }
    }

    // Ansicht wechseln wie setHours() im Web: ein gewähltes Fenster bleibt (in einer festen
    // Ansicht der Umlauf, in dem es beginnt); ist es das laufende, gilt wieder jetzt.
    fun nextView() {
        val next = clockView.next()
        val start = first?.let { if (next.rolling > 0) it else it - ClockGeometry.mod(it, next.length) }
        clockView = next
        first = if (ClockGeometry.isCurrent(start, now, next)) null else start
    }

    val palette = remember(look.background, look.frame, ambient) {
        val marks = CalendarColors.marks.mapValues { Color(it.value) }
        if (ambient) {
            // Ruhemodus: gedämpft, schwarz, nichts gedimmt (OLED, Einbrennen).
            ClockPalette(
                background = Color.Black,
                frame = look.frame.copy(alpha = 0.6f),
                text = Color(0xFFFEFEFE).copy(alpha = 0.7f),
                hand = Color(0xFFFF3B4F).copy(alpha = 0.8f),
                marks = marks.mapValues { it.value.copy(alpha = 0.55f) },
            )
        } else {
            ClockPalette(background = look.background, frame = look.frame, marks = marks)
        }
    }

    val entries = (state.data?.entries ?: emptyList()) + extra
    val calendarOf = (state.data?.entries ?: emptyList()).indices.map { state.data?.calendarOf?.getOrNull(it) ?: "" } +
        extra.indices.map { extraCalendars.getOrElse(it) { "" } }

    // Die Krone je Seite: Die Seite, die offen ist, holt sich den Fokus selbst (der Pager nimmt ihn
    // beim Wechsel der Seite sonst weg, und die Krone bliebe ohne Wirkung); onStep je ROTARY_STEP
    // Pixel mit +1 (vor) oder −1 (zurück).
    fun Modifier.crown(onStep: (Int) -> Unit): Modifier = this
        .requestFocusOnHierarchyActive()
        .onRotaryScrollEvent { event ->
            if (ambient) return@onRotaryScrollEvent false
            rotary += event.verticalScrollPixels
            while (rotary >= ROTARY_STEP) { onStep(1); rotary -= ROTARY_STEP }
            while (rotary <= -ROTARY_STEP) { onStep(-1); rotary += ROTARY_STEP }
            true
        }
        .focusable()

    // Der Ring: Tippen wechselt die Ansicht, lange drücken holt neu; im Ruhemodus ohne Bedienung.
    val ring = @Composable {
        Box(
            Modifier
                .fillMaxSize()
                .crown { step(it) }
                .pointerInput(ambient) {
                    if (!ambient) {
                        detectTapGestures(onTap = { nextView() }, onLongPress = { refreshNow() })
                    }
                },
        ) {
            ClockFace(
                entries = entries,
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

    Box(
        Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        if (ambient) {
            // Ruhemodus: immer der Ring in 24 h (Wahl des Users 03.12.2026), auch von der Spirale aus.
            ring()
        } else {
            // Oben Ring und Spirale, darunter die Liste „Coming up“ (Wischen nach oben, User
            // 06.12.2026). Die Krone gehört der offenen Seite, nicht dem Pager (sonst wechselte sie
            // die Seite statt die Zeit zu schieben bzw. die Liste zu scrollen).
            VerticalPagerScaffold(
                pagerState = vertical,
                pageIndicatorAnimationSpec = PagerScaffoldDefaults.FadeOutAnimationSpec,
            ) {
                VerticalPager(
                    state = vertical,
                    flingBehavior = PagerScaffoldDefaults.snapWithSpringFlingBehavior(vertical),
                    rotaryScrollableBehavior = null,
                ) { level ->
                    if (level == LIST_PAGE) {
                        ComingUpList(entries, calendarOf, now, palette.background, palette.frame)
                    } else {
                        // Zwei Seiten: Wischen nach links zur Spirale, nach rechts zurück; auf dem Ring gehört
                        // der linke Rand dem System (Wischen nach rechts schließt die App, PagerDefaults
                        // .gestureInclusion). Die Punkte der Seiten erscheinen nur beim Wischen: unten steht die Ziffer.
                        HorizontalPagerScaffold(
                            pagerState = pager,
                            pageIndicatorAnimationSpec = PagerScaffoldDefaults.FadeOutAnimationSpec,
                        ) {
                            HorizontalPager(
                                state = pager,
                                flingBehavior = PagerScaffoldDefaults.snapWithSpringFlingBehavior(pager),
                            ) { page ->
                                if (page == SPIRAL_PAGE) {
                                    // Die Krone schiebt einen Tag, Tippen wechselt die Stufe im Kreis.
                                    Box(Modifier.fillMaxSize().crown { shiftDays(it) }) {
                                        SpiralFace(
                                            entries = entries,
                                            now = now,
                                            zoom = zoom,
                                            shift = shift,
                                            palette = palette,
                                            dimPast = look.dim,
                                            fontScale = look.scale,
                                            numerals = look.numerals,
                                            modifier = Modifier.fillMaxSize(),
                                            onTap = { nextZoom() },
                                            onLongPress = { refreshNow() },
                                        )
                                    }
                                } else {
                                    ring()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
