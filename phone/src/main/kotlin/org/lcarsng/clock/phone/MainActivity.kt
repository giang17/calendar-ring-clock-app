package org.lcarsng.clock.phone

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.lcarsng.clock.calendar.CalendarColors
import org.lcarsng.clock.data.ClockRepository
import org.lcarsng.clock.data.clockConfig
import org.lcarsng.clock.trip.TripLive
import org.lcarsng.clock.phone.widget.ClockWidget
import org.lcarsng.clock.data.DemoDay
import org.lcarsng.clock.data.ShowcaseDay
import org.lcarsng.clock.data.PhoneCalendarSource
import org.lcarsng.clock.data.Status
import org.lcarsng.clock.data.Wall
import org.lcarsng.clock.data.statusNote
import org.lcarsng.clock.face.Antonio
import org.lcarsng.clock.face.Clock
import org.lcarsng.clock.face.ClockFace
import org.lcarsng.clock.face.ClockGeometry
import org.lcarsng.clock.face.ClockLogo
import org.lcarsng.clock.face.ClockPalette
import org.lcarsng.clock.face.ClockTexts
import org.lcarsng.clock.face.ClockView
import org.lcarsng.clock.face.Entry
import org.lcarsng.clock.face.LogoTone
import org.lcarsng.clock.face.SpiralAllDay
import org.lcarsng.clock.face.SpiralFace
import org.lcarsng.clock.face.SpiralZoom
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale

/**
 * Schrift der Uhr auf dem Handy: das 1,4-Fache der Web-Uhr wie am Handgelenk (Wahl des Users
 * am 26.11.2026, Variante B der Matrix docs/theme/2026-11-26_uhr-handy-varianten.png im
 * Workspace; ×1 wäre bei 6,5 cm Uhr für die kleinen Zeilen nur etwa 1,4 mm hoch). Der Grund
 * war dort schwarz; seit demselben Abend die Kartenfläche CARD_BG wie die übrigen Kästen.
 */
const val FONT_SCALE = 1.4f

/** Höhe des Bildzeichens wie auf der Uhr (Kreis R = 190), Wahl des Users 27.11.2026. */
const val LOGO_SIZE = 60.0

/** Grund der Uhr per Intent bg: space = --lcars-space des Web, black = Schwarz (Vorgabe: CARD_BG). */
private val SPACE = Color(0xFF001B33)

