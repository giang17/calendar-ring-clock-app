package org.lcarsng.clock.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lcarsng.clock.calendar.DeviceData
import org.lcarsng.clock.face.ClockTexts
import java.util.Locale

/** Was die Uhr meldet, wenn das Handy keine Termine schickt. */
class StatusNoteTest {

    private val texts = ClockTexts.of(Locale.ENGLISH)
    private val data = DeviceData(emptyList(), emptyList(), emptyList(), 0, 0, 0, 0)

    private fun note(state: ClockState) = statusNote(state, now = 1, texts = texts)

    @Test
    fun ohneRechtAmHandy() {
        // Mit und ohne ältere Termine: der Grund, nicht „OFFLINE“ (bis 30.12.2026).
        assertEquals("OPEN THE PHONE APP", note(ClockState(null, 0, Status.OPEN_PHONE_APP, blockedAt = 5)))
        assertEquals("OPEN THE PHONE APP", note(ClockState(data, 3, Status.OPEN_PHONE_APP, blockedAt = 5)))
    }

    @Test
    fun keineAntwort() {
        val fresh = ClockState(null, 0, Status.LOADING)
        val used = ClockState(data, 3, Status.OK)
        // Handy-App da, aber noch nie geöffnet: Sie kann nicht antworten.
        assertEquals(Status.OPEN_PHONE_APP, unanswered(fresh, reached = true))
        // Handy nicht erreichbar, oder es hat schon einmal geliefert.
        assertEquals(Status.OFFLINE, unanswered(fresh, reached = false))
        assertEquals(Status.OFFLINE, unanswered(used, reached = true))
        assertEquals("OFFLINE · NO DATA", note(fresh.copy(status = Status.OFFLINE)))
        assertTrue(note(used.copy(status = Status.OFFLINE))!!.startsWith("OFFLINE · AS OF "))
    }

    @Test
    fun hinweisInJederSprache() {
        val all = listOf("en", "de", "vi", "zh", "ja").map { ClockTexts.of(Locale.forLanguageTag(it)) }
        assertEquals("fünf verschiedene Texte", 5, all.map { it.openPhoneApp }.toSet().size)
        all.forEach { assertTrue(it.openPhoneApp, it.openPhoneApp.isNotBlank() && it.openPhoneApp != it.phoneAppNeeded) }
    }
}
