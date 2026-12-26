package com.stash.core.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.stash.core.data.db.entity.MixTasteEntity
import kotlinx.coroutines.flow.Flow

/** What the listener asked of the mixes ([MixTasteEntity]). */
@Dao
interface MixTasteDao {

    /** The last thing said first. */
    @Query("SELECT * FROM mix_tastes ORDER BY said_at DESC, name")
    fun observe(): Flow<List<MixTasteEntity>>

    @Query("SELECT * FROM mix_tastes")
    suspend fun all(): List<MixTasteEntity>

    /** Said again about the same thing, the new word takes the old one's place. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(taste: MixTasteEntity)

    @Query("DELETE FROM mix_tastes WHERE kind = :kind AND about = :about")
    suspend fun delete(kind: String, about: String)
}
