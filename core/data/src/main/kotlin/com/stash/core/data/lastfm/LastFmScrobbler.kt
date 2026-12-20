package com.stash.core.data.lastfm

import android.util.Log
import com.stash.core.common.primaryArtist
import com.stash.core.data.db.dao.ListeningEventDao
import com.stash.core.data.db.dao.TrackDao
import com.stash.core.data.db.entity.ListeningEventEntity
import com.stash.core.data.db.entity.ScrobbleStatus
import com.stash.core.data.db.entity.TrackEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pulls pending listening events out of [ListeningEventDao], resolves
 * the Track metadata, and submits them to Last.fm as scrobbles. Each
 * listen leaves the queue once, with what became of it
 * ([ScrobbleStatus]: sent, rejected or ineligible); failures are retried
 * at next trigger (app start, new listen event, manual "Sync scrobbles"
 * button) and, when a pass is held, by [LastFmScrobbleWorker] once a
 * connection is back, even with the app closed.
 *
 * Runs only when the user has connected Last.fm (session key present).
 * Safe to construct-and-inject unconditionally — [start] is a no-op
 * until a session key appears, so users without Last.fm pay nothing.
 *
 * The queue drains every time a new listen event is recorded (via a
 * Flow of the pending count).
 */
@Singleton
class LastFmScrobbler @Inject constructor(
    private val apiClient: LastFmApiClient,
    private val sessionPreference: LastFmSessionPreference,
    private val listeningEventDao: ListeningEventDao,
    private val trackDao: TrackDao,
    /** The key in force, read when a pass starts: a key saved in Settings applies without a restart. */
    private val credentials: LastFmCredentialsSource,
    private val rateLimitGate: LastFmRateLimitGate,
    private val retryScheduler: ScrobbleRetryScheduler,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * One drain at a time. The automatic pass (on connect and on every listen)
     * and the Settings "Sync scrobbles now" button both drain; run together, the
     * two passes loaded the same unscrobbled rows and each submitted them, and
     * Last.fm keeps duplicate scrobbles. A pass that waits here reloads the
     * queue once it runs, so it only sends what the other pass left.
     */
    private val drainLock = Mutex()

    /**
     * Must be called once from Application.onCreate. Runs with or without a key: one typed in Settings later applies
     * from the next pass ([drainQueue] checks it), and there is no session to drain until it connects.
     */
    fun start() {
        scope.launch {
            combine(
                sessionPreference.session,
                listeningEventDao.pendingScrobbleCount().distinctUntilChanged(),
            ) { session, _ ->
                session
            }.collect { session ->
                if (session != null) drainQueue(session)
            }
        }
    }

    /**
     * Manually drain the pending-scrobble queue once, on demand. Used by
     * the Settings "Sync scrobbles now" button — after the user finishes
     * the Last.fm connect handshake, they can tap this to push the full
     * backlog of accumulated plays. When the session is null the call is
     * a cheap no-op so the UI can surface a "Connect first" message.
     *
     * A tap is a deliberate probe, so it goes out even while the automatic
     * drain is backing off: the user taps because the network is back.
     * Honouring the breaker here made the button do nothing for up to an hour
     * after one failed pass and report "No new scrobbles to send" beside a
     * card still showing plays queued.
     */
    suspend fun drainNow(): DrainResult {
        val session = runCatching { sessionPreference.session.firstOrNull() }.getOrNull()
            ?: return DrainResult(submitted = 0, sessionPresent = false)
        val pass = drainQueue(session, manual = true)
        return DrainResult(
            submitted = pass.sent,
            sessionPresent = pass.end != PassEnd.SESSION_REVOKED,
            held = pass.end == PassEnd.HELD,
            refused = pass.refused,
        )
    }

    /**
     * One pass for [LastFmScrobbleWorker], which runs once a connection is back: a probe like [drainNow], so the
     * backoff does not hold it. Null without a session (disconnected meanwhile: nothing to retry).
     */
    internal suspend fun drainForRetry(): PassEnd? {
        // Without a key a connection fixes nothing: no retry.
        if (!credentials.ready().isConfigured) return null
        val session = runCatching { sessionPreference.session.firstOrNull() }.getOrNull() ?: return null
        return drainQueue(session, manual = true, fromRetry = true).end
    }

    /**
     * Fire-and-forget now-playing notification. Call this when the user
     * starts playing a track (including repeats — each play start is a
     * fresh now-playing ping). No retry on failure; Last.fm treats
     * now-playing as best-effort.
     */
    suspend fun notifyNowPlaying(artist: String, track: String, album: String? = null) {
        if (!credentials.ready().isConfigured) return
        val session = runCatching { sessionPreference.session.firstOrNull() }.getOrNull()
            ?: return
        val submitArtist = scrobbleArtist(artist)
        runCatching {
            apiClient.updateNowPlaying(
                sessionKey = session.sessionKey,
                artist = submitArtist,
                track = track,
                album = album,
            )
        }.onFailure {
            Log.w(TAG, "now-playing update failed", it)
        }
    }

    /**
     * Result of a [drainNow] invocation, surfaced to the Settings UI.
     *
     * @property submitted plays Last.fm recorded in this pass.
     * @property held true when the pass stopped on a failure (offline, Last.fm
     *   down) and left plays queued for a later retry, so the UI can say so
     *   instead of "No new scrobbles to send".
     * @property refused plays this pass took out of the queue without
     *   Last.fm recording them (rejected or ineligible, see [ScrobbleStatus]).
     */
    data class DrainResult(
        val submitted: Int,
        val sessionPresent: Boolean,
        val held: Boolean = false,
        val refused: Int = 0,
    )

    /** How a drain pass ended. */
    internal enum class PassEnd {
        /** Everything it loaded was handled (or there was nothing to send). */
        DRAINED,

        /** Stopped on a failure, or skipped by the backoff; plays stay queued. */
        HELD,

        /** Last.fm rejected the session key, which is now cleared. */
        SESSION_REVOKED,
    }

    /** One pass: how it ended, and the plays it took out of the queue (recorded, or refused for good). */
    internal data class Pass(val end: PassEnd, val sent: Int = 0, val refused: Int = 0)

    /**
     * Submits up to 100 pending events per pass. Last.fm allows
     * `track.scrobble` to submit up to 50 events in one call via the
     * `artist[0]`/`track[0]`/etc. array syntax, but the simpler per-call
     * submission works fine for the low volumes we expect here.
     */
    // Internal so tests can run an automatic pass ([manual] false) directly.
    internal suspend fun drainQueue(session: LastFmSession, manual: Boolean = false, fromRetry: Boolean = false): Pass {
        // Waits for the saved key to be read: at startup the session can come first, and a pass signed with the
        // build's blank key would fail. Without a key (removed, or one that no longer opens) plays stay queued,
        // and no retry is asked for: a connection would not fix it.
        if (!credentials.ready().isConfigured) return Pass(PassEnd.HELD)
        val pass = drainLock.withLock { drainQueueLocked(session, manual) }
        // Held plays wait for the network to come back: the worker needs a connection and backs off on its own. Not
        // from the worker's own pass, which asks for its retry by its result instead (WorkManager keeps one either way).
        if (pass.end == PassEnd.HELD && !fromRetry) retryScheduler.schedule()
        return pass
    }

    private suspend fun drainQueueLocked(session: LastFmSession, manual: Boolean): Pass {
        // Offline, every submission in this pass is doomed, and a pass runs
        // on EVERY recorded listen. Backing off after consecutive failures
        // turns a session's worth of guaranteed-to-fail requests — each one
        // paying DNS plus a connect timeout and holding the radio awake —
        // into one probe per cooldown. Rows are never dropped, only deferred.
        // A manual sync is that probe, so it skips the check (see [drainNow]).
        val now = System.currentTimeMillis()
        if (!manual && rateLimitGate.isOpen(SCROBBLE_GATE_KEY, now)) return Pass(PassEnd.HELD)

        val pending = runCatching { listeningEventDao.pendingScrobbles(limit = 100) }
            .getOrElse {
                Log.w(TAG, "Failed to load pending scrobbles", it)
                return Pass(PassEnd.HELD)
            }
        var sent = 0
        var refused = 0
        for (event in pending) {
            val track = runCatching { trackDao.getById(event.trackId) }.getOrNull()
            // Track deleted between recording and scrobbling, or one Last.fm
            // could only refuse (no artist or title): never sent, and out of the
            // queue so a dead row is not retried forever.
            if (track == null || track.title.isBlank() || track.artist.isBlank()) {
                if (mark(event, ScrobbleStatus.INELIGIBLE)) refused++
                continue
            }
            when (submit(session, event, track)) {
                SubmitOutcome.SENT -> sent++
                SubmitOutcome.REFUSED -> refused++
                SubmitOutcome.RETRY_LATER -> {
                    // Stop at the first failure rather than marching the rest of
                    // the backlog into the same wall: nothing about row 2 can
                    // succeed for a reason row 1 did not already disprove. The
                    // remaining rows stay pending for the next trigger.
                    rateLimitGate.recordRateLimited(SCROBBLE_GATE_KEY, now)
                    return Pass(PassEnd.HELD, sent, refused)
                }
                SubmitOutcome.SESSION_REVOKED -> {
                    forgetRevokedSession(session)
                    return Pass(PassEnd.SESSION_REVOKED, sent, refused)
                }
            }
        }
        rateLimitGate.recordSuccess(SCROBBLE_GATE_KEY)
        return Pass(PassEnd.DRAINED, sent, refused)
    }

    /** Takes [event] out of the queue as [status]; false when the write failed (it stays pending, and goes again). */
    private suspend fun mark(event: ListeningEventEntity, status: String): Boolean =
        try {
            listeningEventDao.markScrobbled(event.id, status)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "could not record scrobble status for event ${event.id}", e)
            false
        }

    /** What one [submit] means for the rest of the pass. */
    private enum class SubmitOutcome {
        /** Last.fm recorded it: the pass goes on. */
        SENT,

        /** Refused for good for this row alone (rejected by Last.fm): the pass goes on. */
        REFUSED,

        /** A failure the next row would hit too (offline, outage, throttling). */
        RETRY_LATER,

        /** Last.fm no longer accepts the stored session key. */
        SESSION_REVOKED,
    }

    private suspend fun submit(
        session: LastFmSession,
        event: ListeningEventEntity,
        track: TrackEntity,
    ): SubmitOutcome {
        val result = apiClient.scrobble(
            sessionKey = session.sessionKey,
            artist = scrobbleArtist(track.artist),
            track = track.title,
            album = track.album.takeIf { it.isNotBlank() },
            timestampEpochSeconds = event.startedAt / 1000,
        )
        result.getOrNull()?.let { ack ->
            return when {
                ack.recorded -> {
                    mark(event, ScrobbleStatus.SENT)
                    SubmitOutcome.SENT
                }
                // The day's limit: the play is fine and goes again after it.
                ack.overDailyLimit -> SubmitOutcome.RETRY_LATER
                // Artist or track ignored, timestamp too old or too new: Last.fm
                // would ignore it again, so it is not sent twice.
                else -> {
                    Log.w(TAG, "Last.fm ignored the scrobble for event ${event.id} (code ${ack.ignoredCode})")
                    mark(event, ScrobbleStatus.REJECTED)
                    SubmitOutcome.REFUSED
                }
            }
        }
        val error = result.exceptionOrNull()
        Log.w(TAG, "Scrobble failed for event ${event.id}", error)
        return when ((error as? LastFmApiException)?.errorCode) {
            // Invalid session key: the user revoked Stash at last.fm, or a
            // password reset ended the session. Session keys never expire on
            // their own, so retrying cannot help; before, this backed off and
            // retried forever while Settings still said "Connected".
            ERROR_INVALID_SESSION -> SubmitOutcome.SESSION_REVOKED
            // Invalid parameters / resource: Last.fm refuses this play itself
            // (a blank artist or title, say). It is marked handled so it cannot
            // sit at the head of the queue, oldest first, and block every
            // later play for good.
            ERROR_INVALID_PARAMETERS, ERROR_INVALID_RESOURCE -> {
                mark(event, ScrobbleStatus.REJECTED)
                SubmitOutcome.REFUSED
            }
            // Everything else (network, 5xx, 11/16 outages, 29 throttling, and
            // app-key errors that are not the user's to fix) leaves the row
            // queued for the next trigger.
            else -> SubmitOutcome.RETRY_LATER
        }
    }

    /**
     * Disconnects Last.fm after it rejected the session key, so Settings shows
     * "Connect" instead of a queue that can never drain. The plays stay queued
     * and go out once the user reconnects. Only the session that failed is
     * cleared: a reconnect made while this pass was running is left alone.
     */
    private suspend fun forgetRevokedSession(session: LastFmSession) {
        Log.w(TAG, "Last.fm rejected the session key; disconnecting so the user can reconnect")
        try {
            if (sessionPreference.session.firstOrNull()?.sessionKey == session.sessionKey) {
                sessionPreference.clear()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "could not clear the revoked Last.fm session", e)
        }
    }

    /**
     * Applies the "only first artist" preference, if the user enabled it.
     */
    private suspend fun scrobbleArtist(artist: String): String =
        if (sessionPreference.firstArtistOnly.firstOrNull() == true) artist.primaryArtist() else artist

    companion object {
        private const val TAG = "LastFmScrobbler"

        /**
         * Breaker key for scrobble submission. Distinct from the read-path
         * API keys sharing [LastFmRateLimitGate], so a throttled read key
         * never blocks writes and a dead network never blocks reads.
         */
        const val SCROBBLE_GATE_KEY = "scrobble-submit"

        /** Last.fm API error codes (https://www.last.fm/api/errorcodes) the drain acts on. */
        private const val ERROR_INVALID_PARAMETERS = 6
        private const val ERROR_INVALID_RESOURCE = 7
        private const val ERROR_INVALID_SESSION = 9
    }
}
