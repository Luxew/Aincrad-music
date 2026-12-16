package com.stash.data.download.ytdlp

import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.stash.core.auth.TokenManager
import com.stash.core.data.sync.classifier.DownloadFailureClassifier
import com.stash.core.data.sync.classifier.DownloadPhase
import com.stash.core.data.sync.classifier.FailureContext
import com.stash.data.download.DownloadExecutor
import com.stash.data.download.DownloadResult
import com.stash.data.download.matching.YouTubeSearchExecutor
import com.stash.data.download.preview.NoFastStreamException
import com.stash.data.download.preview.PreviewUrlExtractor
import com.stash.data.ytmusic.InnerTubeClient
import io.mockk.Called
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class YtDlpDisabledTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = mockk<Context>()
    private val tokens = mockk<TokenManager>()
    private val manager = YtDlpManager(context)

    @Test fun `the real manager only unpacks the bundled ffmpeg and leaves the runtime and the update job off`() = runTest {
        assertThat(manager.enabled).isFalse()
        var unpacked = 0
        manager.unpackBundledPackages = { unpacked++ }
        manager.freshenOp = { error("Unexpected yt-dlp update") }
        manager.initialize()
        manager.ensureFreshened()
        manager.prewarm()
        manager.warmUp()
        manager.initialize()
        YtDlpUpdateWorker.schedulePeriodicUpdate(context)
        // Loudness, tagging and Mornye still find ffmpeg; nothing else of yt-dlp starts.
        assertThat(unpacked).isEqualTo(1)
        assertThat(manager.updateYtDlp()).isEqualTo(YtDlpManager.UpdateResult.Disabled)
        assertThat(manager.getVersion()).isEqualTo("unknown")
        assertThat(manager.quickJsPath).isNull()
        verify { context wasNot Called }
    }

    @Test fun `both download entry points refuse before deleting files or accessing cookies`() = runTest {
        val executor = DownloadExecutor(manager, context, tokens, mockk())
        val existing = temp.newFile("song.m4a").apply { writeText("keep") }
        val youtube = executor.download("https://www.youtube.com/watch?v=dQw4w9WgXcQ", temp.root, "song", emptyList())
        val soundCloud = executor.downloadSoundCloud("https://soundcloud.com/artist/song", null, temp.root, "song")

        for (result in listOf(youtube, soundCloud)) {
            assertThat(result).isInstanceOf(DownloadResult.Error::class.java)
            val failure = FailureContext(DownloadPhase.DOWNLOADING, (result as DownloadResult.Error).message)
            val type = DownloadFailureClassifier().classify(failure)
            assertThat(DownloadFailureClassifier.isTerminal(type)).isTrue()
        }
        assertThat(existing.readText()).isEqualTo("keep")
        assertThat(temp.root.listFiles()!!.toList()).containsExactly(existing)
        verify { listOf(context, tokens) wasNot Called }
    }

    @Test fun `search, fallback and direct preview retries never start the extractor`() = runTest {
        val id = "dQw4w9WgXcQ"
        val innerTube = mockk<InnerTubeClient>()
        coEvery { innerTube.playerForAudio(id, any()) } returns null
        val extractor = PreviewUrlExtractor(context, manager, tokens, innerTube, mockk())

        assertThat(YouTubeSearchExecutor(manager).search("song")).isEmpty()
        assertThat(runCatching { extractor.extractStreamUrl(id) }.exceptionOrNull())
            .isInstanceOf(NoFastStreamException::class.java)
        assertThat(runCatching { extractor.extractStreamUrlViaYtDlp(id) }.exceptionOrNull())
            .isInstanceOf(IllegalStateException::class.java)
        assertThat(runCatching { extractor.extractViaYtDlpForRetry(id) }.exceptionOrNull())
            .isInstanceOf(IllegalStateException::class.java)
        coVerify(exactly = 1) { innerTube.playerForAudio(id, any()) }
        verify { listOf(context, tokens) wasNot Called }
    }
}
