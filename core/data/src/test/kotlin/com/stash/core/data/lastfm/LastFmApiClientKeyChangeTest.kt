package com.stash.core.data.lastfm

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.lastfm.TestLastFmKeys.BUILD_KEY
import com.stash.core.data.lastfm.TestLastFmKeys.BUILD_SECRET
import com.stash.core.data.lastfm.TestLastFmKeys.OWN_KEY
import com.stash.core.data.lastfm.TestLastFmKeys.OWN_SECRET
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.FormBody
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import java.math.BigInteger
import java.security.MessageDigest

/**
 * The key typed in Settings signs the very next request ([LastFmApiClient] reads [LastFmCredentialsSource.current] per
 * call): no restart, and the secret never travels, only the signature made with it.
 */
class LastFmApiClientKeyChangeTest {

    private val sent = mutableListOf<Map<String, String>>()

    private val canned = Interceptor { chain ->
        val form = chain.request().body as FormBody
        sent += (0 until form.size).associate { form.name(it) to form.value(it) }
        Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("ok")
            .body("""{"scrobbles":{"@attr":{"accepted":1,"ignored":0}}}""".toResponseBody("application/json".toMediaType()))
            .build()
    }

    private val store = FakeLastFmUserKeyStore()
    private val credentials = LastFmCredentialsSource(
        LastFmCredentials(apiKey = BUILD_KEY, apiSecret = BUILD_SECRET),
        store,
        clearSession = {},
    )

    private val client = LastFmApiClient(
        okHttpClient = OkHttpClient.Builder().addInterceptor(canned).build(),
        credentials = credentials,
        rateLimitGate = LastFmRateLimitGate(),
        cacheDao = mockk(relaxed = true),
    )

    private suspend fun scrobbleOne() =
        client.scrobble(sessionKey = "sk", artist = "a", track = "t", timestampEpochSeconds = 1L).getOrThrow()

    /** Last.fm's signature: every parameter but format, sorted, then the secret, MD5. */
    private fun signatureOf(params: Map<String, String>, secret: String): String {
        val base = params.filterKeys { it != "format" && it != "api_sig" }.toSortedMap()
            .entries.joinToString("") { (k, v) -> k + v } + secret
        val md5 = MessageDigest.getInstance("MD5").digest(base.toByteArray(Charsets.UTF_8))
        return BigInteger(1, md5).toString(16).padStart(32, '0')
    }

    @Test fun `the key saved in Settings signs the next request, and removing it brings back the build's`() = runTest {
        scrobbleOne()
        credentials.saveOwnKey(OWN_KEY, OWN_SECRET)
        scrobbleOne()
        credentials.removeOwnKey()
        scrobbleOne()

        assertThat(sent.map { it["api_key"] }).containsExactly(BUILD_KEY, OWN_KEY, BUILD_KEY).inOrder()
        assertThat(sent[0]["api_sig"]).isEqualTo(signatureOf(sent[0], BUILD_SECRET))
        assertThat(sent[1]["api_sig"]).isEqualTo(signatureOf(sent[1], OWN_SECRET))
        assertThat(sent[2]["api_sig"]).isEqualTo(signatureOf(sent[2], BUILD_SECRET))
    }

    @Test fun `the secret itself never leaves the phone`() = runTest {
        credentials.saveOwnKey(OWN_KEY, OWN_SECRET)

        scrobbleOne()

        assertThat(sent.single().values).containsNoneOf(OWN_SECRET, BUILD_SECRET)
    }
}
