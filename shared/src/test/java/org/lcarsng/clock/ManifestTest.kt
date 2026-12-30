package org.lcarsng.clock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lcarsng.clock.data.WatchLink
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Was in den Manifesten beider Apps stehen muss, damit shared dort funktioniert. Fehlt es, merkt man es
 * erst am Gerät: nach einem Neustart (kein Wecker der Fahrt), auf einer Reise (Termine in der alten
 * Zeitzone) bzw. auf einem neuen Handy (Einstellungen beim falschen Kalender).
 */
class ManifestTest {

    /** Die Tests laufen im Ordner des Moduls shared. */
    private val manifests = listOf("app", "phone").associateWith { xml("../$it/src/main/AndroidManifest.xml") }

    private fun xml(path: String): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path)).documentElement

    private fun Element.all(tag: String): List<Element> =
        getElementsByTagName(tag).let { list -> (0 until list.length).map { list.item(it) as Element } }

    private fun Element.name() = getAttribute("android:name")

    @Test
    fun weckerNachNeustart() = manifests.forEach { (app, manifest) ->
        val receiver = manifest.all("receiver").single { it.name().endsWith(".TripAlarmReceiver") }
        assertTrue(app, receiver.all("action").any { it.name() == "android.intent.action.BOOT_COMPLETED" })
        assertTrue(app, manifest.all("uses-permission").any { it.name() == "android.permission.RECEIVE_BOOT_COMPLETED" })
    }

    @Test
    fun meldungBeiAndererZeitzone() = manifests.forEach { (app, manifest) ->
        val receiver = manifest.all("receiver").single { it.name().endsWith(".ZoneChangeReceiver") }
        assertTrue(app, receiver.all("action").any { it.name() == "android.intent.action.TIMEZONE_CHANGED" })
    }

    @Test
    fun uhrHoertAlleMeldungenDesHandys() {
        val service = manifests.getValue("app").all("service").single { it.name().endsWith(".WatchLinkService") }
        assertEquals(setOf(WatchLink.DATA, WatchLink.BLOCKED), service.all("data").map { it.getAttribute("android:pathPrefix") }.toSet())
    }

    @Test
    fun nichtsInsBackup() {
        manifests.forEach { (app, manifest) ->
            val application = manifest.all("application").single()
            assertEquals(app, "false", application.getAttribute("android:allowBackup"))
            assertEquals(app, "@xml/data_extraction_rules", application.getAttribute("android:dataExtractionRules"))
        }
        val rules = xml("src/main/res/xml/data_extraction_rules.xml")
        listOf("cloud-backup", "device-transfer").forEach { section ->
            val excluded = rules.all(section).single().all("exclude").filter { it.getAttribute("path") == "." }.map { it.getAttribute("domain") }
            assertEquals(section, setOf("root", "file", "database", "sharedpref", "external"), excluded.toSet())
        }
    }
}
