package com.stash.core.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.stash.core.data.db.entity.SongIdentityEntity
import com.stash.core.data.db.entity.TrackTagEntity
import kotlinx.coroutines.flow.Flow

/** A library song to ask MusicBrainz about. No play count and no date: what is asked must not say what was heard. */
data class SongToIdentify(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    val isrc: String?,
    /** [ASKED_AS] of the song as it is now, for [SongIdentityEntity.askedAs]. */
    @ColumnInfo(name = "asked_as") val askedAs: String,
)

/** A song only the listener can place, with the recordings to choose from. */
data class DoubtfulSong(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "album_art_url") val albumArtUrl: String?,
    @ColumnInfo(name = "album_art_path") val albumArtPath: String?,
    val doubts: String,
)

/** A placed song whose tags are due. */
data class SongToTag(
    val id: Long,
    @ColumnInfo(name = "recording_id") val recordingId: String,
    @ColumnInfo(name = "artist_id") val artistId: String?,
)

/** A placed song without a real cover, and the album it came from. */
data class SongToCover(
    val id: Long,
    @ColumnInfo(name = "release_id") val releaseId: String?,
    @ColumnInfo(name = "release_group_id") val releaseGroupId: String?,
)

/** An artist's id under the name the library files it by. */
data class ArtistKeyId(
    @ColumnInfo(name = "artist_key") val artistKey: String,
    @ColumnInfo(name = "artist_id") val artistId: String,
)

/**
 * A song with no cover, or with a frame of a YouTube video for one (every cover the app takes from a video is on that
 * host). A cover file on the phone counts as one: it is the picture inside the song's own file.
 */
private const val WANTS_COVER =
    "(t.album_art_url IS NULL OR t.album_art_url = '' OR t.album_art_url LIKE '%i.ytimg.com/%') " +
        "AND (t.album_art_path IS NULL OR t.album_art_path = '')"

/** A placed song: who it is by, and what it is called. */
data class PlacedSong(val artistId: String, val title: String, val album: String)

/** What a song is asked with: change any of it and it is another question. The length is left out: it is often filled in later. */
internal const val ASKED_AS = "(t.title || char(10) || t.artist || char(10) || t.album || char(10) || COALESCE(t.isrc, ''))"

/** The `song_identities` table (v86). Who a song is, only [com.stash.core.data.identity.SongIdentities] writes. */
@Dao
interface SongIdentityDao {

    /**
     * Library songs to ask about, newest first: never asked, asked under other words, or not settled and last asked
     * before [askAgainBefore]. What the listener chose is never asked again. A song with no length, album or ISRC waits
     * until it has one: a title and a name don't say whose song it is.
     */
    @Query(
        """
        SELECT t.id, t.title, t.artist, t.album, t.duration_ms, t.isrc, """ + ASKED_AS + """ AS asked_as
        FROM tracks t
        LEFT JOIN song_identities i ON i.track_id = t.id
        WHERE (i.track_id IS NULL
               OR (i.how != 'LISTENER'
                   AND (i.asked_as != """ + ASKED_AS + """
                        OR (i.state != 'CERTAIN' AND i.checked_at < :askAgainBefore))))
          AND TRIM(t.title) != '' AND TRIM(t.artist) != ''
          AND (t.duration_ms > 0 OR TRIM(t.album) != '' OR TRIM(COALESCE(t.isrc, '')) != '')
          AND (""" + IN_LIBRARY + """)
        ORDER BY t.id DESC
        LIMIT :limit
        """,
    )
    suspend fun songsToIdentify(askAgainBefore: Long, limit: Int): List<SongToIdentify>

    @Query("SELECT * FROM song_identities WHERE track_id = :trackId")
    suspend fun of(trackId: Long): SongIdentityEntity?

    /** Writes [rows] over whatever was there: only for what the listener chose. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(rows: List<SongIdentityEntity>)

    /** Which of [trackIds] the listener settled. */
    @Query(
        """
        SELECT track_id FROM song_identities WHERE how = 'LISTENER' AND track_id IN (:trackIds)
        """,
    )
    suspend fun chosenByListener(trackIds: List<Long>): List<Long>

    @Query("SELECT id FROM tracks WHERE id IN (:trackIds)")
    suspend fun stillThere(trackIds: List<Long>): List<Long>

    /**
     * Writes [rows], at most a few hundred, except those of songs the listener has settled and songs deleted while they
     * were being asked about.
     */
    @Transaction
    suspend fun saveFound(rows: List<SongIdentityEntity>) {
        val ids = rows.map { it.trackId }
        val chosen = chosenByListener(ids).toSet()
        val there = stillThere(ids).toSet()
        save(rows.filter { it.trackId in there && it.trackId !in chosen })
    }

