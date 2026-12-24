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
        assertThat(dao.observeUnsavedDownloads().first()).isEqualTo(PhoneCopyCount(2, 200))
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
}
