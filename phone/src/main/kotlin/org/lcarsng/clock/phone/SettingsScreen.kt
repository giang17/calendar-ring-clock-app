package org.lcarsng.clock.phone

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.lcarsng.clock.calendar.CalendarColors
import org.lcarsng.clock.calendar.source.CalendarChoice
import org.lcarsng.clock.calendar.source.DeviceCalendar
import org.lcarsng.clock.calendar.source.PhoneCalendars
import org.lcarsng.clock.data.CalendarSettings
import org.lcarsng.clock.data.PhoneCalendarSource
import org.lcarsng.clock.face.Antonio
import org.lcarsng.clock.face.ClockPalette
import org.lcarsng.clock.face.ClockTexts

/**
 * Beispiel-Kalender für Bildschirmfotos der Einstellungen (Debug, Intent demo): die sechs der Site
 * mit üblichen Farben von Google Calendar, ohne echte Konten.
 */
internal object DemoCalendars {
    private const val ACCOUNT = "you@example.org"
    // Namen auf Deutsch, wenn die App deutsch spricht (Bilder für README und Store, 29.11.2026).
    private val de get() = java.util.Locale.getDefault().language == "de"
    private fun t(en: String, deText: String) = if (de) deText else en
    val devices get() = listOf(
        DeviceCalendar(1, t("Duty roster", "Dienstplan"), ACCOUNT, "com.google", 0xFFFBE983.toInt(), "Europe/Berlin"),
        DeviceCalendar(2, t("Personal", "Privat"), ACCOUNT, "com.google", 0xFF9A9CFF.toInt(), "Europe/Berlin"),
        DeviceCalendar(3, t("Vacation", "Urlaub"), ACCOUNT, "com.google", 0xFFFFAD46.toInt(), "Europe/Berlin"),
        DeviceCalendar(4, t("Holidays in Germany", "Feiertage in Deutschland"), ACCOUNT, "com.google", 0xFF16A765.toInt(), "Europe/Berlin"),
        DeviceCalendar(5, t("Moon phases", "Mondphasen"), ACCOUNT, "com.google", 0xFFCABDBF.toInt(), "Europe/Berlin"),
        DeviceCalendar(6, t("School holidays", "Schulferien"), ACCOUNT, "com.google", 0xFF4986E7.toInt(), "UTC"),
        DeviceCalendar(7, t("Week numbers", "Kalenderwochen"), ACCOUNT, "com.google", 0xFFB99AFF.toInt(), "Europe/Berlin", visible = false, synced = false),
    )
    val choices: List<CalendarChoice>
        get() = PhoneCalendars.merge(devices, emptyMap()).map {
            when (it.id) {
                1L -> it.copy(duty = true)
                5L -> it.copy(timeFromTitle = true)
                6L -> it.copy(titleCut = t(" Bavaria", " Bayern"))
                else -> it
            }
        }
}

/**
 * Erklärung vor der Abfrage des Rechts READ_CALENDAR und Knopf dazu (Plan 2026-11-29 Datenquelle,
 * Abschnitt 4): in der Liste der Uhr und in den Einstellungen, solange das Recht fehlt. Fragt das
 * System nicht mehr (blocked), führt der Knopf in die App-Einstellungen.
 */
@Composable
internal fun CalendarAccessCard(access: CalendarAccess, palette: ClockPalette, modifier: Modifier = Modifier) {
    val texts = ClockTexts.of()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(texts.calendarAccessExplain, style = TextStyle(fontSize = 16.sp, color = palette.text))
        val label = if (access.blocked) texts.openAppSettings else texts.allowCalendarAccess
        Row { Pill(label, palette, filled = true, tab = true, description = label, role = Role.Button) { access.request() } }
    }
}

