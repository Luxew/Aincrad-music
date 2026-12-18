package com.stash.core.data.sync.workers

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Aincrad Music has no release channel yet (Foundation v0.1): the releases the check reads are Stash's, another app. So
 * nothing queues a check, from the cold start, the notification permission or Settings, and a periodic check an earlier
 * build left queued is cancelled. When Aincrad publishes its own releases, [UpdateCheckWorker.RELEASE_CHANNEL_ENABLED]
 * turns on with them and this test goes with it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class UpdateCheckChannelTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val workManager get() = WorkManager.getInstance(context)

    @Before fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
    }

    @After fun tearDown() {
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    private fun queued(name: String) =
        workManager.getWorkInfosForUniqueWork(name).get().filter { !it.state.isFinished }

    @Test fun `this build has no release channel`() {
        assertThat(UpdateCheckWorker.RELEASE_CHANNEL_ENABLED).isFalse()
    }

    @Test fun `no one-shot check is queued, at start or on request`() {
        UpdateCheckWorker.enqueueOneTimeCheck(context)
        UpdateCheckWorker.enqueueOneTimeCheck(context, manual = true)
        assertThat(workManager.getWorkInfosForUniqueWork(UpdateCheckWorker.UNIQUE_ONE_SHOT_NAME).get()).isEmpty()
    }

    @Test fun `the periodic check is not scheduled, and one left queued is cancelled`() {
        // What an earlier build of this install would have queued under the same name.
        val leftOver = androidx.work.PeriodicWorkRequestBuilder<UpdateCheckWorker>(1, java.util.concurrent.TimeUnit.DAYS).build()
        workManager.enqueueUniquePeriodicWork("stash_update_check", androidx.work.ExistingPeriodicWorkPolicy.KEEP, leftOver).result.get()
        assertThat(queued("stash_update_check")).isNotEmpty()

        runBlocking { UpdateCheckWorker.schedulePeriodicCheck(context) }

        assertThat(queued("stash_update_check")).isEmpty()
        assertThat(workManager.getWorkInfoById(leftOver.id).get()!!.state).isEqualTo(WorkInfo.State.CANCELLED)
    }
}