/**
 * Die Uhr auf dem Handy (#94). Phase 2: über der Uhr die Ansicht (24 h, 12 h, 1 h) und Minus,
 * Plus, ↺ wie im Web (`/calendar/clock`); darunter die Termine des Tags. Tippen auf einen
 * Eintrag in der Uhr oder in der Liste wählt ihn: in der Uhr hervorgehoben, in der Liste
 * aufgeklappt mit den Zeilen einer Fahrt (Entry.lines). ↺ kehrt zu jetzt zurück und holt neu.
 * Querformat: die Uhr links, Leiste und Liste rechts.
 *
 * Seit 04.12.2026 der vierte Reiter SPIRAL: statt des Rings die Spirale (fünf Tage um heute, bis 13.12.2026 die Woche) (SpiralFace, wie
 * die zweite Seite der Uhr). Ein Tippen auf die Uhrzeit in der Mitte wechselt im Kreis zwischen
 * fünf Tagen, drei Tagen und dem Tag in 6-h-Windungen, Minus und Plus schieben die Spirale einen Tag zurück oder vor, ↺ zurück um heute
 * (seit 05.12.2026); Tippen auf einen Eintrag wählt ihn, die Liste zeigt dann seinen Tag (sonst
 * heute, verschoben mit Minus und Plus).
 *
 * Für Bildschirmfotos per Intent: now (Wanduhrzeit, z. B. 2026-11-24T13:20, hält die Zeit
 * an), view (24, 12, 1), page (spiral: mit der Spirale beginnen), zoom (3: drei Tage, 1: der Tag in 6-h-Windungen statt der
 * fünf Tage), scale (Schrift, Vorgabe FONT_SCALE), bg (space, black statt der
 * Kartenfläche), logo (marktext: mit Marke wie bis 29.11.2026); nur im Debug-Build demo (Beispieltag DemoDay statt der Termine), select
 * (Titel eines Eintrags, der gewählt erscheint) und screen = settings (Einstellungen, mit demo die
 * Beispiel-Kalender; open = Platz des aufgeklappten Kalenders, more = erweiterte Felder) und colors
 * (fixed, surface, accent: andere Farben zum Vergleich, PhoneColors.of).
 *
 * Seit 29.11.2026 (Plan Datenquelle, Phase 2) kommen die Termine aus dem Kalender des Handys; das
 * Zahnrad in der Leiste öffnet die Einstellungen (SettingsScreen: Quelle, Kalender, Farben, Dienst).
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val extras = intent.extras
        // Farben aus dem Hintergrundbild, hell oder dunkel wie das System (User 01.12.2026); nur Debug
        // colors = fixed, surface, accent, dark, lightA, lightC zum Vergleich.
        val fixed = PhoneColors.of(this, if (BuildConfig.DEBUG) extras?.getString("colors") else null)
        // Symbole in Status- und Navigationsleiste passend zum Grund (hell: dunkle Symbole).
        val bars = if (fixed.light) {
            SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        } else {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        super.onCreate(savedInstanceState)
        ClockRepository.schedule(this)
        // Live Update einer Fahrt (#2 Phase 4) nur ohne gekoppelte Uhr: dann nach dem Recht für
        // Hinweise fragen (das System fragt nach zwei Absagen nicht mehr). Nur im Debug-Build:
        // demoTrip, eine ausgedachte Fahrt ab jetzt + 1 Minute wie auf der Uhr, auch sie nur ohne Uhr.
        val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { TripLive.update(this) }
        val demoTrip = BuildConfig.DEBUG && extras?.getBoolean("demoTrip", false) == true
        lifecycleScope.launch {
            val live = clockConfig.liveTrips(this@MainActivity)
            if (live && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (demoTrip) TripLive.plan(this@MainActivity, if (live) listOf(DemoDay.trip(Wall.now())) else emptyList(), demo = true)
        }
        val fixedNow = extras?.getString("now")?.let { LocalDateTime.parse(it).toEpochSecond(ZoneOffset.UTC) }
        // Startansicht 12 h (User 27.11.2026, überall in der Uhr; bis dahin 24 h).
        val startView = when (extras?.getInt("view", 12)) {
            24 -> ClockView.DAY
            1 -> ClockView.HOUR
            else -> ClockView.HALF
        }
        val startSpiral = extras?.getString("page") == "spiral"
        val startZoom = when (extras?.getInt("zoom", 5)) {
            3 -> SpiralZoom.THREE_DAYS
            1 -> SpiralZoom.DAY
            else -> SpiralZoom.FIVE_DAYS
        }
        val scale = extras?.getFloat("scale", FONT_SCALE) ?: FONT_SCALE
        val background = when (extras?.getString("bg")) {
            "space" -> SPACE
            "black" -> Color.Black
            else -> fixed.card
        }
        val base = if (background == fixed.card) fixed else fixed.copy(outer = background)
        val colors = if (BuildConfig.DEBUG) base.copy(ink = PhoneColors.ink(base, extras?.getString("ink"))) else base
        // showcase: der ausgedachte Tag für README und Store (ShowcaseDay) statt DemoDay.
        val showcase = BuildConfig.DEBUG && extras?.getBoolean("showcase", false) == true
        val demo = showcase || BuildConfig.DEBUG && extras?.getBoolean("demo", false) == true
        val select = if (BuildConfig.DEBUG) extras?.getString("select") else null
        // Ohne Marke wie auf der Uhr (User 29.11.2026, Variante A2); bis dahin Bildzeichen mit
        // Schriftzug (27.11.2026). logo = marktext für Vergleiche.
        val logo = if (extras?.getString("logo") == "marktext") ClockLogo.MARK_TEXT else ClockLogo.NONE
        // Nur Debug, für Bildschirmfotos: screen = settings öffnet die Einstellungen, open = Platz des
        // aufgeklappten Kalenders, more = mit den erweiterten Feldern.
        val startSettings = BuildConfig.DEBUG && extras?.getString("screen") == "settings"
        val openAt = if (BuildConfig.DEBUG) extras?.getInt("open", -1) ?: -1 else -1
        val more = BuildConfig.DEBUG && extras?.getBoolean("more", false) == true
        // Nur Debug, für Bildschirmfotos des Widgets (#3): widget = showcase zeigt dort den
        // ausgedachten Tag (mit now zu fester Zeit), widget = live wieder den Kalender.
        if (BuildConfig.DEBUG) extras?.getString("widget")?.let { ClockWidget.setShowcase(this, it == "showcase", extras.getString("now")) }
        setContent {
            CompositionLocalProvider(LocalPhoneColors provides colors) {
                PhoneApp(fixedNow, startView, scale, background, demo, select, logo, startSettings, openAt, more, showcase, startSpiral, startZoom)
            }
        }
    }
}

/** Das Recht, den Kalender zu lesen: blocked = das System fragt nicht mehr, request fragt bzw. öffnet die App-Einstellungen. */
class CalendarAccess(val permitted: Boolean, val blocked: Boolean, val request: () -> Unit)