    /**
     * The songs filed under [artistKey] whose artist is known. By one, it is that artist; by two, they are two artists of
     * one name in this library, and the name alone says nothing.
     */
    @Query(
        """
        SELECT s.artist_id AS artistId, t.title AS title, t.album AS album
        FROM song_identities s JOIN tracks t ON t.id = s.track_id
        WHERE s.artist_key = :artistKey AND s.state = 'CERTAIN' AND s.artist_id IS NOT NULL
        """,
    )
    suspend fun placedSongs(artistKey: String): List<PlacedSong>

    /** Artist keys with at least one song placed: their artist is known, so other artists' songs go first. */
    @Query("SELECT DISTINCT artist_key FROM song_identities WHERE state = 'CERTAIN' AND artist_id IS NOT NULL")
    suspend fun knownArtistKeys(): List<String>

    /** Every artist key with the ids of the artists its songs are by. A key with two is two artists of one name. */
    @Query("SELECT DISTINCT artist_key, artist_id FROM song_identities WHERE state = 'CERTAIN' AND artist_id IS NOT NULL")
    suspend fun artistKeysWithIds(): List<ArtistKeyId>

    /**
     * Placed library songs whose tags were never asked for, or not since [askAgainBefore], newest first. A song with
     * tags from Last.fm keeps them.
     */
    @Query(
        """
        SELECT i.track_id AS id, i.recording_id, i.artist_id
        FROM song_identities i JOIN tracks t ON t.id = i.track_id
        WHERE i.state = 'CERTAIN' AND i.recording_id IS NOT NULL AND i.tags_checked_at < :askAgainBefore
          AND NOT EXISTS (SELECT 1 FROM track_tags g
                          WHERE g.track_id = i.track_id AND g.provider = 'lastfm' AND g.tag != '__untaggable__')
          AND (""" + IN_LIBRARY + """)
        ORDER BY i.track_id DESC
        """,
    )
    suspend fun songsToTag(askAgainBefore: Long): List<SongToTag>

    /** Files [rows], the tags of the [checked] songs. A song without any in [rows] keeps the ones it has. */
    @Transaction
    suspend fun saveTags(checked: List<Long>, rows: List<TrackTagEntity>, now: Long) {
        val there = stillThere(checked).toSet()
        val kept = rows.filter { it.trackId in there }
        clearTags(kept.map { it.trackId }.distinct())
        insertTags(kept)
        markTagsChecked(checked, now)
    }

    @Query("DELETE FROM track_tags WHERE track_id IN (:trackIds)")
    suspend fun clearTags(trackIds: List<Long>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTags(rows: List<TrackTagEntity>)

    @Query("UPDATE song_identities SET tags_checked_at = :now WHERE track_id IN (:trackIds)")
    suspend fun markTagsChecked(trackIds: List<Long>, now: Long)

    /** Placed library songs that want a cover ([WANTS_COVER]) and know their album, not asked since [askAgainBefore]. */
    @Query(
        """
        SELECT i.track_id AS id, i.release_id, i.release_group_id
        FROM song_identities i JOIN tracks t ON t.id = i.track_id
        WHERE i.state = 'CERTAIN' AND (i.release_id IS NOT NULL OR i.release_group_id IS NOT NULL)
          AND i.cover_checked_at < :askAgainBefore
          AND """ + WANTS_COVER + """ AND (""" + IN_LIBRARY + """)
        ORDER BY i.track_id DESC
        """,
    )
    suspend fun songsToCover(askAgainBefore: Long): List<SongToCover>

    /** Files the archive's answer for [trackIds]: [url], or null when it has no cover, which changes nothing in the song. */
    @Transaction
    suspend fun saveCover(trackIds: List<Long>, url: String?, now: Long) {
        if (url != null) setCover(trackIds, url)
        markCoverChecked(trackIds, now)
    }

    /** Only where a cover is still wanted: one that came meanwhile wins. */
    @Query("UPDATE tracks SET album_art_url = :url WHERE id IN (SELECT t.id FROM tracks t WHERE t.id IN (:trackIds) AND " + WANTS_COVER + ")")
    suspend fun setCover(trackIds: List<Long>, url: String)

    @Query("UPDATE song_identities SET cover_checked_at = :now WHERE track_id IN (:trackIds)")
    suspend fun markCoverChecked(trackIds: List<Long>, now: Long)

    /** The songs waiting for the listener, by artist and title. */
    @Query(
        """
        SELECT t.id, t.title, t.artist, t.album, t.duration_ms, t.album_art_url, t.album_art_path, i.doubts
        FROM song_identities i JOIN tracks t ON t.id = i.track_id
        WHERE i.state = 'DOUBTFUL' AND i.doubts IS NOT NULL AND (""" + IN_LIBRARY + """)
        ORDER BY t.artist COLLATE NOCASE, t.title COLLATE NOCASE, t.id
        """,
    )
    fun observeDoubtful(): Flow<List<DoubtfulSong>>
}
