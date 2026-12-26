package com.stash.core.data.smartmix

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.dao.TrackBlocklistDao
import com.stash.core.data.db.dao.TrackSkipEventDao
import com.stash.core.data.recs.Freshness
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class MixLimitsTest {

    private val skips = mockk<TrackSkipEventDao>()
    private val blocklist = mockk<TrackBlocklistDao>()

    @Test fun `what was blocked and what is skipped at once three times in ninety days is out`() = runTest {
        val now = 1_800_000_000_000L
        coEvery { skips.getEarlySkipBannedCanonicalKeys(3, now - 90L * 24 * 60 * 60 * 1000, Freshness.EARLY_SKIP_MS) } returns listOf("low|words")
        coEvery { blocklist.getAllKeys() } returns listOf("ride|vapour trail")
        coEvery { blocklist.getAllYoutubeIds() } returns listOf("aaaaaaaaaaa")
        val barred = MixLimits(skips, blocklist).also { it.now = { now } }.read()
        fun candidate(artist: String, title: String, video: String? = null) =
            SmartMixEngine.candidate(FoundSong(artist, title, videoId = video), SongFacts(), MixReason.BySeed(artist), 1L)
        assertThat(candidate("Low", "Words") in barred).isTrue()
        assertThat(candidate("Ride", "Vapour Trail") in barred).isTrue()
        assertThat(candidate("Someone", "Else", "aaaaaaaaaaa") in barred).isTrue()
        assertThat(candidate("Someone", "Else") in barred).isFalse()
    }
}
