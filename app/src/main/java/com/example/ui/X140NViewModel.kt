package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.InstalledAppInfo
import com.example.data.InstalledAppsProvider
import com.example.data.MockMemoryEntry
import com.example.data.MockMemoryType
import com.example.data.RuntimeSnapshot
import com.example.data.SandboxLogEntry
import com.example.data.ScriptRecord
import com.example.data.network.HttpsUrlValidator
import com.example.runtime.X140NRuntimeController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditorUiState(
    val scriptId: Long? = null,
    val scriptName: String = "",
    val content: String = "",
    val isDirty: Boolean = false,
    val isLoading: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false
)

data class DownloadDialogState(
    val isOpen: Boolean = false,
    val url: String = "",
    val customName: String = "",
    val isDownloading: Boolean = false,
    val error: String? = null
)

class X140NViewModel(application: Application) : AndroidViewModel(application) {
    private val controller = X140NRuntimeController.getInstance(application)
    private val appsProvider = InstalledAppsProvider(application)

    val runtime: StateFlow<RuntimeSnapshot> = controller.runtime
    val scripts: StateFlow<List<ScriptRecord>> = controller.scripts
    val memoryEntries: StateFlow<List<MockMemoryEntry>> = controller.memoryStore.entries
    val memorySearchHits: StateFlow<List<Long>> = controller.memoryStore.lastSearchResults
    val logs: StateFlow<List<SandboxLogEntry>> = controller.logs

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _appsLoading = MutableStateFlow(false)
    val appsLoading: StateFlow<Boolean> = _appsLoading.asStateFlow()

    private val _editorState = MutableStateFlow(EditorUiState())
    val editorState: StateFlow<EditorUiState> = _editorState.asStateFlow()

    private val _downloadDialog = MutableStateFlow(DownloadDialogState())
    val downloadDialog: StateFlow<DownloadDialogState> = _downloadDialog.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        refreshInstalledApps()
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    private fun showSnackbar(msg: String) {
        _snackbarMessage.value = msg
    }

    fun setMasterEnabled(enabled: Boolean) = controller.setMasterEnabled(enabled)
    fun selectActiveScript(scriptId: Long) = controller.selectActiveScript(scriptId)
    fun startActiveScript() = controller.startActiveScript()
    fun stopActiveScript() = controller.stopActiveScript()
    fun clearLogs() = controller.clearLogs()
    fun resetSandboxMemory() {
        controller.resetSandboxMemory()
        showSnackbar("Sandbox memory restored to defaults")
    }

