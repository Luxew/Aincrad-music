package com.stash.core.data.lastfm

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.db.dao.ListeningEventDao
import com.stash.core.data.db.dao.ScrobbleStatusCount
import com.stash.core.data.db.entity.ListeningEventEntity
import com.stash.core.data.db.entity.ScrobbleStatus
import com.stash.core.data.db.entity.TrackEntity
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.FormBody
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.UnknownHostException

/**
 * The airplane-mode test of Smart Mix phase 1 (design v2 §4 and §11), on the real queue and the real Last.fm client with
 * a stand-in Last.fm server: listens recorded offline stay pending, the passes made offline cost one request and then
 * none, and once the network is back (the retry worker's pass) each listen reaches Last.fm exactly once and is marked
 * sent. A listen Last.fm ignores is rejected and never sent again; a play from another device is never offered.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class LastFmScrobbleOnceTest {

    private lateinit var db: StashDatabase
    private lateinit var dao: ListeningEventDao

    /** Airplane mode: every request fails before it reaches Last.fm. */
    private var offline = false

    /** Requests the app tried, offline or not. */
    private var attempts = 0

    /** The `timestamp` of each scrobble Last.fm received, in order. */
    private val received = mutableListOf<Long>()

    /** Timestamps Last.fm ignores as too old (ignoredMessage code 3). */
    private val tooOld = mutableSetOf<Long>()

    private val retries = FakeScrobbleRetryScheduler()
    private val session = LastFmSession(username = "u", sessionKey = "sk")

    private val lastFm = Interceptor { chain ->
        attempts++
        if (offline) throw UnknownHostException("ws.audioscrobbler.com")
        val form = chain.request().body as FormBody
        val fields = (0 until form.size).associate { form.name(it) to form.value(it) }
        assertThat(fields["method"]).isEqualTo("track.scrobble")
        val timestamp = fields.getValue("timestamp").toLong()
        received += timestamp
        val body = if (timestamp in tooOld) {
            """{"scrobbles":{"scrobble":{"ignoredMessage":{"code":"3","#text":"Timestamp too old"}},"@attr":{"accepted":0,"ignored":1}}}"""
        } else {
            """{"scrobbles":{"scrobble":{"ignoredMessage":{"code":"0","#text":""}},"@attr":{"accepted":1,"ignored":0}}}"""
        }
        Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }

    private lateinit var scrobbler: LastFmScrobbler

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StashDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.listeningEventDao()
        val sessionPreference = mockk<LastFmSessionPreference>(relaxed = true)
        every { sessionPreference.session } returns flowOf(session)
        every { sessionPreference.firstArtistOnly } returns flowOf(false)
        val credentials = LastFmCredentials(apiKey = "key", apiSecret = "secret")
        val gate = LastFmRateLimitGate()
        scrobbler = LastFmScrobbler(
            apiClient = LastFmApiClient(
                okHttpClient = OkHttpClient.Builder().addInterceptor(lastFm).build(),
                credentials = credentials,
                rateLimitGate = gate,
                cacheDao = mockk(relaxed = true),
            ),
            sessionPreference = sessionPreference,
            listeningEventDao = dao,
            trackDao = db.trackDao(),
            credentials = LastFmCredentialsSource.fixed(credentials),
            rateLimitGate = gate,
            retryScheduler = retries,
        )
    }

    @After
    fun tearDown() = db.close()

    private suspend fun listen(atSeconds: Long, originDevice: String? = null) {
        dao.insert(
            ListeningEventEntity(
                trackId = TRACK_ID,
                startedAt = atSeconds * 1_000L,
                completedAt = atSeconds * 1_000L + 30_000L,
                scrobbled = originDevice != null,
                originDevice = originDevice,
            ),
        )
    }

    private fun statuses(): List<String> = db.openHelper.readableDatabase
        .query("SELECT scrobble_status FROM listening_events ORDER BY started_at")
        .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }

    @Test
    fun `listens made in airplane mode each reach Last-fm once when the network is back`() = runTest {
        db.trackDao().insert(TrackEntity(id = TRACK_ID, title = "Song", artist = "Band", album = "Album", durationMs = 200_000))
        offline = true
        listen(1_700_000_001L)
        listen(1_700_000_301L)
        listen(1_700_000_601L)

        // A tap on "Sync now" offline: one request, nothing marked, and the retry worker asked for.
        val tap = scrobbler.drainNow()
        assertThat(tap.held).isTrue()
        assertThat(tap.submitted).isEqualTo(0)
        assertThat(attempts).isEqualTo(1)

        // Two more listens offline: their automatic passes are held by the backoff and touch no network.
        listen(1_700_000_901L)
        scrobbler.drainQueue(session)
        listen(1_700_001_201L)
        scrobbler.drainQueue(session)
        assertThat(attempts).isEqualTo(1)
        assertThat(retries.scheduled).isEqualTo(3)
        assertThat(dao.pendingScrobbles()).hasSize(5)
        assertThat(statuses()).containsExactly(*Array(5) { ScrobbleStatus.PENDING })

        // The network is back: WorkManager runs the retry worker's pass.
        offline = false
        assertThat(scrobbler.drainForRetry()).isEqualTo(LastFmScrobbler.PassEnd.DRAINED)

        assertThat(received)
            .containsExactly(1_700_000_001L, 1_700_000_301L, 1_700_000_601L, 1_700_000_901L, 1_700_001_201L)
            .inOrder()
        assertThat(dao.pendingScrobbles()).isEmpty()
        assertThat(statuses()).containsExactly(*Array(5) { ScrobbleStatus.SENT })

        // Every later pass, automatic, manual or the worker's, sends none of them again.
        scrobbler.drainQueue(session)
        scrobbler.drainNow()
        assertThat(scrobbler.drainForRetry()).isEqualTo(LastFmScrobbler.PassEnd.DRAINED)
        assertThat(received).hasSize(5)
    }

    @Test
    fun `a listen Last-fm ignores is rejected and a play from another device is never offered`() = runTest {
        db.trackDao().insert(TrackEntity(id = TRACK_ID, title = "Song", artist = "Band", album = "Album", durationMs = 200_000))
        listen(1_600_000_000L)
        tooOld += 1_600_000_000L
        listen(1_700_000_000L)
        listen(1_700_000_300L, originDevice = "web")

        val pass = scrobbler.drainNow()

        assertThat(pass.submitted).isEqualTo(1)
        assertThat(pass.refused).isEqualTo(1)
        assertThat(received).containsExactly(1_600_000_000L, 1_700_000_000L).inOrder()
        assertThat(statuses()).containsExactly(ScrobbleStatus.REJECTED, ScrobbleStatus.SENT, ScrobbleStatus.INELIGIBLE).inOrder()
        assertThat(dao.scrobbleStatusCounts().first()).containsExactly(
            ScrobbleStatusCount(ScrobbleStatus.REJECTED, 1),
            ScrobbleStatusCount(ScrobbleStatus.SENT, 1),
            ScrobbleStatusCount(ScrobbleStatus.INELIGIBLE, 1),
        )

        scrobbler.drainNow()
        assertThat(received).hasSize(2)
    }

    private companion object {
        const val TRACK_ID = 1L
    }
}
