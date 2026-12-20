package com.stash.core.data.lastfm

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sends the listens a scrobble pass had to hold (offline, Last.fm down or busy) once a connection is back, even with the
 * app closed (Smart Mix phase 1, design v2 §4). Needs a connection; while Last.fm keeps failing, WorkManager backs off
 * exponentially (30 s, doubling, capped at 5 h). Done once a pass gets through, or without a session to send with.
 *
 * Each run is one [LastFmScrobbler] pass under its lock, so it never sends a listen another pass is sending, and a listen
 * leaves the queue once (see [com.stash.core.data.db.entity.ScrobbleStatus]).
 */
@HiltWorker
class LastFmScrobbleWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val scrobbler: LastFmScrobbler,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = resultOf(scrobbler.drainForRetry())

    companion object {
        const val UNIQUE_WORK_NAME = "aincrad_lastfm_scrobble_retry"

        /** WorkManager's back-off start; it doubles per retry up to WorkManager's 5 h ceiling. */
        internal const val BACKOFF_SECONDS = 30L

        /** Retry while plays are held; done when the pass got through, Last.fm dropped the session, or there is none. */
        internal fun resultOf(end: LastFmScrobbler.PassEnd?): ListenableWorker.Result =
            if (end == LastFmScrobbler.PassEnd.HELD) ListenableWorker.Result.retry() else ListenableWorker.Result.success()

        internal fun request(): OneTimeWorkRequest = OneTimeWorkRequestBuilder<LastFmScrobbleWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
    }
}

/** How [LastFmScrobbler] reaches WorkManager: a seam, so its tests see what it asked for. */
interface ScrobbleRetryScheduler {
    /** Queues [LastFmScrobbleWorker], needing a connection; one already waiting (or backing off) or running is kept. */
    fun schedule()
}

@Singleton
class WorkManagerScrobbleRetryScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : ScrobbleRetryScheduler {

    override fun schedule() {
        // KEEP: a retry already waiting for the network or backing off stays as it is, so a listen recorded offline never
        // restarts the back-off.
        runCatching {
            WorkManager.getInstance(context)
                .enqueueUniqueWork(LastFmScrobbleWorker.UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, LastFmScrobbleWorker.request())
        }.onFailure { Log.w(TAG, "couldn't queue the scrobble retry", it) }
    }

    private companion object {
        const val TAG = "ScrobbleRetryScheduler"
    }
}
