package com.stash.core.data.lastfm

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.dao.ListeningEventDao
import com.stash.core.data.db.dao.TrackDao
import com.stash.core.data.db.entity.ListeningEventEntity
import com.stash.core.data.db.entity.ScrobbleStatus
import com.stash.core.data.db.entity.TrackEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * What each listen becomes on Last.fm (Smart Mix phase 1, design v2 §5.1): sent when Last.fm records it, rejected when
 * Last.fm refuses or ignores it, ineligible when it is never offered. Every one of those leaves the queue for good; only a
 * failure that is not the play's own (offline, outage, the day's limit) keeps it pending, and asks for the retry worker.
 */
class LastFmScrobbleStatusTest {

    private val session = LastFmSession(username = "u", sessionKey = "sk")

    private fun event(id: Long) = ListeningEventEntity(id = id, trackId = id, startedAt = 1_000_000L * id, completedAt = 1_000_000L * id)

    private fun track(id: Long, title: String = "t$id", artist: String = "a$id") =
        TrackEntity(id = id, title = title, artist = artist, album = "al", durationMs = 180_000)

    private val apiClient: LastFmApiClient = mockk(relaxed = true)
    private val dao: ListeningEventDao = mockk(relaxed = true)
    private val trackDao: TrackDao = mockk(relaxed = true)
    private val retries = FakeScrobbleRetryScheduler()
    private val sessionPreference: LastFmSessionPreference = mockk(relaxed = true)

    private fun scrobbler(
        hasSession: Boolean = true,
        credentials: LastFmCredentialsSource = LastFmCredentialsSource.fixed(LastFmCredentials(apiKey = "k", apiSecret = "s")),
    ): LastFmScrobbler {
        every { sessionPreference.session } returns flowOf(if (hasSession) session else null)
        every { sessionPreference.firstArtistOnly } returns flowOf(false)
        return LastFmScrobbler(
            apiClient = apiClient,
            sessionPreference = sessionPreference,
            listeningEventDao = dao,
            trackDao = trackDao,
            credentials = credentials,
            rateLimitGate = LastFmRateLimitGate(),
            retryScheduler = retries,
        )
    }

    private fun lastFmAnswers(byArtist: Map<String, Result<LastFmScrobbleAck>>) {
        coEvery { apiClient.scrobble(any(), any(), any(), any(), any()) } answers {
            byArtist[secondArg()] ?: Result.success(LastFmScrobbleAck.RECORDED)
        }
    }

    @Test
    fun `a recorded play is sent and one Last-fm ignored is rejected, and the pass goes on`() = runTest {
        coEvery { dao.pendingScrobbles(any()) } returns (1L..4L).map { event(it) }
        coEvery { trackDao.getById(any()) } answers { track(firstArg()) }
        // Artist ignored, track ignored, timestamp too old (Last.fm's ignoredMessage codes 1, 2, 3).
        lastFmAnswers(
            mapOf(
                "a1" to Result.success(LastFmScrobbleAck(1)),
                "a2" to Result.success(LastFmScrobbleAck(2)),
                "a3" to Result.success(LastFmScrobbleAck(3)),
            ),
        )

        val result = scrobbler().drainNow()

        coVerify { dao.markScrobbled(1L, ScrobbleStatus.REJECTED) }
        coVerify { dao.markScrobbled(2L, ScrobbleStatus.REJECTED) }
        coVerify { dao.markScrobbled(3L, ScrobbleStatus.REJECTED) }
        coVerify { dao.markScrobbled(4L, ScrobbleStatus.SENT) }
        assertThat(result.submitted).isEqualTo(1)
        assertThat(result.refused).isEqualTo(3)
        assertThat(result.held).isFalse()
        assertThat(retries.scheduled).isEqualTo(0)
    }

