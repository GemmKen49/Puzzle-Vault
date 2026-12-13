package com.dazzle.puzzlev.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedConfigDao {
    /** Saving under an existing name replaces that configuration (unique index on typeId + name). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(config: SavedConfig): Long

    @Query("SELECT * FROM saved_config WHERE typeId = :typeId ORDER BY name COLLATE NOCASE")
    fun observe(typeId: String): Flow<List<SavedConfig>>

    @Query("DELETE FROM saved_config WHERE id = :id")
    suspend fun delete(id: Long)
}
