package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.ScriptDao
import com.example.data.local.ScriptEntity
import com.example.data.network.DownloadResult
import com.example.data.network.HttpsScriptDownloader
import com.example.data.network.HttpsUrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

class ScriptRepository(
    private val context: Context,
    private val scriptDao: ScriptDao,
    private val downloader: HttpsScriptDownloader = HttpsScriptDownloader()
) {
    private val scriptsDir: File
        get() = File(context.filesDir, "scripts").apply { if (!exists()) mkdirs() }

    val scripts: Flow<List<ScriptRecord>> = scriptDao.observeAll().map { entities ->
        entities.map { it.toRecord() }
    }

    suspend fun ensureBuiltinsSeeded(): Long? = withContext(Dispatchers.IO) {
        if (scriptDao.count() > 0) return@withContext null
        var firstId: Long? = null
        for ((idx, template) in SampleScripts.all.withIndex()) {
            val file = writeScriptFile(template.fileName, template.content)
            val id = scriptDao.insert(
                ScriptEntity(
                    name = template.fileName,
                    source = ScriptSource.BUILTIN.name,
                    filePath = file.absolutePath,
                    sourceUrl = null,
                    sizeBytes = file.length(),
                    downloadStatus = DownloadStatus.READY.name,
                    lastError = null,
                    isLoaded = idx == 0,
                    updatedAtMs = System.currentTimeMillis() - idx * 1000L
                )
            )
            if (idx == 0) firstId = id
        }
        firstId
    }

    suspend fun readScriptContent(scriptId: Long): Result<String> = withContext(Dispatchers.IO) {
        val entity = scriptDao.getById(scriptId)
            ?: return@withContext Result.failure(IllegalArgumentException("Script not found."))
        val file = File(entity.filePath)
        if (!file.exists()) {
            return@withContext Result.failure(IllegalStateException("Script file missing on disk."))
        }
        runCatching { file.readText(Charsets.UTF_8) }
    }

    suspend fun saveScriptContent(scriptId: Long, newName: String, content: String): Result<ScriptRecord> =
        withContext(Dispatchers.IO) {
            val entity = scriptDao.getById(scriptId)
                ?: return@withContext Result.failure(IllegalArgumentException("Script not found."))
            val sanitizedName = sanitizeScriptName(newName.ifBlank { entity.name })
            val bytes = content.toByteArray(Charsets.UTF_8)
            if (bytes.size > HttpsUrlValidator.MAX_SCRIPT_BYTES) {
                return@withContext Result.failure(IllegalArgumentException("Script exceeds 512 KB limit."))
            }
            val file = File(entity.filePath)
            file.parentFile?.mkdirs()
            file.writeBytes(bytes)
            val updated = entity.copy(
                name = sanitizedName,
                sizeBytes = bytes.size.toLong(),
                downloadStatus = DownloadStatus.READY.name,
                lastError = null,
                updatedAtMs = System.currentTimeMillis()
            )
            scriptDao.update(updated)
            Result.success(updated.toRecord())
        }

    suspend fun createBlankScript(name: String): Result<ScriptRecord> = withContext(Dispatchers.IO) {
        val cleanName = sanitizeScriptName(name.ifBlank { "custom_test.lua" })
        val starter = """
            -- $cleanName (X140N Sandbox)
            gg.clearResults()
            gg.searchNumber(100, gg.TYPE_DWORD)
            print("Matches: " .. gg.getResultsCount())
            gg.toast("Ready: $cleanName")
        """.trimIndent()
        val file = writeScriptFile("${System.currentTimeMillis()}_$cleanName", starter)
        val entity = ScriptEntity(
            name = cleanName,
            source = ScriptSource.LOCAL.name,
            filePath = file.absolutePath,
            sizeBytes = file.length(),
            downloadStatus = DownloadStatus.READY.name,
            isLoaded = true,
            updatedAtMs = System.currentTimeMillis()
        )
        val id = scriptDao.insert(entity)
        Result.success(entity.copy(id = id).toRecord())
    }

    suspend fun importFromSaf(uri: Uri): Result<ScriptRecord> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val displayName = queryDisplayName(uri) ?: "imported_script.lua"
            val cleanName = sanitizeScriptName(displayName)
            val stream = resolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Unable to open selected document."))
            val contentBytes = stream.use { input ->
                val data = input.readBytes()
                if (data.size > HttpsUrlValidator.MAX_SCRIPT_BYTES) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Imported file exceeds 512 KB limit.")
                    )
                }
                data
            }
            val text = contentBytes.toString(Charsets.UTF_8)
            val file = writeScriptFile("${System.currentTimeMillis()}_$cleanName", text)
            val entity = ScriptEntity(
                name = cleanName,
                source = ScriptSource.LOCAL.name,
                filePath = file.absolutePath,
                sourceUrl = null,
                sizeBytes = file.length(),
                downloadStatus = DownloadStatus.READY.name,
                lastError = null,
                isLoaded = true,
                updatedAtMs = System.currentTimeMillis()
            )
            val id = scriptDao.insert(entity)
            Result.success(entity.copy(id = id).toRecord())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadFromHttps(url: String, customName: String? = null): Result<ScriptRecord> =
        withContext(Dispatchers.IO) {
            val validationError = HttpsUrlValidator.validate(url)
            if (validationError != null) {
                return@withContext Result.failure(IllegalArgumentException(validationError))
            }
            val suggested = sanitizeScriptName(
                customName?.takeIf { it.isNotBlank() }
                    ?: HttpsUrlValidator.extractSuggestedFileName(url)
            )
            val pendingEntity = ScriptEntity(
                name = suggested,
                source = ScriptSource.HTTPS.name,
                filePath = "",
                sourceUrl = url.trim(),
                sizeBytes = 0L,
                downloadStatus = DownloadStatus.DOWNLOADING.name,
                lastError = null,
                isLoaded = false,
                updatedAtMs = System.currentTimeMillis()
            )
            val rowId = scriptDao.insert(pendingEntity)

            when (val result = downloader.download(url)) {
                is DownloadResult.Success -> {
                    val file = writeScriptFile("${rowId}_$suggested", result.content)
                    scriptDao.updateDownloadResult(
                        id = rowId,
                        status = DownloadStatus.READY.name,
                        sizeBytes = result.sizeBytes,
                        error = null,
                        filePath = file.absolutePath
                    )
                    val updated = scriptDao.getById(rowId)
                        ?: return@withContext Result.failure(IllegalStateException("Saved script missing."))
                    Result.success(updated.toRecord())
                }
                is DownloadResult.Failure -> {
                    scriptDao.updateDownloadResult(
                        id = rowId,
                        status = DownloadStatus.FAILED.name,
                        sizeBytes = 0L,
                        error = result.reason,
                        filePath = ""
                    )
                    Result.failure(IllegalStateException(result.reason))
                }
            }
        }

    suspend fun retryHttpsDownload(scriptId: Long): Result<ScriptRecord> = withContext(Dispatchers.IO) {
        val entity = scriptDao.getById(scriptId)
            ?: return@withContext Result.failure(IllegalArgumentException("Script not found."))
        val url = entity.sourceUrl
            ?: return@withContext Result.failure(IllegalStateException("Script has no HTTPS URL."))
        scriptDao.updateDownloadResult(
            id = scriptId,
            status = DownloadStatus.DOWNLOADING.name,
            sizeBytes = entity.sizeBytes,
            error = null,
            filePath = entity.filePath
        )
        when (val result = downloader.download(url)) {
            is DownloadResult.Success -> {
                val file = writeScriptFile("${scriptId}_${sanitizeScriptName(entity.name)}", result.content)
                scriptDao.updateDownloadResult(
                    id = scriptId,
                    status = DownloadStatus.READY.name,
                    sizeBytes = result.sizeBytes,
                    error = null,
                    filePath = file.absolutePath
                )
                val updated = scriptDao.getById(scriptId)!!
                Result.success(updated.toRecord())
            }
            is DownloadResult.Failure -> {
                scriptDao.updateDownloadResult(
                    id = scriptId,
                    status = DownloadStatus.FAILED.name,
                    sizeBytes = entity.sizeBytes,
                    error = result.reason,
                    filePath = entity.filePath
                )
                Result.failure(IllegalStateException(result.reason))
            }
        }
    }

    suspend fun setLoaded(scriptId: Long, loaded: Boolean) = withContext(Dispatchers.IO) {
        scriptDao.setLoaded(scriptId, loaded)
    }

    suspend fun delete(scriptId: Long) = withContext(Dispatchers.IO) {
        val entity = scriptDao.getById(scriptId)
        if (entity != null && entity.filePath.isNotBlank()) {
            runCatching { File(entity.filePath).delete() }
        }
        scriptDao.deleteById(scriptId)
    }

    private fun writeScriptFile(fileName: String, content: String): File {
        val safe = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val file = File(scriptsDir, safe)
        file.writeText(content, Charsets.UTF_8)
        return file
    }

    private fun sanitizeScriptName(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^A-Za-z0-9._ -]"), "_")
        return when {
            cleaned.isBlank() -> "script.lua"
            cleaned.endsWith(".lua", ignoreCase = true) -> cleaned
            else -> "$cleaned.lua"
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }
}
