package com.stash.data.download.phone

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.stash.core.data.audio.FFmpegBridge
import com.stash.core.data.db.dao.PendingPhoneCopy
import com.stash.core.data.prefs.PhoneCopyFormat
import com.stash.data.download.files.WebmAudioRemuxer
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/** What each download becomes on its way to the Music folder, and that nothing is left in the cache. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class DownloadedSongSourceTest {
    @get:Rule val dir = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var fails = false
    private val runs = mutableListOf<List<String>>()

    /** "Converts" by writing the output's extension into it. */
    private val ffmpeg = object : FFmpegBridge {
        override suspend fun runWithStderrCapture(args: List<String>): String {
            runs += args
            if (fails) throw IOException("ffmpeg exited with code 1")
            File(args.last()).writeText("made " + args.last().substringAfterLast('.'))
            return ""
        }
    }
    private var prepared = 0
    private val source = DownloadedSongSource(context, WebmAudioRemuxer(ffmpeg), Mp3Converter(ffmpeg)) { prepared++ }

    private fun song(ext: String, text: String = "sound"): PendingPhoneCopy {
        val file = File(dir.root, "song.$ext").apply { writeText(text) }
        return PendingPhoneCopy(
            trackId = 7, title = "T", artist = "A", albumArtist = "", album = "", filePath = file.absolutePath, fileFormat = ext,
            fileSizeBytes = file.length(), metadataEmbeddedAt = null, uri = null,
        )
    }

    private fun cache() = File(context.cacheDir, "phone-copy").list().orEmpty().toList()
    private fun PhoneSong.text() = open()!!.use { it.readBytes().decodeToString() }

    @Test fun `the original is the download itself`() = runTest {
        for (ext in listOf("opus", "m4a", "flac", "mp3")) {
            val got = source.of(song(ext), PhoneCopyFormat.ORIGINAL)!!
            assertThat(got.ext to got.text()).isEqualTo(ext to "sound")
            assertThat(got.format).isEqualTo(PhoneCopyFormat.ORIGINAL)
        }
        assertThat(runs).isEmpty()
        assertThat(prepared).isEqualTo(0)
    }

    @Test fun `a webm is put into an opus, once ffmpeg is there`() = runTest {
        val got = source.of(song("webm"), PhoneCopyFormat.ORIGINAL)!!
        assertThat(got.ext to got.text()).isEqualTo("opus" to "made opus")
        assertThat(got.format).isEqualTo(PhoneCopyFormat.ORIGINAL)
        assertThat(prepared).isEqualTo(1)
        got.close()
        assertThat(cache()).isEmpty()
    }

    @Test fun `as MP3 everything is converted but an MP3`() = runTest {
        for (ext in listOf("opus", "m4a", "flac", "webm")) {
            val from = song(ext)
            val got = source.of(from, PhoneCopyFormat.MP3)!!
            assertThat(got.ext to got.text()).isEqualTo("mp3" to "made mp3")
            assertThat(got.bytes).isEqualTo(8)
            assertThat(got.format).isEqualTo(PhoneCopyFormat.MP3)
            assertThat(File(from.filePath).readText()).isEqualTo("sound")
            got.close()
            assertThat(cache()).isEmpty()
        }
        assertThat(prepared).isEqualTo(4)
        runs.clear()
        val same = source.of(song("mp3"), PhoneCopyFormat.MP3)!!
        assertThat(same.text()).isEqualTo("sound")
        assertThat(same.format).isEqualTo(PhoneCopyFormat.ORIGINAL)
        assertThat(runs).isEmpty()
    }

    @Test fun `a failed conversion leaves nothing behind, and a missing download is no song`() = runTest {
        fails = true
        assertThat(runCatching { source.of(song("opus"), PhoneCopyFormat.MP3) }.exceptionOrNull()).isInstanceOf(IOException::class.java)
        assertThat(cache()).isEmpty()
        val gone = song("opus").also { File(it.filePath).delete() }
        assertThat(source.of(gone, PhoneCopyFormat.MP3)).isNull()
        assertThat(source.of(gone, PhoneCopyFormat.ORIGINAL)).isNull()
    }

    @Test fun `what a killed run left in the cache is cleared`() = runTest {
        source.of(song("opus"), PhoneCopyFormat.MP3)
        assertThat(cache()).isNotEmpty()
        source.clearLeftovers()
        assertThat(cache()).isEmpty()
    }
}
