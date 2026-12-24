package com.stash.core.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import com.stash.core.data.db.entity.PhoneCopyEntity
import kotlinx.coroutines.flow.Flow

/** A song waiting for its copy, with what naming and copying it needs. */
data class PendingPhoneCopy(
    @ColumnInfo(name = "track_id") val trackId: Long,
    val title: String,
    val artist: String,
    @ColumnInfo(name = "album_artist") val albumArtist: String,
    val album: String,
    @ColumnInfo(name = "file_path") val filePath: String,
    @ColumnInfo(name = "file_format") val fileFormat: String,
    @ColumnInfo(name = "file_size_bytes") val fileSizeBytes: Long,
    @ColumnInfo(name = "metadata_embedded_at") val metadataEmbeddedAt: Long?,
    /** The copy it has already, which the new one takes the place of. */
    val uri: String?,
)

/** How many songs, and the bytes of their files. */
data class PhoneCopyCount(val songs: Int, val bytes: Long)

/** A copy that is on the phone, as its row has it. */
data class SavedPhoneCopy(
    @ColumnInfo(name = "track_id") val trackId: Long,
    val uri: String,
    @ColumnInfo(name = "relative_path") val relativePath: String?,
    @ColumnInfo(name = "display_name") val displayName: String?,
    @ColumnInfo(name = "lyrics_uri") val lyricsUri: String?,
)

/**
 * The copies of songs in the phone's Music folder (`phone_copies`, `phone_playlists`). What is still to copy is
 * [PENDING], computed from the library each time: nothing has to file a song here when its download lands.
 */
@Dao
interface PhoneCopyDao {

    // ── What is still to copy ───────────────────────────────────────────

    /** Songs waiting for a copy, oldest first. [auto] is the "new downloads too" switch. */
    @Query(
        """
        SELECT t.id AS track_id, t.title, t.artist, t.album_artist, t.album, t.file_path, t.file_format,
            t.file_size_bytes, t.metadata_embedded_at, c.uri AS uri
        """ + PENDING + " ORDER BY t.id",
    )
    suspend fun pending(auto: Boolean): List<PendingPhoneCopy>

    @Query("SELECT COUNT(*) " + PENDING)
    fun observePendingCount(auto: Boolean): Flow<Int>

    // ── What the listener wants ─────────────────────────────────────────

    /** "Save to phone": [trackIds] are wanted, and tried again if they failed before. A copy they have stays. */
    @Transaction
    suspend fun ask(trackIds: List<Long>) {
        for (ids in trackIds.chunked(CloudDao.BIND_CHUNK)) {
            insertWish(ids, "ASKED")
            updateToAsked(ids)
        }
    }

    @Query("INSERT OR IGNORE INTO phone_copies (track_id, wish, size_bytes, source_size, attempts) SELECT id, :wish, 0, 0, 0 FROM tracks WHERE id IN (:trackIds)")
    suspend fun insertWish(trackIds: List<Long>, wish: String)

    @Query("UPDATE phone_copies SET wish = 'ASKED', attempts = 0, error = NULL WHERE track_id IN (:trackIds)")
    suspend fun updateToAsked(trackIds: List<Long>)

    /** Every download of the listener's without a copy is wanted: "Save the downloads you already have". */
    @Transaction
    suspend fun askForExisting() {
        askInsertExisting()
        askUpdateExisting()
    }

    @Query("INSERT OR IGNORE INTO phone_copies (track_id, wish, size_bytes, source_size, attempts) SELECT t.id, 'ASKED', 0, 0, 0 FROM tracks t WHERE $OWN_DOWNLOAD")
    suspend fun askInsertExisting()

    @Query(
        """
        UPDATE phone_copies SET wish = 'ASKED', attempts = 0, error = NULL
        WHERE uri IS NULL AND track_id IN (SELECT t.id FROM tracks t WHERE $OWN_DOWNLOAD)
        """,
    )
    suspend fun askUpdateExisting()