/**
 * Die Handy-App: die Uhr (PhoneClockScreen) oder die Einstellungen (SettingsScreen; Quelle und
 * Kalender, Plan 2026-11-29 Datenquelle, Phase 2). Hier liegt die Abfrage des Rechts READ_CALENDAR:
 * erst die Erklärung in der App (CalendarAccessCard), dann fragt das System.
 */
@Composable
fun PhoneApp(
    fixedNow: Long?,
    startView: ClockView,
    scale: Float,
    background: Color,
    demo: Boolean,
    select: String? = null,
    logo: ClockLogo = ClockLogo.NONE,
    startSettings: Boolean = false,
    openAt: Int = -1,
    more: Boolean = false,
    showcase: Boolean = false,
    startSpiral: Boolean = false,
    startZoom: SpiralZoom = SpiralZoom.FIVE_DAYS,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val repository = remember { ClockRepository.get(context) }
    val scope = rememberCoroutineScope()
    var settingsOpen by rememberSaveable { mutableStateOf(startSettings) }
    var permitted by remember { mutableStateOf(PhoneCalendarSource.permitted(context)) }
    var blocked by rememberSaveable { mutableStateOf(false) }
    var asked by remember { mutableLongStateOf(0L) }

    fun appSettings() {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permitted = granted
        // Kommt die Absage sofort und ohne dass das System eine Begründung erwartet, fragt es nicht
        // mehr („nicht mehr fragen“): dann führt der Knopf in die App-Einstellungen.
        val silent = !granted && activity?.shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR) == false &&
            System.currentTimeMillis() - asked < 500
        blocked = silent
        if (granted) scope.launch { repository.refresh(force = true) } else if (silent) appSettings()
    }
    // Zurück aus den Einstellungen des Systems: das Recht kann sich geändert haben.
    LifecycleResumeEffect(Unit) {
        permitted = PhoneCalendarSource.permitted(context)
        if (permitted) blocked = false
        onPauseOrDispose { }
    }
    val access = CalendarAccess(permitted, blocked) {
        if (blocked) appSettings() else {
            asked = System.currentTimeMillis()
            launcher.launch(Manifest.permission.READ_CALENDAR)
        }
    }

    val close = { settingsOpen = false }
    // Geänderte Quelle, Kalender oder Farben gelten, sobald man die Einstellungen verlässt.
    val apply = {
        scope.launch {
            repository.load()
            repository.refresh(force = true)
        }
        Unit
    }
    BackHandler(enabled = settingsOpen, onBack = close)
    // Die Einstellungen nehmen hochkant den ganzen Bildschirm, quer den Platz von Leiste und Liste
    // rechts neben der Uhr (User 01.12.2026).
    val settingsPanel: @Composable (Modifier) -> Unit = { m -> SettingsScreen(background, access, demo, openAt, more, apply, close, m) }
    PhoneClockScreen(fixedNow, startView, scale, background, demo, select, logo, access, showcase, settingsPanel.takeIf { settingsOpen }, startSpiral, startZoom) { settingsOpen = true }
}

