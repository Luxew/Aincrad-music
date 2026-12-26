package com.stash.core.data.smartmix

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.dao.PlacedSong
import com.stash.core.data.db.dao.SongIdentityDao
import com.stash.core.data.identity.identityKey
import com.stash.core.data.radio.v2.RadioDepth
import com.stash.core.data.source.NO_CACHE
import com.stash.core.data.source.TEST_USER_AGENT
import com.stash.core.data.source.TestVersion
import com.stash.core.data.source.openGate
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test

/** ListenBrainz's artist radio, answered by a local server in the shape its documentation gives (read 2026-12-25). */
class ListenBrainzCandidatesTest {

    private val server = MockWebServer()
    private val identities = mockk<SongIdentityDao>()
    private lateinit var source: ListenBrainzCandidates

    @Before fun setUp() {
        server.start()
        coEvery { identities.placedSongs(any()) } returns emptyList()
        coEvery { identities.placedSongs(identityKey("Slowdive")) } returns listOf(PlacedSong(SLOWDIVE, "alison", ""), PlacedSong(SLOWDIVE, "dagger", ""))
        source = ListenBrainzCandidates(OkHttpClient(), TestVersion, NO_CACHE, identities).apply {
            root = server.url("/")
            gate = openGate()
        }
    }

    @After fun tearDown() = server.shutdown()

    private fun recording(artistId: String, name: String) =
        """{"recording_mbid":"r","similar_artist_mbid":"$artistId","similar_artist_name":"$name","total_listen_count":5}"""

    @Test fun `who is near comes from the artist's MusicBrainz id, and nothing else is sent`() = runTest {
        server.enqueue(MockResponse().setBody("""{"$SLOWDIVE":[${recording(SLOWDIVE, "Slowdive")}],"m2":[${recording("m2", "Ride")}],"m3":[${recording("m3", "Lush")}]}"""))
        val near = source.relatedArtists(SeedArtist("Slowdive"), RadioDepth.FAR)
        assertThat(near.map { it.name to it.mbid }).containsExactly("Ride" to "m2", "Lush" to "m3")
        val asked = server.takeRequest()
        assertThat(asked.requestUrl!!.encodedPath).isEqualTo("/1/lb-radio/artist/$SLOWDIVE")
        assertThat(asked.requestUrl!!.queryParameter("mode")).isEqualTo("hard")
        assertThat(asked.requestUrl!!.queryParameterNames)
            .containsExactly("mode", "max_similar_artists", "max_recordings_per_artist", "pop_begin", "pop_end")
        assertThat(asked.getHeader("User-Agent")).isEqualTo(TEST_USER_AGENT)
        assertThat(asked.getHeader("Authorization")).isNull()
    }

    @Test fun `an artist the library hasn't placed, or two of one name, is not asked about`() = runTest {
        coEvery { identities.placedSongs(identityKey("Nirvana")) } returns listOf(PlacedSong("us", "lithium", ""), PlacedSong("uk", "rainbow chaser", ""))
        assertThat(source.relatedArtists(SeedArtist("Nirvana"), RadioDepth.MIXED)).isEmpty()
        assertThat(source.relatedArtists(SeedArtist("Nobody"), RadioDepth.MIXED)).isEmpty()
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test fun `the songs it names of an artist are the most played there, by id`() = runTest {
        val songs = (1..9).joinToString(",") { """{"artist_name":"Ride","recording_name":"Song $it","release_name":"Nowhere","length":258000,"recording_mbid":"r$it"}""" }
        server.enqueue(MockResponse().setBody("[$songs]"))
        val named = source.namedSongsBy(RelatedArtist("Ride", 0.6, mbid = "m2"))
        assertThat(named.map { it.title }).containsExactly("Song 1", "Song 2", "Song 3", "Song 4", "Song 5").inOrder()
        assertThat(named.first()).isEqualTo(FoundSong("Ride", "Song 1", album = "Nowhere", durationMs = 258_000))
        assertThat(server.takeRequest().path).isEqualTo("/1/popularity/top-recordings-for-artist/m2")
        assertThat(source.namedSongsBy(RelatedArtist("Ride", 0.6))).isEmpty() // a name alone isn't asked about
        server.enqueue(MockResponse().setBody("""{"code":404}"""))
        assertThat(source.namedSongsBy(RelatedArtist("Lush", 0.6, mbid = "m3"))).isEmpty()
        assertThat(server.requestCount).isEqualTo(2)
    }

    @Test fun `an error or an answer of another shape is no one near`() = runTest {
        for (body in listOf("<html>", "[]", """{"m2":[]}""", """{"m2":{"a":1}}""", """{"m2":[{"recording_mbid":"r"}]}""")) {
            server.enqueue(MockResponse().setBody(body))
            assertThat(source.relatedArtists(SeedArtist("Slowdive"), RadioDepth.MIXED)).isEmpty()
        }
        server.enqueue(MockResponse().setResponseCode(429))
        assertThat(source.relatedArtists(SeedArtist("Slowdive"), RadioDepth.MIXED)).isEmpty()
    }

    private companion object {
        const val SLOWDIVE = "f27ec8db-af05-4f36-916e-3d57f91ecf5e"
    }
}
