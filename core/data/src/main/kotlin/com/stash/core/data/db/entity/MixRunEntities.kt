package com.stash.core.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One making of a mix ([com.stash.core.data.smartmix.MixKey]). Making it again adds a row and leaves the earlier ones, so
 * the listener can go back to one; only the last few are kept.
 */
@Entity(tableName = "mix_runs", indices = [Index("mix")])
data class MixRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** [com.stash.core.data.smartmix.MixKey] as text. */
    val mix: String,
    @ColumnInfo(name = "made_at") val madeAt: Long,
    /** The dice it was made with: the same ones, over the same library, make the same mix. */
    val dice: Long,
    /** [com.stash.core.data.smartmix.MixParams], as JSON. */
    val params: String,
    /** Whether it is the one its playlist holds. One for each mix. */
    val shown: Boolean,
)

/** A song that was in the running for a mix: one it plays, one of the best it left out, or one it can't play. */
@Entity(
    tableName = "mix_run_songs",
    primaryKeys = ["run_id", "position"],
    foreignKeys = [
        ForeignKey(entity = MixRunEntity::class, parentColumns = ["id"], childColumns = ["run_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TrackEntity::class, parentColumns = ["id"], childColumns = ["track_id"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("track_id")],
)
data class MixRunSongEntity(
    @ColumnInfo(name = "run_id") val runId: Long,
    /** Its place in the mix; the ones left out come after, the best first. */
    val position: Int,
    /** Whether the mix plays it. */
    val chosen: Boolean,
    /** Its row in the library's table: every chosen song has one. Null when it was only considered, or was deleted since. */
    @ColumnInfo(name = "track_id") val trackId: Long?,
    val artist: String,
    val title: String,
    @ColumnInfo(name = "video_id") val videoId: String?,
    val score: Double,
    /** [com.stash.core.data.smartmix.MixReason], as JSON. */
    val reason: String,
    /** Whether its row was written for this mix: it goes with it, unless the listener did something with the song. */
    val brought: Boolean,
    /** Whether a source named it and it can't play here: shown apart, as an idea. */
    @ColumnInfo(defaultValue = "0") val suggested: Boolean = false,
)
