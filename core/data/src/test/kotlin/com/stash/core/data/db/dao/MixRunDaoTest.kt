package com.stash.core.data.db.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.db.entity.ListeningEventEntity
import com.stash.core.data.db.entity.MixRunEntity
import com.stash.core.data.db.entity.MixRunSongEntity
import com.stash.core.data.db.entity.PlaylistEntity
import com.stash.core.data.db.entity.PlaylistTrackCrossRef
import com.stash.core.data.db.entity.TrackEntity
import com.stash.core.model.MusicSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class MixRunDaoTest {

    private lateinit var db: StashDatabase
    private lateinit var dao: MixRunDao

    @Before fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StashDatabase::class.java)
            .allowMainThreadQueries().build()
        dao = db.mixRunDao()
        (1L..9L).forEach { db.trackDao().insert(TrackEntity(id = it, title = "Song $it", artist = "Artist $it", isStreamable = true)) }
    }

    @After fun tearDown() = db.close()

    private fun run(mix: String, at: Long) = MixRunEntity(mix = mix, madeAt = at, dice = 1, params = "{}", shown = true)

    private fun song(position: Int, trackId: Long?, brought: Boolean = false, chosen: Boolean = true) = MixRunSongEntity(
        runId = 0, position = position, chosen = chosen, trackId = trackId, artist = "A", title = "T$position", videoId = null,
        score = 0.5, reason = "{}", brought = brought,
    )

    @Test fun `one making of each mix is shown, the newest unless another is asked for`() = runTest {
        val first = dao.keep(run("weekly", 1), listOf(song(0, 1)))
        val other = dao.keep(run("discover", 2), listOf(song(0, 2)))
        val second = dao.keep(run("weekly", 3), listOf(song(1, 4), song(0, 3)))
        assertThat(dao.runsOf("weekly").map { it.id to it.shown }).containsExactly(second to true, first to false).inOrder()
        assertThat(dao.songsOf(second).map { it.trackId }).containsExactly(3L, 4L).inOrder()
        dao.show("weekly", first)
        assertThat(dao.observeRuns().first().filter { it.shown }.map { it.id }).containsExactly(first, other)
    }

    @Test fun `a making forgotten takes the songs written for it that nothing else knows`() = runTest {
        // 1 is the listener's; 2 to 9 were written for the mix, and all but the last two are known by something else by now
        val run = dao.keep(run("weekly", 1), listOf(song(0, 1)) + (2L..9L).map { song(it.toInt(), it, brought = true) })
        db.listeningEventDao().insert(ListeningEventEntity(trackId = 2, startedAt = 5))
        val list = db.playlistDao().insert(PlaylistEntity(name = "Mine", source = MusicSource.LOCAL))
        db.playlistDao().insertAllCrossRefs(listOf(PlaylistTrackCrossRef(list, 3)))
        dao.keep(run("discover", 2), listOf(song(0, 4)))
        val sql = db.openHelper.writableDatabase
        sql.execSQL("UPDATE tracks SET stash_liked_at = 5 WHERE id = 5")
        sql.execSQL("UPDATE tracks SET is_downloaded = 1 WHERE id = 6")
        sql.execSQL("UPDATE tracks SET play_count = 1 WHERE id = 7")
        dao.forget(run)
        assertThat((1L..9L).filter { db.trackDao().getById(it) != null }).containsExactly(1L, 2L, 3L, 4L, 5L, 6L, 7L)
        assertThat(dao.runsOf("weekly")).isEmpty()
        assertThat(dao.songsOf(run)).isEmpty()
    }

    @Test fun `it remembers which songs were written for a mix`() = runTest {
        dao.keep(run("weekly", 1), listOf(song(0, 1), song(1, 2, brought = true), song(2, null, chosen = false)))
        assertThat(dao.broughtAmong(listOf(1, 2, 3))).containsExactly(2L)
    }
}
