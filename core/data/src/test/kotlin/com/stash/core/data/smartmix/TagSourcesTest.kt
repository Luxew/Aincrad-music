package com.stash.core.data.smartmix

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.musicbrainz.MusicBrainzClient
import com.stash.core.data.source.NO_CACHE
import com.stash.core.data.source.OutsideSource
import com.stash.core.data.source.SourceSwitches
import com.stash.core.data.source.TestVersion
import com.stash.core.data.source.openGate
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.Test

/** The places that know which songs carry a tag, answered in the shapes their documentation gives (read 2026-12-25). */
class TagSourcesTest {

    private val server = MockWebServer()
    private var on = true
    private lateinit var listenBrainz: ListenBrainzCandidates

    private var known = """[{"recording_mbid":"r1","percent":90.0},{"recording_mbid":"r2","percent":60.5}]"""
    private var others = "[]"
    private var facts: MockResponse = MockResponse().setBody(FACTS)

    @Before fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.requestUrl!!.encodedPath == "/1/metadata/recording/" -> facts
                request.requestUrl!!.queryParameter("pop_end") == "100" -> MockResponse().setBody(known)
                else -> MockResponse().setBody(others)
            }
        }
        server.start()
        listenBrainz = ListenBrainzCandidates(OkHttpClient(), TestVersion, NO_CACHE, mockk(), SourceSwitches { on || it != OutsideSource.LISTENBRAINZ }).apply {
            root = server.url("/")
            gate = openGate()
        }
    }

    @After fun tearDown() = server.shutdown()

    @Test fun `ListenBrainz gives the songs of every tag asked for, with their names, tags and years`() = runTest {
        val songs = listenBrainz.tagged(listOf("shoegaze", "dream pop"))!!
        assertThat(songs.map { it.title }).containsExactly("Alison", "Vapour Trail").inOrder()
        val alison = songs.first()
        assertThat(alison.artist).isEqualTo("Slowdive")
        assertThat(alison.year).isEqualTo(1993)
        assertThat(alison.known).isEqualTo(0.9)
        assertThat(alison.tags.map { it.name }).containsExactly("shoegaze", "dream pop").inOrder()
        assertThat(alison.tags.first().weight).isEqualTo(1f)
        assertThat(alison.artistTags.map { it.name }).containsExactly("british")
        // A song without tags of its own is read by its album's.
        assertThat(songs[1].tags.map { it.name }).containsExactly("shoegaze")

        val asked = server.takeRequest().requestUrl!!
        assertThat(asked.encodedPath).isEqualTo("/1/lb-radio/tags")
        assertThat(asked.queryParameterValues("tag")).containsExactly("shoegaze", "dream pop").inOrder()
        assertThat(asked.queryParameter("operator")).isEqualTo("AND")
    }

    @Test fun `only the songs of the years asked for`() = runTest {
        assertThat(listenBrainz.tagged(listOf("shoegaze"), 1990..1992)!!.map { it.title }).containsExactly("Vapour Trail")
    }

    @Test fun `no answer is not the same as no songs`() = runTest {
        known = "[]"
        assertThat(listenBrainz.tagged(listOf("nothing"))).isEmpty()
        known = "<html>"
        assertThat(listenBrainz.tagged(listOf("shoegaze"))).isNull()
        known = """[{"recording_mbid":"r1","percent":90.0}]"""
        facts = MockResponse().setResponseCode(500)
        assertThat(listenBrainz.tagged(listOf("shoegaze"))).isNull()
    }

    @Test fun `switched off, it isn't asked`() = runTest {
        on = false
        assertThat(listenBrainz.tagged(listOf("shoegaze"))).isNull()
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test fun `MusicBrainz is asked for recordings with every tag, first out in those years`() = runTest {
        val client = mockk<MusicBrainzClient>()
        coEvery { client.searchRecordings(any(), any()) } returns Json.parseToJsonElement(
            """{"recordings":[
                {"title":"Alison","first-release-date":"1993-05-17","tags":[{"name":"shoegaze","count":4}],
                 "artist-credit":[{"name":"Slowdive"}]},
                {"title":"Get Lucky","artist-credit":[{"name":"Daft Punk","joinphrase":" feat. "},{"name":"Pharrell Williams"}]},
                {"title":"No artist"}]}""",
        ).jsonObject
        val songs = MusicBrainzTagged(client).tagged(listOf("shoegaze", "dream pop"), 1990..1999)!!
        coVerify { client.searchRecordings("""tag:"shoegaze" AND tag:"dream pop" AND firstreleasedate:[1990 TO 1999-12-31]""", any()) }
        assertThat(songs.map { it.artist }).containsExactly("Slowdive", "Daft Punk feat. Pharrell Williams").inOrder()
        assertThat(songs.first().year).isEqualTo(1993)
        assertThat(songs.first().tags.map { it.name }).containsExactly("shoegaze")
        assertThat(songs[1].year).isNull()

        coEvery { client.searchRecordings(any(), any()) } returns null
        assertThat(MusicBrainzTagged(client).tagged(listOf("shoegaze"))).isNull()
    }

    private companion object {
        const val FACTS = """{
            "r1":{"artist":{"name":"Slowdive"},"recording":{"name":"Alison"},"release":{"name":"Souvlaki","year":1993},
                  "tag":{"recording":[{"tag":"shoegaze","count":8},{"tag":"dream pop","count":4},{"tag":"dream-pop","count":2}],
                         "artist":[{"tag":"british","count":1}]}},
            "r2":{"artist":{"name":"Ride"},"recording":{"name":"Vapour Trail"},"release":{"name":"Nowhere","year":1990},
                  "tag":{"release_group":[{"tag":"shoegaze","count":3}]}}}"""
    }
}
