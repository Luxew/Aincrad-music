package com.stash.app.startup

import com.stash.app.startup.AutomaticNetwork.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Aincrad Music: a cold start opens by itself only the connections the owner has reviewed ([AutomaticNetwork]). Since
 * 18 December 2026 those are the YouTube and yt-dlp ones and the update check against Aincrad's own releases; followed
 * shared mixes, which reach a Stash server, stay off.
 *
 * Reads StashApplication's source, as [com.stash.app.AddonStoresStayOnThisPhoneTest] reads its rules file: the start is
 * an Application whose dependencies a unit test can't build, and what matters is that each call that reaches a server
 * sits behind its switch.
 */
class AutomaticNetworkTest {

    private val startup = File("src/main/kotlin/com/stash/app/StashApplication.kt").readLines()

    @Test fun `only the reviewed tasks start on their own`() {
        val reviewed = setOf(
            Task.YOUTUBE_PO_TOKENS,
            Task.YOUTUBE_MUSIC_WARMUP,
            Task.YTDLP_PREWARM,
            Task.YTDLP_DAILY_UPDATE,
            Task.ARTIST_IMAGE_BACKFILL,
            Task.UPDATE_CHECK,
        )
        reviewed.forEach { assertTrue("$it is not allowed", AutomaticNetwork.allows(it)) }
        assertEquals(reviewed, AutomaticNetwork.allowed)
    }

    @Test fun `followed shared mixes stay off because they reach a Stash server`() {
        assertFalse(AutomaticNetwork.allows(Task.SHARED_MIX_FOLLOW))
        assertEquals(listOf(Task.SHARED_MIX_FOLLOW), AutomaticNetwork.denied())
    }

    @Test fun `every task names who it reaches`() {
        Task.entries.forEach { assertTrue("$it names no destination", it.destination.isNotBlank()) }
    }

    @Test fun `every call that reaches a server waits for its switch`() {
        CALLS.forEach { (task, call) ->
            val at = startup.indices.filter { call in startup[it] }
            assertEquals("$call appears once in StashApplication", 1, at.size)
            val guard = "AutomaticNetwork.allows(Task.$task)"
            val guarded = (at.single() - GUARD_REACH..at.single()).any { it >= 0 && guard in startup[it] }
            assertTrue("$call is not behind $guard", guarded)
        }
    }

    @Test fun `a daily yt-dlp update is cancelled when its switch is off`() {
        val at = startup.indexOfFirst { "YtDlpUpdateWorker.cancelPeriodicUpdate(" in it }
        assertTrue("the start cancels the daily update when it is off", at >= 0)
    }

    @Test fun `a daily update check is cancelled when its switch is off`() {
        val at = startup.indexOfFirst { "UpdateCheckWorker.cancelPeriodicCheck(" in it }
        assertTrue("the start cancels the daily update check when it is off", at >= 0)
    }

    private companion object {
        /** How many lines above a call its switch may sit: an `if` and its block, or a `return@launch` over a request. */
        const val GUARD_REACH = 4

        val CALLS = listOf(
            Task.YOUTUBE_PO_TOKENS to "innerTubeClient.warmPoTokens()",
            Task.YOUTUBE_MUSIC_WARMUP to "\"https://music.youtube.com/\"",
            Task.YTDLP_PREWARM to "ytDlpManager.prewarm()",
            Task.YTDLP_DAILY_UPDATE to "YtDlpUpdateWorker.schedulePeriodicUpdate(",
            Task.ARTIST_IMAGE_BACKFILL to "ArtistImageBackfillWorker.enqueueOneTime(",
            Task.SHARED_MIX_FOLLOW to "SharedMixFollowWorker.enqueue(",
            Task.UPDATE_CHECK to "UpdateCheckWorker.schedulePeriodicCheck(",
            Task.UPDATE_CHECK to "UpdateCheckWorker.enqueueOneTimeCheck(",
        )
    }
}
