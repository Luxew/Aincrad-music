package com.stash.core.data.db.dao

import androidx.room.Dao
import androidx.room.Query

/** A song played or skipped since some time, by its canonical words (`TrackCanonical`), with the last time it was. */
data class HeardSong(val artist: String, val title: String, val lastAt: Long)

/** A skip, with how far into the song it came. */
data class SkipRow(val artist: String, val title: String, val at: Long, val positionMs: Long)

/** How many times a song was played between two moments. [videoId]: the video it plays from, when it has one. */
data class SongPlays(val artist: String, val title: String, val videoId: String?, val plays: Int, val lastAt: Long)

/** An artist the listener keeps in [playlists] of the same playlists as some other songs. */
data class ArtistTogether(val artist: String, val playlists: Int)

/**
 * What the listener actually heard, for recommendations v2: its freshness (no repeats) and what skips teach a
 * station. Reads the existing `listening_events` (plays) and `track_skip_events` (skips, radio songs included:
 * the recorder saves a row for them first), so a song that was queued but never reached doesn't count.
 */
@Dao
interface RecsHistoryDao {

    @Query(
        """
        SELECT t.canonical_artist AS artist, t.canonical_title AS title, MAX(e.at) AS lastAt FROM (
            SELECT track_id, started_at AS at FROM listening_events WHERE started_at >= :sinceMs
            UNION ALL
            SELECT track_id, skipped_at AS at FROM track_skip_events WHERE skipped_at >= :sinceMs
        ) e JOIN tracks t ON t.id = e.track_id
        GROUP BY t.canonical_artist, t.canonical_title
        """,
    )
    suspend fun heardSince(sinceMs: Long): List<HeardSong>

    /** The songs played on this phone between two moments, both included, the most played first. */
    @Query(
        """
        SELECT t.artist AS artist, t.title AS title, t.youtube_id AS videoId, COUNT(*) AS plays, MAX(e.started_at) AS lastAt
        FROM listening_events e JOIN tracks t ON t.id = e.track_id
        WHERE e.started_at BETWEEN :fromMs AND :toMs AND e.origin_device IS NULL
        GROUP BY t.canonical_artist, t.canonical_title ORDER BY plays DESC, lastAt DESC
        """,
    )
    suspend fun playsBetween(fromMs: Long, toMs: Long): List<SongPlays>

    @Query(
        """
        SELECT t.artist AS artist, t.title AS title, s.skipped_at AS at, s.position_ms AS positionMs
        FROM track_skip_events s JOIN tracks t ON t.id = s.track_id
        WHERE s.skipped_at >= :sinceMs AND s.position_ms <= :maxPositionMs
        ORDER BY s.skipped_at
        """,
    )
    suspend fun earlySkipsSince(sinceMs: Long, maxPositionMs: Long): List<SkipRow>

    /**
     * The artists in the same playlists as [trackIds] (at most a few hundred), those in most of them first: what the
     * listener puts together is near for them, and it is known without asking anyone. Not the app's own mixes, nor a
     * playlist of more than [maxSongs] songs: everything is next to everything there.
     */
    @Query(
        """
        SELECT t.artist AS artist, COUNT(DISTINCT near.playlist_id) AS playlists
        FROM playlist_tracks near JOIN tracks t ON t.id = near.track_id
        WHERE near.removed_at IS NULL AND near.playlist_id IN (
            SELECT mine.playlist_id FROM playlist_tracks mine JOIN playlists p ON p.id = mine.playlist_id
            WHERE mine.track_id IN (:trackIds) AND mine.removed_at IS NULL AND p.is_active = 1 AND p.type = 'CUSTOM'
              AND (SELECT COUNT(*) FROM playlist_tracks n WHERE n.playlist_id = p.id AND n.removed_at IS NULL) <= :maxSongs
        )
        GROUP BY t.artist ORDER BY playlists DESC, t.artist LIMIT :limit
        """,
    )
    suspend fun artistsTogether(trackIds: List<Long>, maxSongs: Int, limit: Int): List<ArtistTogether>
}
