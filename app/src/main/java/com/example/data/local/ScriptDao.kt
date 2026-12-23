package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ScriptDao {
    @Query("SELECT * FROM scripts ORDER BY isLoaded DESC, updatedAtMs DESC")
    fun observeAll(): Flow<List<ScriptEntity>>

    @Query("SELECT * FROM scripts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScriptEntity?

    @Query("SELECT COUNT(*) FROM scripts")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ScriptEntity): Long

    @Update
    suspend fun update(entity: ScriptEntity)

    @Query("UPDATE scripts SET isLoaded = :loaded, updatedAtMs = :updatedAt WHERE id = :id")
    suspend fun setLoaded(id: Long, loaded: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE scripts SET downloadStatus = :status, sizeBytes = :sizeBytes, lastError = :error, filePath = :filePath, updatedAtMs = :updatedAt WHERE id = :id")
    suspend fun updateDownloadResult(
        id: Long,
        status: String,
        sizeBytes: Long,
        error: String?,
        filePath: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM scripts WHERE id = :id")
    suspend fun deleteById(id: Long)
}
