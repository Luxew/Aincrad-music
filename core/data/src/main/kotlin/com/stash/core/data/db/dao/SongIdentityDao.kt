package com.stash.core.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.stash.core.data.db.entity.SongIdentityEntity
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

/** What a song is asked with: change any of it and it is another question. The length is left out: it is often filled in later. */
internal const val ASKED_AS = "(t.title || char(10) || t.artist || char(10) || t.album || char(10) || COALESCE(t.isrc, ''))"

/** The `song_identities` table (v86). Written by [com.stash.core.data.identity.SongIdentities] only. */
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
     * The MusicBrainz artists that songs filed under [artistKey] turned out to be by. One is that artist; two are two
     * artists of one name in this library, and the name alone says nothing.
     */
    @Query(
        """
        SELECT DISTINCT artist_id FROM song_identities
        WHERE artist_key = :artistKey AND state = 'CERTAIN' AND artist_id IS NOT NULL
        """,
    )
    suspend fun artistIds(artistKey: String): List<String>

    /** Artist keys with at least one song placed: their artist is known, so other artists' songs go first. */
    @Query("SELECT DISTINCT artist_key FROM song_identities WHERE state = 'CERTAIN' AND artist_id IS NOT NULL")
    suspend fun knownArtistKeys(): List<String>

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