/**
 * Einstellungen der Handy-App (Plan 2026-11-29 Datenquelle, Phase 2): die Kalender des Systems je Konto (die Android nicht
 * abgleicht, zuletzt und ausgegraut mit Hinweis, UnsyncedRow; ausgeblendete sind aus) — an/aus,
 * aufgeklappt Farbe aus der LCARS-Farbtafel (CalendarColors), Dienst (höchstens einer) und unter
 * „Mehr“ Titel kürzen und Uhrzeit aus dem Titel. Jede Änderung wird sofort gespeichert
 * (CalendarSettings); beim Verlassen (zurück oder App in den Hintergrund) liest die App neu (onApply). Aufbau wie die Uhr: Gruppen in Rahmen auf
 * der Kartenfläche. Nur die Gruppen: Grund und Platz gibt PhoneClockScreen (hochkant der ganze
 * Bildschirm, quer rechts neben der Uhr).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsScreen(
    background: Color,
    access: CalendarAccess,
    demo: Boolean,
    openAt: Int = -1,
    startMore: Boolean = false,
    onApply: () -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val texts = ClockTexts.of()
    val settings = remember { CalendarSettings(context) }
    val colors = LocalPhoneColors.current
    val palette = remember(background, colors) {
        ClockPalette(background = background, frame = colors.accent, text = colors.text, marks = CalendarColors.marks.mapValues { Color(it.value) })
    }

    var devices by remember { mutableStateOf<List<DeviceCalendar>?>(null) }
    var choices by remember { mutableStateOf<List<CalendarChoice>>(emptyList()) }
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    var more by rememberSaveable { mutableStateOf(startMore) }

    // Die Kalender des Systems lesen; neu, sobald das Recht da ist und bei jeder Rückkehr (in der
    // Kalender-App kann inzwischen ein Kalender eingeschaltet worden sein).
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumes++
        // Verlässt man die Einstellungen — zurück oder aus der App heraus —, gelten sie: neu lesen.
        // (29.11.2026: nur „zurück“ las neu; wer mit der Home-Taste ging, behielt den alten Stand.)
        onPauseOrDispose { onApply() }
    }
    LaunchedEffect(access.permitted, demo, resumes) {
        if (demo) {
            devices = DemoCalendars.devices
            choices = DemoCalendars.choices
            if (resumes <= 1) open = DemoCalendars.devices.getOrNull(openAt)?.id
        } else if (access.permitted) {
            val read = withContext(Dispatchers.IO) {
                runCatching {
                    val d = PhoneCalendarSource.calendars(context)
                    d to settings.choices(d)
                }.getOrNull()
            }
            // Antwortet der Kalender des Systems nicht, bleibt stehen, was da ist.
            devices = read?.first ?: devices ?: emptyList()
            if (read != null) choices = read.second
        } else {
            devices = null
        }
    }

    // Knopf „Synchronisieren“ an einem Kalender ohne Abgleich: SYNC_EVENTS einschalten (einzige
    // Änderung der App am Kalender), danach ist er gewählt. Das Schreibrecht wird erst hier gefragt.
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<DeviceCalendar?>(null) }
    fun enable(d: DeviceCalendar) {
        scope.launch {
            val (list, next) = withContext(Dispatchers.IO) {
                if (!PhoneCalendarSource.enableSync(context, d)) return@withContext null
                val list = runCatching { PhoneCalendarSource.calendars(context) }.getOrNull() ?: return@withContext null
                list to settings.choices(list).map { if (it.id == d.id) it.copy(on = true) else it }.also(settings::save)
            } ?: return@launch
            devices = list
            choices = next
            open = null
        }
    }
    val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val d = pending
        pending = null
        if (granted && d != null) enable(d)
    }
    fun sync(d: DeviceCalendar) {
        if (demo) return
        if (PhoneCalendarSource.canWrite(context)) enable(d) else {
            pending = d
            writeLauncher.launch(Manifest.permission.WRITE_CALENDAR)
        }
    }

    fun update(next: List<CalendarChoice>) {
        choices = next
        if (!demo) settings.save(next)
    }

    fun change(id: Long, f: (CalendarChoice) -> CalendarChoice) = update(choices.map { if (it.id == id) f(it) else it })

    val heading = TextStyle(fontFamily = Antonio, fontSize = 18.sp, color = palette.frame)
    val hint = TextStyle(fontSize = 14.sp, color = palette.text.copy(alpha = 0.7f))
    val gap = 8.dp

    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        Group(fill = CARD_BG) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("‹", palette, description = texts.back) { onBack() }
                Text(texts.settingsHeading, style = TextStyle(fontFamily = Antonio, fontSize = 22.sp, color = palette.frame))
            }
        }
        Group(Modifier.weight(1f), fill = CARD_BG, align = Alignment.TopStart) {
            LazyColumn(Modifier.fillMaxSize()) {
                item { Text(texts.calendars, style = heading, modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 4.dp)) }
                val list = devices
                if (list == null) {
                    item { CalendarAccessCard(access, palette, Modifier.padding(4.dp)) }
                } else if (list.isEmpty()) {
                    item { Text(texts.noPhoneCalendars, style = heading.copy(fontSize = 16.sp, color = palette.frame.copy(alpha = 0.8f)), modifier = Modifier.padding(4.dp)) }
                }
                list?.groupBy { it.account }?.forEach { (account, calendars) ->
                    item(key = "account:$account") {
                        Text(
                            account, style = hint, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
                        )
                    }
                    // Erst die Kalender, die Android abgleicht; die übrigen ausgegraut mit Hinweis.
                    calendars.filter { it.synced }.forEach { d ->
                        val c = choices.firstOrNull { it.id == d.id } ?: return@forEach
                        item(key = d.id) {
                            CalendarRow(d, c, open == d.id, more || c.titleCut.isNotEmpty() || c.timeFromTitle, palette, texts, heading, hint,
                                onOpen = { open = if (open == d.id) null else d.id },
                                onMore = { more = !more },
                                onChange = { f -> change(d.id, f) },
                                onDuty = { on -> update(PhoneCalendars.setDuty(choices, d.id, on)) },
                            )
                        }
                    }
                    calendars.filter { !it.synced }.forEach { d ->
                        item(key = d.id) {
                            UnsyncedRow(d, open == d.id, palette, texts, heading, hint, onSync = { sync(d) }) { open = if (open == d.id) null else d.id }
                        }
                    }
                }
            }
        }
    }
}

/** Ein Kalender: Farbe, Name, Schalter; aufgeklappt Farbe, Dienst und unter „Mehr“ die Sonderregeln. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarRow(
    device: DeviceCalendar,
    choice: CalendarChoice,
    open: Boolean,
    more: Boolean,
    palette: ClockPalette,
    texts: ClockTexts,
    heading: TextStyle,
    hint: TextStyle,
    onOpen: () -> Unit,
    onMore: () -> Unit,
    onChange: ((CalendarChoice) -> CalendarChoice) -> Unit,
    onDuty: (Boolean) -> Unit,
) {
    val color = palette.mark(choice.color)
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (open) color.copy(alpha = 0.16f) else Color.Transparent),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(6.dp).height(40.dp).clip(RoundedCornerShape(3.dp)).background(color).alpha(if (choice.on) 1f else 0.4f))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).alpha(if (choice.on) 1f else 0.5f)) {
                Text(device.name, style = TextStyle(fontSize = 16.sp, color = palette.text), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (choice.duty) Text(texts.duty, style = heading.copy(fontSize = 15.sp, color = color))
            }
            Spacer(Modifier.width(12.dp))
            OnOff(choice.on, palette, device.name) { on -> onChange { it.copy(on = on) } }
        }
        if (open) {
            Column(Modifier.fillMaxWidth().padding(start = 22.dp, end = 8.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(texts.color, style = heading.copy(fontSize = 15.sp))
                // 10 Farben: bei 508 dp Breite (moto g85) in einer Zeile, schmaler in zwei.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CalendarColors.marks.keys.forEach { name ->
                        val chosen = name == choice.color
                        Box(
                            Modifier
                                .size(36.dp)
                                .then(if (chosen) Modifier.border(2.dp, palette.text, CircleShape) else Modifier)
                                .padding(5.dp)
                                .clip(CircleShape)
                                .background(palette.mark(name))
                                .semantics { contentDescription = name }
                                .selectable(selected = chosen, role = Role.RadioButton) { onChange { it.copy(color = name) } },
                        )
                    }
                }
                Row { Pill(texts.duty, palette, filled = choice.duty, tab = true, description = texts.duty, role = Role.Switch) { onDuty(!choice.duty) } }
                Text(texts.dutyExplain, style = hint)
                if (!more) {
                    Row { Pill(texts.more, palette, tab = true, description = texts.more, role = Role.Button) { onMore() } }
                } else {
                    Text(texts.titleCut, style = heading.copy(fontSize = 15.sp))
                    var cut by remember(device.id) { mutableStateOf(choice.titleCut) }
                    BasicTextField(
                        value = cut,
                        onValueChange = { v ->
                            cut = v
                            onChange { it.copy(titleCut = v) }
                        },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 16.sp, color = palette.text),
                        cursorBrush = SolidColor(palette.frame),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .clip(GROUP_SHAPE)
                            .border(1.5.dp, palette.frame, GROUP_SHAPE)
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .semantics { contentDescription = texts.titleCut },
                    )
                    Text(texts.titleCutExplain, style = hint)
                    Row {
                        Pill(texts.timeFromTitle, palette, filled = choice.timeFromTitle, tab = true, description = texts.timeFromTitle, role = Role.Switch) {
                            onChange { it.copy(timeFromTitle = !it.timeFromTitle) }
                        }
                    }
                    Text(texts.timeFromTitleExplain.format(device.timeZone.ifEmpty { "UTC" }), style = hint)
                }
            }
        }
    }
}

/**
 * Ein Kalender, den Android nicht abgleicht (SYNC_EVENTS = 0): ausgegraut mit „NOT SYNCED“, ohne
 * Schalter — seine Termine liegen nicht auf dem Handy. Tippen erklärt das und zeigt den Knopf
 * „SYNC“, der den Abgleich einschaltet (onSync; User 29.11.2026, Plan Abschnitt 8 Frage 5).
 */
