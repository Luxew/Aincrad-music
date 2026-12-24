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
 * v84 -> v85, "Save to phone" (2026-12-23): `phone_copies` and `phone_playlists`, both empty. Nothing in the library
 * changes. Every run validates the result against the exported 85.json.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class MigrationV84V85Test {

    private val dbName = "migration-v84v85-test"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        StashDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test fun `84 to 85 adds the two empty tables and leaves the library alone`() {
        helper.createDatabase(dbName, 84).use { seedLibrary(it) }

        val db = helper.runMigrationsAndValidate(dbName, 85, true, StashDatabase.MIGRATION_84_85)

        assertLibraryUnchanged(db)
        for (table in listOf("phone_copies", "phone_playlists")) {
            db.query("SELECT COUNT(*) FROM $table").use { c ->
                c.moveToFirst()
                assertEquals(table, 0, c.getInt(0))
            }
        }
    }

    @Test fun `a song or playlist that goes takes its row with it`() {
        helper.createDatabase(dbName, 84).use { seedLibrary(it) }
        val db = helper.runMigrationsAndValidate(dbName, 85, true, StashDatabase.MIGRATION_84_85)
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO phone_copies (track_id, wish, size_bytes, source_size, attempts) VALUES (1, 'ASKED', 0, 0, 0)")
        db.execSQL("INSERT INTO phone_playlists (playlist_id, asked_at) VALUES (9, 5)")

        db.execSQL("DELETE FROM tracks WHERE id = 1")
        db.execSQL("DELETE FROM playlists WHERE id = 9")

        db.query("SELECT (SELECT COUNT(*) FROM phone_copies) + (SELECT COUNT(*) FROM phone_playlists)").use { c ->
            c.moveToFirst()
            assertEquals(0, c.getInt(0))
        }
    }

    @Test fun `83 reaches 85 through the chain`() {
        helper.createDatabase(dbName, 83).use { seedLibrary(it) }
        val db = helper.runMigrationsAndValidate(dbName, 85, true, StashDatabase.MIGRATION_83_84, StashDatabase.MIGRATION_84_85)
        assertLibraryUnchanged(db)
    }
}
