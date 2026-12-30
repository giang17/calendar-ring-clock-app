package org.lcarsng.clock

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Was in den Manifesten beider Apps stehen muss, damit shared dort funktioniert. Fehlt es, merkt man es
 * erst am Gerät: nach einem Neustart (kein Wecker der Fahrt).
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
}
