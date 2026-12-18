package com.stash.core.data.sync.workers

import android.content.Context
import androidx.test.core.app.ApplicationProvider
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
 * Aincrad Music has its own release channel since 18 December 2026 (A.7): the test APKs that Debug pre-release
 * publishes in Luxew/Aincrad-music. So the check queues again, at start and on request, and the daily one can be
 * cancelled when the start may not reach GitHub on its own (AutomaticNetwork in the app module).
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

    @Test fun `this build has a release channel`() {
        assertThat(UpdateCheckWorker.RELEASE_CHANNEL_ENABLED).isTrue()
    }

    @Test fun `the start queues a one-shot check that waits for a network`() {
        // A manual check runs at once, without the network constraint, so only the start's one stays queued here.
        UpdateCheckWorker.enqueueOneTimeCheck(context)
        UpdateCheckWorker.enqueueOneTimeCheck(context)
        assertThat(queued(UpdateCheckWorker.UNIQUE_ONE_SHOT_NAME)).hasSize(1)
    }

    @Test fun `the daily check is scheduled, and cancelled when the start may not reach GitHub`() {
        runBlocking { UpdateCheckWorker.schedulePeriodicCheck(context) }
        assertThat(queued("stash_update_check")).hasSize(1)

        UpdateCheckWorker.cancelPeriodicCheck(context)

        assertThat(queued("stash_update_check")).isEmpty()
    }
}
