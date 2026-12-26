package com.stash.core.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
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
 * v87 -> v88, the mixes kept on the phone (phase 4.2, 2026-12-25). Two new tables, nothing else changes. Every run validates
 * the result against the exported 88.json.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class MigrationV87V88Test {

    private val dbName = "migration-v87v88-test"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        StashDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    private fun rows(db: SupportSQLiteDatabase, sql: String): List<List<String?>> =
        db.query(sql).use { c -> buildList { while (c.moveToNext()) add((0 until c.columnCount).map { c.getString(it) }) } }

    @Test fun `87 to 88 adds the makings of the mixes and leaves the library as it was`() {
        helper.createDatabase(dbName, 87).use { seedLibrary(it) }
        val db = helper.runMigrationsAndValidate(dbName, 88, true, StashDatabase.MIGRATION_87_88)
        assertLibraryUnchanged(db)
        assertEquals(emptyList<List<String?>>(), rows(db, "SELECT * FROM mix_runs"))

        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO mix_runs (id, mix, made_at, dice, params, shown) VALUES (7, 'weekly', 5, 1, '{}', 1)")
        db.execSQL(
            "INSERT INTO mix_run_songs (run_id, position, chosen, track_id, artist, title, video_id, score, reason, brought) " +
                "VALUES (7, 0, 1, 1, 'A', 'B', NULL, 0.5, '{}', 0)",
        )
        // A song deleted from the library leaves its place in the making; a making deleted takes its songs with it.
        db.execSQL("DELETE FROM tracks WHERE id = 1")
        assertEquals(listOf(listOf(null, "A")), rows(db, "SELECT track_id, artist FROM mix_run_songs"))
        db.execSQL("DELETE FROM mix_runs")
        assertEquals(emptyList<List<String?>>(), rows(db, "SELECT * FROM mix_run_songs"))
    }

    @Test fun `86 reaches 88 through the chain`() {
        helper.createDatabase(dbName, 86).use { seedLibrary(it) }
        val db = helper.runMigrationsAndValidate(dbName, 88, true, StashDatabase.MIGRATION_86_87, StashDatabase.MIGRATION_87_88)
        assertLibraryUnchanged(db)
    }
}
