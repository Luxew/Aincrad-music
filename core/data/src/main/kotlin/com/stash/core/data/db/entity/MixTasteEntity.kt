package com.stash.core.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

/**
 * Something the listener asked of the mixes and radios ([com.stash.core.data.smartmix.MixTaste]): never a song or an
 * artist, or less of an artist or a genre. It changes what they choose, never the library.
 */
@Entity(tableName = "mix_tastes", primaryKeys = ["kind", "about"])
data class MixTasteEntity(
    val kind: String,
    /** The song's words, the artist's key or the genre: what candidates are told by. */
    val about: String,
    /** How the screens name it: the song's title, the artist, the genre. */
    val name: String,
    /** A song's artist; null for the rest. */
    val artist: String?,
    /** Not at all; else only less. */
    val never: Boolean,
    @ColumnInfo(name = "said_at") val saidAt: Long,
)