@Composable
fun PhoneClockScreen(
    fixedNow: Long?,
    startView: ClockView,
    scale: Float,
    background: Color,
    demo: Boolean,
    select: String? = null,
    logo: ClockLogo = ClockLogo.NONE,
    access: CalendarAccess? = null,
    showcase: Boolean = false,
    side: (@Composable (Modifier) -> Unit)? = null,
    startSpiral: Boolean = false,
    startZoom: SpiralZoom = SpiralZoom.FIVE_DAYS,
    onSettings: () -> Unit = {},
) {
    val context = LocalContext.current
    val repository = remember { ClockRepository.get(context) }
    val state by repository.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    var now by remember { mutableLongStateOf(fixedNow ?: Wall.now()) }
    var clockView by rememberSaveable { mutableStateOf(startView) }
    var first by rememberSaveable { mutableStateOf<Long?>(null) }
    // Spirale statt Ring (Reiter SPIRAL) und ihre Zoomstufe; gemerkt wie die Ansicht des Rings.
    var spiral by rememberSaveable { mutableStateOf(startSpiral) }
    var zoom by rememberSaveable { mutableStateOf(startZoom) }
    // Um so viele Tage ist die Spirale verschoben (Minus und Plus, User 05.12.2026); 0 = um heute.
    var shift by rememberSaveable { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<Entry?>(null) }
    // Der Tag, zu dessen laufendem oder nächstem Termin die Liste schon gescrollt hat (#96).
    var scrolledFor by remember { mutableStateOf<Long?>(null) }

    // Beim Öffnen und Zurückkommen: Zwischenspeicher, dann neu holen; offen alle 30 Minuten.
    // Kalender des Handys als Quelle: solange die App offen ist, auch bei jeder Änderung im
    // Kalender des Systems (z. B. nach dem Abgleich auf Wunsch), gebündelt nach 1,5 s.
    LifecycleResumeEffect(access?.permitted) {
        scrolledFor = null
        val job = scope.launch {
            repository.load()
            while (true) {
                repository.refresh()
                delay(30 * 60 * 1000L)
            }
        }
        var changed: Job? = null
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                changed?.cancel()
                changed = scope.launch {
                    delay(1_500)
                    repository.refresh(force = true)
                }
            }
        }
        val observing = access?.permitted == true &&
            runCatching { context.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer) }.isSuccess
        onPauseOrDispose {
            job.cancel()
            changed?.cancel()
            if (observing) context.contentResolver.unregisterContentObserver(observer)
        }
    }
    // Die Zeit läuft: zu jeder vollen Minute neu.
    if (fixedNow == null) {
        LaunchedEffect(Unit) {
            while (true) {
                now = Wall.now()
                delay((60 - now % 60) * 1000)
            }
        }
    }

    val entries = when {
        // Die ausgedachte Woche (Spirale); an ihrem Tag dasselbe wie ShowcaseDay.of().
        showcase -> ShowcaseDay.week(now).first
        demo -> DemoDay.entries(now)
        else -> state.data?.entries ?: emptyList()
    }
    LaunchedEffect(entries, select) {
        if (select != null && selected == null) entries.firstOrNull { it.title == select }?.let { selected = it }
    }

    // Wie setHours() im Web und auf der Uhr: ein gewähltes Fenster bleibt; ist es das
    // laufende, gilt wieder jetzt.
    fun setView(next: ClockView) {
        spiral = false
        if (next == clockView) return
        val start = first?.let { if (next.rolling > 0) it else it - ClockGeometry.mod(it, next.length) }
        clockView = next
        first = if (ClockGeometry.isCurrent(start, now, next)) null else start
    }

    // Minus und Plus: im Ring ein Fenster zurück oder vor, in der Spirale einen Tag (wie der Ring
    // in 24 h, User 05.12.2026; bis dahin zoomten sie, das macht jetzt ein Tippen auf die Mitte).
    fun step(n: Int) {
        if (spiral) {
            shift += n
        } else {
            first = ClockGeometry.stepWindow(first, n, now, clockView)
        }
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun zoomSpiral() {
        zoom = zoom.next()
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun reset() {
        first = null
        shift = 0
        selected = null
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        scope.launch { repository.refresh(force = true, sync = true) }
    }

    // Der Tag der Liste: der des Fensters (rollend: die Zeit, um die es rollt); in der Spirale der
    // Tag des gewählten Eintrags, sonst heute, um shift Tage verschoben.
    val ref = if (spiral) selected?.start ?: (now + shift * 86_400L) else first?.let { it + clockView.rolling } ?: now
    val dayStart = ref - ClockGeometry.mod(ref, 86_400)
    // In 24 h und in der Spirale der ganze Tag, in 12 h und 1 h nur, was das Fenster der Uhr berührt
    // (User 27.11.2026): dieselben Termine wie auf dem Zifferblatt.
    val wholeDay = spiral || clockView == ClockView.DAY
    val windowStart = if (wholeDay) dayStart else first ?: ClockGeometry.currentFirst(now, clockView)
    val windowEnd = if (wholeDay) dayStart + 86_400 else windowStart + clockView.length
    val dayEntries = entriesBetween(entries, windowStart, windowEnd)
    val data = state.data
    // Außerhalb der geladenen Tage: der Zeitraum aus from und to der Antwort (seit 27.11.2026
    // gestern bis 7 Tage voraus, CalendarPayload.deviceWindow()).
    val outside = if (!demo && data != null && data.to > data.from && (dayStart + 86_400 <= data.from || dayStart >= data.to)) {
        loadedDays(data.from, data.to)
    } else {
        null
    }
    val note = if (demo) null else statusNote(state, now)

    val colors = LocalPhoneColors.current
    val palette = remember(background, colors) {
        ClockPalette(background = background, frame = colors.accent, text = colors.text, marks = CalendarColors.marks.mapValues { Color(it.value) }, markInk = colors.ink)
    }
    val listState = rememberLazyListState()
    LaunchedEffect(selected) {
        val index = dayEntries.indexOf(selected)
        if (index >= 0) listState.animateScrollToItem(index + if (note != null) 1 else 0)
    }
    // Heute: Vergangenes gedimmt wie auf der Uhr, und beim Öffnen steht der laufende oder
    // nächste Termin oben; das Vergangene liegt darüber (User 27.11.2026). Einmal je Tag und
    // Rückkehr in die App, damit die Liste dem Wischen nicht jede Minute wegspringt.
    val today = now - ClockGeometry.mod(now, 86_400) == dayStart
    LaunchedEffect(dayStart, dayEntries.size, today) {
        if (!today || selected != null || dayEntries.isEmpty() || scrolledFor == dayStart) return@LaunchedEffect
        val index = dayEntries.indexOfFirst { !isPast(it, now) }.let { if (it < 0) dayEntries.lastIndex else it }
        listState.scrollToItem(index + if (note != null) 1 else 0)
        scrolledFor = dayStart
    }

    // Waagrecht wischen wie − und +: nach links das nächste Fenster (in der Spirale der nächste Tag),
    // nach rechts das vorige, ein Schritt je Wisch (User 30.11. und 05.12.2026). Das Wischen hebt das
    // Tippen auf.
    val swipe = Modifier.pointerInput(Unit) {
        val min = SWIPE_MIN.toPx()
        var dx = 0f
        detectHorizontalDragGestures(
            onDragStart = { dx = 0f },
            onDragEnd = { if (dx <= -min) step(1) else if (dx >= min) step(-1) },
        ) { change, amount ->
            change.consume()
            dx += amount
        }
    }
    val clock: @Composable (Dp) -> Unit = { size ->
        if (spiral) SpiralFace(
            entries = entries,
            now = now,
            zoom = zoom,
            shift = shift,
            palette = palette,
            fontScale = scale,
            selected = selected,
            // Tippen auf einen Eintrag wählt ihn (nochmals: abwählen), daneben hebt es die Wahl auf.
            onTap = { hit -> selected = if (hit == selected) null else hit },
            // Tippen auf die Uhrzeit in der Mitte wechselt fünf Tage, drei Tage und Tag (User 05. und 13.12.2026).
            onCentreTap = ::zoomSpiral,
            onLongPress = ::reset,
            // Ganztägiges als Bögen: auf dem Handy ist Platz (Wahl des Users 05.12.2026).
            allDay = SpiralAllDay.ARC,
            modifier = Modifier.size(size).then(swipe),
        ) else ClockFace(
            entries = entries,
            now = now,
            view = clockView,
            first = first,
            palette = palette,
            fontScale = scale,
            logo = logo,
            logoSize = LOGO_SIZE,
            logoTone = LogoTone.WHITE_SHADED,
            selected = selected,
            // Tippen auf einen Eintrag wählt ihn (nochmals: abwählen); daneben hebt es eine Wahl
            // auf, ohne Wahl wechselt es die Ansicht 24 h → 12 h → 1 h wie auf der Uhr (User 30.11.2026).
            onTap = { hit ->
                when {
                    hit != null -> selected = if (hit == selected) null else hit
                    selected != null -> selected = null
                    else -> setView(clockView.next())
                }
            },
            onLongPress = ::reset,
            modifier = Modifier.size(size).then(swipe),
        )
    }
    val tools: @Composable () -> Unit = {
        Toolbar(clockView, spiral, palette, ::setView, { spiral = true }, ::step, ::reset, onSettings)
    }
    val list: @Composable (Modifier) -> Unit = { modifier ->
        // Ohne das Recht am Kalender: statt der Termine die Erklärung mit dem Knopf zur Abfrage.
        val ask = access?.takeIf { !demo && state.status == Status.NO_PERMISSION }
        DayList(dayEntries, dayStart, if (today) now else null, selected, palette, listState, modifier, note, outside, ask) { e ->
            selected = if (e == selected) null else e
        }
    }

    // Drei Gruppen in Rahmen wie die Uhr im Web (lcars-clock__frame): Leiste, Uhr, Liste; side
    // (die Einstellungen) quer statt Leiste und Liste, hochkant statt allem.
    val gap = 8.dp
    val inset = GROUP_PAD + 1.dp
    // Der ganze Bildschirm in der Fläche der Kästen (Wahl des Users 26.11.2026: „sieht am
    // besten aus“), die Rahmen gliedern ihn.
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(LocalPhoneColors.current.outer)
            .safeDrawingPadding()
            .padding(gap),
    ) {
        val w = maxWidth
        val h = maxHeight
        if (w > h) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                Group(Modifier.fillMaxHeight(), wide = false, fill = palette.background) { clock(h - inset * 2) }
                if (side != null) {
                    side(Modifier.weight(1f).fillMaxHeight())
                } else {
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                        Group(fill = CARD_BG) { tools() }
                        Group(Modifier.weight(1f), fill = CARD_BG) { list(Modifier.fillMaxHeight()) }
                    }
                }
            }
        } else if (side != null) {
            side(Modifier.fillMaxSize())
        } else {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
                Group(fill = CARD_BG) { tools() }
                Group(fill = palette.background) { clock(minOf(w - inset * 2, h * 0.6f)) }
                Group(Modifier.weight(1f), fill = CARD_BG) { list(Modifier.fillMaxHeight()) }
            }
        }
    }
}

