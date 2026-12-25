package com.stash.core.data.db

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.platform.app.InstrumentationRegistry
import com.stash.core.data.db.dao.DayCount
import com.stash.core.data.listening.DayRange
import com.stash.core.data.listening.ListeningDay
import com.stash.core.data.listening.ListeningHistoryRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneOffset

/**
 * An app update never changes what was heard: a history written by an older version is opened with every migration up to
 * today's, as the app does it, and the figures of Your listening are the ones its events add up to
 * (docs/HISTORIAL_LOCAL.md).
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class HistorySurvivesMigrationsTest {

    private val dbName = "history-survives-migrations-test"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        StashDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    private fun song(db: SupportSQLiteDatabase, id: Long, artist: String, durationMs: Long) = db.execSQL(
        "INSERT INTO tracks (id, title, artist, album, duration_ms, file_format, quality_kbps, file_size_bytes, source, " +
            "date_added, play_count, is_downloaded, canonical_title, canonical_artist, match_confidence, match_dismissed, match_flagged) " +
            "VALUES ($id, 'Song $id', '$artist', 'Album', $durationMs, 'flac', 0, 10, 'LOCAL', 0, 0, 0, 'song $id', '$artist', 1.0, 0, 0)",
    )

    private fun <T> updated(read: suspend (StashDatabase, ListeningHistoryRepository) -> T): T {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.databaseBuilder(context, StashDatabase::class.java, dbName)
            .addMigrations(*StashDatabase.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
        var out: T? = null
        try {
            runTest { out = read(db, ListeningHistoryRepository(db.listeningHistoryDao(), { 0L }, { ZoneOffset.UTC })) }
        } finally {
            db.close()
        }
        @Suppress("UNCHECKED_CAST")
        return out as T
    }

    @Test fun `a history with local days and real times keeps every figure`() {
        val day = 20_700L
        helper.createDatabase(dbName, 59).use { db ->
            song(db, 1, "Nujabes", 200_000)
            song(db, 2, "LiSA", 100_000)
            fun listen(track: Long, onDay: Long, minute: Int, listenedMs: String) = db.execSQL(
                "INSERT INTO listening_events (track_id, started_at, scrobbled, yt_scrobbled, local_day, local_minute, listened_ms) " +
                    "VALUES ($track, ${onDay * ListeningDay.MS_PER_DAY + minute * 60_000L}, 1, 0, $onDay, $minute, $listenedMs)",
            )
            listen(1, day, 600, "150000")
            listen(1, day, 660, "NULL")
            listen(2, day + 1, 1_439, "90000")
            db.execSQL("INSERT INTO track_skip_events (track_id, skipped_at, position_ms) VALUES (2, ${day * ListeningDay.MS_PER_DAY}, 3000)")
        }

        updated { db, history ->
            val all = DayRange(0, 100_000)
            val totals = history.observeTotals(all).first()
            assertEquals(3, totals.plays)
            assertEquals(2, totals.songs)
            assertEquals(2, totals.days)
            assertEquals(150_000L + 200_000L + 90_000L, totals.listenedMs)
            assertEquals(1, totals.estimatedPlays)
            assertEquals(listOf(DayCount(day, 2, 350_000), DayCount(day + 1, 1, 90_000)), history.observeDayCounts(all).first())
            assertEquals(listOf(1L to 2, 2L to 1), history.observeTopTracks(all, 10).first().map { it.track.id to it.plays })
            assertEquals(listOf(10 to 1, 11 to 1, 23 to 1), history.observeHourHistogram(all).first().map { it.hour to it.plays })
            assertEquals(1, db.trackSkipEventDao().countSkipsSince(2, 0))
        }
    }

    @Test fun `a history from before local days counts on the UTC day, by the song's length`() {
        val day = 20_600L
        helper.createDatabase(dbName, 58).use { db ->
            song(db, 1, "Nujabes", 200_000)
            repeat(2) { i ->
                db.execSQL(
                    "INSERT INTO listening_events (track_id, started_at, scrobbled, yt_scrobbled) " +
                        "VALUES (1, ${(day + i) * ListeningDay.MS_PER_DAY + 3_600_000L}, 0, 0)",
                )
            }
        }

        updated { _, history ->
            val all = DayRange(0, 100_000)
            assertEquals(listOf(DayCount(day, 1, 200_000), DayCount(day + 1, 1, 200_000)), history.observeDayCounts(all).first())
            assertEquals(2, history.observeTotals(all).first().estimatedPlays)
            assertEquals(day, history.firstListenDay())
        }
    }
}
