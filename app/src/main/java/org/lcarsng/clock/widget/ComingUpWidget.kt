@file:SuppressLint("RestrictedApi")

package org.lcarsng.clock.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.remote.creation.compose.action.rememberPendingIntentAction
import androidx.compose.remote.creation.compose.layout.RemoteAlignment
import androidx.compose.remote.creation.compose.layout.RemoteArrangement
import androidx.compose.remote.creation.compose.layout.RemoteBox
import androidx.compose.remote.creation.compose.layout.RemoteColumn
import androidx.compose.remote.creation.compose.layout.RemoteComposable
import androidx.compose.remote.creation.compose.layout.RemoteRow
import androidx.compose.remote.creation.compose.layout.RemoteText
import androidx.compose.remote.creation.compose.modifier.RemoteModifier
import androidx.compose.remote.creation.compose.modifier.background
import androidx.compose.remote.creation.compose.modifier.clickable
import androidx.compose.remote.creation.compose.modifier.fillMaxSize
import androidx.compose.remote.creation.compose.modifier.fillMaxWidth
import androidx.compose.remote.creation.compose.modifier.height
import androidx.compose.remote.creation.compose.modifier.padding
import androidx.compose.remote.creation.compose.modifier.width
import androidx.compose.remote.creation.compose.state.RemoteColor
import androidx.compose.remote.creation.compose.state.RemoteInt
import androidx.compose.remote.creation.compose.state.RemoteString
import androidx.compose.remote.creation.compose.state.RemoteTimeVariables
import androidx.compose.remote.creation.compose.state.rc
import androidx.compose.remote.creation.compose.state.rdp
import androidx.compose.remote.creation.compose.state.ri
import androidx.compose.remote.creation.compose.state.rs
import androidx.compose.remote.creation.compose.state.rsp
import androidx.compose.remote.creation.compose.state.selectIfLe
import androidx.compose.remote.creation.compose.state.selectIfLt
import androidx.compose.remote.creation.compose.text.RemoteTextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.glance.wear.AssociateWithGlanceWearWidget
import androidx.glance.wear.GlanceWearWidget
import androidx.glance.wear.GlanceWearWidgetService
import androidx.glance.wear.WearWidgetBrush
import androidx.glance.wear.WearWidgetData
import androidx.glance.wear.WearWidgetDocument
import androidx.glance.wear.color
import androidx.glance.wear.core.WearWidgetParams
import androidx.glance.wear.core.ContainerInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.lcarsng.clock.calendar.CalendarColors
import org.lcarsng.clock.calendar.TripTexts
import org.lcarsng.clock.calendar.Upcoming
import org.lcarsng.clock.complication.Complications
import org.lcarsng.clock.complication.DemoExtra
import org.lcarsng.clock.data.ClockRepository
import org.lcarsng.clock.data.Wall
import org.lcarsng.clock.face.Clock
import org.lcarsng.clock.face.ClockTexts
import org.lcarsng.clock.face.Entry
import org.lcarsng.clock.presentation.MainActivity
import org.lcarsng.clock.presentation.theme.WatchColors

/**
 * Widget „Coming up“ (#93, Phase 4 Teil 2, Wunsch des Users 28.11.2026): was als Nächstes kommt,
 * wie die Kachel der Herzfrequenz ein schneller Blick — oben, was gerade läuft (Fahrt mit dem
 * nächsten Schritt, sonst ein Dienst mit seinem Ende und einem Balken, der sich leert), darunter
 * die nächsten drei Termine, ganz unten Ganztägiges von heute und morgen (Upcoming im Modul
 * calendar). Tippen öffnet die App.
 *
 * Wear Widgets (Glance Wear mit Remote Compose, Alpha): Die App liefert ein Dokument, die Uhr
 * zeichnet es. Die Pixel Watch 5 zeigt SMALL (gemessen 213 × 72 dp) und LARGE, entgegen der
 * Tabelle im Leitfaden zur Umstellung (28.11.2026); an Plätzen für Kacheln eine Kachel
 * (CONTAINER_TYPE_TILE_COMPAT). Wie viel hineinpasst, regelt Budget. Schrift der Uhr: eigene
 * Schriften kennt das Format nicht.
 *
 * Nur ab Wear OS 7 (API 37): Der Dienst ist darunter abgeschaltet (`@bool/coming_up_widget_enabled`).
 * Wear OS 6 bindet ihn als alte Kachel, und Glance Wear 1.0.0-alpha23 beantwortet dort kein
 * onTileRequest (LegacyTileProviderImpl), die Kachel bliebe schwarz (29.11.2026, #4).
 *
 * „in 25 min“ und „5 h 20 left“ rechnet die Uhr selbst weiter (RemoteTimeVariables.epochSecond,
 * minutesUntil). Neu gezeichnet wird nach jedem Abruf (Complications.requestUpdates, etwa alle
 * 30 Minuten) und wenn der Schritt einer Fahrt wechselt (StepAlarm).
 */
class ComingUpWidget : GlanceWearWidget() {