/** Mindestweg eines Wischs auf der Uhr, damit ein unruhiges Tippen keinen Schritt auslöst. */
internal val SWIPE_MIN = 48.dp

/** Innenabstand einer Gruppe. */
internal val GROUP_PAD = 6.dp

/**
 * Linie der Rahmen: --lcars-box-border-color des Themes im Standardkontrast (40 % --lcars-blue
 * auf --lcars-space, die ruhige dunkle Linie der Kästen), Rundung wie --lcars-box-radius-wide.
 */
internal val GROUP_LINE: Color @Composable @ReadOnlyComposable get() = LocalPhoneColors.current.line
internal val GROUP_SHAPE = RoundedCornerShape(10.dp)

/** Fläche der Kästen und der Knöpfe (PhoneColors.card, fest die der Uhr aus dem Kern). */
internal val CARD_BG: Color @Composable @ReadOnlyComposable get() = LocalPhoneColors.current.card

/** Eine Gruppe im Rahmen, fill = Fläche; der Inhalt bleibt in den Rundungen (clip). */
@Composable
internal fun Group(
    modifier: Modifier = Modifier,
    wide: Boolean = true,
    fill: Color = Color.Transparent,
    align: Alignment = Alignment.Center,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .then(if (wide) Modifier.fillMaxWidth() else Modifier)
            .clip(GROUP_SHAPE)
            .background(fill)
            .border(1.dp, GROUP_LINE, GROUP_SHAPE)
            .padding(GROUP_PAD),
        contentAlignment = align,
    ) { content() }
}

