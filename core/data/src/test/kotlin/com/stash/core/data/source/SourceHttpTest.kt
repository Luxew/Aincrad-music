package com.stash.core.data.source

import com.google.common.truth.Truth.assertThat
import com.stash.core.common.source.SourceGate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class SourceHttpTest {

    @get:Rule val folder = TemporaryFolder()
    private val server = MockWebServer()
    private val kept = SourceFreshness(foundS = 3_600, missingS = 60)

    @Before fun setUp() = server.start()

    @After fun tearDown() = server.shutdown()

    private fun url(path: String = "/thing") = server.url(path).toString()

    private fun json(body: String = """{"a":1}""") =
        MockResponse().setHeader("Content-Type", "application/json").setBody(body)

    private fun http(gate: SourceGate = openGate(), keeping: Boolean = false) = SourceHttp(
        OkHttpClient(), TEST_USER_AGENT, gate,
        cache = if (keeping) SourceCache(folder.newFolder()).cache else null,
        kept = kept.takeIf { keeping },
    )

    @Test fun `it asks under the app's own name`() = runTest {
        server.enqueue(json())
        val reply = http().get(url(), 5_000) as SourceReply.Answer
        assertThat(reply.ok).isTrue()
        assertThat(reply.body).isEqualTo("""{"a":1}""")
        assertThat(server.takeRequest().getHeader("User-Agent")).isEqualTo(TEST_USER_AGENT)
    }

    @Test fun `an answer is kept, and a kept one is given even while the source is paused`() = runTest {
        server.enqueue(json())
        val gate = openGate()
        val http = http(gate, keeping = true)
        http.get(url(), 5_000)
        gate.refused()

        assertThat((http.get(url(), 5_000) as SourceReply.Answer).body).isEqualTo("""{"a":1}""")
        assertThat(http.get(url("/other"), 5_000)).isEqualTo(SourceReply.Paused)
        assertThat(server.requestCount).isEqualTo(1)
    }

    @Test fun `no such thing is kept too, and so is a redirect`() = runTest {
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setResponseCode(307).setHeader("Location", url("/moved")))
        server.enqueue(json())
        val http = http(keeping = true)

        repeat(2) { assertThat((http.get(url("/missing"), 5_000) as SourceReply.Answer).missing).isTrue() }
        repeat(2) { assertThat((http.get(url("/listing"), 5_000) as SourceReply.Answer).ok).isTrue() }
        assertThat(server.requestCount).isEqualTo(3)
    }

    @Test fun `what the source says about keeping its answers goes first`() = runTest {
        repeat(2) { server.enqueue(json().setHeader("Cache-Control", "no-store")) }
        val http = http(keeping = true)
        repeat(2) { http.get(url(), 5_000) }
        assertThat(server.requestCount).isEqualTo(2)
    }

    @Test fun `a server error or a maintenance page isn't kept`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setHeader("Content-Type", "text/html").setBody("<html>maintenance</html>"))
        server.enqueue(json())
        val http = http(keeping = true)
        repeat(3) { http.get(url(), 5_000) }
        assertThat((http.get(url(), 5_000) as SourceReply.Answer).ok).isTrue()
        assertThat(server.requestCount).isEqualTo(3)
    }

    @Test fun `failing again and again stops the asking`() = runTest {
        repeat(3) { server.enqueue(MockResponse().setResponseCode(502)) }
        val http = http(openGate(failures = 3))
        repeat(3) { assertThat((http.get(url(), 5_000) as SourceReply.Answer).code).isEqualTo(502) }
        assertThat(http.get(url(), 5_000)).isEqualTo(SourceReply.Paused)
        assertThat(server.requestCount).isEqualTo(3)
    }

    @Test fun `a connection cut short counts as a failure`() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        val http = http(openGate(failures = 1))
        assertThat(http.get(url(), 5_000)).isInstanceOf(SourceReply.Unreachable::class.java)
        assertThat(http.get(url(), 5_000)).isEqualTo(SourceReply.Paused)
    }

    @Test fun `a phone without network isn't the source failing`() = runTest {
        val gate = openGate(failures = 1)
        val noDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = throw UnknownHostException(hostname)
        }
        val offline = OkHttpClient.Builder().dns(noDns).build()
        val http = SourceHttp(offline, TEST_USER_AGENT, gate)
        assertThat(http.get("https://musicbrainz.example/", 5_000)).isInstanceOf(SourceReply.Unreachable::class.java)
        assertThat(gate.pausedForMs()).isEqualTo(0L)
    }

    @Test fun `it waits as long as the source asks when that is soon`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503).setHeader("Retry-After", "4"))
        server.enqueue(json())
        val reply = http().get(url(), 5_000, retries = 2, retryMs = 1_000) { it is SourceReply.Answer && it.code == 503 }
        assertThat((reply as SourceReply.Answer).ok).isTrue()
        assertThat(currentTime).isEqualTo(4_000L)
    }

    @Test fun `a long wait isn't waited for - the source is left alone that long`() = runTest {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "120"))
        val gate = SourceGate("test", 0L, now = { currentTime })
        val http = http(gate)
        val reply = http.get(url(), 5_000, retries = 2) { true }
        assertThat((reply as SourceReply.Answer).code).isEqualTo(429)
        assertThat(gate.pausedForMs()).isEqualTo(120_000L)

        advanceTimeBy(120_000L)
        server.enqueue(json())
        assertThat((http.get(url(), 5_000) as SourceReply.Answer).ok).isTrue()
    }

    @Test fun `it gives up on a source that takes too long`() = runTest {
        server.enqueue(json().setHeadersDelay(5, TimeUnit.SECONDS))
        assertThat(http().get(url(), 200)).isInstanceOf(SourceReply.Unreachable::class.java)
    }

    @Test fun `cancelling the caller cancels the request and isn't a failure`() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val gate = openGate(failures = 1)
        val started = CompletableDeferred<Unit>()
        val asking = async(Dispatchers.IO) {
            started.complete(Unit)
            http(gate).get(url(), 60_000)
        }
        started.await()
        withContext(Dispatchers.IO) { server.takeRequest(5, TimeUnit.SECONDS) }
        asking.cancelAndJoin()

        assertThat(asking.isCancelled).isTrue()
        assertThat(gate.pausedForMs()).isEqualTo(0L)
    }
}