    /**
     * The switch was just turned on: every download here now without a row is noted as not asked for, so only the ones
     * that come later are copied.
     */
    @Query(
        """
        INSERT OR IGNORE INTO phone_copies (track_id, wish, size_bytes, source_size, attempts)
        SELECT id, 'NOT_ASKED', 0, 0, 0 FROM tracks WHERE is_downloaded = 1
        """,
    )
    suspend fun noteExistingDownloads()

    /**
     * Stopped by the listener: what waits is not tried again until it is asked for. The rows it lacks are made first, so
     * a new download the switch had picked up stops too.
     */
    @Transaction
    suspend fun stopPending(auto: Boolean) {
        for (ids in pending(auto).map { it.trackId }.chunked(CloudDao.BIND_CHUNK)) {
            insertWish(ids, "NOT_ASKED")
            giveUp(ids)
        }
    }

    @Query("UPDATE phone_copies SET attempts = $MAX_ATTEMPTS, error = NULL WHERE track_id IN (:trackIds)")
    suspend fun giveUp(trackIds: List<Long>)

    // ── What happened ───────────────────────────────────────────────────

    /** The copy is there. A song the switch or a playlist brought counts as asked for from now on: its copy is kept up to date. */
    @Transaction
    suspend fun markSaved(
        trackId: Long,
        uri: String,
        relativePath: String,
        displayName: String,
        sizeBytes: Long,
        format: String,
        sourceSize: Long,
        sourceTaggedAt: Long?,
        now: Long,
    ) {
        insertWish(listOf(trackId), "ASKED")
        updateSaved(trackId, uri, relativePath, displayName, sizeBytes, format, sourceSize, sourceTaggedAt, now)
    }

    @Query(
        """
        UPDATE phone_copies SET wish = 'ASKED', uri = :uri, relative_path = :relativePath, display_name = :displayName,
            size_bytes = :sizeBytes, format = :format, source_size = :sourceSize, source_tagged_at = :sourceTaggedAt,
            saved_at = :now, attempts = 0, error = NULL
        WHERE track_id = :trackId
        """,
    )
    suspend fun updateSaved(
        trackId: Long,
        uri: String,
        relativePath: String,
        displayName: String,
        sizeBytes: Long,
        format: String,
        sourceSize: Long,
        sourceTaggedAt: Long?,
        now: Long,
    )

    /** A try failed; after [MAX_ATTEMPTS] the song waits until it is asked for again. */
    @Transaction
    suspend fun markFailed(trackId: Long, error: String) {
        insertWish(listOf(trackId), "ASKED")
        countFailure(trackId, error)
    }

    @Query("UPDATE phone_copies SET attempts = attempts + 1, error = :error WHERE track_id = :trackId")
    suspend fun countFailure(trackId: Long, error: String)

    /** The copies are gone, by the listener's hand: they don't come back on their own. */
    @Transaction
    suspend fun markRemoved(trackIds: List<Long>) {
        for (ids in trackIds.chunked(CloudDao.BIND_CHUNK)) {
            insertWish(ids, "REMOVED")
            updateRemoved(ids)
        }
    }

    @Query(
        """
        UPDATE phone_copies SET wish = 'REMOVED', uri = NULL, relative_path = NULL, display_name = NULL, size_bytes = 0,
            format = NULL, source_size = 0, source_tagged_at = NULL, saved_at = NULL, attempts = 0, error = NULL,
            lyrics_uri = NULL, lyrics_fetched_at = NULL
        WHERE track_id IN (:trackIds)
        """,
    )
    suspend fun updateRemoved(trackIds: List<Long>)

    // ── What is there ───────────────────────────────────────────────────

    @Query("SELECT * FROM phone_copies WHERE track_id = :trackId")
    suspend fun get(trackId: Long): PhoneCopyEntity?

    /** Every copy the app made that its rows still name. */
    @Query("SELECT track_id, uri, relative_path, display_name, lyrics_uri FROM phone_copies WHERE uri IS NOT NULL")
    suspend fun saved(): List<SavedPhoneCopy>

    @Query("SELECT track_id, uri, relative_path, display_name, lyrics_uri FROM phone_copies WHERE uri IS NOT NULL AND track_id IN (:trackIds)")
    suspend fun savedOf(trackIds: List<Long>): List<SavedPhoneCopy>

