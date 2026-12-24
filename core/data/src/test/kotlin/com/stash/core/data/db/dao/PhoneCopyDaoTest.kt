package com.stash.core.data.db.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.db.entity.PlaylistEntity
import com.stash.core.data.db.entity.PlaylistTrackCrossRef
import com.stash.core.data.db.entity.TrackEntity
import com.stash.core.model.MusicSource
import com.stash.core.model.PlaylistType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/** Which songs wait for a copy in the phone's Music folder ([PhoneCopyDao.PENDING]), and what each answer does to that. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class PhoneCopyDaoTest {

    private lateinit var db: StashDatabase
    private lateinit var dao: PhoneCopyDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StashDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.phoneCopyDao()
    }

    @After fun tearDown() { db.close() }

    private suspend fun song(
        title: String,
        downloaded: Boolean = true,
        likedAt: Long? = 1L,
        bytes: Long = 100,
        source: MusicSource = MusicSource.YOUTUBE,
        taggedAt: Long? = null,
    ): Long = db.trackDao().insert(
        TrackEntity(
            title = title, artist = "Artist", source = source, isDownloaded = downloaded,
            filePath = if (downloaded) "/music/$title.opus" else null, fileSizeBytes = bytes, stashLikedAt = likedAt,
            metadataEmbeddedAt = taggedAt,
        ),
    )

    private suspend fun playlist(name: String, type: PlaylistType = PlaylistType.CUSTOM, active: Boolean = true): Long =
        db.playlistDao().insert(PlaylistEntity(name = name, source = MusicSource.BOTH, sourceId = name, type = type, isActive = active))

    private suspend fun member(playlistId: Long, trackId: Long, removed: Boolean = false) = db.playlistDao().insertCrossRef(
        PlaylistTrackCrossRef(playlistId = playlistId, trackId = trackId, position = 0, removedAt = if (removed) Instant.EPOCH else null),
    )

    private suspend fun waiting(auto: Boolean = false) = dao.pending(auto).map { it.title }

    private suspend fun save(id: Long, bytes: Long = 100, taggedAt: Long? = null) =
        dao.markSaved(id, "content://media/$id", "Music/Aincrad Music/Artist/", "$id.opus", bytes, "original", bytes, taggedAt, 5)

    private fun run(sql: String) = db.openHelper.writableDatabase.execSQL(sql)

    @Test fun `with the switch off only what was asked for waits, and only once it is downloaded`() = runTest {
        val asked = song("Asked")
        val later = song("Later", downloaded = false)
        song("Other")
        dao.ask(listOf(asked, later))
        assertThat(waiting()).containsExactly("Asked")

        run("UPDATE tracks SET is_downloaded = 1, file_path = '/music/Later.opus' WHERE id = $later")
        assertThat(waiting()).containsExactly("Asked", "Later").inOrder()
        assertThat(dao.observePendingCount(false).first()).isEqualTo(2)

        save(asked)
        save(later)
        assertThat(waiting()).isEmpty()
        assertThat(dao.observeSaved(asked).first()).isTrue()
        assertThat(dao.observeSavedCount().first()).isEqualTo(PhoneCopyCount(2, 200))
    }

    @Test fun `the switch takes the downloads that come after it, not the ones that were there`() = runTest {
        song("Before")
        dao.noteExistingDownloads()
        assertThat(waiting(auto = true)).isEmpty()

        song("After")
        assertThat(waiting(auto = true)).containsExactly("After")
        assertThat(waiting(auto = false)).isEmpty()
    }

    @Test fun `the switch leaves out what the mixes download by themselves, and this phone's own files`() = runTest {
        val mix = playlist("Daily Discover", PlaylistType.STASH_MIX)
        val gone = playlist("Deleted", active = false)
        val mine = playlist("Mine")
        val fromMix = song("From a mix", likedAt = null)
        member(mix, fromMix)
        member(gone, song("From a deleted playlist", likedAt = null))
        member(mine, song("Taken out", likedAt = null), removed = true)
        song("Brought in", source = MusicSource.LOCAL)
        song("In nothing", likedAt = null)
        val both = song("In a mix and mine", likedAt = null)
        member(mix, both)
        member(mine, both)
        song("Liked")

        assertThat(waiting(auto = true)).containsExactly("In a mix and mine", "Liked")
        assertThat(dao.observeUnsavedDownloads().first()).isEqualTo(UnsavedPhoneDownloads(songs = 2, bytes = 200, mp3Bytes = 0))
        // As MP3 at 320 kbps: 40 bytes a millisecond, but for one that is an MP3 already.
        run("UPDATE tracks SET duration_ms = 1000")
        assertThat(dao.observeUnsavedDownloads().first().mp3Bytes).isEqualTo(80_000)
        run("UPDATE tracks SET file_format = 'mp3'")
        assertThat(dao.observeUnsavedDownloads().first().mp3Bytes).isEqualTo(200)
        // Asked for by name, any of them is copied.
        dao.ask(listOf(fromMix))
        assertThat(waiting()).containsExactly("From a mix")
    }

    @Test fun `the downloads that are there already are saved when asked, the ones removed before included`() = runTest {
        val removed = song("Removed")
        val saved = song("Saved")
        song("Never")
        dao.noteExistingDownloads()
        save(saved)
        dao.markRemoved(listOf(removed))
        assertThat(dao.observeUnsavedDownloads().first().songs).isEqualTo(2)

        dao.askForExisting()
        assertThat(waiting()).containsExactly("Removed", "Never")
    }

    @Test fun `a copy the listener removed comes back only when asked for`() = runTest {
        val id = song("Song")
        val list = playlist("Kept")
        member(list, id)
        run("INSERT INTO phone_playlists (playlist_id, asked_at) VALUES ($list, 1)")
        assertThat(waiting()).containsExactly("Song")
        save(id)

        dao.markRemoved(listOf(id))
        assertThat(dao.observeSaved(id).first()).isFalse()
        assertThat(waiting(auto = true)).isEmpty()

        dao.ask(listOf(id))
        assertThat(waiting()).containsExactly("Song")
    }

    @Test fun `a saved playlist brings what is added to it, and nothing that left it`() = runTest {
        val list = playlist("Kept")
        run("INSERT INTO phone_playlists (playlist_id, asked_at) VALUES ($list, 1)")
        assertThat(waiting()).isEmpty()
        member(list, song("Added"))
        member(list, song("Left"), removed = true)
        assertThat(waiting()).containsExactly("Added")
    }

    @Test fun `a better file or newer tags renew the copy`() = runTest {
        val better = song("Better")
        val tagged = song("Tagged")
        val moved = song("Moved")
        listOf(better, tagged, moved).forEach { save(it) }
        assertThat(waiting()).isEmpty()

        run("UPDATE tracks SET file_size_bytes = 900 WHERE id = $better")
        run("UPDATE tracks SET metadata_embedded_at = 7 WHERE id = $tagged")
        // The library moved to another folder: the same file, no new copy.
        run("UPDATE tracks SET file_path = '/sdcard/Moved.opus' WHERE id = $moved")
        assertThat(waiting()).containsExactly("Better", "Tagged")
        assertThat(dao.pending(false).map { it.uri }).containsExactly("content://media/$better", "content://media/$tagged")

        save(better, bytes = 900)
        save(tagged, taggedAt = 7)
        assertThat(waiting()).isEmpty()
    }

    @Test fun `a song that fails every try waits for the listener`() = runTest {
        val id = song("Broken")
        dao.ask(listOf(id))
        repeat(PhoneCopyDao.MAX_ATTEMPTS - 1) { dao.markFailed(id, "IOException") }
        assertThat(waiting()).containsExactly("Broken")
        assertThat(dao.observeFailedCount().first()).isEqualTo(0)

        dao.markFailed(id, "IOException")
        assertThat(waiting()).isEmpty()
        assertThat(dao.observeFailedCount().first()).isEqualTo(1)

        dao.retryFailed()
        assertThat(waiting()).containsExactly("Broken")
        assertThat(dao.observeFailedCount().first()).isEqualTo(0)
    }

    @Test fun `stopping leaves what waited alone, a new download the switch picked up included`() = runTest {
        val asked = song("Asked")
        song("New")
        dao.ask(listOf(asked))
        assertThat(waiting(auto = true)).containsExactly("Asked", "New")

        dao.stopPending(auto = true)
        assertThat(waiting(auto = true)).isEmpty()
        // Stopped is not failed: there is nothing to try again.
        assertThat(dao.observeFailedCount().first()).isEqualTo(0)

        dao.ask(listOf(asked))
        song("Newer")
        assertThat(waiting(auto = true)).containsExactly("Asked", "Newer")
    }

    @Test fun `thousands of songs at once are no problem`() = runTest {
        val ids = (1..2_500).map { song("Song $it") }
        dao.ask(ids)
        assertThat(waiting()).hasSize(2_500)
        dao.markRemoved(ids)
        assertThat(waiting()).isEmpty()
    }

    // ── Playlists and lyrics ────────────────────────────────────────────

    private suspend fun put(playlistId: Long, trackId: Long, position: Int, addedAt: Long = 0) = db.playlistDao().insertCrossRef(
        PlaylistTrackCrossRef(playlistId = playlistId, trackId = trackId, position = position, addedAt = Instant.ofEpochMilli(addedAt)),
    )

    private suspend fun words(trackId: Long, fetchedAt: Long, synced: String? = "[00:01.00]One", plain: String? = null) = run(
        "INSERT OR REPLACE INTO lyrics (track_id, plain_text, synced_lrc, instrumental, source, fetched_at, sync_offset_ms) VALUES " +
            "($trackId, ${plain?.let { "'$it'" } ?: "NULL"}, ${synced?.let { "'$it'" } ?: "NULL"}, 0, 'test', $fetchedAt, 0)",
    )

    @Test fun `a saved playlist asks for every song in it, one taken off before too, and for those added later`() = runTest {
        val list = playlist("List")
        val here = song("Here", likedAt = null)
        val removed = song("Removed", likedAt = null)
        val coming = song("Coming", downloaded = false, likedAt = null)
        listOf(here, removed, coming).forEach { member(list, it) }
        dao.markRemoved(listOf(removed))

        dao.savePlaylist(list, now = 1)
        assertThat(waiting()).containsExactly("Here", "Removed")
        assertThat(dao.countPendingIn(list, auto = false)).isEqualTo(2)
        assertThat(dao.observePlaylistSaved(list).first()).isTrue()
        assertThat(dao.observeAllSaved(list).first()).isFalse()

        save(here)
        save(removed)
        run("UPDATE tracks SET is_downloaded = 1, file_path = '/music/Coming.opus' WHERE id = $coming")
        assertThat(waiting()).containsExactly("Coming")
        save(coming)
        assertThat(dao.observeAllSaved(list).first()).isTrue()

        member(list, song("Added", likedAt = null))
        assertThat(waiting()).containsExactly("Added")
        assertThat(dao.observeAllSaved(list).first()).isFalse()
        // Taken off by hand after the playlist was saved: it stays off.
        dao.markRemoved(listOf(here))
        assertThat(waiting()).containsExactly("Added")
    }

    @Test fun `stopping lets go of what is still downloading and of the playlists left half saved`() = runTest {
        val whole = playlist("Whole")
        val half = playlist("Half")
        val done = song("Done", likedAt = null)
        val coming = song("Coming", downloaded = false, likedAt = null)
        val waits = song("Waits", likedAt = null)
        val single = song("Single", downloaded = false, likedAt = null)
        member(whole, done)
        member(half, done)
        member(half, coming)
        member(half, waits)
        dao.savePlaylist(whole, 1)
        dao.savePlaylist(half, 1)
        dao.ask(listOf(single))
        save(done)

        dao.stopPending(auto = false)
        run("UPDATE tracks SET is_downloaded = 1, file_path = '/music/x.opus' WHERE id IN ($coming, $single)")
        assertThat(waiting()).isEmpty()
        assertThat(dao.playlists().map { it.name }).containsExactly("Whole")

        dao.savePlaylist(half, 2)
        assertThat(waiting()).containsExactly("Coming", "Waits")
    }

    @Test fun `a playlist's list has the songs that are on the phone, in the order its page shows them`() = runTest {
        val list = playlist("List")
        val daily = playlist("Daily", type = PlaylistType.DAILY_MIX)
        val ids = (1..5).map { song("S$it") }
        ids.forEachIndexed { i, id ->
            put(list, id, position = 10 - i, addedAt = i.toLong())
            put(daily, id, position = i, addedAt = (i % 3).toLong())
        }
        dao.savePlaylist(list, 1)
        dao.savePlaylist(daily, 1)
        assertThat(dao.playlistSongs()).isEmpty()
        ids.filter { it != ids[2] }.forEach { save(it) }

        suspend fun page(id: Long) = db.trackDao().getByPlaylist(id, includeStreamable = true).first().map { it.title } - "S3"
        suspend fun written(id: Long) = dao.playlistSongs().filter { it.playlistId == id }.map { it.title }
        assertThat(written(list)).containsExactly("S5", "S4", "S2", "S1").inOrder()
        assertThat(written(list)).isEqualTo(page(list))
        assertThat(written(daily)).isEqualTo(page(daily))

        // The listener's own order.
        run("INSERT INTO playlist_order (playlist_id) VALUES ($list)")
        ids.forEachIndexed { i, id -> run("INSERT INTO playlist_order_entries (playlist_id, track_id, rank) VALUES ($list, $id, ${i * 10})") }
        assertThat(written(list)).containsExactly("S1", "S2", "S4", "S5").inOrder()
        assertThat(written(list)).isEqualTo(page(list))
    }

    @Test fun `a playlist taken off the phone leaves the songs another saved one has`() = runTest {
        val one = playlist("One")
        val two = playlist("Two")
        val unsaved = playlist("Unsaved")
        val shared = song("Shared")
        val own = song("Own")
        val elsewhere = song("Elsewhere")
        listOf(shared, own, elsewhere).forEach { member(one, it) }
        member(two, shared)
        member(unsaved, elsewhere)
        dao.savePlaylist(one, 1)
        dao.savePlaylist(two, 1)
        assertThat(dao.songsOnlyIn(one)).containsExactly(own, elsewhere)
        dao.forgetPlaylists(listOf(two))
        assertThat(dao.songsOnlyIn(one)).containsExactly(shared, own, elsewhere)
    }

    @Test fun `lyrics wait once their song is on the phone, and again when newer ones come`() = runTest {
        val id = song("Song")
        words(id, fetchedAt = 5)
        assertThat(dao.pendingLyrics()).isEmpty()
        save(id)
        assertThat(dao.pendingLyrics().map { it.title }).containsExactly("Song")
        assertThat(dao.observeLyricsWaiting().first()).isTrue()

        dao.markLyrics(id, "content://media/9", fetchedAt = 5)
        assertThat(dao.observeLyricsWaiting().first()).isFalse()
        words(id, fetchedAt = 6)
        assertThat(dao.pendingLyrics()).hasSize(1)
        dao.markLyrics(id, null, fetchedAt = 6)
        assertThat(dao.pendingLyrics()).isEmpty()

        // A new copy may have another name: its lyrics are written again.
        save(id, bytes = 200)
        assertThat(dao.pendingLyrics()).hasSize(1)

        val silent = song("Instrumental")
        save(silent)
        words(silent, fetchedAt = 1, synced = null, plain = " ")
        assertThat(dao.pendingLyrics().map { it.title }).containsExactly("Song")
    }
}
