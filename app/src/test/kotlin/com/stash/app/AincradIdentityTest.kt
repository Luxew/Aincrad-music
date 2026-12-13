package com.stash.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Aincrad Music installs as its own app, apart from Stash (Foundation v0.1, docs/ROADMAP.md step 4): its own id, its
 * own name on the launcher, and a "Resume playback" shortcut that opens this app rather than an installed Stash.
 * The code keeps Stash's namespace (com.stash.app) for now; only the installed identity changes.
 *
 * Reads the resource files themselves, as [AddonStoresStayOnThisPhoneTest] does: they are what the launcher reads.
 */
class AincradIdentityTest {

    private val baseId = BuildConfig.APPLICATION_ID.removeSuffix(".debug")

    @Test fun `the app installs as com luxew aincradmusic`() {
        assertEquals("com.luxew.aincradmusic", baseId)
    }

    @Test fun `every variant shortcut opens this app`() {
        assertEquals(baseId, targetPackage("src/main/res/xml/shortcuts.xml"))
        assertEquals("$baseId.debug", targetPackage("src/debug/res/xml/shortcuts.xml"))
    }

    @Test fun `the launcher shows Aincrad Music in every language`() {
        val names = File("src/main/res").listFiles { f -> f.isDirectory && f.name.startsWith("values") }.orEmpty()
            .map { File(it, "strings.xml") }
            .filter { it.exists() }
            .mapNotNull { file -> APP_NAME.find(file.readText())?.let { file.parentFile.name to it.groupValues[1] } }
            .toMap()
        assertTrue("the default strings name the app", "values" in names)
        names.forEach { (folder, name) -> assertEquals(folder, "Aincrad Music", name) }
    }

    private fun targetPackage(path: String): String? = TARGET_PACKAGE.find(File(path).readText())?.groupValues?.get(1)

    private companion object {
        val APP_NAME = Regex("""<string name="app_name">([^<]*)</string>""")
        val TARGET_PACKAGE = Regex("""android:targetPackage="([^"]+)"""")
    }
}
