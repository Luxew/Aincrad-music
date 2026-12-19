package com.stash.core.data.lastfm

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.dao.LastFmCacheDao
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.FormBody
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test

/**
 * Phase 1 of v0.2 Smart Mix (docs/AUDITORIA_SMART_MIX.md): Aincrad Music sends Last.fm four methods,
 * `auth.getToken`, `auth.getSession`, `track.scrobble` and `track.updateNowPlaying`, and nothing else.
 * Every other method fails before the response cache and the network, as the "throttled" failure every
 * caller already handles.
 *
 * The client here is the app's own: built with the four-argument constructor Hilt uses.
 */
class LastFmApiClientMethodLockTest {

    /** The Last.fm method of every request that reached the network. */
    private val sent = mutableListOf<String>()

    private val answering = Interceptor { chain ->
        val method = chain.request().lastFmMethod()
        sent += method
        val body = when (method) {
            "auth.getToken" -> """{"token":"TOKEN"}"""
            "auth.getSession" -> """{"session":{"name":"listener","key":"SESSION","subscriber":0}}"""
            "track.scrobble" -> """{"scrobbles":{"@attr":{"accepted":1,"ignored":0}}}"""
            "track.updateNowPlaying" -> """{"nowplaying":{}}"""
            else -> """{"error":3,"message":"Invalid Method"}"""
        }
        Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("canned")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }

    /** Strict: a refused method must not even look in the response cache. */
    private val cacheDao = mockk<LastFmCacheDao>()

    private val client = LastFmApiClient(
        okHttpClient = OkHttpClient.Builder().addInterceptor(answering).build(),
        credentials = LastFmCredentials(apiKey = "key", apiSecret = "secret", proxyUrl = "https://proxy.example/lastfm"),
        rateLimitGate = LastFmRateLimitGate(),
        cacheDao = cacheDao,
    )

    private fun Request.lastFmMethod(): String =
        url.queryParameter("method")
            ?: (body as? FormBody)?.let { form -> (0 until form.size).firstOrNull { form.name(it) == "method" }?.let(form::value) }
            ?: "?"

    // -- The four that are sent --------------------------------------------------------------------------------------------

    @Test fun `connecting the account sends auth getToken and auth getSession`() = runTest {
        assertThat(client.getAuthToken().getOrThrow()).isEqualTo("TOKEN")
        assertThat(client.getSession("TOKEN").getOrThrow()).isEqualTo("listener" to "SESSION")

        assertThat(sent).containsExactly("auth.getToken", "auth.getSession").inOrder()
    }

    @Test fun `a scrobble and Now Playing are sent`() = runTest {
        assertThat(client.scrobble("SESSION", "Artist", "Song", timestampEpochSeconds = 1_700_000_000L).isSuccess).isTrue()
        assertThat(client.updateNowPlaying("SESSION", "Artist", "Song").isSuccess).isTrue()

        assertThat(sent).containsExactly("track.scrobble", "track.updateNowPlaying").inOrder()
    }

    // -- Everything else is refused before the cache and the network -------------------------------------------------------

    private suspend fun refused(): List<Pair<String, Result<*>>> = listOf(
        "track.love" to client.setLoved("SESSION", "Artist", "Song", loved = true),
        "track.unlove" to client.setLoved("SESSION", "Artist", "Song", loved = false),
        "track.getTopTags" to client.getTrackTopTags("Artist", "Song"),
        "artist.getTopTags" to client.getArtistTopTags("Artist"),
        "artist.getTopTags" to client.getArtistTopTagsAnswer("Artist"),
        "artist.getInfo" to client.getArtistInfo("Artist"),
        "artist.getSimilar" to client.getSimilarArtists("Artist"),
        "track.getSimilar" to client.getSimilarTracks("Artist", "Song"),
        "artist.getTopTracks" to client.getArtistTopTracks("Artist"),
        "user.getTopArtists" to client.getUserTopArtists("listener"),
        "user.getTopTracks" to client.getUserTopTracks("listener"),
        "tag.getTopArtists" to client.getTagTopArtists("rock"),
        "tag.getTopTracks" to client.getTagTopTracks("rock"),
        "track.getInfo" to client.getTrackInfo("Artist", "Song"),
        "track.getInfo" to client.getTrackInfo("Artist", "Song", username = "listener"),
        "track.getInfo" to client.getTrackInfo("Artist", "Song", proxyOnly = true),
        "user.getLovedTracks" to client.getUserLovedTracks("listener"),
        "user.getRecentTracks" to client.getUserRecentTracks("listener", fromSec = 0L, toSec = 1L),
        "user.getRecentTracks" to client.getUserRecentTracksSigned("SESSION", "listener", fromSec = 0L, toSec = 1L),
        "user.getRecentTracks" to runCatching { client.userRecentTracksJson("listener", fromSec = null, toSec = 1L, page = 1) },
        "user.getRecentTracks" to runCatching { client.userRecentTracksSignedJson("SESSION", "listener", fromSec = null, toSec = 1L, page = 1) },
        "user.getInfo" to client.getUserRegisteredAt("listener"),
    )

    @Test fun `every other method fails without a request or a cache read`() = runTest {
        val results = refused()

        for ((method, result) in results) {
            val failure = result.exceptionOrNull()
            assertThat(failure).isInstanceOf(LastFmMethodBlockedException::class.java)
            assertThat((failure as LastFmMethodBlockedException).method).isEqualTo(method)
        }
        assertThat(sent).isEmpty()
        coVerify(exactly = 0) { cacheDao.get(any()) }
    }

    @Test fun `a refused method reads as throttled, so callers record no data and delete nothing`() = runTest {
        for ((_, result) in refused()) {
            assertThat(result.exceptionOrNull()).isInstanceOf(LastFmRateLimitedException::class.java)
            assertThat(result.isLastFmRateLimited()).isTrue()
        }
    }

    // -- The policy itself ---------------------------------------------------------------------------------------------------

    @Test fun `the policy allows exactly the four methods`() {
        assertThat(LastFmMethodPolicy.ALLOWED)
            .containsExactly("auth.getToken", "auth.getSession", "track.scrobble", "track.updateNowPlaying")
        assertThat(LastFmMethodPolicy.readsAllowed).isFalse()
        assertThat(LastFmMethodPolicy.lovesAllowed).isFalse()
    }

    @Test fun `a key is for scrobbling only, and the credentials never print it`() {
        val credentials = LastFmCredentials(apiKey = "KEY123", apiSecret = "SECRET456", extraReadApiKeys = listOf("EXTRA789"))

        assertThat(credentials.isConfigured).isTrue()
        assertThat(credentials.canRead).isFalse()
        assertThat(credentials.toString()).doesNotContain("KEY123")
        assertThat(credentials.toString()).doesNotContain("SECRET456")
        assertThat(credentials.toString()).doesNotContain("EXTRA789")
    }
}
