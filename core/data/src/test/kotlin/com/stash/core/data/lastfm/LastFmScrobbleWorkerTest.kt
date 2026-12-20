package com.stash.core.data.lastfm

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.BackoffPolicy
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.impl.WorkManagerImpl
import androidx.work.impl.model.WorkSpec
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The scrobble retry as WorkManager holds it: it waits for a connection, backs off exponentially from 30 s, and one
 * already waiting or running is kept, so listens recorded offline never restart it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class LastFmScrobbleWorkerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    /** The stand-in pass finishes when this completes: held by the test, so the RUNNING work stays running. */
    private val neverDone = CompletableDeferred<ListenableWorker.Result>()

    @Before fun setUp() {
        val factory = object : WorkerFactory() {
            override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker =
                object : CoroutineWorker(appContext, workerParameters) {
                    override suspend fun doWork(): Result = neverDone.await()
                }
        }
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder()
                .setExecutor(SynchronousExecutor())
                .setTaskExecutor(SynchronousExecutor())
                .setWorkerFactory(factory)
                .build(),
        )
    }

    @After fun tearDown() {
        neverDone.complete(ListenableWorker.Result.success())
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    private fun retry(): List<WorkInfo> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(LastFmScrobbleWorker.UNIQUE_WORK_NAME).get()

    private fun spec(info: WorkInfo): WorkSpec =
        WorkManagerImpl.getInstance(context).workDatabase.workSpecDao().getWorkSpec(info.id.toString())!!

    @Test fun `it waits for a connection and backs off exponentially from 30 seconds`() {
        WorkManagerScrobbleRetryScheduler(context).schedule()

        val spec = spec(retry().single())
        assertThat(spec.constraints.requiredNetworkType).isEqualTo(NetworkType.CONNECTED)
        assertThat(spec.backoffPolicy).isEqualTo(BackoffPolicy.EXPONENTIAL)
        assertThat(spec.backoffDelayDuration).isEqualTo(LastFmScrobbleWorker.BACKOFF_SECONDS * 1_000L)
        assertThat(spec.initialDelay).isEqualTo(0L)
    }

    @Test fun `listens recorded offline keep the retry already queued or running`() {
        val scheduler = WorkManagerScrobbleRetryScheduler(context)
        scheduler.schedule()
        val waiting = retry().single()
        assertThat(waiting.state).isEqualTo(WorkInfo.State.ENQUEUED)

        scheduler.schedule()
        assertThat(retry().single().id).isEqualTo(waiting.id)

        WorkManagerTestInitHelper.getTestDriver(context)!!.setAllConstraintsMet(waiting.id)
        assertThat(retry().single().state).isEqualTo(WorkInfo.State.RUNNING)
        scheduler.schedule()

        val after = retry()
        assertThat(after).hasSize(1)
        assertThat(after.single().id).isEqualTo(waiting.id)
        assertThat(after.single().state).isEqualTo(WorkInfo.State.RUNNING)
    }
}
