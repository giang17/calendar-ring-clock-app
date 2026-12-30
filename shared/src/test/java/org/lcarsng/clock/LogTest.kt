package org.lcarsng.clock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Nichts aus dem Kalender ins Systemlog: Wer ein Log an einen Fehlerbericht hängt, veröffentlicht es
 * mit. Uhrzeiten genügen zum Nachvollziehen. Geprüft wird der Code aller Module, die Tests laufen im
 * Ordner des Moduls shared.
 */
class LogTest {

    private val modules = listOf("app", "phone", "shared", "calendar", "clockface")

    /** Felder und Werte mit Inhalten aus dem Kalender; auch ganze Objekte, deren toString() sie enthält. */
    private val content = Regex(
        "\\b(title|location|description|text|sub|lines|steps|segments|heading|entry|entries|event|events|journey|json|row|rows)\\b" +
            "|\\$\\{?(item|trip|leg|step|calendar|it)\\b(?![.(\\[])",
    )

    /** Die Log-Aufrufe eines Textes, je von „Log.“ bis zur schließenden Klammer. */
    private fun calls(source: String): List<String> = Regex("\\bLog\\.(v|d|i|w|e|wtf|println)\\(").findAll(source).map { start ->
        var depth = 0
        val end = (start.range.last until source.length).first { i ->
            if (source[i] == '(') depth++ else if (source[i] == ')') depth--
            depth == 0
        }
        source.substring(start.range.first, end + 1)
    }.toList()

    @Test
    fun keineKalenderinhalteImLog() {
        val found = modules.flatMap { module ->
            val files = File("../$module/src").walk().filter { it.extension in setOf("kt", "java") && "/test/" !in it.path }.toList()
            assertTrue("$module: Code gefunden", files.isNotEmpty())
            files.flatMap { file -> calls(file.readText()).map { file.name to it } }
        }
        assertTrue("Log-Aufrufe gefunden", found.isNotEmpty())
        assertEquals(emptyList<Pair<String, String>>(), found.filter { (_, call) -> content.containsMatchIn(call) })
    }

    @Test
    fun erkenntInhalte() {
        fun leaks(call: String) = calls(call).single().contains(content)
        assertTrue(leaks("""Log.w(TAG, "no lane for ${'$'}{item.entry.title.take(30)} (${'$'}{Clock.hhmm(item.from)})")"""))
        assertTrue(leaks("""Log.w(TAG, "no lane for ${'$'}item")"""))
        assertEquals(false, leaks("""Log.w(TAG, "no lane for the appointment at ${'$'}{Clock.hhmm(item.from)}")"""))
    }
}