    @Test
    fun `the day's scrobble limit keeps the play pending and waits for the retry`() = runTest {
        coEvery { dao.pendingScrobbles(any()) } returns (1L..3L).map { event(it) }
        coEvery { trackDao.getById(any()) } answers { track(firstArg()) }
        lastFmAnswers(mapOf("a2" to Result.success(LastFmScrobbleAck(LastFmScrobbleAck.IGNORED_DAILY_LIMIT))))

        val result = scrobbler().drainNow()

        coVerify { dao.markScrobbled(1L, ScrobbleStatus.SENT) }
        coVerify(exactly = 0) { dao.markScrobbled(2L, any()) }
        // Stopped there: the third would hit the same limit.
        coVerify(exactly = 2) { apiClient.scrobble(any(), any(), any(), any(), any()) }
        assertThat(result.held).isTrue()
        assertThat(retries.scheduled).isEqualTo(1)
    }

    @Test
    fun `a deleted song and one without artist or title are ineligible and never sent`() = runTest {
        coEvery { dao.pendingScrobbles(any()) } returns (1L..4L).map { event(it) }
        coEvery { trackDao.getById(1L) } returns null
        coEvery { trackDao.getById(2L) } returns track(2L, title = " ")
        coEvery { trackDao.getById(3L) } returns track(3L, artist = "")
        coEvery { trackDao.getById(4L) } returns track(4L)
        lastFmAnswers(emptyMap())

        val result = scrobbler().drainNow()

        coVerify { dao.markScrobbled(1L, ScrobbleStatus.INELIGIBLE) }
        coVerify { dao.markScrobbled(2L, ScrobbleStatus.INELIGIBLE) }
        coVerify { dao.markScrobbled(3L, ScrobbleStatus.INELIGIBLE) }
        coVerify { dao.markScrobbled(4L, ScrobbleStatus.SENT) }
        coVerify(exactly = 1) { apiClient.scrobble(any(), "a4", any(), any(), any()) }
        coVerify(exactly = 1) { apiClient.scrobble(any(), any(), any(), any(), any()) }
        assertThat(result.submitted).isEqualTo(1)
        assertThat(result.refused).isEqualTo(3)
    }

    @Test
    fun `an offline pass asks for the retry worker, a pass that gets through does not`() = runTest {
        coEvery { dao.pendingScrobbles(any()) } returns listOf(event(1))
        coEvery { trackDao.getById(any()) } answers { track(firstArg()) }
        coEvery { apiClient.scrobble(any(), any(), any(), any(), any()) } returns Result.failure(java.net.UnknownHostException("offline"))
        val s = scrobbler()

        s.drainQueue(session) // fails: held
        s.drainQueue(session) // the backoff skips the network: still held
        assertThat(retries.scheduled).isEqualTo(2)

        lastFmAnswers(emptyMap())
        s.drainNow()
        assertThat(retries.scheduled).isEqualTo(2)
    }

    @Test
    fun `a revoked session asks for no retry`() = runTest {
        coEvery { dao.pendingScrobbles(any()) } returns listOf(event(1))
        coEvery { trackDao.getById(any()) } answers { track(firstArg()) }
        coEvery { apiClient.scrobble(any(), any(), any(), any(), any()) } returns Result.failure(LastFmApiException(9, "Invalid session key"))

        scrobbler().drainNow()

        assertThat(retries.scheduled).isEqualTo(0)
        coVerify(exactly = 0) { dao.markScrobbled(any(), any()) }
    }

    @Test
    fun `the worker's pass is a probe that leaves its retry to WorkManager`() = runTest {
        coEvery { dao.pendingScrobbles(any()) } returns listOf(event(1))
        coEvery { trackDao.getById(any()) } answers { track(firstArg()) }
        coEvery { apiClient.scrobble(any(), any(), any(), any(), any()) } returns Result.failure(java.net.UnknownHostException("offline"))
        val s = scrobbler()
        s.drainQueue(session) // opens the backoff
        val before = retries.scheduled

        // Still offline: held, the request did go out despite the backoff, and no second worker is asked for.
        assertThat(s.drainForRetry()).isEqualTo(LastFmScrobbler.PassEnd.HELD)
        coVerify(exactly = 2) { apiClient.scrobble(any(), any(), any(), any(), any()) }
        assertThat(retries.scheduled).isEqualTo(before)

        lastFmAnswers(emptyMap())
        assertThat(s.drainForRetry()).isEqualTo(LastFmScrobbler.PassEnd.DRAINED)
        coVerify { dao.markScrobbled(1L, ScrobbleStatus.SENT) }
    }