    override suspend fun provideWidgetData(context: Context, params: WearWidgetParams): WearWidgetData {
        val repository = ClockRepository.get(context)
        repository.load()
        val now = Wall.now()
        val data = repository.state.value.data
        val extra = DemoExtra.entries
        val upcoming = Upcoming.of(
            (data?.entries ?: emptyList()) + extra,
            (data?.calendarOf ?: emptyList()) + DemoExtra.calendars(),
            now,
        )
        val budget = Budget.of(params.containerType)
        val texts = ClockTexts.of()
        val tones = WidgetTones(WatchColors.of(context))
        return WearWidgetDocument(background = WearWidgetBrush.color(tones.card)) {
            ComingUp(upcoming, now, budget, texts, tones)
        }
    }

    companion object {
        private const val TAG = "ComingUpWidget"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        /** Nach einem Abruf neu zeichnen lassen, ohne zu warten. */
        fun requestUpdate(context: Context) {
            val app = context.applicationContext
            scope.launch { update(app) }
        }

        /** Neu zeichnen, auch wenn der Schritt einer Fahrt wechselt (StepAlarm); Fehler nur ins Log (Alpha). */
        suspend fun update(context: Context) {
            try {
                ComingUpWidget().triggerUpdateAll(context)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "triggerUpdateAll", e)
            }
        }
    }
}

@AssociateWithGlanceWearWidget(ComingUpWidget::class)
class ComingUpWidgetService : GlanceWearWidgetService() {
    override val widget: GlanceWearWidget = ComingUpWidget()
}

/**
 * Farben wie die App aus dem Farbthema der Uhr (WatchColors, seit 03.12.2026): Grund, Rahmen,
 * Spur des Balkens (20 % Rahmen). Ein neues Farbthema zeigt das Widget beim nächsten Neuzeichnen.
 */
private class WidgetTones(colors: WatchColors) {
    val card = colors.background.toArgb().rc
    val frame = colors.frame.toArgb().rc
    val track = colors.frame.copy(alpha = 0.2f).toArgb().rc
}

private val TEXT = 0xFFFEFEFE.rc
private val DIM = 0xB3FEFEFE.rc

private fun mark(name: String): RemoteColor = (CalendarColors.marks[name] ?: 0xFFA7D4FF).rc

/**
 * Minuten bis target (Wanduhrzeit der App), von der Uhr selbst gezählt: target als echte Unix-Zeit
 * (Wall.toMillis rechnet die Zeitzone heraus) minus epochSecond, aufgerundet. Nur ganze Zahlen:
 * gemessen 28.11.2026 im Emulator (Renderer 1.6.1) zählt epochSecond sekundengenau, mit
 * utcOffsetSeconds lag die Anzeige 2 Minuten daneben, year und dayOfYear ließen die Kachel leer.
 */
private fun minutesUntil(target: Long): RemoteInt =
    ((Wall.toMillis(target) / 1000).toInt().ri - RemoteTimeVariables.epochSecond + 59) / 60

/** „1 h 05“ bzw. „25 min“ („25 phút“) aus Minuten. */
private fun duration(mins: RemoteInt, texts: ClockTexts): RemoteString {
    val h = mins / 60
    val m = mins % 60
    val mm = selectIfLt(m, 10.ri, "0".rs + m.toRemoteString(), m.toRemoteString())
    return selectIfLt(mins, 60.ri, mins.toRemoteString() + " ${texts.minutes}", h.toRemoteString() + " h " + mm)
}

/** Text mit %s um eine Dauer, die die Uhr selbst weiterzählt („in %s“, „noch %s“). */
private fun around(template: String, value: RemoteString): RemoteString =
    template.substringBefore("%s").rs + value + template.substringAfter("%s")

/** „in 25 min“, ab Beginn „now“ (ClockTexts, #98). */
private fun until(target: Long, texts: ClockTexts): RemoteString {
    val mins = minutesUntil(target)
    return selectIfLe(mins, 0.ri, texts.now.rs, around(texts.inTime, duration(mins, texts)))
}

/** „5 h 20 left“ („noch 5 h 20“), am Ende „ends now“ (ClockTexts, #98). */
private fun left(target: Long, texts: ClockTexts): RemoteString {
    val mins = minutesUntil(target)
    return selectIfLe(mins, 0.ri, texts.endsNow.rs, around(texts.left, duration(mins, texts)))
}

/**
 * Platz je Größe in Zeilen (ein Termin = zwei Textzeilen, das Jetzt ebenso), gemessen 28.11.2026
 * auf der Pixel Watch 5 und im Emulator: SMALL zwei, LARGE drei, die Kachel drei und darunter eine
 * Zeile Ganztägiges. Ganztägiges sonst nur, wenn Termine fehlen.
 */
private class Budget(val rows: Int, val allDayLines: Int) {
    companion object {
        fun of(containerType: Int) = when (containerType) {
            ContainerInfo.CONTAINER_TYPE_SMALL -> Budget(2, 0)
            ContainerInfo.CONTAINER_TYPE_LARGE -> Budget(3, 0)
            else -> Budget(3, 1)
        }
    }
}

