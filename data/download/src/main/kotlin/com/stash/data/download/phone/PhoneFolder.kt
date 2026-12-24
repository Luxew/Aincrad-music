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

    /** Removes one file; false when it was not there any more. */
    fun delete(uri: String): Boolean

    /** Removes what a copy cut short (the app killed mid-song) left unfinished. */
    fun clearUnfinished()
}

/**
 * [PhoneFolder] through MediaStore's audio collection: this app's own files, which it may list, write and delete with no
 * permission (Android 10 and later). A file is pending, unseen by other apps, until all of it is there.
 */
@RequiresApi(Build.VERSION_CODES.Q)
class PhoneMusicFolder(private val resolver: ContentResolver) : PhoneFolder {
    private val songs: Uri = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    override fun songs(folder: String?): List<PhoneFile> =
        // As a pattern a folder's own "_" and "%" match more than itself; what isn't in it is left out here.
        if (folder == null) rows(PhoneNames.ROOT + "%", pending = false)
        else rows(folder, pending = false).filter { it.folder.equals(folder, ignoreCase = true) }

    override fun writeSong(
        folder: String,
        name: String,
        source: InputStream,
        replaces: List<String>,
        keepGoing: () -> Boolean,
    ): PhoneFile? {
        val inserted = resolver.insert(
            songs,
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(name.substringAfterLast('.', "")))
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            },
        ) ?: return null
        val uri = ContentUris.withAppendedId(songs, ContentUris.parseId(inserted))
        try {
            val written = copy(source, uri, keepGoing)
            if (written == null || written == 0L) {
                resolver.delete(uri, null, null)
                return null
            }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            // Only now: whatever failed before this, the old copy was still there.
            for (old in replaces) delete(old)
            var file = read(uri) ?: PhoneFile(uri.toString(), folder, name, written)
            if (file.name != name && replaces.isNotEmpty()) {
                // MediaStore numbered it, the old copy having its name; that name is free now.
                runCatching { resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name) }, null, null) }
                file = read(uri) ?: file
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
        for (file in rows(PhoneNames.ROOT + "%", pending = true)) delete(file.uri)
    }

    private fun read(uri: Uri): PhoneFile? =
        resolver.query(uri, COLUMNS, null, null, null)?.use { c -> if (c.moveToFirst()) file(c) else null }

    private fun rows(folders: String, pending: Boolean): List<PhoneFile> {
        val where = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.IS_PENDING} = ?"
        val args = arrayOf(folders, if (pending) "1" else "0")
        val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            resolver.query(
                songs,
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
            resolver.query(MediaStore.setIncludePending(songs), COLUMNS, where, args, null)
        }
        cursor ?: throw NoAnswerException()
        return cursor.use { c -> buildList { while (c.moveToNext()) add(file(c)) } }
    }

    private fun file(c: android.database.Cursor) = PhoneFile(
        uri = ContentUris.withAppendedId(songs, c.getLong(0)).toString(),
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
         * The phone's own type for [ext], so MediaStore keeps the extension (a type it reads as another's gets that one
         * added). The audio collection takes only `audio/`.
         */
        internal fun mimeOf(ext: String): String =
            MimeTypeMap.getSingleton()?.getMimeTypeFromExtension(ext)?.takeIf { it.startsWith("audio/") }
                ?: MIME_BY_EXTENSION[ext]
                ?: "audio/mpeg"
    }
}
