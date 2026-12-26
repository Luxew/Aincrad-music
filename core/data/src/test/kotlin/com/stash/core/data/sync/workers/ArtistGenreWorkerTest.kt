package com.stash.core.data.sync.workers

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.google.common.truth.Truth.assertThat
import com.stash.core.data.identity.LibraryTags
import com.stash.core.data.source.OutsideSource
import com.stash.core.data.source.SourceSwitches
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The genre run's time limit, and what WorkManager is told. What it asks and writes is LibraryTagsTest's. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class ArtistGenreWorkerTest {

    private val tags = mockk<LibraryTags>()
    private var now = 0L
    private var switches = SourceSwitches.AllOn

    private fun worker() = TestListenableWorkerBuilder<ArtistGenreWorker>(ApplicationProvider.getApplicationContext<Context>())
        .setWorkerFactory(object : WorkerFactory() {
            override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters) =
                ArtistGenreWorker(appContext, workerParameters, tags, switches).also { it.elapsed = { now } }
        })
        .build()

    @Test fun `it tries again later when MusicBrainz didn't answer`() = runTest {
        coEvery { tags.artists(any()) } returns true
        assertThat(worker().doWork()).isEqualTo(ListenableWorker.Result.success())
        coEvery { tags.artists(any()) } returns false
        assertThat(worker().doWork()).isEqualTo(ListenableWorker.Result.retry())
    }

    @Test fun `with MusicBrainz switched off it asks nothing, and doesn't try again`() = runTest {
        switches = SourceSwitches { it != OutsideSource.MUSICBRAINZ }
        assertThat(worker().doWork()).isEqualTo(ListenableWorker.Result.success())
        io.mockk.coVerify(exactly = 0) { tags.artists(any()) }
    }

    @Test fun `it ends before WorkManager would end it`() = runTest {
        val mayGoOn = ArrayList<Boolean>()
        coEvery { tags.artists(any()) } answers {
            val go = firstArg<() -> Boolean>()
            mayGoOn += go()
            now += ArtistGenreWorker.RUN_FOR_MS
            mayGoOn += go()
            true
        }
        worker().doWork()
        assertThat(mayGoOn).containsExactly(true, false).inOrder()
    }
}
