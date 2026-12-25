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
 * v85 -> v86, which MusicBrainz recording each song is (phase 3.2, 2026-12-25): `song_identities`, empty. Nothing in the
 * library changes. Every run validates the result against the exported 86.json.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class MigrationV85V86Test {

    private val dbName = "migration-v85v86-test"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        StashDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    private fun count(db: androidx.sqlite.db.SupportSQLiteDatabase) =
        db.query("SELECT COUNT(*) FROM song_identities").use { it.moveToFirst(); it.getInt(0) }

    @Test fun `85 to 86 adds the empty table and leaves the library alone`() {
        helper.createDatabase(dbName, 85).use { seedLibrary(it) }

        val db = helper.runMigrationsAndValidate(dbName, 86, true, StashDatabase.MIGRATION_85_86)

        assertLibraryUnchanged(db)
        assertEquals(0, count(db))
    }

    @Test fun `a song that goes takes its row with it`() {
        helper.createDatabase(dbName, 85).use { seedLibrary(it) }
        val db = helper.runMigrationsAndValidate(dbName, 86, true, StashDatabase.MIGRATION_85_86)
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL(
            "INSERT INTO song_identities (track_id, state, how, confidence, source, artist_key, asked_as, checked_at) " +
                "VALUES (1, 'NONE', 'WORDS', 0, 'musicbrainz', 'a', '', 5)",
        )
        assertEquals(1, count(db))

        db.execSQL("DELETE FROM tracks WHERE id = 1")

        assertEquals(0, count(db))
    }

    @Test fun `84 reaches 86 through the chain`() {
        helper.createDatabase(dbName, 84).use { seedLibrary(it) }
        val db = helper.runMigrationsAndValidate(dbName, 86, true, StashDatabase.MIGRATION_84_85, StashDatabase.MIGRATION_85_86)
        assertLibraryUnchanged(db)
    }
}
