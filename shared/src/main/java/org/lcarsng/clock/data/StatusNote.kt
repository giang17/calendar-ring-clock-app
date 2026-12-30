package org.lcarsng.clock.data

import org.lcarsng.clock.face.Clock
import org.lcarsng.clock.face.ClockTexts
import java.util.TimeZone

/** Ab so vielen Sekunden ohne neuen Stand nennt die Uhr ihn. */
const val STALE = 3_600L

/**
 * Hinweis unter der Uhr: ohne Verbindung zum Handy „OFFLINE“ mit dem Stand, sonst der Stand, wenn
 * der letzte über eine Stunde her ist („AS OF 19:01“, „STAND 19:01“, Wanduhrzeit),
 * in der Sprache des Geräts (ClockTexts, #98); während des Abgleichs auf Wunsch „SYNCING“ (#93); am
 * Uhr „OPEN THE PHONE APP“, solange dem Handy das Recht am Kalender fehlt; am
 * Handy ohne Recht „NO CALENDAR ACCESS“, ohne Kalender „NO CALENDARS CHOSEN“.
 * Null, wenn alles in Ordnung ist.
 */
fun statusNote(state: ClockState, now: Long, texts: ClockTexts = ClockTexts.of()): String? {
    val offset = TimeZone.getDefault().getOffset(state.fetchedAt * 1000) / 1000
    val asOf = if (state.fetchedAt > 0) texts.asOf.format(Clock.hhmm(state.fetchedAt + offset)) else texts.noData
    return when (state.status) {
        Status.OFFLINE -> "${texts.offline} · $asOf"
        Status.LOADING -> if (state.data == null) texts.loading else null
        Status.SYNCING -> texts.syncing
        Status.NO_PERMISSION -> texts.noCalendarAccess
        Status.NO_PHONE_APP -> texts.phoneAppNeeded
        Status.OPEN_PHONE_APP -> texts.openPhoneApp
        Status.NO_CALENDARS -> texts.noCalendarsChosen
        Status.OK -> if (Wall.now() - (state.fetchedAt + offset) > STALE && state.fetchedAt > 0) asOf else null
    }.takeIf { now > 0 }
}