    /** The file at [uri] is the copy of a song other than [trackId]. */
    @Query("SELECT EXISTS (SELECT 1 FROM phone_copies WHERE uri = :uri AND track_id != :trackId)")
    suspend fun isOtherSongs(uri: String, trackId: Long): Boolean

    /** The song has its copy on the phone. */
    @Query("SELECT EXISTS (SELECT 1 FROM phone_copies WHERE track_id = :trackId AND uri IS NOT NULL)")
    fun observeSaved(trackId: Long): Flow<Boolean>

    @Query("SELECT COUNT(*) AS songs, COALESCE(SUM(size_bytes), 0) AS bytes FROM phone_copies WHERE uri IS NOT NULL")
    fun observeSavedCount(): Flow<PhoneCopyCount>

    /** The listener's downloads with no copy, and how much they take. */
    @Query(
        """
        SELECT COUNT(*) AS songs, COALESCE(SUM(t.file_size_bytes), 0) AS bytes FROM tracks t
        WHERE $OWN_DOWNLOAD AND NOT EXISTS (SELECT 1 FROM phone_copies c WHERE c.track_id = t.id AND c.uri IS NOT NULL)
        """,
    )
    fun observeUnsavedDownloads(): Flow<PhoneCopyCount>

    /** Songs that failed every try. */
    @Query(
        """
        SELECT COUNT(*) FROM phone_copies c JOIN tracks t ON t.id = c.track_id
        WHERE c.attempts >= $MAX_ATTEMPTS AND c.error IS NOT NULL AND t.is_downloaded = 1
        """,
    )
    fun observeFailedCount(): Flow<Int>

    /** "Try again": the failed songs wait again. */
    @Query("UPDATE phone_copies SET attempts = 0, error = NULL WHERE attempts >= $MAX_ATTEMPTS AND error IS NOT NULL")
    suspend fun retryFailed()

    companion object {
        /** Tries before a song waits for the listener. */
        const val MAX_ATTEMPTS = 3

        /**
         * A download of the listener's own (over `tracks` as `t`): liked, or in a playlist that isn't a mix. The songs
         * Stash's mixes download by themselves come and go, and would fill the folder; a file brought in from this phone
         * is already in it.
         */
        const val OWN_DOWNLOAD = """
            t.is_downloaded = 1 AND t.file_path IS NOT NULL AND t.source != 'LOCAL'
            AND (
                t.stash_liked_at IS NOT NULL
                OR EXISTS (
                    SELECT 1 FROM playlist_tracks op JOIN playlists o ON o.id = op.playlist_id
                    WHERE op.track_id = t.id AND op.removed_at IS NULL AND o.is_active = 1
                        AND o.type NOT IN ('STASH_MIX', 'DAILY_MIX')
                )
            )
        """

        /**
         * A downloaded song whose copy is wanted (asked for, in a saved playlist and not taken off the phone, or a new
         * download of the listener's while the switch is on) and is missing or older than the download: another file (a
         * better quality) or tags written since.
         */
        const val PENDING = """
            FROM tracks t LEFT JOIN phone_copies c ON c.track_id = t.id
            WHERE t.is_downloaded = 1 AND t.file_path IS NOT NULL
                AND COALESCE(c.attempts, 0) < $MAX_ATTEMPTS
                AND (
                    c.uri IS NULL
                    OR (c.source_size > 0 AND t.file_size_bytes > 0 AND c.source_size != t.file_size_bytes)
                    OR COALESCE(t.metadata_embedded_at, 0) > COALESCE(c.source_tagged_at, 0)
                )
                AND (
                    c.wish = 'ASKED'
                    OR (
                        COALESCE(c.wish, '') != 'REMOVED'
                        AND EXISTS (
                            SELECT 1 FROM playlist_tracks pt JOIN phone_playlists pp ON pp.playlist_id = pt.playlist_id
                            WHERE pt.track_id = t.id AND pt.removed_at IS NULL
                        )
                    )
                    OR (:auto = 1 AND c.track_id IS NULL AND ($OWN_DOWNLOAD))
                )
        """
    }
}
