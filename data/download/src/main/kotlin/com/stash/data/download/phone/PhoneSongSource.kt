package com.stash.data.download.phone

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.stash.core.data.db.dao.PendingPhoneCopy
import com.stash.core.data.prefs.PhoneCopyFormat
import com.stash.data.download.files.WebmAudioRemuxer
import com.stash.data.download.ytdlp.YtDlpManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import javax.inject.Inject

/**
 * A song's file, ready to be copied. [bytes] is null when its folder doesn't say. [close] removes what was made for it.
 * [format] is what the copy is: the download's own form unless it was converted.
 */
class PhoneSong(
    val ext: String,
    val bytes: Long?,
    val open: () -> InputStream?,
    val close: () -> Unit = {},
    val format: PhoneCopyFormat = PhoneCopyFormat.ORIGINAL,
)

/** Where the copies come from: the app's own downloads ([DownloadedSongSource]), or a test's. */
fun interface PhoneSongSource {
    /** Null when the download can't be read, or is in a form other players and MediaStore don't take. */
    suspend fun of(song: PendingPhoneCopy, format: PhoneCopyFormat): PhoneSong?

    /** Removes what a run that was cut short left behind. Called between runs. */
    fun clearLeftovers() {}
}

/**
 * The app's own downloads, in its private folder or in the one the listener chose. A `.webm` (a download that was never
 * put into an audio file) is one MediaStore calls a video: it is put into an `.opus` first, in the cache, untouched here.
 * An MP3 copy is made in the cache too ([Mp3Converter]).
 */
class DownloadedSongSource(
    private val context: Context,
    private val remuxer: WebmAudioRemuxer,
    private val mp3s: Mp3Converter,
    /** Unpacks the bundled ffmpeg. A run the system starts can come before the app's own start has done it. */
    private val prepareFfmpeg: suspend () -> Unit,
) : PhoneSongSource {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        remuxer: WebmAudioRemuxer,
        mp3s: Mp3Converter,
        ytDlp: YtDlpManager,
    ) : this(context, remuxer, mp3s, ytDlp::initialize)

    private val folder: File get() = File(context.cacheDir, "phone-copy").apply { mkdirs() }

    override fun clearLeftovers() {
        folder.listFiles()?.forEach { it.delete() }
    }

    override suspend fun of(song: PendingPhoneCopy, format: PhoneCopyFormat): PhoneSong? {
        val ext = PhoneNames.extensionOf(song.filePath, song.fileFormat)
        val convert = format == PhoneCopyFormat.MP3 && ext != "mp3"
        if (convert || ext == "webm") prepareFfmpeg()
        if (convert) return converted(song, ext)
        if (ext == "webm") return remuxed(song)
        val bytes = sizeOf(song.filePath)
        return PhoneSong(ext, bytes, open = { open(song.filePath) }).takeIf { bytes == null || bytes > 0 }
    }

    private suspend fun converted(song: PendingPhoneCopy, ext: String): PhoneSong? {
        // ffmpeg opens files only: a download in the listener's own folder is read into the cache first.
        val borrowed = if (song.filePath.startsWith("content://")) File(folder, "${song.trackId}.$ext") else null
        val mp3 = File(folder, "${song.trackId}.mp3")
        try {
            val source = borrowed ?: File(song.filePath)
            if (borrowed != null) (open(song.filePath) ?: return null).use { from -> borrowed.outputStream().use { from.copyTo(it) } }
            if (source.length() <= 0) return null
            mp3s.convert(source, mp3, song)
            return PhoneSong("mp3", mp3.length(), open = { mp3.inputStream() }, close = { mp3.delete() }, format = PhoneCopyFormat.MP3)
        } finally {
            borrowed?.delete()
        }
    }

    private suspend fun remuxed(song: PendingPhoneCopy): PhoneSong? {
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