/** Einträge, die von from bis until (ausschließlich) liegen: ganztägige zuerst, dann nach Beginn. */
private fun entriesBetween(entries: List<Entry>, from: Long, until: Long): List<Entry> {
    return entries.filter { e ->
        if (e.end <= e.start) e.start in from until until else e.end > from && e.start < until
    }.sortedWith(compareBy<Entry> { !it.allDay }.thenBy { it.start }.thenBy { it.end })
}

/** Zeit eines Eintrags in der Liste, bezogen auf den Tag, in der Sprache des Geräts (#98). */
internal fun timeLabel(e: Entry, dayStart: Long, texts: ClockTexts = ClockTexts.of()): String {
    val dayEnd = dayStart + 86_400
    return when {
        e.allDay -> texts.allDay
        e.end <= e.start -> Clock.hhmm(e.start)
        e.start < dayStart && e.end > dayEnd -> texts.allDay
        e.start < dayStart -> texts.until.format(Clock.hhmm(e.end))
        e.end > dayEnd -> texts.from.format(Clock.hhmm(e.start))
        else -> Clock.span(e.start, e.end)
    }
}

/**
 * Leiste über der Uhr: links die Ansichten, rechts Minus, Plus und ↺ — wie im Web die
 * Auswahl neben den Reitern und die Knöpfe oben rechts im Rahmen; die gewählte Ansicht
 * gefüllt, die anderen umrandet.
 */
