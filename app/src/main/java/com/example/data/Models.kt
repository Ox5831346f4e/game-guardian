package com.example.data

import android.graphics.drawable.Drawable

enum class ScriptSource(val label: String) {
    BUILTIN("BUILTIN"),
    LOCAL("LOCAL SAF"),
    HTTPS("HTTPS")
}

enum class DownloadStatus(val label: String) {
    READY("READY"),
    PENDING("PENDING"),
    DOWNLOADING("DOWNLOADING"),
    FAILED("FAILED")
}

enum class MockMemoryType(val label: String, val ggConst: Int) {
    DWORD("DWORD", 4),
    FLOAT("FLOAT", 16),
    DOUBLE("DOUBLE", 64),
    QWORD("QWORD", 32),
    WORD("WORD", 2),
    BYTE("BYTE", 1);

    companion object {
        fun fromGgType(ggConst: Int): MockMemoryType =
            entries.firstOrNull { it.ggConst == ggConst } ?: DWORD
    }
}

enum class ExecutionStatus(val label: String) {
    STOPPED("STOPPED"),
    RUNNING("RUNNING"),
    COMPLETED("COMPLETED"),
    ERROR("ERROR")
}

enum class LogLevel {
    INFO,
    TOAST,
    ALERT,
    WARN,
    ERROR
}

data class MockMemoryEntry(
    val address: Long,
    val label: String,
    val category: String,
    val type: MockMemoryType,
    val value: String,
    val defaultValue: String,
    val frozen: Boolean = false
) {
    val addressHex: String
        get() = "0x" + address.toString(16).uppercase().padStart(8, '0')
}

data class SandboxLogEntry(
    val id: Long,
    val timestampMs: Long,
    val level: LogLevel,
    val message: String
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isSelfApp: Boolean,
    val versionName: String,
    val icon: Drawable? = null
)

data class ScriptRecord(
    val id: Long,
    val name: String,
    val source: ScriptSource,
    val filePath: String,
    val sourceUrl: String?,
    val sizeBytes: Long,
    val downloadStatus: DownloadStatus,
    val lastError: String?,
    val isLoaded: Boolean,
    val updatedAtMs: Long
) {
    val formattedSize: String
        get() = when {
            sizeBytes < 1024L -> "$sizeBytes B"
            sizeBytes < 1024L * 1024L -> String.format("%.1f KB", sizeBytes / 1024.0)
            else -> String.format("%.2f MB", sizeBytes / (1024.0 * 1024.0))
        }
}

data class RuntimeSnapshot(
    val masterEnabled: Boolean = true,
    val status: ExecutionStatus = ExecutionStatus.STOPPED,
    val activeScriptId: Long? = null,
    val activeScriptName: String? = null,
    val statusMessage: String = "Sandbox idle",
    val lastError: String? = null,
    val overlayRunning: Boolean = false,
    val selectedPackage: String = "com.x140n.injector",
    val selectedAppLabel: String = "X140N Injector",
    val lastRunMatchCount: Int = 0
)
