package com.stash.core.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import com.stash.core.data.db.entity.LyricsEntity
import com.stash.core.data.db.entity.PhoneCopyEntity
import com.stash.core.model.PlaylistType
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

/** The listener's downloads that have no copy: how many, what they take, and what they would take as MP3 at 320 kbps. */
data class UnsavedPhoneDownloads(
    val songs: Int,
    val bytes: Long,
    @ColumnInfo(name = "mp3_bytes") val mp3Bytes: Long,
)

/** A copy that is on the phone, as its row has it. */
data class SavedPhoneCopy(
    @ColumnInfo(name = "track_id") val trackId: Long,
    val uri: String,
    @ColumnInfo(name = "relative_path") val relativePath: String?,
    @ColumnInfo(name = "display_name") val displayName: String?,
    @ColumnInfo(name = "lyrics_uri") val lyricsUri: String?,
)

/** A song on the phone whose lyrics file is missing or has older lyrics, with what goes at the top of the file. */
data class PendingPhoneLyrics(
    @ColumnInfo(name = "track_id") val trackId: Long,
    val title: String,
    val artist: String,
    @ColumnInfo(name = "album_artist") val albumArtist: String,
    val album: String,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
)

/** A playlist saved to the phone, with its file as last written. */
data class SavedPhonePlaylist(
    @ColumnInfo(name = "playlist_id") val playlistId: Long,
    val name: String,
    val uri: String?,
    @ColumnInfo(name = "display_name") val displayName: String?,
    @ColumnInfo(name = "content_hash") val contentHash: String?,
)

/** A song of a saved playlist that has its copy on the phone. */
data class PhonePlaylistSong(
    @ColumnInfo(name = "playlist_id") val playlistId: Long,
    val title: String,
    val artist: String,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "relative_path") val relativePath: String,
    @ColumnInfo(name = "display_name") val displayName: String,
)