    @Test
    fun `without a key plays wait, nothing goes out, and the key saved in Settings sends them`() = runTest {
        coEvery { dao.pendingScrobbles(any()) } returns (1L..2L).map { event(it) }
        coEvery { trackDao.getById(any()) } answers { track(firstArg()) }
        lastFmAnswers(emptyMap())
        val credentials = LastFmCredentialsSource(LastFmCredentials(apiKey = "", apiSecret = ""), FakeLastFmUserKeyStore(), clearSession = {})
        val s = scrobbler(credentials = credentials)

        val waiting = s.drainNow()
        s.notifyNowPlaying("a1", "t1")

        assertThat(waiting.submitted).isEqualTo(0)
        assertThat(waiting.held).isTrue()
        assertThat(s.drainForRetry()).isNull()
        coVerify(exactly = 0) { apiClient.scrobble(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { apiClient.updateNowPlaying(any(), any(), any(), any()) }
        coVerify(exactly = 0) { dao.markScrobbled(any(), any()) }
        // A connection would not fix a missing key: no retry is asked for.
        assertThat(retries.scheduled).isEqualTo(0)

        assertThat(credentials.saveOwnKey(TestLastFmKeys.OWN_KEY, TestLastFmKeys.OWN_SECRET)).isEqualTo(LastFmKeySave.SAVED)
        val sent = s.drainNow()

        assertThat(sent.submitted).isEqualTo(2)
        coVerify { dao.markScrobbled(1L, ScrobbleStatus.SENT) }
        coVerify { dao.markScrobbled(2L, ScrobbleStatus.SENT) }
    }

    @Test
    fun `at startup a pass waits for the saved key instead of signing without one`() = runTest {
        coEvery { dao.pendingScrobbles(any()) } returns listOf(event(1L))
        coEvery { trackDao.getById(any()) } answers { track(firstArg()) }
        lastFmAnswers(emptyMap())
        val store = FakeLastFmUserKeyStore(loadedNow = false)
        val s = scrobbler(credentials = LastFmCredentialsSource(LastFmCredentials(apiKey = "", apiSecret = ""), store, clearSession = {}))

        val pass = async { s.drainNow() }
        runCurrent()
        coVerify(exactly = 0) { apiClient.scrobble(any(), any(), any(), any(), any()) }
        store.saved.value = TestLastFmKeys.own()
        store.loaded.complete(Unit)

        assertThat(pass.await().submitted).isEqualTo(1)
        coVerify { dao.markScrobbled(1L, ScrobbleStatus.SENT) }
    }

    @Test
    fun `without a session the worker has nothing to retry`() = runTest {
        assertThat(scrobbler(hasSession = false).drainForRetry()).isNull()
        coVerify(exactly = 0) { apiClient.scrobble(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `the worker retries only while plays are held`() {
        assertThat(LastFmScrobbleWorker.resultOf(LastFmScrobbler.PassEnd.HELD))
            .isEqualTo(androidx.work.ListenableWorker.Result.retry())
        assertThat(LastFmScrobbleWorker.resultOf(LastFmScrobbler.PassEnd.DRAINED))
            .isEqualTo(androidx.work.ListenableWorker.Result.success())
        assertThat(LastFmScrobbleWorker.resultOf(LastFmScrobbler.PassEnd.SESSION_REVOKED))
            .isEqualTo(androidx.work.ListenableWorker.Result.success())
        assertThat(LastFmScrobbleWorker.resultOf(null)).isEqualTo(androidx.work.ListenableWorker.Result.success())
    }
}