@Composable
private fun Toolbar(
    current: ClockView,
    spiral: Boolean,
    palette: ClockPalette,
    onView: (ClockView) -> Unit,
    onSpiral: () -> Unit,
    onStep: (Int) -> Unit,
    onReset: () -> Unit,
    onSettings: () -> Unit,
) {
    val texts = ClockTexts.of()
    val (previous, next) = when {
        spiral || current == ClockView.DAY -> texts.previousDay to texts.nextDay
        current == ClockView.HALF -> texts.previousHalf to texts.nextHalf
        else -> texts.previousHour to texts.nextHour
    }
    // Mit dem vierten Reiter passt die Leiste hochkant nur mit schmaleren Knöpfen und engeren
    // Abständen (compact); mit genug Platz (quer, Tablet) bleibt sie, wie sie war.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < TOOLBAR_WIDE
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(ClockView.DAY to "24 H", ClockView.HALF to "12 H", ClockView.HOUR to "1 H").forEach { (v, label) ->
                Pill(label, palette, filled = !spiral && v == current, tab = true, description = texts.view.format(label), compact = compact) { onView(v) }
            }
            Pill(texts.spiral, palette, filled = spiral, tab = true, description = texts.view.format(texts.spiral), compact = compact) { onSpiral() }
            Spacer(Modifier.weight(1f))
            Pill("−", palette, description = previous, compact = compact) { onStep(-1) }
            Pill("+", palette, description = next, compact = compact) { onStep(1) }
            Pill("↺", palette, description = texts.backToNow, compact = compact) { onReset() }
            Pill("⚙", palette, description = texts.settings, compact = compact) { onSettings() }
        }
    }
}

/** Ab dieser Breite hat die Leiste Platz für Knöpfe in voller Breite (4 Reiter, 4 Knöpfe, Abstände). */
private val TOOLBAR_WIDE = 470.dp

/**
 * Knopf der Leisten: filled = gewählt (gefüllt), tab = Schrift wie die Ansichten (sonst größer, für
 * Zeichen). role: Vorgabe Reiter bei tab, sonst Knopf; Role.Switch für einen Schalter (filled = an).
 * compact: schmaler (mindestens 40 dp, weniger Rand) für die volle Leiste der Uhr hochkant.
 */
@Composable
internal fun Pill(
    text: String,
    palette: ClockPalette,
    filled: Boolean = false,
    tab: Boolean = false,
    description: String,
    role: Role = if (tab) Role.Tab else Role.Button,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = GROUP_SHAPE
    Box(
        Modifier
            .defaultMinSize(minWidth = if (compact) 40.dp else 48.dp)
            .height(40.dp)
            .clip(shape)
            .background(if (filled) palette.frame else CARD_BG)
            .then(if (filled) Modifier else Modifier.border(1.5.dp, palette.frame, shape))
            .semantics(mergeDescendants = true) { contentDescription = description }
            .then(
                when (role) {
                    Role.Tab -> Modifier.selectable(selected = filled, role = Role.Tab, onClick = onClick)
                    Role.Switch -> Modifier.toggleable(value = filled, role = Role.Switch) { onClick() }
                    else -> Modifier.clickable(role = role, onClick = onClick)
                },
            )
            .padding(horizontal = if (compact) 5.dp else 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        val color = if (filled) LocalPhoneColors.current.onAccent else palette.frame
        when (text) {
            // Minus und Plus gezeichnet wie im Web: Antonio hat die Zeichen nicht, die
            // Ersatzschrift zeichnet sie neben den Ziffern zu klein.
            "−", "+" -> Canvas(Modifier.size(18.dp)) {
                val w = 2.5.dp.toPx()
                drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), w, StrokeCap.Round)
                if (text == "+") drawLine(color, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), w, StrokeCap.Round)
            }
            // Zahnrad (Einstellungen) und Winkel (zurück) gezeichnet, aus demselben Grund.
            "⚙" -> Canvas(Modifier.size(20.dp)) {
                val r = size.minDimension / 2
                for (i in 0 until 8) {
                    val a = i * Math.PI / 4
                    val dir = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
                    drawLine(color, center + dir * (r * 0.6f), center + dir * r, r * 0.36f)
                }
                drawCircle(color, r * 0.56f, style = Stroke(r * 0.34f))
            }
            "‹" -> Canvas(Modifier.size(18.dp)) {
                val w = 2.5.dp.toPx()
                val x = size.width * 0.3f
                drawLine(color, Offset(size.width * 0.7f, 0f), Offset(x, size.height / 2), w, StrokeCap.Round)
                drawLine(color, Offset(x, size.height / 2), Offset(size.width * 0.7f, size.height), w, StrokeCap.Round)
            }
            // ↺ setzt die Ersatzschrift auf die Grundlinie, also tief: um 3 dp nach oben.
            else -> Text(
                text,
                style = TextStyle(fontFamily = Antonio, fontSize = if (tab) 20.sp else 26.sp, color = color, textAlign = TextAlign.Center),
                modifier = if (tab) Modifier else Modifier.offset(y = (-3).dp),
            )
        }
    }
}

