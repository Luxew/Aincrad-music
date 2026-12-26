package com.stash.core.data.smartmix

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.radio.v2.RadioDepth
import com.stash.data.ytmusic.CanonicalMatch
import com.stash.data.ytmusic.RadioQueuePage
import com.stash.data.ytmusic.YTMusicApiClient
import com.stash.data.ytmusic.model.ArtistProfile
import com.stash.data.ytmusic.model.ArtistSummary
import com.stash.data.ytmusic.model.TrackSummary
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDate

class YouTubeMusicCandidatesTest {

    private val yt = mockk<YTMusicApiClient>()
    private var day = LocalDate.of(2026, 12, 25)
    private val source = YouTubeMusicCandidates(yt).also { it.today = { day } }

    private fun song(id: String, title: String, artist: String) = TrackSummary(id, title, artist, "Album", 200.0, "https://img/$id")

    private fun page(name: String, popular: List<TrackSummary> = emptyList(), related: List<String> = emptyList()) = ArtistProfile(
        id = "UC$name", name = name, avatarUrl = null, subscribersText = null, popular = popular, albums = emptyList(), singles = emptyList(),
        related = related.map { ArtistSummary("UC$it", it, null) },
    )

    @Test fun `an artist's page says who is near, the nearest first, and is read once a day`() = runTest {
        coEvery { yt.resolveArtist("Slowdive") } returns ArtistSummary("UCSlowdive", "Slowdive", null)
        coEvery { yt.getArtistPage("UCSlowdive") } returns page("Slowdive", related = listOf("Ride", "Lush"))
        val near = source.relatedArtists(SeedArtist("Slowdive"), RadioDepth.MIXED)
        assertThat(near.map { it.name }).containsExactly("Ride", "Lush").inOrder()
        assertThat(near[0].closeness).isGreaterThan(near[1].closeness)
        assertThat(near[0].browseId).isEqualTo("UCRide")
        source.relatedArtists(SeedArtist("Slowdive"), RadioDepth.MIXED)
        coVerify(exactly = 1) { yt.getArtistPage("UCSlowdive") }
        day = day.plusDays(1)
        source.relatedArtists(SeedArtist("Slowdive"), RadioDepth.MIXED)
        coVerify(exactly = 2) { yt.getArtistPage("UCSlowdive") }
    }

    @Test fun `a search that finds someone else's page is not believed, and no answer is asked again`() = runTest {
        coEvery { yt.resolveArtist("Low") } returns ArtistSummary("UCFlo", "Flo Rida", null)
        assertThat(source.relatedArtists(SeedArtist("Low"), RadioDepth.MIXED)).isEmpty()
        coVerify(exactly = 0) { yt.getArtistPage(any()) }
        coEvery { yt.resolveArtist("Low") } returns ArtistSummary("UCLow", "Low", null)
        coEvery { yt.getArtistPage("UCLow") } returns page("Low", related = listOf("Codeine"))
        assertThat(source.relatedArtists(SeedArtist("Low"), RadioDepth.MIXED).map { it.name }).containsExactly("Codeine")
    }

    @Test fun `an artist's songs are the ones that credit it`() = runTest {
        coEvery { yt.getArtistPage("UCLow") } returns page(
            "Low", popular = listOf(song("aaaaaaaaaaa", "Words", "Low"), song("bbbbbbbbbbb", "Cover", "Someone"), song("ccccccccccc", "Fear", "")),
        )
        val songs = source.songsBy(RelatedArtist("Low", 1.0, "UCLow"))
        assertThat(songs.map { it.title }).containsExactly("Words", "Fear").inOrder()
        assertThat(songs.map { it.artist }.toSet()).containsExactly("Low")
        assertThat(songs.first().videoId).isEqualTo("aaaaaaaaaaa")
        assertThat(songs.first().durationMs).isEqualTo(200_000)
    }

    @Test fun `a song without a Related tab gives what its radio plays`() = runTest {
        coEvery { yt.getRelatedSongs("aaaaaaaaaaa") } returns null
        coEvery { yt.startRadio("aaaaaaaaaaa", any(), any()) } returns
            RadioQueuePage(listOf(song("aaaaaaaaaaa", "Words", "Low"), song("bbbbbbbbbbb", "D", "Codeine")), null)
        assertThat(source.relatedSongs(SeedSong("Words", "Low", "aaaaaaaaaaa")).map { it.title }).containsExactly("D")
    }

    @Test fun `a song without a video is looked for by its words`() = runTest {
        coEvery { yt.searchCanonicalMatch("Low", "Words") } returns CanonicalMatch("aaaaaaaaaaa", "https://img/a")
        coEvery { yt.getRelatedSongs("aaaaaaaaaaa") } returns listOf(song("bbbbbbbbbbb", "D", "Codeine"))
        assertThat(source.relatedSongs(SeedSong("Words", "Low, Someone")).map { it.title }).containsExactly("D")
        assertThat(source.find(SeedSong("Words", "Low"))?.videoId).isEqualTo("aaaaaaaaaaa")
        coEvery { yt.searchCanonicalMatch("Low", "Nothing") } returns null
        assertThat(source.find(SeedSong("Nothing", "Low"))).isNull()
        assertThat(source.relatedSongs(SeedSong("Nothing", "Low"))).isEmpty()
    }
}