@Composable
private fun UnsyncedRow(
    device: DeviceCalendar,
    open: Boolean,
    palette: ClockPalette,
    texts: ClockTexts,
    heading: TextStyle,
    hint: TextStyle,
    onSync: () -> Unit,
    onOpen: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 4.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(6.dp).height(40.dp).clip(RoundedCornerShape(3.dp)).border(1.dp, palette.frame.copy(alpha = 0.4f), RoundedCornerShape(3.dp)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(device.name, style = TextStyle(fontSize = 16.sp, color = palette.text.copy(alpha = 0.5f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(texts.notSynced, style = heading.copy(fontSize = 15.sp, color = palette.frame.copy(alpha = 0.7f)))
            }
        }
        if (open) {
            Column(Modifier.padding(start = 18.dp, top = 6.dp, end = 8.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(texts.notSyncedExplain, style = hint)
                Row { Pill(texts.syncCalendar, palette, filled = true, tab = true, description = texts.syncCalendar, role = Role.Button) { onSync() } }
            }
        }
    }
}

/** Schalter an/aus in den Farben der Uhr: an = gefüllt in der Rahmenfarbe, Knopf rechts. */
@Composable
private fun OnOff(on: Boolean, palette: ClockPalette, description: String, onChange: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier
            .width(52.dp)
            .height(28.dp)
            .clip(shape)
            .background(if (on) palette.frame else CARD_BG)
            .then(if (on) Modifier else Modifier.border(1.5.dp, palette.frame.copy(alpha = 0.6f), shape))
            .semantics { contentDescription = description }
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .padding(4.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(20.dp).clip(CircleShape).background(if (on) LocalPhoneColors.current.onAccent else palette.frame.copy(alpha = 0.6f)))
    }
}