/** Der geladene Zeitraum („THU 26 – FRI 4“), from bis to (ausschließlich) in Wanduhrzeit. */
private fun loadedDays(from: Long, to: Long, locale: Locale = Locale.getDefault()): String =
    "${Clock.day(from, locale)} – ${Clock.day(to - 1, locale)}"

/** Ganz vorbei (ein Zeitpunkt nach seiner Minute), ganztägige erst nach ihrem Tag. */
private fun isPast(e: Entry, now: Long): Boolean = maxOf(e.end, e.start + 60) <= now

/**
 * Termine des Tags; der gewählte aufgeklappt mit seinen Zeilen. now nur heute: Vergangenes
 * dann in der Deckkraft des Vergangenen auf der Uhr (pastOpacity), der gewählte nicht.
 */
@Composable
private fun DayList(
    entries: List<Entry>,
    dayStart: Long,
    now: Long?,
    selected: Entry?,
    palette: ClockPalette,
    state: LazyListState,
    modifier: Modifier,
    note: String?,
    outside: String?,
    ask: CalendarAccess?,
    onSelect: (Entry) -> Unit,
) {
    val hint = TextStyle(fontFamily = Antonio, fontSize = 16.sp, color = palette.frame.copy(alpha = 0.8f))
    LazyColumn(modifier.fillMaxWidth(), state = state) {
        if (note != null) {
            item { Text(note, style = hint, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) }
        }
        if (ask != null) {
            item { CalendarAccessCard(ask, palette, Modifier.padding(10.dp)) }
        } else if (entries.isEmpty()) {
            item {
                Text(
                    ClockTexts.of().let { t -> if (outside != null) t.outsideLoadedDays.format(outside) else t.noAppointments },
                    style = hint, modifier = Modifier.padding(10.dp),
                )
            }
        }
        items(entries) { e ->
            val color = palette.mark(e.mark)
            val open = e == selected
            val dim = now != null && !open && isPast(e, now)
            Row(
                Modifier
                    .fillMaxWidth()
                    .alpha(if (dim) palette.pastOpacity else 1f)
                    .background(if (open) color.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable { onSelect(e) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Box(Modifier.width(6.dp).height(40.dp).clip(RoundedCornerShape(3.dp)).background(color))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(timeLabel(e, dayStart), style = TextStyle(fontFamily = Antonio, fontSize = 18.sp, color = palette.frame))
                    // Zugeklappt höchstens zwei Zeilen, dann „…“ (#96: mit einer Zeile ohne overflow brach
                    // Compose am letzten ganzen Wort ab, „… nach“ ohne Ziel).
                    Text(
                        e.title, style = TextStyle(fontSize = 16.sp, color = palette.text),
                        maxLines = if (open) 4 else 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (open) {
                        e.lines.forEach { (time, text) ->
                            Row(Modifier.padding(top = 4.dp)) {
                                Text(time, style = TextStyle(fontFamily = Antonio, fontSize = 16.sp, color = palette.frame), modifier = Modifier.width(52.dp))
                                Text(text, style = TextStyle(fontSize = 15.sp, color = palette.text.copy(alpha = 0.85f)))
                            }
                        }
                    }
                }
            }
        }
    }
}
