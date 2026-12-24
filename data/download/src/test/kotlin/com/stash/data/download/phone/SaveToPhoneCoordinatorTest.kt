package com.stash.data.download.phone

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.stash.core.common.TrackCanonical
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.db.dao.PhoneCopyDao
import com.stash.core.data.db.entity.PhoneCopyWish
import com.stash.core.data.db.entity.PlaylistEntity
import com.stash.core.data.db.entity.PlaylistTrackCrossRef
import com.stash.core.data.db.entity.TrackEntity
import com.stash.core.data.prefs.PhoneCopyFormat
import com.stash.core.data.prefs.PhoneCopyPreference
import com.stash.core.data.repository.DownloadRequestResult
import com.stash.core.data.repository.MusicRepository
import com.stash.core.model.MusicSource
import com.stash.core.model.PlaylistType
import com.stash.core.model.Track
import com.stash.data.download.files.NoAnswerException
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.io.InputStream

/** [SaveToPhoneCoordinator] with the Music folder in memory: what ends up in it whatever happens on the way. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class SaveToPhoneCoordinatorTest {

    /** The Music folder, in memory. A song being written is in [unfinished] until it is whole. */
    private class MemoryFolder : PhoneFolder {
        val files = LinkedHashMap<String, PhoneFile>()
        val contents = HashMap<String, ByteArray>()
        val unfinished = LinkedHashMap<String, PhoneFile>()
        var answers = true
        /** Bytes that still fit; the write that needs more fails as a full phone's does. */
        var room = Long.MAX_VALUE
        /** Called after each block of a write: a test cancels, or changes things, from here. */
        var onBlock: (name: String) -> Unit = {}
        private var next = 1

        override fun songs(folder: String?): List<PhoneFile> {
            if (!answers) throw NoAnswerException()
            return files.values.filter { folder == null || it.folder == folder }
        }

        override fun writeSong(folder: String, name: String, source: InputStream, replaces: List<String>, keepGoing: () -> Boolean): PhoneFile? {
            val uri = "content://media/${next++}"
            unfinished[uri] = PhoneFile(uri, folder, name, 0)
            try {
                val out = java.io.ByteArrayOutputStream()
                val block = ByteArray(4)
                while (true) {
                    if (!keepGoing()) return null
                    val n = source.read(block)
                    if (n < 0) break
                    if (n > room) throw IOException("write failed: ENOSPC (No space left on device)")
                    room -= n
                    out.write(block, 0, n)
                    onBlock(name)
                }
                if (out.size() == 0) return null
                replaces.forEach { delete(it) }
                check(files.values.none { it.folder == folder && it.name == name }) { "$name is taken" }
                contents[uri] = out.toByteArray()
                return PhoneFile(uri, folder, name, out.size().toLong()).also { files[uri] = it }
            } finally {
                unfinished.remove(uri)
            }
        }

        override var takesTexts = true
        val texts = LinkedHashMap<String, PhoneFile>()
        /** The next small file fails, for a reason that isn't the room left. */
        var refusesTexts = false
        var textWrites = 0

        override fun texts(): List<PhoneFile> {
            if (!answers) throw NoAnswerException()
            return texts.values.toList()
        }

        override fun writeText(folder: String, name: String, text: String, over: String?): PhoneFile? {
            textWrites++
            if (refusesTexts) throw IllegalArgumentException("Primary directory Music not allowed")
            if (text.length > room) throw IOException("write failed: ENOSPC (No space left on device)")
            val uri = over ?: "content://media/${next++}"
            check(texts.values.none { it.uri != uri && it.folder == folder && it.name == name }) { "$name is taken" }
            contents[uri] = text.toByteArray()
            return PhoneFile(uri, folder, over?.let { texts.getValue(it).name } ?: name, text.length.toLong()).also { texts[uri] = it }
        }

        /** The text of the file called [name], or null when there is none. */
        fun text(name: String): String? = texts.values.singleOrNull { it.name == name }?.let { contents.getValue(it.uri).decodeToString() }

        override fun delete(uri: String): Boolean {
            if (texts.remove(uri) != null) return contents.remove(uri) != null
            contents.remove(uri)
            return files.remove(uri) != null
        }

        override fun clearUnfinished() = unfinished.clear()

        fun names() = files.values.map { it.name }
    }

    private class MemoryPreference : PhoneCopyPreference {
        val on = MutableStateFlow(false)
        val noted = MutableStateFlow<Long?>(null)
        override val saveNewDownloads: Flow<Boolean> = on
        override suspend fun setSaveNewDownloads(on: Boolean) { this.on.value = on }
        override val format = MutableStateFlow(PhoneCopyFormat.ORIGINAL)
        override suspend fun setFormat(format: PhoneCopyFormat) { this.format.value = format }
        override suspend fun notedLibrary(): Long? = noted.value
        override suspend fun setNotedLibrary(count: Long) { noted.value = count }
    }

    private class CountingRunner : SaveToPhoneRunner {
        val starts = MutableStateFlow(0)
        var stops = 0
        override fun start() { starts.value++ }
        override fun startNow() { starts.value++ }
        override fun stop() { stops++ }
    }

    private lateinit var db: StashDatabase
    private lateinit var dao: PhoneCopyDao
    private lateinit var phone: SaveToPhoneCoordinator
    private val folder = MemoryFolder()
    private val preference = MemoryPreference()
    private val runner = CountingRunner()
    private val music = mockk<MusicRepository>()
    private var swaps = 0L
    private var free: Long? = null
    /** The downloads' files, by path. One that isn't here can't be read. */
    private val downloads = HashMap<String, ByteArray>()
    private var closed = 0
    /** Called while a song's copy is being made ready, before it is put in the folder. */
    private var whileMaking: suspend (trackId: Long) -> Unit = {}
    private val keptDownloaded = mutableListOf<Long>()
    private var queues = 0

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), StashDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.phoneCopyDao()
        coEvery { music.ensureTrackPersisted(any()) } answers { firstArg<Track>().id }
        val source = PhoneSongSource { song, format ->
            whileMaking(song.trackId)
            downloads[song.filePath]?.let { bytes ->
                val ext = PhoneNames.extensionOf(song.filePath, song.fileFormat)
                if (format == PhoneCopyFormat.MP3 && ext != "mp3") {
                    val mp3 = bytes + bytes
                    PhoneSong("mp3", mp3.size.toLong(), { mp3.inputStream() }, { closed++ }, PhoneCopyFormat.MP3)
                } else {
                    PhoneSong(ext, bytes.size.toLong(), { bytes.inputStream() }, { closed++ })
                }
            }
        }
        phone = SaveToPhoneCoordinator(dao, db.trackDao(), music, preference, source, runner, folder, { swaps }, { free }, { keptDownloaded += it.id; queues })
    }

    @After fun tearDown() {
        phone.stopWatching()
        db.close()
    }

    private suspend fun song(title: String, artist: String = "Artist", bytes: Int = 10, downloaded: Boolean = true, readable: Boolean = true, file: String = title): Long {
        if (readable) downloads["/music/$file.opus"] = ByteArray(bytes) { title.first().code.toByte() }
        return db.trackDao().insert(
            TrackEntity(
                title = title, artist = artist, album = "Album", source = MusicSource.YOUTUBE, isDownloaded = downloaded,
                filePath = if (downloaded) "/music/$file.opus" else null, fileSizeBytes = bytes.toLong(), stashLikedAt = 1,
                youtubeId = "video_$file", durationMs = 200_000,
                canonicalTitle = TrackCanonical.title(title), canonicalArtist = TrackCanonical.artist(artist),
            ),
        )
    }

    private fun track(id: Long) = Track(id = id, title = "T$id", artist = "Artist")
    private suspend fun ask(vararg ids: Long) = phone.save(ids.map(::track))
    private fun sql(text: String) = db.openHelper.writableDatabase.execSQL(text)

    @Test fun `the songs asked for are copied, readable by anyone, and the run says how it goes`() = runBlocking<Unit> {
        val a = song("One")
        val b = song("Two")
        song("Not asked for")
        assertThat(ask(a, b)).isEqualTo(SaveToPhoneResult(copying = 2))
        assertThat(runner.starts.value).isEqualTo(1)

        val seen = mutableListOf<Pair<Int, Int>>()
        phone.run { done, total -> seen += done to total }

        assertThat(folder.files.values.map { it.folder + it.name }).containsExactly(
            "Music/Aincrad Music/Artist/Album/Artist - One.opus",
            "Music/Aincrad Music/Artist/Album/Artist - Two.opus",
        )
        assertThat(seen).containsExactly(0 to 2, 1 to 2).inOrder()
        assertThat(phone.isSaved(a).first()).isTrue()
        assertThat(phone.saved.first().songs).isEqualTo(2)
        assertThat(phone.state.value).isEqualTo(SaveToPhoneState())
        assertThat(closed).isEqualTo(2)

        // Nothing waits: a second run copies nothing.
        val before = folder.files.toMap()
        phone.run()
        assertThat(folder.files).isEqualTo(before)
    }

    @Test fun `a song that isn't downloaded is downloaded first and copied when it lands`() = runBlocking<Unit> {
        val id = song("Later", downloaded = false)
        coEvery { music.requestDownload(id) } returns DownloadRequestResult.QUEUED
        assertThat(ask(id)).isEqualTo(SaveToPhoneResult(downloading = 1))
        phone.run()
        assertThat(folder.files).isEmpty()

        sql("UPDATE tracks SET is_downloaded = 1, file_path = '/music/Later.opus' WHERE id = $id")
        phone.run()
        assertThat(folder.names()).containsExactly("Artist - Later.opus")
    }

    @Test fun `a song whose download another row holds copies that one, and one that can't be downloaded says so`() = runBlocking<Unit> {
        val held = song("Same", file = "held")
        val asked = song("Same", downloaded = false, file = "asked")
        val never = song("Preview", downloaded = false)
        coEvery { music.requestDownload(asked) } returns DownloadRequestResult.ALREADY_ON_PHONE
        coEvery { music.requestDownload(never) } returns DownloadRequestResult.NOT_QUEUED

        assertThat(ask(asked, never)).isEqualTo(SaveToPhoneResult(copying = 1, refused = 1))
        phone.run()
        assertThat(phone.isSaved(held).first()).isTrue()
        assertThat(folder.files).hasSize(1)
        assertThat(dao.get(never)).isNull()
    }

    @Test fun `two songs of one name are both kept`() = runBlocking<Unit> {
        val first = song("Intro", file = "a", bytes = 10)
        val second = song("Intro", file = "b", bytes = 20)
        ask(first, second)
        phone.run()
        assertThat(folder.names()).containsExactly("Artist - Intro.opus", "Artist - Intro (2).opus")
    }

    @Test fun `a better download renews its copy in place`() = runBlocking<Unit> {
        val id = song("Song")
        ask(id)
        phone.run()
        downloads["/music/Song.flac"] = ByteArray(50) { 9 }
        sql("UPDATE tracks SET file_path = '/music/Song.flac', file_size_bytes = 50, file_format = 'flac' WHERE id = $id")
        phone.run()
        assertThat(folder.names()).containsExactly("Artist - Song.flac")
        assertThat(folder.contents.values.single()).hasLength(50)

        // Same name, newer tags.
        sql("UPDATE tracks SET metadata_embedded_at = 7 WHERE id = $id")
        phone.run()
        assertThat(folder.names()).containsExactly("Artist - Song.flac")
        assertThat(dao.pending(false)).isEmpty()
    }

    @Test fun `a song deleted from the library leaves its copy, and coming back takes it over`() = runBlocking<Unit> {
        val id = song("Song")
        ask(id)
        phone.run()
        sql("PRAGMA foreign_keys = ON")
        sql("DELETE FROM tracks WHERE id = $id")
        phone.run()
        assertThat(folder.names()).containsExactly("Artist - Song.opus")

        val again = song("Song")
        ask(again)
        phone.run()
        assertThat(folder.names()).containsExactly("Artist - Song.opus")
        assertThat(phone.isSaved(again).first()).isTrue()
    }

    @Test fun `a copy deleted from another app is not made again`() = runBlocking<Unit> {
        val gone = song("Gone")
        val moved = song("Moved")
        val stays = song("Stays")
        ask(gone, moved, stays)
        phone.run()
        folder.files.values.removeIf { it.name.endsWith("Gone.opus") }
        folder.files.replaceAll { _, f -> if (f.name.endsWith("Moved.opus")) f.copy(name = "Mine now.opus") else f }

        phone.run()
        assertThat(folder.names()).containsExactly("Mine now.opus", "Artist - Stays.opus")
        assertThat(dao.get(gone)?.wish).isEqualTo(PhoneCopyWish.REMOVED.name)
        assertThat(phone.isSaved(moved).first()).isFalse()
        assertThat(phone.isSaved(stays).first()).isTrue()
    }

    @Test fun `removing takes the copy only, never a file that isn't it`() = runBlocking<Unit> {
        val a = song("One")
        val b = song("Two")
        ask(a, b)
        phone.run()
        phone.remove(listOf(a))
        assertThat(folder.names()).containsExactly("Artist - Two.opus")
        assertThat(db.trackDao().getById(a)?.isDownloaded).isTrue()

        // After a restore on another phone, the address is some other file's.
        val uri = dao.get(b)!!.uri!!
        folder.files[uri] = PhoneFile(uri, "Music/Aincrad Music/Else/", "Else.opus", 5)
        phone.remove(listOf(b))
        assertThat(folder.names()).containsExactly("Else.opus")
        assertThat(phone.isSaved(b).first()).isFalse()
    }

    @Test fun `a phone that doesn't answer takes nothing for deleted`() = runBlocking<Unit> {
        val id = song("Song")
        ask(id)
        phone.run()
        folder.answers = false
        assertThat(runCatching { phone.run() }.exceptionOrNull()).isInstanceOf(NoAnswerException::class.java)
        assertThat(runCatching { phone.remove(listOf(id)) }.exceptionOrNull()).isInstanceOf(NoAnswerException::class.java)
        assertThat(phone.isSaved(id).first()).isTrue()
        assertThat(phone.state.value.running).isFalse()
    }

    @Test fun `a song that can't be read is left for later and the rest go on`() = runBlocking<Unit> {
        val broken = song("Broken", readable = false)
        val fine = song("Fine")
        ask(broken, fine)
        repeat(PhoneCopyDao.MAX_ATTEMPTS) { phone.run() }
        assertThat(folder.names()).containsExactly("Artist - Fine.opus")
        assertThat(phone.failed.first()).isEqualTo(1)
        assertThat(dao.pending(false)).isEmpty()

        downloads["/music/Broken.opus"] = ByteArray(10)
        phone.retry()
        phone.run()
        assertThat(folder.names()).containsExactly("Artist - Fine.opus", "Artist - Broken.opus")
        assertThat(phone.failed.first()).isEqualTo(0)
    }

    @Test fun `a download that changes while it is copied leaves no wrong copy`() = runBlocking<Unit> {
        val id = song("Song")
        val short = PhoneSongSource { _, _ -> PhoneSong("opus", 10, { ByteArray(6).inputStream() }) }
        phone = SaveToPhoneCoordinator(dao, db.trackDao(), music, preference, short, runner, folder, { swaps }, { free }, { 0 })
        ask(id)
        phone.run()
        assertThat(folder.files).isEmpty()
        assertThat(dao.get(id)?.attempts).isEqualTo(1)
    }

    @Test fun `without room nothing is copied, and it says how much is missing`() = runBlocking<Unit> {
        ask(song("One"), song("Two"))
        free = SaveToPhoneCoordinator.SPARE + 4
        phone.run()
        assertThat(folder.files).isEmpty()
        assertThat(phone.state.value).isEqualTo(SaveToPhoneState(missingBytes = 6))
        // It was the phone's fault, not the songs'.
        assertThat(dao.pending(false).map { it.title }).containsExactly("One", "Two")

        free = SaveToPhoneCoordinator.SPARE + 100
        phone.retry()
        assertThat(phone.state.value.missingBytes).isNull()
        phone.run()
        assertThat(folder.files).hasSize(2)
    }

    @Test fun `a phone that fills up half way through a song keeps the whole ones only`() = runBlocking<Unit> {
        ask(song("One"), song("Two"))
        folder.room = 15
        phone.run()
        assertThat(folder.names()).containsExactly("Artist - One.opus")
        assertThat(folder.unfinished).isEmpty()
        assertThat(phone.state.value.missingBytes).isEqualTo(10)
        assertThat(dao.pending(false).map { it.title }).containsExactly("Two")
    }

    @Test fun `stopping leaves whole songs, and asking again finishes the rest`() = runBlocking<Unit> {
        val ids = listOf(song("One"), song("Two"), song("Three"))
        ask(*ids.toLongArray())
        lateinit var job: Job
        folder.onBlock = { if (it.endsWith("Two.opus")) job.cancel() }
        job = launch(Dispatchers.Default, start = kotlinx.coroutines.CoroutineStart.LAZY) { phone.run() }
        job.start()
        job.join()
        assertThat(folder.names()).containsExactly("Artist - One.opus")
        assertThat(folder.unfinished).isEmpty()
        assertThat(phone.state.value.running).isFalse()
        folder.onBlock = {}

        // A phone that killed the app: what waits still waits.
        assertThat(dao.pending(false)).hasSize(2)
        // The listener's Cancel: it doesn't.
        phone.cancel()
        assertThat(runner.stops).isEqualTo(1)
        assertThat(dao.pending(false)).isEmpty()
        assertThat(phone.failed.first()).isEqualTo(0)

        ask(*ids.toLongArray())
        phone.run()
        assertThat(folder.files).hasSize(3)
    }

    @Test fun `a song asked for while others are copied goes in the same run`() = runBlocking<Unit> {
        val first = song("One")
        val second = song("Two")
        ask(first)
        folder.onBlock = { if (it.endsWith("One.opus")) runBlocking { dao.ask(listOf(second)) } }
        phone.run()
        assertThat(folder.files).hasSize(2)
    }

    @Test fun `the switch copies the downloads that come after it`() = runBlocking<Unit> {
        song("Before")
        phone.setSaveNewDownloads(true)
        song("After")
        phone.run()
        assertThat(folder.names()).containsExactly("Artist - After.opus")

        phone.saveExisting()
        phone.run()
        assertThat(folder.files).hasSize(2)
    }

    @Test fun `the watcher starts a run when a download lands, and a restored library is not new`() = runBlocking<Unit> {
        phone.setSaveNewDownloads(true)
        // A backup put another library in place while the switch was on.
        song("Restored")
        swaps = 1
        phone.start()
        withTimeout(20_000) { preference.noted.first { it == 1L } }
        val id = song("New")
        withTimeout(20_000) { runner.starts.first { it > 0 } }
        assertThat(dao.pending(true).map { it.trackId }).containsExactly(id)
    }

    // ── Lyrics ──────────────────────────────────────────────────────────

    private fun words(id: Long, text: String, at: Long) = sql(
        "INSERT OR REPLACE INTO lyrics (track_id, synced_lrc, instrumental, source, fetched_at, sync_offset_ms) VALUES ($id, '$text', 0, 'test', $at, 0)",
    )

    @Test fun `a copy has its lyrics next to it, those that come later too`() = runBlocking<Unit> {
        val early = song("Early")
        val late = song("Late")
        words(early, "[00:01.00]One", at = 1)
        ask(early, late)
        phone.run()
        assertThat(folder.texts.values.map { it.folder + it.name }).containsExactly("Music/Aincrad Music/Artist/Album/Artist - Early.lrc")
        assertThat(folder.text("Artist - Early.lrc")).isEqualTo("[ti:Early]\n[ar:Artist]\n[al:Album]\n[length:3:20]\n[by:Aincrad Music]\n[00:01.00]One")

        words(late, "[00:01.00]Two", at = 2)
        words(early, "[00:01.00]Better", at = 3)
        phone.run()
        assertThat(folder.texts).hasSize(2)
        assertThat(folder.text("Artist - Early.lrc")).endsWith("Better")
        val writes = folder.textWrites
        phone.run()
        assertThat(folder.textWrites).isEqualTo(writes)

        phone.remove(listOf(early))
        assertThat(folder.texts.values.map { it.name }).containsExactly("Artist - Late.lrc")
    }

    @Test fun `a renamed song takes its lyrics with it`() = runBlocking<Unit> {
        val id = song("Song")
        words(id, "[00:01.00]One", at = 1)
        ask(id)
        phone.run()
        sql("UPDATE tracks SET title = 'Song (Live)', metadata_embedded_at = 9 WHERE id = $id")
        phone.run()
        assertThat(folder.names()).containsExactly("Artist - Song (Live).opus")
        assertThat(folder.texts.values.map { it.name }).containsExactly("Artist - Song (Live).lrc")
    }

    @Test fun `lyrics the phone won't take don't stop the songs, and aren't tried for ever`() = runBlocking<Unit> {
        val id = song("Song")
        words(id, "[00:01.00]One", at = 1)
        folder.refusesTexts = true
        ask(id)
        phone.run()
        assertThat(folder.files).hasSize(1)
        assertThat(phone.failed.first()).isEqualTo(0)
        phone.run()
        assertThat(folder.textWrites).isEqualTo(1)
    }

    @Test fun `Android 10 gets the songs only`() = runBlocking<Unit> {
        folder.takesTexts = false
        val id = song("Song")
        words(id, "[00:01.00]One", at = 1)
        val list = playlist("List", id)
        phone.savePlaylist(list)
        phone.run()
        phone.run()
        assertThat(folder.files).hasSize(1)
        assertThat(folder.textWrites).isEqualTo(0)
        assertThat(phone.isPlaylistSaved(list).first()).isTrue()
    }

    // ── Albums and playlists ────────────────────────────────────────────

    private suspend fun playlist(name: String, vararg songs: Long): Long {
        val id = db.playlistDao().insert(PlaylistEntity(name = name, source = MusicSource.BOTH, sourceId = name, type = PlaylistType.CUSTOM))
        songs.forEachIndexed { i, song -> add(id, song, i) }
        every { music.getTracksByPlaylist(id) } returns flowOf(songs.map(::track))
        return id
    }

    private suspend fun add(playlist: Long, song: Long, position: Int) =
        db.playlistDao().insertCrossRef(PlaylistTrackCrossRef(playlistId = playlist, trackId = song, position = position))

    private fun listed(name: String) = folder.text(name)!!.lines().filter { it.isNotEmpty() && !it.startsWith("#") }

    @Test fun `a saved playlist has its list, and both follow what changes in it`() = runBlocking<Unit> {
        val one = song("One")
        val two = song("Two")
        val coming = song("Coming", downloaded = false)
        val list = playlist("De viaje", two, one, coming)
        queues = 1
        assertThat(phone.savePlaylist(list)).isEqualTo(SaveToPhoneResult(copying = 2, downloading = 1))
        assertThat(keptDownloaded).containsExactly(list)
        phone.run()
        assertThat(folder.texts.values.single().folder).isEqualTo("Music/Aincrad Music/Playlists/")
        assertThat(listed("De viaje.m3u8")).containsExactly("../Artist/Album/Artist - Two.opus", "../Artist/Album/Artist - One.opus").inOrder()

        // One lands, another is added, a third leaves the playlist.
        sql("UPDATE tracks SET is_downloaded = 1, file_path = '/music/Coming.opus' WHERE id = $coming")
        val added = song("Added")
        add(list, added, 3)
        sql("UPDATE playlist_tracks SET removed_at = 1 WHERE track_id = $two")
        val uri = folder.texts.keys.single()
        phone.run()
        assertThat(listed("De viaje.m3u8")).containsExactly(
            "../Artist/Album/Artist - One.opus", "../Artist/Album/Artist - Coming.opus", "../Artist/Album/Artist - Added.opus",
        ).inOrder()
        assertThat(folder.texts.keys).containsExactly(uri)
        // What left the playlist is still the listener's song.
        assertThat(folder.names()).contains("Artist - Two.opus")

        val writes = folder.textWrites
        phone.run()
        assertThat(folder.textWrites).isEqualTo(writes)

        sql("UPDATE playlists SET name = 'Verano' WHERE id = $list")
        phone.run()
        assertThat(folder.texts.values.map { it.name }).containsExactly("Verano.m3u8")
        assertThat(folder.text("Verano.m3u8")).contains("#PLAYLIST:Verano")
    }

    @Test fun `two playlists of one name both have their list`() = runBlocking<Unit> {
        val a = playlist("Mix", song("One"))
        val b = db.playlistDao().insert(PlaylistEntity(name = "Mix", source = MusicSource.BOTH, sourceId = "other", type = PlaylistType.CUSTOM))
        add(b, song("Two"), 0)
        phone.savePlaylist(a)
        phone.savePlaylist(b)
        phone.run()
        assertThat(folder.texts.values.map { it.name }).containsExactly("Mix.m3u8", "Mix (2).m3u8")
        phone.run()
        assertThat(folder.textWrites).isEqualTo(2)
    }

    @Test fun `a playlist taken off the phone goes with its songs, but not with another list's`() = runBlocking<Unit> {
        val shared = song("Shared")
        val own = song("Own")
        val a = playlist("A", shared, own)
        val b = playlist("B", shared)
        phone.savePlaylist(a)
        phone.savePlaylist(b)
        phone.run()
        phone.removePlaylist(a)
        assertThat(folder.names()).containsExactly("Artist - Shared.opus")
        assertThat(folder.texts.values.map { it.name }).containsExactly("B.m3u8")
        assertThat(phone.isPlaylistSaved(a).first()).isFalse()
        phone.run()
        assertThat(folder.files).hasSize(1)
    }

    @Test fun `a list deleted from another app is not made again, and its songs stay`() = runBlocking<Unit> {
        val list = playlist("List", song("One"))
        phone.savePlaylist(list)
        phone.run()
        folder.texts.clear()
        add(list, song("Two"), 1)
        phone.run()
        assertThat(phone.isPlaylistSaved(list).first()).isFalse()
        assertThat(folder.names()).containsExactly("Artist - One.opus")
        assertThat(folder.texts).isEmpty()
    }

    @Test fun `a full phone says so for a list too, and writes it once there is room`() = runBlocking<Unit> {
        val list = playlist("List", song("One"))
        phone.savePlaylist(list)
        folder.room = 12
        phone.run()
        assertThat(folder.files).hasSize(1)
        assertThat(folder.texts).isEmpty()
        assertThat(phone.state.value.missingBytes).isNotNull()
        folder.room = Long.MAX_VALUE
        phone.retry()
        phone.run()
        assertThat(folder.texts).hasSize(1)
        assertThat(phone.state.value.missingBytes).isNull()
    }

    @Test fun `an album is its songs, without a list`() = runBlocking<Unit> {
        val one = song("One")
        val two = song("Two")
        val album = playlist("Album", one, two)
        assertThat(phone.saveAlbum(album)).isEqualTo(SaveToPhoneResult(copying = 2))
        assertThat(phone.isAlbumSaved(album).first()).isFalse()
        phone.run()
        assertThat(phone.isAlbumSaved(album).first()).isTrue()
        assertThat(folder.texts).isEmpty()
        phone.removeAlbum(album)
        assertThat(folder.files).isEmpty()
    }

    @Test fun `one song that breaks doesn't take the selection with it`() = runBlocking<Unit> {
        val broken = song("Broken")
        val fine = song("Fine")
        coEvery { music.ensureTrackPersisted(match { it.id == broken }) } throws IllegalStateException("gone")
        assertThat(ask(broken, fine)).isEqualTo(SaveToPhoneResult(copying = 1, refused = 1))
        phone.run()
        assertThat(folder.names()).containsExactly("Artist - Fine.opus")
    }

    @Test fun `the watcher writes the lyrics and the lists that fall behind`() = runBlocking<Unit> {
        val id = song("One")
        val list = playlist("List", id)
        phone.savePlaylist(list)
        phone.run()
        val before = runner.starts.value
        phone.start()
        sql("UPDATE playlists SET name = 'Renamed' WHERE id = $list")
        db.invalidationTracker.refreshVersionsAsync()
        withTimeout(20_000) { runner.starts.first { it > before } }
        phone.run()
        assertThat(folder.texts.values.map { it.name }).containsExactly("Renamed.m3u8")

        val then = runner.starts.value
        words(id, "[00:01.00]One", at = 1)
        db.invalidationTracker.refreshVersionsAsync()
        withTimeout(20_000) { runner.starts.first { it > then } }
        phone.run()
        assertThat(folder.text("Artist - One.lrc")).endsWith("One")
    }

    // ── MP3 ─────────────────────────────────────────────────────────────

    @Test fun `the format counts from then on, and the copies there stay as they are`() = runBlocking<Unit> {
        val old = song("Old")
        ask(old)
        phone.run()
        phone.setFormat(PhoneCopyFormat.MP3)
        phone.run()
        assertThat(folder.names()).containsExactly("Artist - Old.opus")

        val new = song("New")
        ask(new)
        phone.run()
        assertThat(folder.names()).containsExactly("Artist - Old.opus", "Artist - New.mp3")
        assertThat(dao.get(old)!!.format).isEqualTo("original")
        assertThat(dao.get(new)!!.format).isEqualTo("mp3")
        assertThat(dao.get(new)!!.sizeBytes).isEqualTo(20)

        // Settled: the copy's own size isn't the download's, and that is no reason to make it again.
        val copies = folder.files.keys.toList()
        phone.run()
        assertThat(folder.files.keys.toList()).isEqualTo(copies)
    }

    @Test fun `a copy made again in the other format takes the old one's place, with its lyrics and in its list`() = runBlocking<Unit> {
        val id = song("Song")
        words(id, "[00:01.00]One", at = 1)
        val list = playlist("List", id)
        phone.savePlaylist(list)
        phone.run()
        phone.setFormat(PhoneCopyFormat.MP3)
        sql("UPDATE tracks SET metadata_embedded_at = 9 WHERE id = $id")
        phone.run()
        assertThat(folder.names()).containsExactly("Artist - Song.mp3")
        assertThat(folder.texts.values.map { it.name }).containsExactly("List.m3u8", "Artist - Song.lrc")
        assertThat(listed("List.m3u8")).containsExactly("../Artist/Album/Artist - Song.mp3")
    }

    @Test fun `a song taken off the phone while its MP3 is made doesn't wait for it, and doesn't come back`() = runBlocking<Unit> {
        phone.setFormat(PhoneCopyFormat.MP3)
        val id = song("Song")
        ask(id)
        whileMaking = { withTimeout(5_000) { phone.remove(listOf(it)) } }
        phone.run()
        assertThat(folder.files).isEmpty()
        assertThat(closed).isEqualTo(1)
        assertThat(phone.failed.first()).isEqualTo(0)
    }

    @Test fun `a conversion that fails saves nothing and is told, and the others go on`() = runBlocking<Unit> {
        phone.setFormat(PhoneCopyFormat.MP3)
        val broken = song("Broken")
        val fine = song("Fine")
        whileMaking = { if (it == broken) throw IOException("ffmpeg exited with code 1") }
        ask(broken, fine)
        repeat(3) { phone.run() }
        assertThat(folder.names()).containsExactly("Artist - Fine.mp3")
        assertThat(phone.failed.first()).isEqualTo(1)
    }

    @Test fun `no room to convert is a full phone, not a broken song`() = runBlocking<Unit> {
        phone.setFormat(PhoneCopyFormat.MP3)
        val id = song("Song")
        whileMaking = { throw IOException("ffmpeg exited with code 228:\nNo space left on device") }
        ask(id)
        phone.run()
        assertThat(phone.state.value.missingBytes).isNotNull()
        assertThat(dao.get(id)!!.attempts).isEqualTo(0)
    }
}
