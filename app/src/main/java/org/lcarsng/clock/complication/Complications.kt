package org.lcarsng.clock.complication

import org.lcarsng.clock.widget.ComingUpWidget
import android.content.ComponentName
import android.content.Context
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.CountDownTimeReference
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.data.TimeDifferenceComplicationText
import androidx.wear.watchface.complications.data.TimeDifferenceStyle
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import org.lcarsng.clock.data.ClockRepository
import org.lcarsng.clock.data.Wall
import org.lcarsng.clock.face.Clock
import org.lcarsng.clock.face.ClockTexts
import org.lcarsng.clock.face.Entry
import java.time.Instant
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Komplikationen für jedes Zifferblatt (Phase 4, #80). Die Daten kommen aus dem
 * Zwischenspeicher der App (ClockRepository); nach jedem Abruf fordert die App neue an
 * (requestUpdates), sonst das System alle 5 Minuten (UPDATE_PERIOD_SECONDS im Manifest).
 * Die Zeit bis zu einem Termin zählt das Zifferblatt selbst (TimeDifferenceComplicationText).
 */
/**
 * Nur Debug-Build: die Probefahrt der App (Intent demoTrip) auch für die Datenquellen, solange der
 * Prozess lebt — so lassen sich Bahnen und Kasten des Schritts im Zifferblatt prüfen.
 */
object DemoExtra {
    @Volatile var entries: List<Entry> = emptyList()
    /** Kalender je Eintrag (duty für den Dienst), fehlende als "". */
    @Volatile var calendarOf: List<String> = emptyList()
    fun calendars(): List<String> = entries.indices.map { calendarOf.getOrElse(it) { "" } }
}

object Complications {

    /** Maschinenname des Dienstplans auf der Site (lcars_calendar.settings). */
    const val DUTY = "duty"

    /** Neue Daten für alle Komplikationen anfordern (nach einem Abruf), auch die Bahnen. */
    fun requestUpdates(context: Context) {
        listOf(
            NextEntryComplicationService::class.java, DutyComplicationService::class.java,
            Lane1ComplicationService::class.java, Lane2ComplicationService::class.java, Lane3ComplicationService::class.java,
            NextStepComplicationService::class.java, AllDayComplicationService::class.java,
        ).forEach {
            ComplicationDataSourceUpdateRequester.create(context, ComponentName(context, it)).requestUpdateAll()
        }
        // Widget „Coming up“ (#93) mit denselben Daten.
        ComingUpWidget.requestUpdate(context)
    }

    /** Der nächste Termin mit Uhrzeit, der noch nicht begonnen hat (ganztägige nicht). */
    fun next(entries: List<Entry>, now: Long): Entry? =
        entries.filter { !it.allDay && it.start > now }.minByOrNull { it.start }

    /** Der laufende Dienst (Kalender duty), sonst null. */
    fun duty(entries: List<Entry>, calendars: List<String>, now: Long): Entry? =
        entries.indices.filter { calendars[it] == DUTY && !entries[it].allDay && entries[it].start <= now && now < entries[it].end }
            .map { entries[it] }.minByOrNull { it.end }

    /** „SAT 28 NOV 2026 13:00“ bzw. heute nur „13:00“ (Clock.startText). */
    fun whenText(entry: Entry, now: Long, locale: Locale = Locale.getDefault()): String =
        Clock.startText(entry.start, now, locale)

    /** Wochentag einer Wanduhrzeit, kurz und groß („SAT“, „SA“, „T7“; Clock.weekday). */
    fun weekday(wall: Long, locale: Locale = Locale.getDefault()): String = Clock.weekday(wall, locale)

    fun short(text: String, max: Int): String = if (text.length > max) text.take(max - 1) + "…" else text

    fun countdown(wall: Long) = TimeDifferenceComplicationText.Builder(
        TimeDifferenceStyle.SHORT_DUAL_UNIT,
        CountDownTimeReference(Instant.ofEpochMilli(Wall.toMillis(wall))),
    ).setMinimumTimeUnit(TimeUnit.MINUTES).build()
}

/** Nächster Termin: kurz die Zeit bis dahin und der Titel, lang Wann und Titel. */
class NextEntryComplicationService : SuspendingComplicationDataSourceService() {

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData {
        val repository = ClockRepository.get(this)
        repository.load()
        val now = Wall.now()
        val entries = (repository.state.value.data?.entries ?: emptyList()) + DemoExtra.entries
        val entry = Complications.next(entries, now) ?: return NoDataComplicationData()
        return build(request.complicationType, entry, now)
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData {
        val now = Wall.now()
        return build(type, Entry(now + 25 * 60, now + 3600, title = ClockTexts.of().appointment), now)
    }

    private fun build(type: ComplicationType, entry: Entry, now: Long): ComplicationData {
        val title = entry.title.substringBefore(" · ")
        val description = PlainComplicationText.Builder("$title, ${Complications.whenText(entry, now)}").build()
        return when (type) {
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(
                PlainComplicationText.Builder("${Complications.whenText(entry, now)} ${Complications.short(title, 24)}").build(),
                description,
            ).setTitle(Complications.countdown(entry.start)).build()
            // Das kleine Feld fasst rund 7 Zeichen: bis 12 Stunden vorher die Zeit bis dahin
            // unter dem Titel, sonst die Uhrzeit unter dem Wochentag („SAT“ / „13:00“; „SAT 13:00“
            // wurde im Emulator zu „SAT 1…“).
            ComplicationType.SHORT_TEXT -> if (entry.start - now <= 12 * 3600) {
                ShortTextComplicationData.Builder(Complications.countdown(entry.start), description)
                    .setTitle(PlainComplicationText.Builder(Complications.short(title, 7)).build()).build()
            } else {
                ShortTextComplicationData.Builder(PlainComplicationText.Builder(Clock.hhmm(entry.start)).build(), description)
                    .setTitle(PlainComplicationText.Builder(Complications.weekday(entry.start)).build()).build()
            }
            else -> NoDataComplicationData()
        }
    }
}

/** Rest des laufenden Dienstes: ein Bogen, der sich leert, und die Zeit bis zum Ende. */
class DutyComplicationService : SuspendingComplicationDataSourceService() {

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData {
        val repository = ClockRepository.get(this)
        repository.load()
        val now = Wall.now()
        val data = repository.state.value.data
        val duty = Complications.duty(
            (data?.entries ?: emptyList()) + DemoExtra.entries,
            (data?.calendarOf ?: emptyList()) + DemoExtra.calendars(),
            now,
        ) ?: return NoDataComplicationData()
        return build(request.complicationType, duty, now)
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData {
        val now = Wall.now()
        return build(type, Entry(now - 16 * 3600, now + 8 * 3600), now)
    }

    private fun build(type: ComplicationType, duty: Entry, now: Long): ComplicationData {
        val total = (duty.end - duty.start).toFloat().coerceAtLeast(1f)
        val left = (duty.end - now).toFloat().coerceIn(0f, total)
        val texts = ClockTexts.of()
        val description = PlainComplicationText.Builder(texts.dutyUntilDescription.format(Clock.hhmm(duty.end))).build()
        return when (type) {
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(left, 0f, total, description)
                .setText(Complications.countdown(duty.end))
                .setTitle(PlainComplicationText.Builder(texts.duty).build())
                .build()
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(Complications.countdown(duty.end), description)
                .setTitle(PlainComplicationText.Builder(texts.duty).build())
                .build()
            else -> NoDataComplicationData()
        }
    }
}
