package com.stash.data.download.phone

import android.util.Log
import com.stash.core.data.audio.FFmpegBridge
import com.stash.core.data.db.dao.PendingPhoneCopy
import java.io.File
import java.io.IOException
import javax.inject.Inject

/**
 * Makes the MP3 copies: 320 kbps, with the title, artist and album the library has, and the cover and the other tags the
 * download has. In one pass and with no network: the tags a catalogue knows were put in the download already.
 */
class Mp3Converter @Inject constructor(
    private val ffmpeg: FFmpegBridge,
) {
    /** Writes [source] as MP3 to [target]. Throws when it can't, and leaves nothing there then. */
    suspend fun convert(source: File, target: File, song: PendingPhoneCopy) {
        try {
            try {
                run(source, target, song, cover = true)
            } catch (e: IOException) {
                if (NO_ROOM in e.message.orEmpty()) throw e
                // A cover in a form MP3 doesn't take must not cost the song.
                Log.w(TAG, "converting again, without the cover")
                run(source, target, song, cover = false)
            }
        } catch (e: Throwable) {
            target.delete()
            throw e
        }
    }

    private suspend fun run(source: File, target: File, song: PendingPhoneCopy, cover: Boolean) {
        ffmpeg.runWithStderrCapture(args(source, target, song, cover))
        if (target.length() <= 0) throw IOException("ffmpeg wrote no MP3")
    }

    companion object {
        private const val TAG = "Mp3Converter"
        private const val NO_ROOM = "No space left"
        const val KBPS = 320

        /** Ogg keeps its tags on the audio stream; the other containers, on the file. */
        private val TAGS_ON_THE_STREAM = setOf("opus", "ogg", "oga")

        internal fun args(source: File, target: File, song: PendingPhoneCopy, cover: Boolean): List<String> = buildList {
            add("-y")
            add("-nostdin")
            add("-i"); add(source.absolutePath)
            add("-map"); add("0:a:0")
            if (cover) {
                // The cover inside the download, when it has one.
                add("-map"); add("0:v:0?")
                add("-c:v"); add("copy")
                add("-disposition:v:0"); add("attached_pic")
            }
            if (source.extension.lowercase() in TAGS_ON_THE_STREAM) {
                add("-map_metadata"); add("0:s:a:0")
            }
            tag("title", song.title)
            tag("artist", song.artist)
            tag("album", song.album)
            tag("album_artist", song.albumArtist.ifBlank { song.artist })
            add("-c:a"); add("libmp3lame")
            add("-b:a"); add("${KBPS}k")
            // 2.3: the tags old players and cars read; many don't know 2.4.
            add("-id3v2_version"); add("3")
            add(target.absolutePath)
        }

        private fun MutableList<String>.tag(key: String, value: String) {
            val clean = value.replace(CONTROL, "").trim()
            if (clean.isNotEmpty()) { add("-metadata"); add("$key=$clean") }
        }

        private val CONTROL = Regex("[\\x00-\\x1f]")
    }
}
