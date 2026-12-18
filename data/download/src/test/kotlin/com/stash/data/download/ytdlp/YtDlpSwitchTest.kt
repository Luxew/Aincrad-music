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
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * yt-dlp is on in Aincrad Music (the owner's decision of 18 December 2026, AGENTS.md). [YtDlpManager.ENABLED] stays as
 * a single switch for every yt-dlp path; the last two tests keep its off position honest with a manager that reports
 * it off.
 */
class YtDlpSwitchTest {
    @get:Rule val temp = TemporaryFolder()
    private val context = mockk<Context>()
    private val tokens = mockk<TokenManager>()

    /** A manager with the switch off, as a build with [YtDlpManager.ENABLED] false would have it. */
    private val off = mockk<YtDlpManager> { every { enabled } returns false }

    @Test fun `yt-dlp is on in this build`() {
        assertThat(YtDlpManager.ENABLED).isTrue()
        assertThat(YtDlpManager(context).enabled).isTrue()
        verify { context wasNot Called }
    }

    @Test fun `with the switch off both download entry points refuse before deleting files or accessing cookies`() = runTest {
        val executor = DownloadExecutor(off, context, tokens, mockk())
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

    @Test fun `with the switch off search, fallback and direct preview retries never start the extractor`() = runTest {
        val id = "dQw4w9WgXcQ"
        val innerTube = mockk<InnerTubeClient>()
        coEvery { innerTube.playerForAudio(id, any()) } returns null
        val extractor = PreviewUrlExtractor(context, off, tokens, innerTube, mockk())

        assertThat(YouTubeSearchExecutor(off).search("song")).isEmpty()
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
