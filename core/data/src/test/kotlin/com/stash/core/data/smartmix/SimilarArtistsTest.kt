package com.stash.core.data.smartmix

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.entity.TrackEntity
import com.stash.core.data.genre.ArtistGenreIndex
import com.stash.core.data.radio.v2.RadioDepth
import com.stash.core.data.recs.ArtistFamilies
import com.stash.core.data.recs.ArtistFamily
import com.stash.core.data.recs.ArtistKey
import com.stash.data.ytmusic.YTMusicApiClient
import com.stash.data.ytmusic.model.ArtistSummary
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class SimilarArtistsTest {

    private val library = mockk<MixLibrary>()
    private val families = mockk<ArtistFamilies>()
    private val limits = mockk<MixLimits>()
    private var barred = Barred.NOTHING
    private val yt = mockk<YTMusicApiClient>()

    private val listenBrainz = object : CandidateProvider {
        override val source = MixSource.LISTENBRAINZ
        override suspend fun relatedArtists(seed: SeedArtist, depth: RadioDepth) =
            listOf("Lush", "Catherine Wheel", "Mojave 3").map { RelatedArtist(it, 0.6) }
    }

    private val page = listOf("Ride", "Lush", "Slowdive").map { ArtistSummary("UC$it", it, "https://img/$it") }

    private fun similar(vararg providers: CandidateProvider = arrayOf(listenBrainz)) =
        SimilarArtists(providers.toSet(), library, families, limits, yt)

    @Before fun setUp() {
        coEvery { limits.read() } answers { barred }
        coEvery { families.known(any()) } returns ArtistFamily.byName("Slowdive")
        coEvery { families.within(any(), any()) } returns
            ArtistFamily(ArtistKey.of("Slowdive"), setOf(ArtistKey.of("Slowdive"), ArtistKey.of("Mojave 3")), fromMusicBrainz = true)
        coEvery { library.read(any()) } returns
            LibraryShelf(listOf(LibrarySong(TrackEntity(id = 1, title = "Vapour Trail", artist = "Ride"))), ArtistGenreIndex.EMPTY, emptyMap())
        coEvery { library.artistsTogetherWith(any()) } returns emptyList()
    }

    @Test fun `the page's own list comes at once, and the ones more sources name go first after`() = runTest {
        val lists = similar().of("Slowdive", "UCSlowdive", page)
        assertThat(lists.first().map { it.name }).containsExactly("Ride", "Lush").inOrder()
        val all = lists.last()
        // Its own bands are not artists like it.
        assertThat(all.map { it.name }).containsExactly("Lush", "Ride", "Catherine Wheel").inOrder()
        assertThat(all.first().avatarUrl).isEqualTo("https://img/Lush")
        assertThat(all.first().browseId).isEqualTo("UCLush")
        assertThat(all.last().browseId).isNull()
        assertThat(all.filter { it.inLibrary }.map { it.name }).containsExactly("Ride")
    }

    @Test fun `an artist the listener doesn't want recommended isn't`() = runTest {
        barred = Barred(emptySet(), emptySet(), artists = setOf(ArtistKey.of("Lush")))
        assertThat(similar().of("Slowdive", null, page).last().map { it.name }).doesNotContain("Lush")
    }

    @Test fun `with every source down, the listener's own playlists say who is near`() = runTest {
        val down = object : CandidateProvider {
            override val source = MixSource.LISTENBRAINZ
            override suspend fun relatedArtists(seed: SeedArtist, depth: RadioDepth): List<RelatedArtist> = throw java.io.IOException("down")
        }
        coEvery { library.artistsTogetherWith(any()) } returns listOf(RelatedArtist("Ride", 1.0))
        assertThat(similar(down).of("Slowdive", null, emptyList()).last().map { it.name }).containsExactly("Ride")
    }

    @Test fun `a page no source gave is looked up by name, and someone else's isn't opened`() = runTest {
        val known = SimilarArtist("Ride", "UCRide", null)
        assertThat(similar().page(known)?.id).isEqualTo("UCRide")
        coVerify(exactly = 0) { yt.resolveArtist(any()) }
        coEvery { yt.resolveArtist("Low") } returns ArtistSummary("UCFlo", "Flo Rida", null)
        assertThat(similar().page(SimilarArtist("Low", null, null))).isNull()
        coEvery { yt.resolveArtist("Low") } returns ArtistSummary("UCLow", "Low", "photo")
        assertThat(similar().page(SimilarArtist("Low", null, null))?.avatarUrl).isEqualTo("photo")
    }
}
