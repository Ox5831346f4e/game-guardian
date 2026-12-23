package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.DownloadStatus
import com.example.data.ScriptRecord
import com.example.data.ScriptSource

@Entity(tableName = "scripts")
data class ScriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val source: String,
    val filePath: String,
    val sourceUrl: String? = null,
    val sizeBytes: Long = 0L,
    val downloadStatus: String = DownloadStatus.READY.name,
    val lastError: String? = null,
    val isLoaded: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun toRecord(): ScriptRecord = ScriptRecord(
        id = id,
        name = name,
        source = runCatching { ScriptSource.valueOf(source) }.getOrDefault(ScriptSource.LOCAL),
        filePath = filePath,
        sourceUrl = sourceUrl,
        sizeBytes = sizeBytes,
        downloadStatus = runCatching { DownloadStatus.valueOf(downloadStatus) }
            .getOrDefault(DownloadStatus.READY),
        lastError = lastError,
        isLoaded = isLoaded,
        updatedAtMs = updatedAtMs
    )
}
