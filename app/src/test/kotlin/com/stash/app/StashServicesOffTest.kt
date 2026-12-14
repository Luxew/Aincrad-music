package com.stash.app

import com.stash.core.data.tipjar.di.TipJarModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Aincrad Music Foundation: Stash's own services that the app still reached without the user asking for them.
 *
 * - The tip jar (stash-tipjar.rawnaldclark.workers.dev): Home fetched its supporters list on every cold start.
 * - Stash's link hosts (stashfm.app and stash-share.rawnaldclark.workers.dev): with android:autoVerify, installing the
 *   app made Android fetch their assetlinks.json, which names com.stash.app, not Aincrad Music. Their links now open
 *   in the browser.
 * - The camera permission, which only the web link's QR scanner used. The web link is off (StashAccountsOffTest).
 *
 * Reads app/build.gradle.kts and the manifest source, as [StashAccountsOffTest] and [AincradIdentityTest] do: unit tests
 * build only the debug variant.
 */
class StashServicesOffTest {

    private val build = File("build.gradle.kts").readText()
    private val manifest: Element = DocumentBuilderFactory.newInstance()
        .apply { isNamespaceAware = true }
        .newDocumentBuilder()
        .parse(File("src/main/AndroidManifest.xml"))
        .documentElement

    @Test fun `the build names no tip jar host`() {
        assertEquals("", BuildConfig.SUPPORTERS_JSON_URL)
    }

    @Test fun `core data gets no tip jar host either`() {
        assertEquals("", TipJarModule.provideSupportersJsonUrl())
    }

    @Test fun `the manifest asks Android to verify no host`() {
        val verified = elements("intent-filter").filter { it.hasAttributeNS(ANDROID, "autoVerify") }
        assertEquals("intent filters with android:autoVerify", 0, verified.size)
    }

    @Test fun `Stash's hosts open the app only through aliases that release and debug switch off`() {
        val stashData = elements("data").filter { data -> STASH_HOSTS.any { data.getAttributeNS(ANDROID, "host") == it } }
        assertTrue("the manifest still lists Stash's link hosts", stashData.isNotEmpty())
        stashData.forEach { data ->
            val component = data.parentNode.parentNode as Element
            val name = component.getAttributeNS(ANDROID, "name")
            assertEquals("$name holds ${data.getAttributeNS(ANDROID, "host")}", "activity-alias", component.tagName)
            val placeholder = PLACEHOLDER.matchEntire(component.getAttributeNS(ANDROID, "enabled"))?.groupValues?.get(1)
            assertTrue("$name is enabled by a build placeholder", placeholder != null)
            val values = Regex("""manifestPlaceholders\["$placeholder"] = "(\w+)"""").findAll(build).map { it.groupValues[1] }.toList()
            assertEquals("$placeholder in release and debug", listOf("false", "false"), values)
        }
    }

    @Test fun `the merged manifest drops the camera permission`() {
        val camera = elements("uses-permission").filter { it.getAttributeNS(ANDROID, "name") == "android.permission.CAMERA" }
        assertEquals(1, camera.size)
        assertEquals("remove", camera.single().getAttributeNS(TOOLS, "node"))
        val features = elements("uses-feature").map { it.getAttributeNS(ANDROID, "name") }
        assertTrue("no camera feature: $features", features.none { it.startsWith("android.hardware.camera") })
    }

    private fun elements(tag: String): List<Element> {
        val nodes = manifest.getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
        const val TOOLS = "http://schemas.android.com/tools"
        val STASH_HOSTS = listOf("stashfm.app", "stash-share.rawnaldclark.workers.dev")
        val PLACEHOLDER = Regex("""\$\{(\w+)}""")
    }
}
