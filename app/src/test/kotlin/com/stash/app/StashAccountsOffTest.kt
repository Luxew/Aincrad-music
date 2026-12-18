package com.stash.app

import com.stash.app.di.WebLinkConfigModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

/**
 * Aincrad Music Foundation: Stash's web link (sync.stashfm.app) and Stash accounts are off in every build. They are
 * Stash's own service; off, no screen leads to them, the /link App Link stays disabled and nothing calls the server.
 *
 * The debug values are checked as compiled. Release is checked in app/build.gradle.kts, as [AincradIdentityTest] reads
 * resource files: unit tests only build the debug variant.
 */
class StashAccountsOffTest {

    @Test fun `the debug build compiles the web link and accounts off`() {
        assertFalse(BuildConfig.WEB_LINK_ENABLED)
        assertFalse(BuildConfig.ACCOUNTS_ENABLED)
    }

    @Test fun `the app hands core data a config with both off`() {
        val config = WebLinkConfigModule.provideWebLinkConfig()
        assertFalse("web link", config.enabled)
        assertFalse("accounts", config.accounts)
    }

    @Test fun `release and debug both switch them off`() {
        val build = File("build.gradle.kts").readText()
        FLAGS.forEach { flag ->
            val values = flag.findAll(build).map { it.groupValues[1] }.toList()
            assertEquals("${flag.pattern} in release and debug", listOf("false", "false"), values)
        }
    }

    private companion object {
        val FLAGS = listOf(
            Regex("""buildConfigField\("Boolean", "WEB_LINK_ENABLED", "(\w+)"\)"""),
            Regex("""buildConfigField\("Boolean", "ACCOUNTS_ENABLED", "(\w+)"\)"""),
            Regex("""manifestPlaceholders\["webLinkEnabled"] = "(\w+)""""),
        )
    }
}
