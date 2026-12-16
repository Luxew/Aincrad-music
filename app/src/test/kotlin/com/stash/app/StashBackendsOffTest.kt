package com.stash.app

import com.stash.core.data.tipjar.DonationGoalRepository
import com.stash.core.model.share.ShareConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Aincrad Music Foundation: Stash's own backends, which the app reached when the user opened a Stash feature.
 *
 * - "Made for you" (playlists.stashfm.app), Stash's paid playlists: no Worker in release, and in debug only the one
 *   local.properties names.
 * - Stash's share Worker (stashfm.app and stash-share.rawnaldclark.workers.dev): shared mixes, song links, Listen
 *   Together, Sessions, Community and the donation goal. No share call goes there; a debug build can still name its
 *   own Worker (`share.baseUrl`).
 *
 * Reads app/build.gradle.kts as [StashAccountsOffTest] does: unit tests build only the debug variant, whose values
 * also depend on the developer's local.properties.
 */
class StashBackendsOffTest {

    private val build = File("build.gradle.kts").readText().replace("\r\n", "\n")

    @Test fun `release names no Made for you Worker and debug falls back to none`() {
        assertEquals("", Regex("""val playlistsReleaseBaseUrl = "(.*)"""").find(build)?.groupValues?.get(1))
        val fields = Regex("""buildConfigField\("String", "PLAYLISTS_BASE_URL", "\\"\$(\w+)\\""\)""").findAll(build)
            .map { it.groupValues[1] }.toList()
        assertEquals("release, then debug", listOf("playlistsReleaseBaseUrl", "playlistsDebugBaseUrl"), fields)
        val debug = build.substringAfter("val playlistsDebugBaseUrl").substringBefore("\n\n")
        assertFalse("debug has no default Worker: $debug", debug.contains("ifEmpty"))
        assertFalse(build.contains("\"https://playlists.stashfm.app\""))
    }

    @Test fun `no share call goes to Stash's Worker`() {
        assertFalse(ShareConfig.STASH_WORKER_ENABLED)
        assertTrue(ShareConfig.API_BASE_URLS.isEmpty())
    }

    @Test fun `the donation goal is not read from stashfm-app`() {
        assertEquals("", DonationGoalRepository.injectedUrl())
    }
}
