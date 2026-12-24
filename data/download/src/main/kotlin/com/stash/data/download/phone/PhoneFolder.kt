package com.stash.data.download.phone

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.annotation.RequiresApi
import com.stash.data.download.files.NoAnswerException
import java.io.InputStream

/** A file of this app's in the phone's Music folder. */
data class PhoneFile(val uri: String, val folder: String, val name: String, val bytes: Long)

/** `Music/Aincrad Music` on this phone: [PhoneMusicFolder] in the app, one in memory in tests. */
interface PhoneFolder {
    /**
     * The songs this app put there and that are still there, or only those directly in [folder]. Throws when the phone
     * doesn't answer: that is not an empty folder.
     */
    fun songs(folder: String? = null): List<PhoneFile>

    /**
     * Copies [source] as [name] into [folder], in the place of [replaces] (removed only once the new file is whole). Null
     * when nothing was written ([keepGoing] said to stop, or the source was empty): then no half file is left. The file
     * says the name it really got.
     */
    fun writeSong(folder: String, name: String, source: InputStream, replaces: List<String>, keepGoing: () -> Boolean): PhoneFile?

    /** Whether lyrics and playlists can go next to the songs: Android 10 takes only audio into the Music folder. */
    val takesTexts: Boolean

    /** The lyrics and playlists this app put there and that are still there. Throws when the phone doesn't answer. */
    fun texts(): List<PhoneFile>

    /**
     * Writes [text] into [folder] as [name], or over the file at [over] (which is [name] already). The file says the name it
     * really got; null when the phone took none.
     */
    fun writeText(folder: String, name: String, text: String, over: String? = null): PhoneFile?

    /** Removes one file; false when it was not there any more. */
    fun delete(uri: String): Boolean

    /** Removes what a copy cut short (the app killed mid-song) left unfinished. */
    fun clearUnfinished()
}

