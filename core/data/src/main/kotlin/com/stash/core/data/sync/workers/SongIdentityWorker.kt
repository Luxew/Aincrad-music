package com.stash.core.data.sync.workers

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.stash.core.data.identity.IdentityResolver
import com.stash.core.data.identity.LibraryCovers
import com.stash.core.data.identity.LibraryTags
import com.stash.core.data.sync.enqueueUniquePeriodicWorkReviving
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/**
 * Finds out which MusicBrainz recording each library song is ([IdentityResolver]), a stretch a day, and then asks by those
 * ids for the songs' tags, their artists' genres ([LibraryTags]) and the covers they lack ([LibraryCovers]).
 *
 * Nobody waits for it, so it runs on an unmetered network with the battery not low. At one request a second
 * [IDENTIFY_FOR_MS] cover thousands of songs with an ISRC, or some four hundred without one; the next goes on from there.
 * MusicBrainz asks apps not to call at a fixed time: each phone's day counts from when the app was installed.
 */
@HiltWorker
class SongIdentityWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val resolver: IdentityResolver,
    private val tags: LibraryTags,
    private val covers: LibraryCovers,
) : CoroutineWorker(appContext, params) {

    /** Test seam: milliseconds since some fixed moment. */
    internal var elapsed: () -> Long = { System.nanoTime() / 1_000_000 }

    override suspend fun doWork(): Result {
        val start = elapsed()
        fun within(ms: Long) = { !isStopped && elapsed() - start < ms }
        val run = resolver.identify(within(IDENTIFY_FOR_MS))
        Log.i(TAG, "asked about ${run.asked} songs, more left=${run.left}, unanswered=${run.unanswered}")
        tags.songs(within(RUN_FOR_MS))
        tags.artists(within(RUN_FOR_MS))
        covers.fill(within(RUN_FOR_MS))
        // Not a retry when MusicBrainz is down: the songs stay due, and tomorrow is soon enough.
        return Result.success()
    }

    companion object {
        private const val TAG = "SongIdentity"
        private const val WORK_NAME = "aincrad_song_identity"

        /** Inside WorkManager's ten minutes, with room for the last request's retries. */
        internal const val RUN_FOR_MS = 8 * 60_000L

        /** The rest is for what the songs placed so far lack: a big library takes days to place, and shouldn't wait for them. */
        internal const val IDENTIFY_FOR_MS = 5 * 60_000L

        suspend fun schedulePeriodic(context: Context) {
            val work = PeriodicWorkRequestBuilder<SongIdentityWorker>(1, TimeUnit.DAYS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.UNMETERED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWorkReviving(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, work)
        }
    }
}
