package com.stash.core.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/** What the listener wants of a song's copy in the phone's Music folder ([PhoneCopyEntity.wish]). */
enum class PhoneCopyWish {
    /** Asked for: with "Save to phone", or as a new download while the switch is on. Kept up to date. */
    ASKED,

    /**
     * Not asked for: a download that was already here when the switch was turned on, so only later ones are copied.
     * A saved playlist still copies it.
     */
    NOT_ASKED,

    /** Taken off the phone, from Aincrad or from another app: never copied again unless asked for. */
    REMOVED,
}

/**
 * One song's copy in `Music/Aincrad Music`, where any player can read it. The app's own download stays where it is:
 * this row only says what was copied out and what the listener wants of it.
 *
 * What is still to copy is a query over this table ([com.stash.core.data.db.dao.PhoneCopyDao]), not a queue, so every
 * way a song is downloaded is covered without each of them filing anything.
 *
 * The row goes with its song. The copy stays: it is the listener's file.
 */
@Entity(
    tableName = "phone_copies",
    foreignKeys = [
        ForeignKey(entity = TrackEntity::class, parentColumns = ["id"], childColumns = ["track_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class PhoneCopyEntity(
    @PrimaryKey @ColumnInfo(name = "track_id") val trackId: Long,
    /** [PhoneCopyWish] name. */
    val wish: String,
    /** The copy in MediaStore; null while there is none. */
    val uri: String? = null,
    /** Where the copy is and what it is called, as MediaStore gave it back: `Music/Aincrad Music/Artist/Album/`. */
    @ColumnInfo(name = "relative_path") val relativePath: String? = null,
    @ColumnInfo(name = "display_name") val displayName: String? = null,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long = 0,
    /** `original` or `mp3`. */
    val format: String? = null,
    /** The download this copy was made from: its size and when its tags were written. A change renews the copy. */
    @ColumnInfo(name = "source_size") val sourceSize: Long = 0,
    @ColumnInfo(name = "source_tagged_at") val sourceTaggedAt: Long? = null,
    @ColumnInfo(name = "saved_at") val savedAt: Long? = null,
    /** Tries that failed since the last success or the last time it was asked for. */
    val attempts: Int = 0,
    val error: String? = null,
    /** The lyrics file next to the copy, and when the lyrics in it were fetched. */
    @ColumnInfo(name = "lyrics_uri") val lyricsUri: String? = null,
    @ColumnInfo(name = "lyrics_fetched_at") val lyricsFetchedAt: Long? = null,
)

/**
 * A playlist saved to the phone: its songs are copied, those added later too, and its `.m3u8` in
 * `Music/Aincrad Music/Playlists` is rewritten when it changes. The row goes with the playlist; the files stay.
 */
@Entity(
    tableName = "phone_playlists",
    foreignKeys = [
        ForeignKey(entity = PlaylistEntity::class, parentColumns = ["id"], childColumns = ["playlist_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class PhonePlaylistEntity(
    @PrimaryKey @ColumnInfo(name = "playlist_id") val playlistId: Long,
    @ColumnInfo(name = "asked_at") val askedAt: Long,
    /** The `.m3u8` in MediaStore; null until it is written. */
    val uri: String? = null,
    @ColumnInfo(name = "display_name") val displayName: String? = null,
    /** A digest of the text last written: an unchanged playlist is not written again. */
    @ColumnInfo(name = "content_hash") val contentHash: String? = null,
    @ColumnInfo(name = "saved_at") val savedAt: Long? = null,
)