/** Uhrzeit, an anderen Tagen mit Datum („MON 30 NOV 2026 12:14“). */
private fun whenText(entry: Entry, now: Long): String = Complications.whenText(entry, now)

@RemoteComposable
@Composable
private fun ComingUp(upcoming: Upcoming, now: Long, budget: Budget, texts: ClockTexts, tones: WidgetTones) {
    val open = rememberPendingIntentAction { ctx ->
        PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
    }
    RemoteColumn(
        modifier = RemoteModifier.fillMaxSize().clickable(open),
        verticalArrangement = RemoteArrangement.spacedBy(3.rdp),
        horizontalAlignment = RemoteAlignment.Start,
    ) {
        val current = upcoming.current
        if (current != null) CurrentBlock(current, texts, tones)
        val rows = upcoming.next.take(budget.rows - (if (current != null) 1 else 0))
        rows.forEach { NextRow(it, now, texts, tones) }
        if (current == null && rows.isEmpty()) {
            RemoteText(texts.nothingComingUp.rs, color = DIM, fontSize = 14.rsp)
        }
        // Ganztägiges: eine Zeile ist eine halbe Terminzeile; freie Terminzeilen zählen doppelt.
        val free = budget.rows - rows.size - (if (current != null) 1 else 0) - (if (current == null && rows.isEmpty()) 1 else 0)
        upcoming.allDay.take(budget.allDayLines + 2 * free).forEach { entry ->
            val day = if (entry.start <= now) texts.today else texts.tomorrow
            RemoteText(
                "$day · ${entry.title}".rs, color = DIM, fontSize = 12.rsp,
                maxLines = 1, overflow = RemoteTextOverflow.Ellipsis,
            )
        }
    }
}

@RemoteComposable
@Composable
private fun CurrentBlock(current: Upcoming.Current, texts: ClockTexts, tones: WidgetTones) {
    when (current) {
        is Upcoming.Current.Trip -> {
            val step = current.step
            RemoteColumn(modifier = RemoteModifier.fillMaxWidth()) {
                RemoteText(
                    (step?.text ?: "${TripTexts.of().arrival.uppercase()} ${Clock.hhmm(current.entry.end)}").rs,
                    color = mark(current.entry.mark), fontSize = 15.rsp,
                    maxLines = 1, overflow = RemoteTextOverflow.Ellipsis,
                )
                if (step != null && step.sub.isNotEmpty()) {
                    RemoteText(step.sub.rs, color = DIM, fontSize = 12.rsp, maxLines = 1, overflow = RemoteTextOverflow.Ellipsis)
                }
            }
        }
        is Upcoming.Current.Duty -> {
            val duty = current.entry
            RemoteColumn(
                modifier = RemoteModifier.fillMaxWidth(),
                verticalArrangement = RemoteArrangement.spacedBy(3.rdp),
            ) {
                RemoteText(
                    (texts.dutyUntil.format(Clock.hhmm(duty.end)) + " · ").rs + left(duty.end, texts),
                    color = mark(duty.mark), fontSize = 13.rsp, maxLines = 1, overflow = RemoteTextOverflow.Ellipsis,
                )
                // Balken, der sich bis zum Ende leert: Rest und Abgelaufenes als Gewichte.
                val total = ((duty.end - duty.start) / 60).toInt().coerceAtLeast(1)
                val rest = minutesUntil(duty.end).let { r -> selectIfLt(r, 0.ri, 0.ri, r) }
                RemoteRow(modifier = RemoteModifier.fillMaxWidth().height(4.rdp)) {
                    RemoteBox(modifier = RemoteModifier.weight(rest.toRemoteFloat() + 0.001f).height(4.rdp).background(mark(duty.mark)))
                    RemoteBox(modifier = RemoteModifier.weight((total.ri - rest).toRemoteFloat() + 0.001f).height(4.rdp).background(tones.track))
                }
            }
        }
    }
}

@RemoteComposable
@Composable
private fun NextRow(entry: Entry, now: Long, texts: ClockTexts, tones: WidgetTones) {
    val soon = entry.start - now <= 12 * 3_600
    RemoteRow(
        modifier = RemoteModifier.fillMaxWidth(),
        horizontalArrangement = RemoteArrangement.spacedBy(6.rdp),
        verticalAlignment = RemoteAlignment.CenterVertically,
    ) {
        RemoteBox(modifier = RemoteModifier.width(3.rdp).height(28.rdp).background(mark(entry.mark)))
        RemoteColumn {
            val time = whenText(entry, now).rs
            RemoteText(
                if (soon) time + " · " + until(entry.start, texts) else time,
                color = tones.frame, fontSize = 12.rsp, maxLines = 1,
            )
            RemoteText(
                entry.title.substringBefore(" · ").rs, color = TEXT, fontSize = 14.rsp,
                maxLines = 1, overflow = RemoteTextOverflow.Ellipsis,
            )
        }
    }
}
