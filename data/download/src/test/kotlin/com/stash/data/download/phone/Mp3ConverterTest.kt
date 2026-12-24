package com.stash.data.download.phone

import com.google.common.truth.Truth.assertThat
import com.stash.core.data.audio.FFmpegBridge
import com.stash.core.data.db.dao.PendingPhoneCopy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class Mp3ConverterTest {
    @get:Rule val dir = TemporaryFolder()

    private val song = PendingPhoneCopy(
        trackId = 7, title = "Jóga", artist = "Björk", albumArtist = "", album = "Homogenic", filePath = "", fileFormat = "opus",
        fileSizeBytes = 1, metadataEmbeddedAt = null, uri = null,
    )

    /** Answers each run with [answer], which may write the file. */
    private class FakeFfmpeg(val answer: (args: List<String>) -> Unit) : FFmpegBridge {
        val runs = mutableListOf<List<String>>()
        override suspend fun runWithStderrCapture(args: List<String>): String {
            runs += args
            answer(args)
            return ""
        }
    }

    private fun List<String>.after(flag: String) = zipWithNext().filter { it.first == flag }.map { it.second }

    @Test fun `the library's names go over the download's tags, at 320 kbps, with its cover`() {
        val args = Mp3Converter.args(File("/music/a.opus"), File("/cache/7.mp3"), song, cover = true)
        assertThat(args.after("-metadata")).containsExactly("title=Jóga", "artist=Björk", "album=Homogenic", "album_artist=Björk").inOrder()
        assertThat(args.after("-map")).containsExactly("0:a:0", "0:v:0?").inOrder()
        assertThat(args.after("-c:a")).containsExactly("libmp3lame")
        assertThat(args.after("-b:a")).containsExactly("320k")
        assertThat(args.after("-map_metadata")).containsExactly("0:s:a:0")
        assertThat(args.last()).endsWith("7.mp3")
        assertThat(Mp3Converter.args(File("/music/a.flac"), File("/cache/7.mp3"), song, cover = false).after("-map_metadata")).isEmpty()
        assertThat(Mp3Converter.args(File("/music/a.flac"), File("/cache/7.mp3"), song.copy(album = " "), cover = false).after("-metadata"))
            .containsExactly("title=Jóga", "artist=Björk", "album_artist=Björk")
    }

    @Test fun `a cover MP3 doesn't take is left out, not the song`() = runTest {
        val target = File(dir.root, "7.mp3")
        val ffmpeg = FakeFfmpeg { args -> if ("0:v:0?" in args) throw IOException("ffmpeg exited with code 234") else target.writeText("mp3") }
        Mp3Converter(ffmpeg).convert(File("a.opus"), target, song)
        assertThat(ffmpeg.runs).hasSize(2)
        assertThat(target.readText()).isEqualTo("mp3")
    }

    @Test fun `what fails, is cancelled or finds no room leaves nothing`() = runTest {
        val target = File(dir.root, "7.mp3")
        val broken = FakeFfmpeg { target.writeText("half"); throw IOException("ffmpeg exited with code 1") }
        assertThat(runCatching { Mp3Converter(broken).convert(File("a.opus"), target, song) }.exceptionOrNull()).isInstanceOf(IOException::class.java)
        assertThat(target.exists()).isFalse()

        val full = FakeFfmpeg { target.writeText("half"); throw IOException("ffmpeg exited with code 228:\nNo space left on device") }
        assertThat(runCatching { Mp3Converter(full).convert(File("a.opus"), target, song) }.exceptionOrNull()).hasMessageThat().contains("No space left")
        assertThat(full.runs).hasSize(1)
        assertThat(target.exists()).isFalse()

        val cancelled = FakeFfmpeg { target.writeText("half"); throw CancellationException() }
        assertThat(runCatching { Mp3Converter(cancelled).convert(File("a.opus"), target, song) }.exceptionOrNull()).isInstanceOf(CancellationException::class.java)
        assertThat(cancelled.runs).hasSize(1)
        assertThat(target.exists()).isFalse()

        val silent = FakeFfmpeg { }
        assertThat(runCatching { Mp3Converter(silent).convert(File("a.opus"), target, song) }.exceptionOrNull()).isInstanceOf(IOException::class.java)
    }

    // ── With a real ffmpeg, where there is one (the CI installs it) ─────

    private fun run(vararg cmd: String): String {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        val out = p.inputStream.readBytes().toString(Charsets.UTF_8)
        check(p.waitFor(60, TimeUnit.SECONDS)) { "timed out" }
        if (p.exitValue() != 0) throw IOException("exit ${p.exitValue()}: ${cmd.toList()}\n$out")
        return out
    }

    private object Real : FFmpegBridge {
        override suspend fun runWithStderrCapture(args: List<String>): String {
            val p = ProcessBuilder(listOf("ffmpeg", "-v", "error") + args).redirectErrorStream(true).start()
            val out = p.inputStream.readBytes().toString(Charsets.UTF_8)
            if (p.waitFor() != 0) throw IOException("ffmpeg exited with code ${p.exitValue()}:\n$out")
            return out
        }
    }

    private fun probe(file: File, vararg show: String) =
        run("ffprobe", "-v", "error", *show, "-of", "default=nw=1", file.absolutePath).lines().filter { it.isNotBlank() }

    @Test fun `a real ffmpeg makes an MP3 with the names, the cover and the other tags`() = runTest {
        assumeTrue("no ffmpeg on the PATH", runCatching { run("ffmpeg", "-version"); run("ffprobe", "-version") }.isSuccess)
        val cover = File(dir.root, "cover.jpg")
        run("ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", "color=c=red:s=64x64:d=1", "-frames:v", "1", cover.absolutePath)
        for ((ext, codec, rate) in listOf(Triple("opus", "libopus", 48000), Triple("m4a", "aac", 44100), Triple("flac", "flac", 96000))) {
            val bare = File(dir.root, "bare.$ext")
            run(
                "ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", "sine=frequency=440:duration=2:sample_rate=$rate", "-ac", "2", "-c:a", codec,
                "-metadata", "title=Old", "-metadata", "genre=Art Pop", "-metadata", "date=1997", bare.absolutePath,
            )
            val source = File(dir.root, "song.$ext")
            if (ext == "opus") {
                val picture = android.util.Base64.encodeToString(
                    com.stash.data.download.files.FlacPictureBlock.build(cover.readBytes()), android.util.Base64.NO_WRAP,
                )
                run("ffmpeg", "-v", "error", "-y", "-i", bare.absolutePath, "-metadata:s:a:0", "METADATA_BLOCK_PICTURE=$picture", "-c", "copy", source.absolutePath)
            } else {
                run(
                    "ffmpeg", "-v", "error", "-y", "-i", bare.absolutePath, "-i", cover.absolutePath, "-map", "0:a", "-map", "1:0",
                    "-disposition:v:0", "attached_pic", "-c", "copy", source.absolutePath,
                )
            }
            val target = File(dir.root, "$ext.mp3")
            Mp3Converter(Real).convert(source, target, song)

            val audio = probe(target, "-select_streams", "a:0", "-show_entries", "stream=codec_name,bit_rate,sample_rate")
            assertThat(audio).contains("codec_name=mp3")
            assertThat(audio).contains("bit_rate=320000")
            assertThat(probe(target, "-select_streams", "v", "-show_entries", "stream=codec_name")).hasSize(1)
            val tags = probe(target, "-show_entries", "format_tags").map { it.removePrefix("TAG:") }
            assertThat(tags).containsAtLeast("title=Jóga", "artist=Björk", "album=Homogenic", "album_artist=Björk", "genre=Art Pop", "date=1997")
        }
        // No cover, no trouble.
        val plain = File(dir.root, "plain.mp3")
        Mp3Converter(Real).convert(File(dir.root, "bare.opus"), plain, song)
        assertThat(probe(plain, "-show_entries", "stream=codec_name")).containsExactly("codec_name=mp3")
    }
}
