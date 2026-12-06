package org.lcarsng.clock.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Text
import org.lcarsng.clock.calendar.CalendarColors
import org.lcarsng.clock.calendar.TripTexts
import org.lcarsng.clock.calendar.Upcoming
import org.lcarsng.clock.face.Antonio
import org.lcarsng.clock.face.Clock
import org.lcarsng.clock.face.ClockTexts
import org.lcarsng.clock.face.Entry
import org.lcarsng.clock.complication.Complications

/** So viele kommende Termine zeigt die Liste (das Widget zeigt je nach Größe zwei oder drei). */
private const val NEXT_COUNT = 10

/** So viele ganztägige Einträge von heute und morgen. */
private const val ALL_DAY_COUNT = 4

private val TEXT = Color(0xFFFEFEFE)
private val DIM = Color(0xB3FEFEFE)

private fun mark(name: String): Color = Color(CalendarColors.marks[name] ?: 0xFFA7D4FF)

/**
 * Was als Nächstes kommt, als Seite der App unter Ring und Spirale (Wischen nach oben, User
 * 06.12.2026): derselbe Inhalt wie das Widget „Coming up“ (Upcoming im Modul calendar) — oben, was
 * gerade läuft (Fahrt mit dem nächsten Schritt, sonst ein Dienst mit Restzeit und Balken), darunter
 * die nächsten Termine, unten Ganztägiges von heute und morgen. Anders als das Widget mit mehr
 * Terminen (NEXT_COUNT) und scrollbar; die Krone scrollt. Zeiten zählen mit now (jede Minute neu).
 */
@Composable
fun ComingUpList(
    entries: List<Entry>,
    calendarOf: List<String>,
    now: Long,
    background: Color,
    frame: Color,
    modifier: Modifier = Modifier,
) {
    val upcoming = Upcoming.of(entries, calendarOf, now, count = NEXT_COUNT, allDayCount = ALL_DAY_COUNT)
    val texts = ClockTexts.of()
    val state = rememberTransformingLazyColumnState()
    // Rand für den runden Bildschirm: oben und unten so viel, dass die erste und letzte Zeile ganz
    // im Kreis stehen, seitlich etwas, damit lange Titel nicht am Rand anstoßen.
    TransformingLazyColumn(
        state = state,
        modifier = modifier.fillMaxSize().background(background),
        contentPadding = PaddingValues(start = 28.dp, end = 22.dp, top = 40.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        val current = upcoming.current
        if (current != null) item { CurrentBlock(current, now, texts, frame) }
        upcoming.next.forEach { entry -> item { NextRow(entry, now, texts, frame) } }
        if (current == null && upcoming.next.isEmpty()) {
            item { Line(texts.nothingComingUp, DIM, 15.sp) }
        }
        upcoming.allDay.forEach { entry ->
            item {
                val day = if (entry.start <= now) texts.today else texts.tomorrow
                Line("$day · ${entry.title}", DIM, 13.sp)
            }
        }
    }
}

@Composable
private fun Line(text: String, color: Color, size: TextUnit, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = TextStyle(color = color, fontSize = size, fontFamily = Antonio),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** „1 h 05“ bzw. „25 min“ aus Minuten (wie das Widget). */
private fun duration(mins: Long, texts: ClockTexts): String =
    if (mins < 60) "$mins ${texts.minutes}" else "${mins / 60} h ${"%02d".format(mins % 60)}"

/** Minuten bis target, aufgerundet. */
private fun minutesUntil(target: Long, now: Long): Long = (target - now + 59).floorDiv(60)

@Composable
private fun CurrentBlock(current: Upcoming.Current, now: Long, texts: ClockTexts, frame: Color) {
    when (current) {
        is Upcoming.Current.Trip -> Column(Modifier.fillMaxWidth()) {
            val step = current.step
            Line(step?.text ?: "${TripTexts.of().arrival.uppercase()} ${Clock.hhmm(current.entry.end)}", mark(current.entry.mark), 17.sp)
            if (step != null && step.sub.isNotEmpty()) Line(step.sub, DIM, 13.sp)
        }
        is Upcoming.Current.Duty -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val duty = current.entry
            val mins = minutesUntil(duty.end, now)
            val rest = if (mins <= 0) texts.endsNow else texts.left.format(duration(mins, texts))
            Line(texts.dutyUntil.format(Clock.hhmm(duty.end)) + " · " + rest, mark(duty.mark), 15.sp)
            // Balken, der sich bis zum Ende leert.
            val total = ((duty.end - duty.start) / 60).coerceAtLeast(1)
            val share = (mins.coerceIn(0, total).toFloat() / total).coerceIn(0f, 1f)
            Row(Modifier.fillMaxWidth().height(4.dp).background(frame.copy(alpha = 0.2f))) {
                if (share > 0f) Box(Modifier.fillMaxWidth(share).height(4.dp).background(mark(duty.mark)))
            }
        }
    }
}

@Composable
private fun NextRow(entry: Entry, now: Long, texts: ClockTexts, frame: Color) {
    val soon = entry.start - now <= 12 * 3_600
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(34.dp).background(mark(entry.mark)))
        Column(Modifier.padding(end = 2.dp)) {
            val time = Complications.whenText(entry, now)
            val mins = minutesUntil(entry.start, now)
            val countdown = if (mins <= 0) texts.now else texts.inTime.format(duration(mins, texts))
            Line(if (soon) "$time · $countdown" else time, frame, 13.sp)
            Line(entry.title.substringBefore(" · "), TEXT, 16.sp)
        }
    }
}
