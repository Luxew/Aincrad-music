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
 * v86 -> v87, who genres and tags come from (phase 3.3, 2026-12-25). What Last.fm gave stays and is marked as its own; its
 * "no genre for this artist" answers go. Every run validates the result against the exported 87.json.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [33])
class MigrationV86V87Test {

    private val dbName = "migration-v86v87-test"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        StashDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    private fun rows(db: SupportSQLiteDatabase, sql: String): List<List<String?>> =
        db.query(sql).use { c -> buildList { while (c.moveToNext()) add((0 until c.columnCount).map { c.getString(it) }) } }

    @Test fun `86 to 87 keeps genres, tags and identities, and says whose they are`() {
        helper.createDatabase(dbName, 86).use { db ->
            seedLibrary(db)
            db.execSQL("INSERT INTO artist_genres (artist_name, genres, status, fetched_at) VALUES ('A', 'rock:1.0', 'TAGGED', 5)")
            db.execSQL("INSERT INTO artist_genres (artist_name, genres, status, fetched_at) VALUES ('B', '', 'UNTAGGABLE', 5)")
            db.execSQL("INSERT INTO artist_genres (artist_name, genres, status, fetched_at) VALUES ('C', '', 'FAILED', 5)")
            db.execSQL("INSERT INTO track_tags (track_id, tag, weight, source, fetched_at) VALUES (1, 'grunge', 1.0, 'TRACK', 5)")
            db.execSQL(
                "INSERT INTO song_identities (track_id, state, how, confidence, source, artist_key, asked_as, checked_at) " +
                    "VALUES (1, 'CERTAIN', 'LISTENER', 100, 'musicbrainz', 'a', '', 5)",
            )
        }

        val db = helper.runMigrationsAndValidate(dbName, 87, true, StashDatabase.MIGRATION_86_87)

        assertLibraryUnchanged(db)
        assertEquals(
            listOf(listOf("A", "rock:1.0", "lastfm", null)),
            rows(db, "SELECT artist_name, genres, source, source_id FROM artist_genres"),
        )
        assertEquals(listOf(listOf("grunge", "lastfm")), rows(db, "SELECT tag, provider FROM track_tags"))
        assertEquals(
            listOf(listOf("LISTENER", "0", "0")),
            rows(db, "SELECT how, tags_checked_at, cover_checked_at FROM song_identities"),
        )
    }

    @Test fun `85 reaches 87 through the chain`() {
        helper.createDatabase(dbName, 85).use { seedLibrary(it) }
        val db = helper.runMigrationsAndValidate(dbName, 87, true, StashDatabase.MIGRATION_85_86, StashDatabase.MIGRATION_86_87)
        assertLibraryUnchanged(db)
    }
}
