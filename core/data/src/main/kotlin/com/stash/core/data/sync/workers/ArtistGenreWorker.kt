package com.stash.core.data.sync.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.stash.core.data.identity.LibraryTags
import com.stash.core.data.source.OutsideSource
import com.stash.core.data.source.SourceSwitches
import com.stash.core.data.sync.enqueueUniquePeriodicWorkReviving
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * Fills `artist_genres` for Top genres in "Your listening" and the Library's "Sort by Genre", from MusicBrainz
 * ([LibraryTags.artists]): the most listened artists first, then the library's others. Forty artists go in one request, so
 * a library of a thousand takes under a minute.
 *
 * Only artists with a song that [SongIdentityWorker] has placed are asked about, by id. When MusicBrainz doesn't answer
 * nothing is written and WorkManager tries again later.
 */
@HiltWorker
class ArtistGenreWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val tags: LibraryTags,
    private val switches: SourceSwitches = SourceSwitches.AllOn,
) : CoroutineWorker(appContext, params) {

    /** Test seam: milliseconds since some fixed moment. */
    internal var elapsed: () -> Long = { System.nanoTime() / 1_000_000 }

    override suspend fun doWork(): Result {
        // Switched off: there is no one to ask, and asking again later wouldn't change it.
        if (!switches.on(OutsideSource.MUSICBRAINZ)) return Result.success()
        val start = elapsed()
        val answered = tags.artists { !isStopped && elapsed() - start < RUN_FOR_MS }
        return if (answered) Result.success() else Result.retry()
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "stash_artist_genres"
        private const val ONE_TIME_WORK_NAME = "stash_artist_genres_now"
        private const val UNMETERED_WORK_NAME = "stash_artist_genres_wifi"

        /** Inside WorkManager's ten minutes, with room for the last request's retries. */
        internal const val RUN_FOR_MS = 8 * 60_000L

        /**
         * The daily pass that picks up newly listened artists. Unmetered network and battery not
         * low: it is background work nobody is waiting for. A live schedule keeps its next run
         * time (UPDATE); a finished one is revived.
         */
        suspend fun schedulePeriodic(context: Context) {
            val work = PeriodicWorkRequestBuilder<ArtistGenreWorker>(
                repeatInterval = 1,
                repeatIntervalTimeUnit = TimeUnit.DAYS,
            )
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.UNMETERED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWorkReviving(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                work,
            )
        }

        /**
         * A run now, for when someone opens "Your listening" (phase 2b): any network, since they
         * are looking at the screen. KEEP, so opening the screen again while a run is queued or
         * going changes nothing. Forty artists go in one small request, and one that is up to date in none.
         */
        fun requestNow(context: Context, unmeteredOnly: Boolean = false) {
            val work = OneTimeWorkRequestBuilder<ArtistGenreWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(if (unmeteredOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                        .build(),
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            // Separate unique work per constraint: a Wi-Fi-only ask waiting on cellular must not
            // swallow (KEEP) the screen's any-network ask. [runLock] still runs one at a time.
            WorkManager.getInstance(context).enqueueUniqueWork(
                if (unmeteredOnly) UNMETERED_WORK_NAME else ONE_TIME_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                work,
            )
        }
    }
}
