package com.stash.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.stash.core.data.db.chunkedForBindWrite
import com.stash.core.data.db.entity.MixRunEntity
import com.stash.core.data.db.entity.MixRunSongEntity
import kotlinx.coroutines.flow.Flow

/** The makings of each mix, and the songs of each ([MixRunEntity]). */
@Dao
interface MixRunDao {

    /** Every making kept, the newest first. */
    @Query("SELECT * FROM mix_runs ORDER BY id DESC")
    fun observeRuns(): Flow<List<MixRunEntity>>

    /** One mix's, the newest first. */
    @Query("SELECT * FROM mix_runs WHERE mix = :mix ORDER BY id DESC")
    suspend fun runsOf(mix: String): List<MixRunEntity>

    /** The songs of a making: the ones it plays in order, then the ones it left out. */
    @Query("SELECT * FROM mix_run_songs WHERE run_id = :runId ORDER BY position")
    suspend fun songsOf(runId: Long): List<MixRunSongEntity>

    /** The songs of the making a mix shows, as [songsOf]. */
    @Query("SELECT s.* FROM mix_run_songs s JOIN mix_runs r ON r.id = s.run_id WHERE r.mix = :mix AND r.shown = 1 ORDER BY s.position")
    fun observeShown(mix: String): Flow<List<MixRunSongEntity>>

    /** Which of these rows were written for a making that is kept. */
    @Query("SELECT DISTINCT track_id FROM mix_run_songs WHERE brought = 1 AND track_id IN (:trackIds)")
    suspend fun broughtAmong(trackIds: List<Long>): List<Long>

    @Insert
    suspend fun insertRun(run: MixRunEntity): Long

    @Insert
    suspend fun insertSongs(songs: List<MixRunSongEntity>)

    @Query("UPDATE mix_runs SET shown = (id = :runId) WHERE mix = :mix")
    suspend fun show(mix: String, runId: Long)

    @Query("DELETE FROM mix_runs WHERE id = :runId")
    suspend fun deleteRun(runId: Long)

    /** Keeps a new making and shows it. [songs] are given its id. */
    @Transaction
    suspend fun keep(run: MixRunEntity, songs: List<MixRunSongEntity>): Long {
        val id = insertRun(run)
        insertSongs(songs.map { it.copy(runId = id) })
        show(run.mix, id)
        return id
    }

    /**
     * Forgets a making, and the songs whose rows were written for it when nothing else knows them: not in a playlist or
     * another making, never played or skipped, not on the phone and not on its way there.
     */
    @Transaction
    suspend fun forget(runId: Long) {
        val brought = songsOf(runId).filter { it.brought }.mapNotNull { it.trackId }
        deleteRun(runId)
        brought.chunkedForBindWrite { deleteUnused(it) }
    }

    @Query(
        """
        DELETE FROM tracks WHERE id IN (:trackIds) AND is_downloaded = 0 AND file_path IS NULL
          AND cloud_uri IS NULL AND stash_liked_at IS NULL AND spotify_saved_at IS NULL AND ytmusic_saved_at IS NULL
          AND lastfm_loved_at IS NULL AND play_count = 0 AND last_played IS NULL
          AND NOT EXISTS (SELECT 1 FROM playlist_tracks x WHERE x.track_id = tracks.id)
          AND NOT EXISTS (SELECT 1 FROM mix_run_songs x WHERE x.track_id = tracks.id)
          AND NOT EXISTS (SELECT 1 FROM listening_events x WHERE x.track_id = tracks.id)
          AND NOT EXISTS (SELECT 1 FROM track_skip_events x WHERE x.track_id = tracks.id)
          AND NOT EXISTS (SELECT 1 FROM download_queue x WHERE x.track_id = tracks.id)
          AND NOT EXISTS (SELECT 1 FROM discovery_queue x WHERE x.track_id = tracks.id)
        """,
    )
    suspend fun deleteUnused(trackIds: List<Long>): Int
}
