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
 * v88 -> v89, what the listener asks of the mixes (phase 4.3, 2026-12-25): a new table, and one new column in the songs of a
 * making. Every run validates the result against the exported 89.json.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class MigrationV88V89Test {

    private val dbName = "migration-v88v89-test"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        StashDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    private fun rows(db: SupportSQLiteDatabase, sql: String): List<List<String?>> =
        db.query(sql).use { c -> buildList { while (c.moveToNext()) add((0 until c.columnCount).map { c.getString(it) }) } }

    @Test fun `88 to 89 keeps the makings there were, none of whose songs is a suggestion`() {
        helper.createDatabase(dbName, 88).use {
            seedLibrary(it)
            it.execSQL("INSERT INTO mix_runs (id, mix, made_at, dice, params, shown) VALUES (7, 'weekly', 5, 1, '{}', 1)")
            it.execSQL(
                "INSERT INTO mix_run_songs (run_id, position, chosen, track_id, artist, title, video_id, score, reason, brought) " +
                    "VALUES (7, 0, 1, 1, 'A', 'B', NULL, 0.5, '{}', 0)",
            )
        }
        val db = helper.runMigrationsAndValidate(dbName, 89, true, StashDatabase.MIGRATION_88_89)
        assertLibraryUnchanged(db)
        assertEquals(listOf(listOf("A", "1", "0")), rows(db, "SELECT artist, chosen, suggested FROM mix_run_songs"))
        assertEquals(emptyList<List<String?>>(), rows(db, "SELECT * FROM mix_tastes"))
        db.execSQL("INSERT INTO mix_tastes (kind, about, name, artist, never, said_at) VALUES ('genre', 'dub', 'dub', NULL, 0, 1)")
        assertEquals(1, rows(db, "SELECT * FROM mix_tastes").size)
    }

    @Test fun `87 reaches 89 through the chain`() {
        helper.createDatabase(dbName, 87).use { seedLibrary(it) }
        val db = helper.runMigrationsAndValidate(dbName, 89, true, StashDatabase.MIGRATION_87_88, StashDatabase.MIGRATION_88_89)
        assertLibraryUnchanged(db)
    }
}
