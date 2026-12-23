package com.example.runtime

import android.content.Context
import com.example.data.DownloadStatus
import com.example.data.ExecutionStatus
import com.example.data.LogLevel
import com.example.data.RuntimeSnapshot
import com.example.data.SandboxLogEntry
import com.example.data.ScriptRecord
import com.example.data.ScriptRepository
import com.example.data.local.AppDatabase
import com.example.data.preferences.AppPreferences
import com.example.lua.LuaSandboxEngine
import com.example.lua.MockMemoryStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class X140NRuntimeController private constructor(context: Context) {
    private val appContext = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val database = AppDatabase.getInstance(appContext)
    val scriptRepository = ScriptRepository(appContext, database.scriptDao())
    val preferences = AppPreferences(appContext)
    val memoryStore = MockMemoryStore()
    private val luaEngine = LuaSandboxEngine(memoryStore)

    private val _runtime = MutableStateFlow(RuntimeSnapshot())
    val runtime: StateFlow<RuntimeSnapshot> = _runtime.asStateFlow()

    private val _scripts = MutableStateFlow<List<ScriptRecord>>(emptyList())
    val scripts: StateFlow<List<ScriptRecord>> = _scripts.asStateFlow()

    private val _logs = MutableStateFlow<List<SandboxLogEntry>>(emptyList())
    val logs: StateFlow<List<SandboxLogEntry>> = _logs.asStateFlow()

    private val logSeq = AtomicLong(1L)
    private val cancelFlag = AtomicBoolean(false)
    private var runJob: Job? = null

    init {
        scope.launch {
            val seededId = scriptRepository.ensureBuiltinsSeeded()
            if (seededId != null) {
                preferences.setActiveScriptId(seededId)
            }
        }
        scope.launch {
            preferences.prefs.collect { prefs ->
                _runtime.update { cur ->
                    val resolvedScriptName = _scripts.value
                        .firstOrNull { it.id == prefs.activeScriptId }?.name
                        ?: cur.activeScriptName
                    cur.copy(
                        masterEnabled = prefs.masterEnabled,
                        selectedPackage = prefs.selectedPackage,
                        selectedAppLabel = prefs.selectedAppLabel,
                        activeScriptId = prefs.activeScriptId,
                        activeScriptName = resolvedScriptName
                    )
                }
            }
        }
        scope.launch {
            scriptRepository.scripts.collect { list ->
                _scripts.value = list
                _runtime.update { cur ->
                    val active = list.firstOrNull { it.id == cur.activeScriptId }
                        ?: list.firstOrNull { it.isLoaded && it.downloadStatus == DownloadStatus.READY }
                    cur.copy(
                        activeScriptId = active?.id,
                        activeScriptName = active?.name
                    )
                }
            }
        }
        appendLog(LogLevel.INFO, "X140N mock sandbox initialized (${memoryStore.entries.value.size} slots).")
    }

    fun setOverlayRunning(running: Boolean) {
        _runtime.update { it.copy(overlayRunning = running) }
    }

    fun setMasterEnabled(enabled: Boolean) {
        scope.launch { preferences.setMasterEnabled(enabled) }
        _runtime.update {
            it.copy(
                masterEnabled = enabled,
                statusMessage = if (enabled) "Controller armed" else "Controller disarmed",
                lastError = if (enabled) it.lastError else null
            )
        }
        if (!enabled) {
            stopActiveScript("Stopped — controller turned OFF")
        } else {
            appendLog(LogLevel.INFO, "Master control toggled ON.")
        }
    }

    fun selectActiveScript(scriptId: Long) {
        val script = _scripts.value.firstOrNull { it.id == scriptId } ?: return
        scope.launch {
            preferences.setActiveScriptId(scriptId)
            if (!script.isLoaded && script.downloadStatus == DownloadStatus.READY) {
                scriptRepository.setLoaded(scriptId, true)
            }
        }
        _runtime.update {
            it.copy(
                activeScriptId = script.id,
                activeScriptName = script.name,
                statusMessage = "Selected ${script.name}",
                lastError = null
            )
        }
    }

    fun cycleLoadedScript() {
        val loaded = _scripts.value.filter { it.isLoaded && it.downloadStatus == DownloadStatus.READY }
        val pool = if (loaded.isNotEmpty()) loaded else _scripts.value.filter { it.downloadStatus == DownloadStatus.READY }
        if (pool.isEmpty()) {
            _runtime.update { it.copy(lastError = "No ready scripts available.") }
            return
        }
        val curIdx = pool.indexOfFirst { it.id == _runtime.value.activeScriptId }
        val next = pool[(curIdx + 1) % pool.size]
        selectActiveScript(next.id)
    }

    fun startActiveScript(overrideSource: String? = null, overrideName: String? = null) {
        val snapshot = _runtime.value
        if (!snapshot.masterEnabled) {
            _runtime.update {
                it.copy(
                    status = ExecutionStatus.ERROR,
                    statusMessage = "Enable ON/OFF toggle first",
                    lastError = "Controller is OFF. Toggle ON to run sandbox scripts."
                )
            }
            return
        }

        val targetScript = _scripts.value.firstOrNull { it.id == snapshot.activeScriptId }
            ?: _scripts.value.firstOrNull { it.isLoaded && it.downloadStatus == DownloadStatus.READY }

        if (overrideSource == null && targetScript == null) {
            _runtime.update {
                it.copy(
                    status = ExecutionStatus.ERROR,
                    statusMessage = "No script selected",
                    lastError = "Load or select a ready Lua script first."
                )
            }
            return
        }

        if (overrideSource == null && targetScript != null && targetScript.downloadStatus != DownloadStatus.READY) {
            val msg = targetScript.lastError ?: "Selected script is not ready (${targetScript.downloadStatus.label})."
            _runtime.update {
                it.copy(
                    status = ExecutionStatus.ERROR,
                    statusMessage = "Script unavailable",
                    lastError = msg
                )
            }
            return
        }

        runJob?.cancel()
        cancelFlag.set(false)

        val scriptLabel = overrideName ?: targetScript?.name ?: "script.lua"
        _runtime.update {
            it.copy(
                status = ExecutionStatus.RUNNING,
                activeScriptId = if (overrideSource == null) targetScript?.id else it.activeScriptId,
                activeScriptName = scriptLabel,
                statusMessage = "Running $scriptLabel",
                lastError = null
            )
        }
        appendLog(LogLevel.INFO, "--- START: $scriptLabel (target label: ${snapshot.selectedPackage}) ---")

        runJob = scope.launch(Dispatchers.Default) {
            val code = overrideSource ?: scriptRepository.readScriptContent(targetScript!!.id).getOrElse { err ->
                _runtime.update {
                    it.copy(
                        status = ExecutionStatus.ERROR,
                        statusMessage = "Read error",
                        lastError = err.message ?: "Unable to read script file."
                    )
                }
                appendLog(LogLevel.ERROR, "Read error: ${err.message}")
                return@launch
            }

            if (targetScript != null && overrideSource == null && !targetScript.isLoaded) {
                scriptRepository.setLoaded(targetScript.id, true)
            }

            val result = luaEngine.execute(
                source = code,
                targetPackage = snapshot.selectedPackage,
                targetAppLabel = snapshot.selectedAppLabel,
                isCancelled = { cancelFlag.get() },
                onLog = { level, msg -> appendLog(level, msg) }
            )

            if (result.success) {
                val summary = result.toastMessage ?: "Completed (${result.matchCount} match)"
                _runtime.update {
                    it.copy(
                        status = ExecutionStatus.COMPLETED,
                        statusMessage = summary.take(56),
                        lastError = null,
                        lastRunMatchCount = result.matchCount
                    )
                }
                appendLog(LogLevel.INFO, "--- DONE: ${result.stepsExecuted} ops, ${result.matchCount} match(es) ---")
            } else {
                val errMsg = result.errorMessage ?: "Script execution failed."
                _runtime.update {
                    it.copy(
                        status = ExecutionStatus.ERROR,
                        statusMessage = "Script error",
                        lastError = errMsg.take(120),
                        lastRunMatchCount = result.matchCount
                    )
                }
                appendLog(LogLevel.ERROR, "--- FAILED: $errMsg ---")
            }
        }
    }

    fun stopActiveScript(reason: String = "Stopped by user") {
        cancelFlag.set(true)
        runJob?.cancel()
        runJob = null
        _runtime.update {
            it.copy(
                status = ExecutionStatus.STOPPED,
                statusMessage = reason,
                lastError = null
            )
        }
        appendLog(LogLevel.WARN, reason)
    }

    fun selectTargetApp(packageName: String, label: String) {
        scope.launch { preferences.setSelectedApp(packageName, label) }
        _runtime.update {
            it.copy(
                selectedPackage = packageName,
                selectedAppLabel = label,
                statusMessage = "Target set: $label"
            )
        }
        appendLog(LogLevel.INFO, "Selected sandbox test target label: $label ($packageName)")
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun resetSandboxMemory() {
        memoryStore.resetAll()
        _runtime.update {
            it.copy(
                statusMessage = "Sandbox memory reset",
                lastRunMatchCount = 0
            )
        }
        appendLog(LogLevel.INFO, "Mock sandbox memory restored to factory defaults.")
    }

    fun appendLog(level: LogLevel, message: String) {
        val entry = SandboxLogEntry(
            id = logSeq.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            level = level,
            message = message
        )
        _logs.update { current -> (current + entry).takeLast(200) }
    }

    companion object {
        @Volatile
        private var instance: X140NRuntimeController? = null

        fun getInstance(context: Context): X140NRuntimeController {
            return instance ?: synchronized(this) {
                instance ?: X140NRuntimeController(context).also { instance = it }
            }
        }
    }
}