/** What saving a playlist needs to know of it. */
data class PhonePlaylistKind(
    val id: Long,
    val type: PlaylistType,
    @ColumnInfo(name = "source_id") val sourceId: String,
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
     * a new download the switch had picked up stops too. So do the songs still downloading, which would be copied as they
     * land, and a playlist left half saved: its menu offers to save it again.
     */
    @Transaction
    suspend fun stopPending(auto: Boolean) {
        for (ids in pending(auto).map { it.trackId }.chunked(CloudDao.BIND_CHUNK)) {
            insertWish(ids, "NOT_ASKED")
            giveUp(ids)
        }
        unaskUncopied()
        forgetUnfinishedPlaylists()
    }

    /** One that failed every try stays as it is: Settings offers to try it again. */
    @Query("UPDATE phone_copies SET wish = 'NOT_ASKED' WHERE wish = 'ASKED' AND uri IS NULL AND error IS NULL")
    suspend fun unaskUncopied()

    @Query(
        """
        DELETE FROM phone_playlists WHERE EXISTS (
            SELECT 1 FROM playlist_tracks pt JOIN phone_copies c ON c.track_id = pt.track_id
            WHERE pt.playlist_id = phone_playlists.playlist_id AND pt.removed_at IS NULL
                AND c.uri IS NULL AND c.wish = 'NOT_ASKED'
        )
        """,
    )
    suspend fun forgetUnfinishedPlaylists()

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
            saved_at = :now, attempts = 0, error = NULL, lyrics_fetched_at = NULL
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

    /** The listener's downloads with no copy, and how much they take. 320 kbps are 40 bytes each millisecond. */
    @Query(
        """
        SELECT COUNT(*) AS songs, COALESCE(SUM(t.file_size_bytes), 0) AS bytes,
            COALESCE(SUM(CASE WHEN LOWER(t.file_format) = 'mp3' THEN t.file_size_bytes ELSE t.duration_ms * 40 END), 0) AS mp3_bytes
        FROM tracks t
        WHERE $OWN_DOWNLOAD AND NOT EXISTS (SELECT 1 FROM phone_copies c WHERE c.track_id = t.id AND c.uri IS NOT NULL)
        """,
    )
    fun observeUnsavedDownloads(): Flow<UnsavedPhoneDownloads>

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

    // ── Lyrics next to the copies ───────────────────────────────────────

    @Query("SELECT c.track_id, t.title, t.artist, t.album_artist, t.album, t.duration_ms " + LYRICS_WAITING + " ORDER BY c.track_id")
    suspend fun pendingLyrics(): List<PendingPhoneLyrics>

    @Query("SELECT EXISTS (SELECT 1 " + LYRICS_WAITING + ")")
    fun observeLyricsWaiting(): Flow<Boolean>

    @Query("SELECT * FROM lyrics WHERE track_id = :trackId")
    suspend fun lyricsOf(trackId: Long): LyricsEntity?

    /** The lyrics fetched at [fetchedAt] are in [uri], or couldn't be written (null): newer ones are tried again. */
    @Query("UPDATE phone_copies SET lyrics_uri = :uri, lyrics_fetched_at = :fetchedAt WHERE track_id = :trackId")
    suspend fun markLyrics(trackId: Long, uri: String?, fetchedAt: Long)

    // ── Playlists ───────────────────────────────────────────────────────

    @Query("SELECT id, type, source_id FROM playlists WHERE id = :playlistId")
    suspend fun playlistKind(playlistId: Long): PhonePlaylistKind?

    /**
     * "Save to phone" on a playlist: it is kept up to date from now on, and every song in it is wanted, one taken off the
     * phone before included. The songs added later need no row ([PENDING]).
     */
    @Transaction
    suspend fun savePlaylist(playlistId: Long, now: Long) {
        insertPlaylist(playlistId, now)
        askInsertMembers(playlistId)
        askUpdateMembers(playlistId)
    }

    @Query("INSERT OR IGNORE INTO phone_playlists (playlist_id, asked_at) VALUES (:playlistId, :now)")
    suspend fun insertPlaylist(playlistId: Long, now: Long)

    @Query(
        """
        INSERT OR IGNORE INTO phone_copies (track_id, wish, size_bytes, source_size, attempts)
        SELECT track_id, 'ASKED', 0, 0, 0 FROM playlist_tracks WHERE playlist_id = :playlistId AND removed_at IS NULL
        """,
    )
    suspend fun askInsertMembers(playlistId: Long)

    @Query(
        """
        UPDATE phone_copies SET wish = 'ASKED', attempts = 0, error = NULL
        WHERE track_id IN (SELECT track_id FROM playlist_tracks WHERE playlist_id = :playlistId AND removed_at IS NULL)
        """,
    )
    suspend fun askUpdateMembers(playlistId: Long)

    /** How many of a playlist's songs are downloaded and wait for their copy. */
    @Query("SELECT COUNT(*) " + PENDING + " AND t.id IN (SELECT track_id FROM playlist_tracks WHERE playlist_id = :playlistId AND removed_at IS NULL)")
    suspend fun countPendingIn(playlistId: Long, auto: Boolean): Int

    /** The songs that leave the phone with a playlist: those no other saved playlist has. */
    @Query(
        """
        SELECT pt.track_id FROM playlist_tracks pt
        WHERE pt.playlist_id = :playlistId AND pt.removed_at IS NULL AND NOT EXISTS (
            SELECT 1 FROM playlist_tracks o JOIN phone_playlists pp ON pp.playlist_id = o.playlist_id
            WHERE o.track_id = pt.track_id AND o.removed_at IS NULL AND o.playlist_id != :playlistId
        )
        """,
    )
    suspend fun songsOnlyIn(playlistId: Long): List<Long>

    @Query("SELECT EXISTS (SELECT 1 FROM phone_playlists WHERE playlist_id = :playlistId)")
    fun observePlaylistSaved(playlistId: Long): Flow<Boolean>

    /** Every song of the album or playlist has its copy. */
    @Query(
        """
        SELECT EXISTS (SELECT 1 FROM playlist_tracks WHERE playlist_id = :playlistId AND removed_at IS NULL)
            AND NOT EXISTS (
                SELECT 1 FROM playlist_tracks pt LEFT JOIN phone_copies c ON c.track_id = pt.track_id
                WHERE pt.playlist_id = :playlistId AND pt.removed_at IS NULL AND c.uri IS NULL
            )
        """,
    )
    fun observeAllSaved(playlistId: Long): Flow<Boolean>

    @Query(SAVED_PLAYLISTS)
    fun observePlaylists(): Flow<List<SavedPhonePlaylist>>

    @Query(SAVED_PLAYLISTS)
    suspend fun playlists(): List<SavedPhonePlaylist>

    @Query(PLAYLIST_SONGS)
    fun observePlaylistSongs(): Flow<List<PhonePlaylistSong>>

    @Query(PLAYLIST_SONGS)
    suspend fun playlistSongs(): List<PhonePlaylistSong>

    /** The text whose digest is [hash] is in [uri], or couldn't be written (its [uri] as it was): a change is tried again. */
    @Query("UPDATE phone_playlists SET uri = :uri, display_name = :displayName, content_hash = :hash, saved_at = :now WHERE playlist_id = :playlistId")
    suspend fun markPlaylistWritten(playlistId: Long, uri: String?, displayName: String?, hash: String, now: Long)

    /** The file at [uri] is the list of a playlist other than [playlistId]. */
    @Query("SELECT EXISTS (SELECT 1 FROM phone_playlists WHERE uri = :uri AND playlist_id != :playlistId)")
    suspend fun isOtherPlaylists(uri: String, playlistId: Long): Boolean

    /** No longer kept up to date. The copies of its songs stay. */
    @Query("DELETE FROM phone_playlists WHERE playlist_id IN (:playlistIds)")
    suspend fun forgetPlaylists(playlistIds: List<Long>)

    companion object {
        /** A copy whose song has lyrics that its `.lrc` hasn't. */
        const val LYRICS_WAITING = """
            FROM phone_copies c JOIN lyrics l ON l.track_id = c.track_id JOIN tracks t ON t.id = c.track_id
            WHERE c.uri IS NOT NULL AND c.relative_path IS NOT NULL AND c.display_name IS NOT NULL
                AND l.fetched_at != COALESCE(c.lyrics_fetched_at, -1)
                AND (TRIM(COALESCE(l.synced_lrc, '')) != '' OR TRIM(COALESCE(l.plain_text, '')) != '')
        """

        const val SAVED_PLAYLISTS = """
            SELECT pp.playlist_id, p.name, pp.uri, pp.display_name, pp.content_hash
            FROM phone_playlists pp JOIN playlists p ON p.id = pp.playlist_id ORDER BY pp.playlist_id
        """

        /**
         * The songs of every saved playlist that are on the phone, in the order its page shows them. Keep the joins and the
         * ORDER BY in step with [TrackDao.getByPlaylist].
         */
        const val PLAYLIST_SONGS = """
            SELECT pt.playlist_id, t.title, t.artist, t.duration_ms, c.relative_path, c.display_name
            FROM phone_playlists pp
            JOIN playlists p ON p.id = pp.playlist_id
            JOIN playlist_tracks pt ON pt.playlist_id = p.id
            JOIN tracks t ON t.id = pt.track_id
            JOIN phone_copies c ON c.track_id = t.id
            LEFT JOIN playlist_order o ON o.playlist_id = pt.playlist_id AND NOT """ + SAVED_ALBUM + """
            LEFT JOIN playlist_order_entries e ON e.playlist_id = pt.playlist_id AND e.track_id = pt.track_id
            LEFT JOIN track_blocklist bl
                ON bl.canonical_key = (t.canonical_artist || '|' || t.canonical_title)
                OR (bl.spotify_uri IS NOT NULL AND bl.spotify_uri = t.spotify_uri)
                OR (bl.youtube_id  IS NOT NULL AND bl.youtube_id  = t.youtube_id)
            WHERE pt.removed_at IS NULL AND bl.canonical_key IS NULL
                AND c.uri IS NOT NULL AND c.relative_path IS NOT NULL AND c.display_name IS NOT NULL
            ORDER BY
                pt.playlist_id ASC,
                CASE WHEN o.playlist_id IS NOT NULL THEN e.rank IS NULL END ASC,
                CASE WHEN o.playlist_id IS NOT NULL THEN e.rank END ASC,
                CASE WHEN p.type = 'DAILY_MIX' AND o.playlist_id IS NULL THEN pt.added_at END DESC,
                pt.position ASC,
                pt.added_at ASC,
                t.id ASC
        """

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
