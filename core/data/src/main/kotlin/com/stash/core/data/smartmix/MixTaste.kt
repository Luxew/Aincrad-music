package com.stash.core.data.smartmix

import com.stash.core.data.db.entity.MixTasteEntity
import com.stash.core.data.recs.ArtistKey
import com.stash.core.data.recs.SongKey

/** Something the listener asked of the mixes and radios. The library, playlists and search stay as they are. */
sealed interface MixTaste {
    /** Not this song. */
    data class NotSong(val title: String, val artist: String) : MixTaste

    /** Nothing by this artist, unless the listener starts a radio from them. */
    data class NotArtist(val name: String) : MixTaste

    data class LessArtist(val name: String) : MixTaste

    data class LessGenre(val genre: String) : MixTaste

    companion object {
        private const val SONG = "song"
        private const val ARTIST = "artist"
        private const val GENRE = "genre"

        internal fun MixTaste.toRow(at: Long): MixTasteEntity = when (this) {
            is NotSong -> MixTasteEntity(SONG, SongKey.of(artist, title), title, artist, never = true, at)
            is NotArtist -> MixTasteEntity(ARTIST, ArtistKey.of(name), name, null, never = true, at)
            is LessArtist -> MixTasteEntity(ARTIST, ArtistKey.of(name), name, null, never = false, at)
            is LessGenre -> MixTasteEntity(GENRE, genre, genre, null, never = false, at)
        }

        /** Null for a kind this version doesn't know. */
        internal fun of(row: MixTasteEntity): MixTaste? = when (row.kind) {
            SONG -> NotSong(row.name, row.artist.orEmpty())
            ARTIST -> if (row.never) NotArtist(row.name) else LessArtist(row.name)
            GENRE -> LessGenre(row.about)
            else -> null
        }
    }
}
