package com.stash.core.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.platform.app.InstrumentationRegistry
import com.stash.core.data.db.AllSongsMigrationFixtures.assertLibraryUnchanged
import com.stash.core.data.db.AllSongsMigrationFixtures.seedLibrary
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v83 -> v84, Smart Mix phase 1 (2026-12-19): `listening_events.scrobble_status`. A listen still owed to Last.fm stays
 * `pending`, one already handled becomes `sent`, a play from another device `ineligible`; nothing else about a listen
 * changes, and the queue (`scrobbled`) is untouched. Every run validates the result against the exported 84.json.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class MigrationV83V84Test {

    private val dbName = "migration-v83v84-test"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        StashDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test fun `83 to 84 gives every listen what became of it on Last-fm`() {
        helper.createDatabase(dbName, 83).use { db ->
            seedLibrary(db)
            val insert = "INSERT INTO listening_events (id, track_id, started_at, scrobbled, yt_scrobbled, completed_at, origin_device, " +
                "local_day, local_minute, listened_ms, played_from_kind) VALUES "
            db.execSQL(insert + "(1, 1, 1000, 0, 0, 31000, NULL, 20000, 600, 28000, 'album')")
            db.execSQL(insert + "(2, 1, 2000, 1, 1, 32000, NULL, 20000, 601, 29000, NULL)")
            db.execSQL(insert + "(3, 1, 3000, 1, 0, 33000, 'web', NULL, NULL, NULL, NULL)")
        }

        val db = helper.runMigrationsAndValidate(dbName, 84, true, StashDatabase.MIGRATION_83_84)

        db.query("SELECT id, scrobble_status, scrobbled, yt_scrobbled, listened_ms, played_from_kind FROM listening_events ORDER BY id").use { c ->
            val rows = buildList {
                while (c.moveToNext()) add(listOf(c.getLong(0), c.getString(1), c.getInt(2), c.getInt(3), c.getLongOrNull(4), c.getString(5)))
            }
            assertEquals(
                listOf(
                    listOf(1L, "pending", 0, 0, 28000L, "album"),
                    listOf(2L, "sent", 1, 1, 29000L, null),
                    listOf(3L, "ineligible", 1, 0, null, null),
                ),
                rows,
            )
        }
        assertLibraryUnchanged(db)
    }

    @Test fun `a listen written after the migration without a status is pending`() {
        helper.createDatabase(dbName, 83).use { seedLibrary(it) }
        val db = helper.runMigrationsAndValidate(dbName, 84, true, StashDatabase.MIGRATION_83_84)

        db.execSQL("INSERT INTO listening_events (track_id, started_at, scrobbled, completed_at) VALUES (1, 4000, 0, 34000)")

        db.query("SELECT scrobble_status FROM listening_events").use { c ->
            c.moveToFirst()
            assertEquals("pending", c.getString(0))
        }
    }

    @Test fun `82 reaches 84 through the chain`() {
        helper.createDatabase(dbName, 82).use { seedLibrary(it) }
        val db = helper.runMigrationsAndValidate(
            dbName, 84, true, StashDatabase.MIGRATION_82_83, StashDatabase.MIGRATION_83_84,
        )
        assertLibraryUnchanged(db)
    }

    private fun android.database.Cursor.getLongOrNull(i: Int): Long? = if (isNull(i)) null else getLong(i)
}