/**
 * [PhoneFolder] through MediaStore: this app's own files, which it may list, write and delete with no permission (Android 10
 * and later). A file is pending, unseen by other apps, until all of it is there.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class PhoneMusicFolder(private val resolver: ContentResolver) : PhoneFolder {
    private val songs: Uri = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    /** Every kind of file; lyrics and playlists have no collection of their own. */
    private val files: Uri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    override fun songs(folder: String?): List<PhoneFile> =
        // As a pattern a folder's own "_" and "%" match more than itself; what isn't in it is left out here.
        if (folder == null) rows(songs, PhoneNames.ROOT + "%", pending = false)
        else rows(songs, folder, pending = false).filter { it.folder.equals(folder, ignoreCase = true) }

    override val takesTexts: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    override fun texts(): List<PhoneFile> =
        if (!takesTexts) emptyList()
        else rows(files, PhoneNames.ROOT + "%", pending = false).filter { it.name.substringAfterLast('.').lowercase() in TEXT_MIMES }

    override fun writeText(folder: String, name: String, text: String, over: String?): PhoneFile? {
        if (!takesTexts) return null
        val bytes = text.toByteArray()
        fun put(uri: Uri): Long? = resolver.openOutputStream(uri, "wt")?.use { it.write(bytes); bytes.size.toLong() }
        if (over != null) {
            // In place: a playlist changes often, and other players keep it by its file.
            val uri = Uri.parse(over)
            put(uri) ?: return null
            return (read(files, uri) ?: PhoneFile(over, folder, name, 0)).copy(bytes = bytes.size.toLong())
        }
        return create(files, folder, name, textMimeOf(name.substringAfterLast('.', "").lowercase()), emptyList(), ::put)
    }

    override fun writeSong(
        folder: String,
        name: String,
        source: InputStream,
        replaces: List<String>,
        keepGoing: () -> Boolean,
    ): PhoneFile? = create(songs, folder, name, mimeOf(name.substringAfterLast('.', "")), replaces) { copy(source, it, keepGoing) }

    /** A new file in [collection], pending until [write] has put all of it there (the bytes; null or none: no file). */
    private fun create(
        collection: Uri,
        folder: String,
        name: String,
        mime: String,
        replaces: List<String>,
        write: (Uri) -> Long?,
    ): PhoneFile? {
        val inserted = resolver.insert(
            collection,
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            },
        ) ?: return null
        val uri = ContentUris.withAppendedId(collection, ContentUris.parseId(inserted))
        try {
            val written = write(uri)
            if (written == null || written == 0L) {
                resolver.delete(uri, null, null)
                return null
            }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            // Only now: whatever failed before this, the old copy was still there.
            for (old in replaces) delete(old)
            var file = read(collection, uri) ?: PhoneFile(uri.toString(), folder, name, written)
            if (file.name != name && replaces.isNotEmpty()) {
                // MediaStore numbered it, the old copy having its name; that name is free now.
                runCatching { resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name) }, null, null) }
                file = read(collection, uri) ?: file
            }
            return file.copy(bytes = written)
        } catch (e: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    /** The bytes written, or null when it was stopped before the end. */
    private fun copy(source: InputStream, uri: Uri, keepGoing: () -> Boolean): Long? {
        val out = resolver.openOutputStream(uri) ?: return null
        return out.use {
            val block = ByteArray(BUFFER)
            var written = 0L
            while (true) {
                if (!keepGoing()) return null
                val n = source.read(block)
                if (n < 0) break
                it.write(block, 0, n)
                written += n
            }
            written
        }
    }

    override fun delete(uri: String): Boolean =
        runCatching { resolver.delete(Uri.parse(uri), null, null) > 0 }.getOrDefault(false)

    override fun clearUnfinished() {
        // The songs are among the files too, where those can be asked for.
        for (file in rows(if (takesTexts) files else songs, PhoneNames.ROOT + "%", pending = true)) delete(file.uri)
    }

    private fun read(collection: Uri, uri: Uri): PhoneFile? =
        resolver.query(uri, COLUMNS, null, null, null)?.use { c -> if (c.moveToFirst()) file(collection, c) else null }

    private fun rows(collection: Uri, folders: String, pending: Boolean): List<PhoneFile> {
        val where = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.IS_PENDING} = ?"
        val args = arrayOf(folders, if (pending) "1" else "0")
        val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            resolver.query(
                collection,
                COLUMNS,
                Bundle().apply {
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, where)
                    putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
                    putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
                },
                null,
            )
        } else {
            @Suppress("DEPRECATION")
            resolver.query(MediaStore.setIncludePending(collection), COLUMNS, where, args, null)
        }
        cursor ?: throw NoAnswerException()
        return cursor.use { c -> buildList { while (c.moveToNext()) add(file(collection, c)) } }
    }

    private fun file(collection: Uri, c: android.database.Cursor) = PhoneFile(
        uri = ContentUris.withAppendedId(collection, c.getLong(0)).toString(),
        folder = c.getString(1).orEmpty(),
        name = c.getString(2).orEmpty(),
        bytes = c.getLong(3),
    )

    companion object {
        private const val BUFFER = 256 * 1024
        private val COLUMNS = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
        )

        /** For the phones that don't know an extension; without a type Android 10 calls every song an MP3. */
        private val MIME_BY_EXTENSION = mapOf(
            "mp3" to "audio/mpeg",
            "m4a" to "audio/mp4",
            "mp4" to "audio/mp4",
            "aac" to "audio/aac",
            "flac" to "audio/flac",
            "opus" to "audio/ogg",
            "ogg" to "audio/ogg",
            "oga" to "audio/ogg",
            "wav" to "audio/x-wav",
            "mka" to "audio/x-matroska",
            "amr" to "audio/amr",
            "awb" to "audio/amr-wb",
        )

        /**
         * The types MediaStore takes for lyrics and playlists in the Music folder; any other has to go to Documents or
         * Download. The first one is for the phones that don't know the extension.
         */
        private val TEXT_MIMES = mapOf(
            "lrc" to listOf("application/lrc"),
            "m3u8" to listOf("application/x-mpegurl", "audio/mpegurl", "audio/x-mpegurl", "application/vnd.apple.mpegurl"),
        )

        /** The phone's own type for [ext] when MediaStore takes it there, so the name is kept as it is. */
        internal fun textMimeOf(ext: String): String {
            val taken = TEXT_MIMES[ext] ?: return "application/octet-stream"
            return MimeTypeMap.getSingleton()?.getMimeTypeFromExtension(ext)?.lowercase()?.takeIf { it in taken } ?: taken.first()
        }

        /**
         * The phone's own type for [ext], so MediaStore keeps the extension (a type it reads as another's gets that one
         * added). The audio collection takes only `audio/`.
         */
        internal fun mimeOf(ext: String): String =
            MimeTypeMap.getSingleton()?.getMimeTypeFromExtension(ext)?.takeIf { it.startsWith("audio/") }
                ?: MIME_BY_EXTENSION[ext]
                ?: "audio/mpeg"
    }
}
