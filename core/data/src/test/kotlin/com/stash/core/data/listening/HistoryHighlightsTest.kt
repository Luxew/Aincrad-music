package com.stash.core.data.listening

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stash.core.data.db.StashDatabase
import com.stash.core.data.db.entity.ListeningEventEntity
import com.stash.core.data.db.entity.PlaylistEntity
import com.stash.core.data.db.entity.PlaylistTrackCrossRef
import com.stash.core.data.db.entity.TrackEntity
import com.stash.core.data.db.entity.TrackSkipEventEntity
import com.stash.core.model.MusicSource
import com.stash.core.model.PlaylistType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId

/** Your listening's highlights read from the stored events: favourites, what is skipped and what came back. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class HistoryHighlightsTest {

    private val zone: ZoneId = ZoneId.of("America/Lima")
    private lateinit var db: StashDatabase
    private lateinit var history: ListeningHistoryRepository
    private var nextSecond = 0L

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StashDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        history = ListeningHistoryRepository(db.listeningHistoryDao(), { 0L }, { zone })
    }

    @After fun tearDown() = db.close()

    private suspend fun song(id: Long, title: String = "Song $id") {
        db.trackDao().insert(
            TrackEntity(id = id, title = title, artist = "Artist", durationMs = 200_000, canonicalTitle = title.lowercase(), canonicalArtist = "artist"),
        )
    }

    private suspend fun listen(id: Long, day: Long, times: Int = 1, stamped: Boolean = true) = repeat(times) {
        // Noon in Lima is still the same day in UTC, so a listen with no day stored counts on the same one.
        val at = ListeningDay.startOf(day, zone) + 12 * 3_600_000L + (nextSecond++) * 1_000L
        db.listeningEventDao().insert(
            ListeningEventEntity(
                trackId = id, startedAt = at, completedAt = at + 60_000,
                localDay = day.takeIf { stamped }, localMinute = (12 * 60).takeIf { stamped },
            ),
        )
    }

    private suspend fun skip(id: Long, atMs: Long) {
        db.trackSkipEventDao().insert(TrackSkipEventEntity(trackId = id, skippedAt = atMs, positionMs = 4_000))
    }

    @Test fun `the favourite is the liked song played most, each like counted once`() = runTest {
        for (id in 1L..4L) song(id)
        val liked = db.playlistDao().insert(
            PlaylistEntity(name = "Liked", source = MusicSource.SPOTIFY, sourceId = "liked", type = PlaylistType.LIKED_SONGS),
        )
        val stashLiked = db.playlistDao().insert(
            PlaylistEntity(name = "Liked here", source = MusicSource.BOTH, sourceId = "stash_liked", type = PlaylistType.STASH_LIKED),
        )
        val mine = db.playlistDao().insert(
            PlaylistEntity(name = "Mine", source = MusicSource.BOTH, sourceId = "mine", type = PlaylistType.CUSTOM),
        )
        db.playlistDao().insertCrossRef(PlaylistTrackCrossRef(playlistId = liked, trackId = 2))
        db.playlistDao().insertCrossRef(PlaylistTrackCrossRef(playlistId = stashLiked, trackId = 2)) // liked twice
        db.playlistDao().insertCrossRef(PlaylistTrackCrossRef(playlistId = stashLiked, trackId = 3))
        db.playlistDao().insertCrossRef(PlaylistTrackCrossRef(playlistId = mine, trackId = 1)) // in a list, not liked
        listen(1, DAY, times = 9)
        listen(2, DAY, times = 3)
        listen(3, DAY + 1, times = 2)
        listen(3, DAY - 1, times = 7) // before the range

        val range = DayRange(DAY, DAY + 6)
        assertEquals(listOf(2L to 3, 3L to 2), history.topLiked(range).map { it.track.id to it.plays })
        assertEquals(5, history.likedPlays(range))
        assertEquals(0, history.likedPlays(DayRange(DAY + 2, DAY + 6)))
    }

    @Test fun `the most skipped songs are counted from the listener's midnight to midnight`() = runTest {
        for (id in 1L..3L) song(id)
        val start = ListeningDay.startOf(DAY, zone)
        val end = ListeningDay.startOf(DAY + 1, zone)
        repeat(3) { skip(1, start + it) }
        repeat(2) { skip(2, end - 1 - it) }
        repeat(5) { skip(3, start - 1 - it) } // the evening before
        repeat(5) { skip(3, end + it) } // the next day

        assertEquals(listOf(1L to 3, 2L to 2), history.mostSkipped(DayRange(DAY, DAY)).map { it.track.id to it.skips })
        assertEquals(listOf(3L), history.mostSkipped(DayRange(DAY - 1, DAY + 1), limit = 1).map { it.track.id })
    }

    @Test fun `clearing the days clears their skips from the list too`() = runTest {
        song(1)
        listen(1, DAY)
        repeat(4) { skip(1, ListeningDay.startOf(DAY, zone) + it) }
        history.deleteDay(DAY)
        assertEquals(emptyList<Any>(), history.mostSkipped(DayRange(DAY - 5, DAY + 5)))
    }

    @Test fun `a song heard again after months is rediscovered, one with no day stored included`() = runTest {
        song(1)
        song(2)
        listen(1, DAY - 200, stamped = false)
        listen(1, DAY + 1)
        listen(1, DAY + 2, times = 2)
        listen(2, DAY - 10)
        listen(2, DAY + 1, times = 8) // never went away

        val back = history.rediscovered(DayRange(DAY, DAY + 6))!!
        assertEquals(1L, back.track.id)
        assertEquals(DAY + 1, back.returnedDay)
        assertEquals(201, back.awayDays)
        assertEquals(3, back.plays)
        assertNull(history.rediscovered(DayRange(DAY - 20, DAY - 1)))
    }

    @Test fun `a song kept twice is not rediscovered when its other copy was playing meanwhile`() = runTest {
        song(1, "Same song")
        song(2, "Same song")
        song(3)
        listen(1, DAY - 200)
        listen(2, DAY - 50)
        listen(1, DAY, times = 9)
        assertNull(history.rediscovered(DayRange(DAY, DAY + 6)))

        // The next best comeback takes its place.
        listen(3, DAY - 100)
        listen(3, DAY, times = 3)
        assertEquals(3L, history.rediscovered(DayRange(DAY, DAY + 6))?.track?.id)
    }

    private companion object {
        /** 2026-10-18. */
        const val DAY = 20_744L
    }
}
