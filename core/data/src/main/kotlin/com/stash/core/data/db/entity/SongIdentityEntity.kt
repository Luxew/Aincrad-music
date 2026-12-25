package com.stash.core.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** What is known of a song's place in MusicBrainz ([SongIdentityEntity.state]). */
enum class IdentityState {
    /** It is [SongIdentityEntity.recordingId]. The only state anything else may use. */
    CERTAIN,

    /** One of [SongIdentityEntity.doubts], and only the listener can tell which. */
    DOUBTFUL,

    /** Not there, or none of the ones that were offered. */
    NONE,
}

/** What settled it ([SongIdentityEntity.how]). */
enum class IdentityHow {
    /** The song's own ISRC. */
    ISRC,

    /** Its title and artist, with its length or its album. */
    WORDS,

    /** The listener chose, and that is never overwritten. */
    LISTENER,
}

/**
 * Which MusicBrainz recording a song of the library is, and how sure that is: genres, covers and biographies are asked
 * for by these ids, never by name, so an artist never gets those of another with the same name.
 *
 * One row for each song asked about, whatever came back, so nothing is asked twice. The song's own row isn't touched:
 * `tracks.mbid` is what Last.fm said once, with no word on how sure it was. The row goes with its song.
 */
@Entity(
    tableName = "song_identities",
    foreignKeys = [
        ForeignKey(entity = TrackEntity::class, parentColumns = ["id"], childColumns = ["track_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("artist_key"), Index("state")],
)
data class SongIdentityEntity(
    @PrimaryKey @ColumnInfo(name = "track_id") val trackId: Long,
    /** [IdentityState] name. */
    val state: String,
    /** [IdentityHow] name. */
    val how: String,
    /** 0 to 100; 0 unless [state] is CERTAIN. */
    val confidence: Int = 0,
    /** Who the ids below belong to. */
    val source: String = MUSICBRAINZ,
    @ColumnInfo(name = "recording_id") val recordingId: String? = null,
    /** The artist the song is filed under, not a guest. Null when MusicBrainz writes the name another way. */
    @ColumnInfo(name = "artist_id") val artistId: String? = null,
    /** The song's album, when the recording is on a release of that name. */
    @ColumnInfo(name = "release_id") val releaseId: String? = null,
    @ColumnInfo(name = "release_group_id") val releaseGroupId: String? = null,
    /** [com.stash.core.data.recs.ArtistKey] of the artist [artistId] is: what to look an artist up by. */
    @ColumnInfo(name = "artist_key") val artistKey: String,
    /** The recordings to choose from, as JSON, while [state] is DOUBTFUL. */
    val doubts: String? = null,
    /** The title, artist, album and ISRC it was asked with: when the song's no longer match, it is asked about again. */
    @ColumnInfo(name = "asked_as") val askedAs: String,
    @ColumnInfo(name = "checked_at") val checkedAt: Long,
    /** When its tags and its cover were last asked for by these ids (v87); 0 when never. */
    @ColumnInfo(name = "tags_checked_at", defaultValue = "0") val tagsCheckedAt: Long = 0,
    @ColumnInfo(name = "cover_checked_at", defaultValue = "0") val coverCheckedAt: Long = 0,
) {
    companion object {
        const val MUSICBRAINZ = "musicbrainz"
    }
}
