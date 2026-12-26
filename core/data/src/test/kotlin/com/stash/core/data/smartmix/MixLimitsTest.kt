package com.stash.core.data.smartmix

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.dao.MixTasteDao
import com.stash.core.data.db.dao.TrackBlocklistDao
import com.stash.core.data.db.dao.TrackSkipEventDao
import com.stash.core.data.recs.ArtistKey
import com.stash.core.data.recs.Freshness
import com.stash.core.data.smartmix.MixTaste.Companion.toRow
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class MixLimitsTest {

    private val skips = mockk<TrackSkipEventDao>()
    private val blocklist = mockk<TrackBlocklistDao>()
    private val tastes = mockk<MixTasteDao>()
    private val now = 1_800_000_000_000L
    private val limits = MixLimits(skips, blocklist, tastes).also { it.now = { now } }

    @Before fun setUp() {
        coEvery { skips.getEarlySkipBannedCanonicalKeys(any(), any(), any()) } returns emptyList()
        coEvery { blocklist.getAllKeys() } returns emptyList()
        coEvery { blocklist.getAllYoutubeIds() } returns emptyList()
        coEvery { tastes.all() } returns emptyList()
    }

    private fun said(vararg all: MixTaste) = coEvery { tastes.all() } returns all.map { it.toRow(1L) }

    private fun candidate(artist: String, title: String, video: String? = null) =
        SmartMixEngine.candidate(FoundSong(artist, title, videoId = video), SongFacts(), MixReason.BySeed(artist), 1L)

    @Test fun `what was blocked and what is skipped at once three times in ninety days is out`() = runTest {
        coEvery { skips.getEarlySkipBannedCanonicalKeys(3, now - 90L * 24 * 60 * 60 * 1000, Freshness.EARLY_SKIP_MS) } returns listOf("low|words")
        coEvery { blocklist.getAllKeys() } returns listOf("ride|vapour trail")
        coEvery { blocklist.getAllYoutubeIds() } returns listOf("aaaaaaaaaaa")
        val barred = limits.read()
        assertThat(candidate("Low", "Words") in barred).isTrue()
        assertThat(candidate("Ride", "Vapour Trail") in barred).isTrue()
        assertThat(candidate("Someone", "Else", "aaaaaaaaaaa") in barred).isTrue()
        assertThat(candidate("Someone", "Else") in barred).isFalse()
    }

    @Test fun `a song and an artist the listener said no to are out, wherever they are credited`() = runTest {
        said(MixTaste.NotSong("Words", "Low"), MixTaste.NotArtist("Ride"))
        val barred = limits.read()
        assertThat(candidate("Low", "Words") in barred).isTrue()
        assertThat(candidate("Low", "Lullaby") in barred).isFalse()
        assertThat(candidate("Ride", "Vapour Trail") in barred).isTrue()
        assertThat(candidate("Lush, Ride", "Together") in barred).isTrue()
        assertThat(barred.share(ArtistKey.of("Ride"))).isEqualTo(0.0)
        assertThat(barred.share(ArtistKey.of("Low"))).isEqualTo(1.0)
    }

    @Test fun `less of an artist or a genre takes score away, and nothing is out`() = runTest {
        said(MixTaste.LessArtist("Lush"), MixTaste.LessGenre("dub"))
        val barred = limits.read()
        assertThat(candidate("Lush", "Ladykillers") in barred).isFalse()
        assertThat(barred.lean("Lush", emptyMap())).isEqualTo(-Barred.LESS)
        assertThat(barred.share(ArtistKey.of("Lush"))).isEqualTo(Barred.LESS_SHARE)
        assertThat(barred.lean("King Tubby", mapOf("dub" to 1.0, "reggae" to 0.4))).isEqualTo(-Barred.LESS)
        assertThat(barred.lean("Primal Scream", mapOf("dub" to 0.5))).isWithin(1e-9).of(-Barred.LESS / 2)
        assertThat(barred.lean("Low", mapOf("slowcore" to 1.0))).isWithin(1e-9).of(0.0)
        assertThat(barred.wants("dub")).isFalse()
        assertThat(barred.wants("slowcore")).isTrue()
    }
}
