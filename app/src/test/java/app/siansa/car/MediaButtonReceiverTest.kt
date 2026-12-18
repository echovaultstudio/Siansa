package app.siansa.car

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * The receiver that lets "play" on headphones or in a car start Siansa again (issue #1752) is exported, so Android
 * can reach it, but only behind Siansa's own signature permission: other apps can't press play for you.
 */
class MediaButtonReceiverTest {
    private val android = "http://schemas.android.com/apk/res/android"

    private fun manifest(): Element {
        val file = listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml")).first { it.isFile }
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        return factory.newDocumentBuilder().parse(file).documentElement
    }

    private fun Element.all(tag: String): List<Element> {
        val nodes = getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    @Test
    fun theMediaButtonReceiverNeedsSiansasOwnSignaturePermission() {
        val root = manifest()
        val receiver = root.all("receiver").single { it.getAttributeNS(android, "name") == "androidx.media3.session.MediaButtonReceiver" }
        assertEquals("true", receiver.getAttributeNS(android, "exported"))
        val needed = receiver.getAttributeNS(android, "permission")
        assertEquals("\${applicationId}.permission.MEDIA_BUTTON", needed)

        val declared = root.all("permission").single { it.getAttributeNS(android, "name") == needed }
        assertEquals("signature", declared.getAttributeNS(android, "protectionLevel"))
    }

    @Test
    fun everyExportedReceiverHasAPermission() {
        manifest().all("receiver").filter { it.getAttributeNS(android, "exported") == "true" }.forEach {
            assertTrue("${it.getAttributeNS(android, "name")} has no permission", it.getAttributeNS(android, "permission").isNotEmpty())
        }
    }
}
