package com.stash.data.download.phone

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.stash.data.download.files.NoAnswerException
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.io.InputStream

/** [PhoneMusicFolder] against a MediaStore of its own: never half a song, never two of one, never someone else's file. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class PhoneMusicFolderTest {

    /**
     * MediaStore's audio, reduced to what the folder asks of it. A file published or renamed to a name that is taken in
     * its folder is given "name (1).ext", as MediaStore does.
     */
    class FakeAudio : ContentProvider() {
        class Row(val id: Long, var name: String, val folder: String, val mime: String?, var pending: Boolean, val file: File, val audio: Boolean)

        val rows = LinkedHashMap<Long, Row>()
        var unanswered = false
        private var next = 1L
        private lateinit var dir: File

        override fun onCreate(): Boolean {
            dir = File(context!!.cacheDir, "audio-${System.nanoTime()}").apply { mkdirs() }
            return true
        }

        override fun getType(uri: Uri): String? = null

        override fun insert(uri: Uri, values: ContentValues?): Uri {
            val id = next++
            rows[id] = Row(
                id = id,
                name = values!!.getAsString(MediaStore.MediaColumns.DISPLAY_NAME),
                folder = values.getAsString(MediaStore.MediaColumns.RELATIVE_PATH),
                mime = values.getAsString(MediaStore.MediaColumns.MIME_TYPE),
                pending = values.getAsInteger(MediaStore.MediaColumns.IS_PENDING) == 1,
                file = File(dir, "$id"),
                audio = "audio" in uri.pathSegments,
            )
            return ContentUris.withAppendedId(uri, id)
        }

        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
            val row = rows[idOf(uri)] ?: return 0
            values!!.getAsString(MediaStore.MediaColumns.DISPLAY_NAME)?.let { row.name = it }
            if (values.getAsInteger(MediaStore.MediaColumns.IS_PENDING) == 0) row.pending = false
            if (!row.pending && rows.values.any { it !== row && !it.pending && it.folder == row.folder && it.name == row.name }) {
                row.name = row.name.substringBeforeLast('.') + " (1)." + row.name.substringAfterLast('.')
            }
            return 1
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
            if (rows.remove(idOf(uri)) != null) 1 else 0

        override fun query(uri: Uri, projection: Array<out String>?, queryArgs: Bundle?, cancellationSignal: CancellationSignal?): Cursor? {
            val id = idOf(uri)
            if (unanswered && id == null) return null
            val args = queryArgs?.getStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS)
            val matching = if (id != null) {
                listOfNotNull(rows[id])
            } else {
                // "relative_path LIKE ? AND is_pending = ?", with LIKE's own rules.
                val like = Regex(
                    args!![0].map { c -> when (c) { '%' -> ".*"; '_' -> "."; else -> Regex.escape(c.toString()) } }.joinToString(""),
                    RegexOption.IGNORE_CASE,
                )
                // The audio collection holds the songs; the files' one, everything.
                rows.values.filter { (it.audio || "audio" !in uri.pathSegments) && like.matches(it.folder) && it.pending == (args[1] == "1") }
            }
            return MatrixCursor(projection!!).apply {
                for (row in matching) {
                    addRow(
                        projection.map { column ->
                            when (column) {
                                MediaStore.MediaColumns._ID -> row.id
                                MediaStore.MediaColumns.DISPLAY_NAME -> row.name
                                MediaStore.MediaColumns.RELATIVE_PATH -> row.folder
                                MediaStore.MediaColumns.SIZE -> row.file.length()
                                else -> null
                            }
                        },
                    )
                }
            }
        }

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? =
            query(uri, projection, null, null)

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            val row = rows[idOf(uri)] ?: throw java.io.FileNotFoundException(uri.toString())
            return ParcelFileDescriptor.open(row.file.apply { if (!exists()) createNewFile() }, ParcelFileDescriptor.parseMode(mode))
        }

        private fun idOf(uri: Uri): Long? = uri.lastPathSegment?.toLongOrNull()
    }

    private lateinit var store: FakeAudio
    private lateinit var folder: PhoneMusicFolder
    private val album = PhoneNames.ROOT + "Artist/Album/"

    @Before fun setUp() {
        store = Robolectric.setupContentProvider(FakeAudio::class.java, MediaStore.AUTHORITY)
        folder = PhoneMusicFolder(ApplicationProvider.getApplicationContext<Context>().contentResolver)
    }

    private fun write(name: String, bytes: Int = 10, into: String = album, replaces: List<String> = emptyList()) =
        folder.writeSong(into, name, ByteArray(bytes) { 7 }.inputStream(), replaces) { true }

    @Test fun `a song is written whole, in its folder, with its own type`() {
        val file = write("A - B.opus")!!
        assertThat(file.name).isEqualTo("A - B.opus")
        assertThat(file.folder).isEqualTo(album)
        assertThat(file.bytes).isEqualTo(10)
        val row = store.rows.values.single()
        assertThat(row.pending).isFalse()
        assertThat(row.mime).isEqualTo("audio/ogg")
        assertThat(row.file.length()).isEqualTo(10)
        assertThat(folder.songs().map { it.uri }).containsExactly(file.uri)
    }

    @Test fun `every kind of song has an audio type, never a guess that renames it`() {
        val types = listOf("mp3", "m4a", "aac", "flac", "opus", "ogg", "wav").associateWith { PhoneMusicFolder.mimeOf(it) }
        assertThat(types.values.all { it.startsWith("audio/") }).isTrue()
        assertThat(types["flac"]).isEqualTo("audio/flac")
        assertThat(types["mp3"]).isEqualTo("audio/mpeg")
        assertThat(types["m4a"]).isNotEqualTo("audio/mpeg")
    }

    @Test fun `a new copy takes the old one's place and its name`() {
        val old = write("A - B.opus")!!
        val new = write("A - B.opus", bytes = 20, replaces = listOf(old.uri))!!
        assertThat(new.name).isEqualTo("A - B.opus")
        assertThat(folder.songs()).containsExactly(new)
    }

    @Test fun `stopped half way, or with nothing to copy, it leaves no file and the old copy stays`() {
        val old = write("A - B.opus")!!
        assertThat(folder.writeSong(album, "A - B.opus", ByteArray(10).inputStream(), listOf(old.uri)) { false }).isNull()
        assertThat(write("A - B.opus", bytes = 0, replaces = listOf(old.uri))).isNull()
        assertThat(store.rows.values.map { it.name }).containsExactly("A - B.opus")
    }

    @Test fun `a copy that breaks leaves no file, the old copy, and says why`() {
        val old = write("A - B.opus")!!
        val broken = object : InputStream() {
            override fun read(): Int = throw IOException("write failed: ENOSPC (No space left on device)")
        }
        val e = runCatching { folder.writeSong(album, "A - B.opus", broken, listOf(old.uri)) { true } }.exceptionOrNull()
        assertThat(e).isInstanceOf(IOException::class.java)
        assertThat(folder.songs()).containsExactly(old)
        assertThat(store.rows).hasSize(1)
    }

    @Test fun `what an earlier run left unfinished is cleared, and nothing else`() {
        val whole = write("Whole.opus")!!
        write("Half.opus")
        store.rows.values.last().pending = true
        assertThat(folder.songs()).containsExactly(whole)
        folder.clearUnfinished()
        assertThat(store.rows.values.map { it.name }).containsExactly("Whole.opus")
    }

    @Test fun `one folder's songs are its own, not a lookalike's`() {
        val under = PhoneNames.ROOT + "A_B/"
        val mine = write("1.opus", into = under)!!
        write("2.opus", into = PhoneNames.ROOT + "AxB/")
        assertThat(folder.songs(under)).containsExactly(mine)
        assertThat(folder.songs()).hasSize(2)
    }

    @Test fun `a phone that doesn't answer is not an empty folder`() {
        write("1.opus")
        store.unanswered = true
        assertThat(runCatching { folder.songs() }.exceptionOrNull()).isInstanceOf(NoAnswerException::class.java)
    }

    @Test fun `lyrics and playlists go among the files, with a type the Music folder takes`() {
        val song = write("A - B.opus")!!
        val lyrics = folder.writeText(album, "A - B.lrc", "[00:01.00]Uno")!!
        val list = folder.writeText(PhoneNames.LISTS, "De viaje.m3u8", "#EXTM3U\n#PLAYLIST:Canción\n")!!
        assertThat(lyrics.folder + lyrics.name).isEqualTo(album + "A - B.lrc")
        assertThat(store.rows.values.map { it.mime }.drop(1)).containsExactly("application/lrc", PhoneMusicFolder.textMimeOf("m3u8")).inOrder()
        assertThat(PhoneMusicFolder.textMimeOf("m3u8")).contains("mpegurl")
        assertThat(store.rows.values.none { it.pending }).isTrue()
        assertThat(store.rows.values.last().file.readText()).isEqualTo("#EXTM3U\n#PLAYLIST:Canción\n")
        // Each on its own side.
        assertThat(folder.songs()).containsExactly(song)
        assertThat(folder.texts()).containsExactly(lyrics, list)
    }

    @Test fun `a list that changes is written over itself, shorter ones too`() {
        val first = folder.writeText(PhoneNames.LISTS, "L.m3u8", "a long first text")!!
        val second = folder.writeText(PhoneNames.LISTS, "L.m3u8", "short", over = first.uri)!!
        assertThat(second.uri).isEqualTo(first.uri)
        assertThat(second.name).isEqualTo("L.m3u8")
        assertThat(store.rows.values.single().file.readText()).isEqualTo("short")
        assertThat(folder.delete(second.uri)).isTrue()
        assertThat(folder.texts()).isEmpty()
    }

    @Test fun `an unfinished list is cleared like a song, and a file of another kind is no list`() {
        folder.writeText(PhoneNames.LISTS, "Half.m3u8", "x")
        store.rows.values.last().pending = true
        folder.clearUnfinished()
        assertThat(store.rows).isEmpty()
        folder.writeText(PhoneNames.LISTS, "cover.jpg", "x")
        assertThat(folder.texts()).isEmpty()
    }

    @Test fun `a deleted file says so once`() {
        val file = write("1.opus")!!
        assertThat(folder.delete(file.uri)).isTrue()
        assertThat(folder.delete(file.uri)).isFalse()
        assertThat(store.rows).isEmpty()
    }
}
