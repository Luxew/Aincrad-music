package com.stash.data.download.phone

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.stash.core.data.db.dao.PendingPhoneCopy
import com.stash.data.download.files.WebmAudioRemuxer
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import javax.inject.Inject

/** A song's file, ready to be copied. [bytes] is null when its folder doesn't say. [close] removes what was made for it. */
class PhoneSong(val ext: String, val bytes: Long?, val open: () -> InputStream?, val close: () -> Unit = {})

/** Where the copies come from: the app's own downloads ([DownloadedSongSource]), or a test's. */
fun interface PhoneSongSource {
    /** Null when the download can't be read, or is in a form other players and MediaStore don't take. */
    suspend fun of(song: PendingPhoneCopy): PhoneSong?
}

/**
 * The app's own downloads, in its private folder or in the one the listener chose. A `.webm` (a download that was never
 * put into an audio file) is one MediaStore calls a video: it is put into an `.opus` first, in the cache, untouched here.
 */
class DownloadedSongSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val remuxer: WebmAudioRemuxer,
) : PhoneSongSource {

    override suspend fun of(song: PendingPhoneCopy): PhoneSong? {
        val ext = PhoneNames.extensionOf(song.filePath, song.fileFormat)
        if (ext == "webm") return remuxed(song)
        val bytes = sizeOf(song.filePath)
        return PhoneSong(ext, bytes, open = { open(song.filePath) }).takeIf { bytes == null || bytes > 0 }
    }

    private suspend fun remuxed(song: PendingPhoneCopy): PhoneSong? {
        val folder = File(context.cacheDir, "phone-copy").apply { mkdirs() }
        val webm = File(folder, "${song.trackId}.webm")
        try {
            val source = open(song.filePath) ?: return null
            source.use { from -> webm.outputStream().use { from.copyTo(it) } }
            val opus = remuxer.toOpusIfWebm(webm)
            if (opus == webm) {
                webm.delete()
                return null
            }
            return PhoneSong(opus.extension, opus.length(), open = { opus.inputStream() }, close = { opus.delete() })
        } catch (e: Throwable) {
            webm.delete()
            throw e
        }
    }

    private fun open(path: String): InputStream? =
        if (path.startsWith("content://")) {
            context.contentResolver.openInputStream(Uri.parse(path))
        } else {
            File(path).takeIf { it.isFile }?.inputStream()
        }

    /** The file's size now; 0 when it isn't there, null when its folder doesn't say. */
    private fun sizeOf(path: String): Long? =
        if (path.startsWith("content://")) {
            context.contentResolver.query(Uri.parse(path), arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }
        } else {
            File(path).takeIf { it.isFile }?.length() ?: 0L
        }
}