    fun selectTargetApp(app: InstalledAppInfo) {
        controller.selectTargetApp(app.packageName, app.label)
        showSnackbar("Test target set to ${app.label}")
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            _appsLoading.value = true
            _installedApps.value = appsProvider.loadLaunchableApps()
            _appsLoading.value = false
        }
    }

    fun importLocalScript(uri: Uri) {
        viewModelScope.launch {
            controller.scriptRepository.importFromSaf(uri)
                .onSuccess { record ->
                    controller.selectActiveScript(record.id)
                    showSnackbar("Imported ${record.name} (${record.formattedSize})")
                }
                .onFailure { err ->
                    showSnackbar("Import failed: ${err.message ?: "Unknown error"}")
                }
        }
    }

    fun openDownloadDialog() {
        viewModelScope.launch {
            val savedUrl = controller.preferences.prefs.first().lastHttpsUrl
            _downloadDialog.value = DownloadDialogState(
                isOpen = true,
                url = savedUrl
            )
        }
    }

    fun dismissDownloadDialog() {
        _downloadDialog.update { it.copy(isOpen = false, error = null) }
    }

    fun updateDownloadUrl(url: String) {
        _downloadDialog.update { it.copy(url = url, error = null) }
    }

    fun updateDownloadName(name: String) {
        _downloadDialog.update { it.copy(customName = name) }
    }

    fun confirmHttpsDownload() {
        val state = _downloadDialog.value
        val validationError = HttpsUrlValidator.validate(state.url)
        if (validationError != null) {
            _downloadDialog.update { it.copy(error = validationError) }
            return
        }
        viewModelScope.launch {
            _downloadDialog.update { it.copy(isDownloading = true, error = null) }
            controller.preferences.setLastHttpsUrl(state.url.trim())
            controller.scriptRepository.downloadFromHttps(
                url = state.url.trim(),
                customName = state.customName.takeIf { it.isNotBlank() }
            ).onSuccess { record ->
                _downloadDialog.value = DownloadDialogState(isOpen = false)
                controller.selectActiveScript(record.id)
                showSnackbar("Downloaded ${record.name} (${record.formattedSize})")
            }.onFailure { err ->
                _downloadDialog.update {
                    it.copy(
                        isDownloading = false,
                        error = err.message ?: "HTTPS download failed."
                    )
                }
            }
        }
    }

    fun retryDownload(scriptId: Long) {
        viewModelScope.launch {
            controller.scriptRepository.retryHttpsDownload(scriptId)
                .onSuccess { showSnackbar("Downloaded ${it.name}") }
                .onFailure { showSnackbar("Retry failed: ${it.message}") }
        }
    }

    fun toggleScriptLoaded(record: ScriptRecord) {
        viewModelScope.launch {
            val next = !record.isLoaded
            controller.scriptRepository.setLoaded(record.id, next)
            if (next) {
                controller.selectActiveScript(record.id)
                showSnackbar("Loaded ${record.name}")
            } else {
                showSnackbar("Unloaded ${record.name}")
            }
        }
    }

    fun deleteScript(record: ScriptRecord) {
        viewModelScope.launch {
            controller.scriptRepository.delete(record.id)
            showSnackbar("Deleted ${record.name}")
        }
    }

    fun createNewScript(name: String, onOpened: () -> Unit) {
        viewModelScope.launch {
            controller.scriptRepository.createBlankScript(name)
                .onSuccess { record ->
                    openScriptInEditor(record, onOpened)
                }
                .onFailure { err ->
                    showSnackbar("Create failed: ${err.message}")
                }
        }
    }

    fun openScriptInEditor(record: ScriptRecord, onOpened: () -> Unit) {
        viewModelScope.launch {
            _editorState.value = EditorUiState(
                scriptId = record.id,
                scriptName = record.name,
                isLoading = true
            )
            onOpened()
            controller.scriptRepository.readScriptContent(record.id)
                .onSuccess { text ->
                    _editorState.value = EditorUiState(
                        scriptId = record.id,
                        scriptName = record.name,
                        content = text,
                        isDirty = false,
                        isLoading = false
                    )
                }
                .onFailure { err ->
                    _editorState.value = EditorUiState(
                        scriptId = record.id,
                        scriptName = record.name,
                        isLoading = false,
                        message = err.message ?: "Unable to read script file.",
                        isError = true
                    )
                }
        }
    }

    fun updateEditorName(name: String) {
        _editorState.update { it.copy(scriptName = name, isDirty = true, message = null) }
    }

    fun updateEditorContent(content: String) {
        _editorState.update { it.copy(content = content, isDirty = true, message = null) }
    }

    fun insertEditorSnippet(snippet: String) {
        _editorState.update {
            val sep = if (it.content.isEmpty() || it.content.endsWith("\n")) "" else "\n"
            it.copy(content = it.content + sep + snippet + "\n", isDirty = true)
        }
    }

    fun saveEditorScript(andLoad: Boolean = false) {
        val state = _editorState.value
        val id = state.scriptId ?: return
        viewModelScope.launch {
            controller.scriptRepository.saveScriptContent(id, state.scriptName, state.content)
                .onSuccess { saved ->
                    if (andLoad) controller.selectActiveScript(saved.id)
                    _editorState.update {
                        it.copy(
                            scriptName = saved.name,
                            isDirty = false,
                            message = if (andLoad) "Saved & loaded into sandbox" else "Saved (${saved.formattedSize})",
                            isError = false
                        )
                    }
                }
                .onFailure { err ->
                    _editorState.update {
                        it.copy(
                            message = err.message ?: "Save failed.",
                            isError = true
                        )
                    }
                }
        }
    }

    fun runEditorScript() {
        val state = _editorState.value
        val id = state.scriptId
        if (id != null && state.isDirty) {
            saveEditorScript(andLoad = true)
        }
        controller.startActiveScript(
            overrideSource = state.content,
            overrideName = state.scriptName.ifBlank { "editor_draft.lua" }
        )
        _editorState.update {
            it.copy(
                message = "Dispatched to sandbox runner",
                isError = false
            )
        }
    }

    // Mock memory inspector actions
    fun searchMockMemory(value: String, type: MockMemoryType?) {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            controller.memoryStore.clearResults()
            return
        }
        val hits = controller.memoryStore.searchNumber(trimmed, type)
        showSnackbar("Sandbox search: ${hits.size} match(es)")
    }

    fun refineMockMemory(value: String, type: MockMemoryType?) {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return
        val hits = controller.memoryStore.refineNumber(trimmed, type)
        showSnackbar("Refined: ${hits.size} match(es)")
    }

    fun clearMockSearch() {
        controller.memoryStore.clearResults()
    }

    fun editMockMemoryValue(address: Long, newValue: String) {
        if (newValue.isBlank()) return
        controller.memoryStore.writeByAddress(address, newValue)
        showSnackbar("Updated 0x${address.toString(16).uppercase()}")
    }

    fun toggleMockMemoryFreeze(entry: MockMemoryEntry) {
        controller.memoryStore.setFrozen(entry.address, !entry.frozen)
    }

    fun setOverlayPermissionHint(granted: Boolean) {
        if (!granted) {
            showSnackbar("Grant 'Display over other apps' permission to launch the floating button.")
        }
    }
}
