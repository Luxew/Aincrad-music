package com.stash.core.data.lyrics

import com.stash.core.data.db.entity.LyricsEntity

/** A song's lyrics as the text of an `.lrc` file: next to a download, and next to its copy in the phone's Music folder. */
object LrcText {
    /** [lyrics] has something to write: timed lines, or plain ones. */
    fun hasWords(lyrics: LyricsEntity): Boolean = !(lyrics.syncedLrc.isNullOrBlank() && lyrics.plainText.isNullOrBlank())

    /** The song's tags, then the timed lines, or the plain ones when there are no timed ones. */
    fun of(title: String, artist: String, albumArtist: String, album: String, durationMs: Long, lyrics: LyricsEntity): String = buildString {
        appendLine("[ti:$title]")
        appendLine("[ar:${albumArtist.ifBlank { artist }}]")
        if (album.isNotBlank()) appendLine("[al:$album]")
        if (durationMs > 0) {
            val sec = (durationMs / 1000).toInt()
            // Not String.format: it writes the phone's own digits (Arabic, say), which no player reads.
            appendLine("[length:${sec / 60}:${(sec % 60).toString().padStart(2, '0')}]")
        }
        appendLine("[by:Aincrad Music]")
        append(lyrics.syncedLrc?.takeUnless(String::isBlank) ?: lyrics.plainText.orEmpty())
    }
}
