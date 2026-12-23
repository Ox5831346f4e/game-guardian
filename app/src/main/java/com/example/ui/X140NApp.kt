package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.overlay.OverlayControlService
import com.example.ui.screens.ControlScreen
import com.example.ui.screens.SandboxScreen
import com.example.ui.screens.ScriptEditorScreen
import com.example.ui.screens.ScriptsScreen
import com.example.ui.screens.TargetAppScreen
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.NeonGreenContainer

enum class X140NTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    CONTROL("CONTROL", Icons.Filled.Tune, Icons.Outlined.Tune, "nav_control"),
    SCRIPTS("SCRIPTS", Icons.Filled.Code, Icons.Outlined.Code, "nav_scripts"),
    SANDBOX("SANDBOX", Icons.Filled.Memory, Icons.Outlined.Memory, "nav_sandbox"),
    TARGET("TARGET", Icons.Filled.Apps, Icons.Outlined.Apps, "nav_target")
}

@Composable
fun X140NApp(vm: X140NViewModel = viewModel()) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val runtime by vm.runtime.collectAsStateWithLifecycle()
    val scripts by vm.scripts.collectAsStateWithLifecycle()
    val memoryEntries by vm.memoryEntries.collectAsStateWithLifecycle()
    val memorySearchHits by vm.memorySearchHits.collectAsStateWithLifecycle()
    val logs by vm.logs.collectAsStateWithLifecycle()
    val installedApps by vm.installedApps.collectAsStateWithLifecycle()
    val appsLoading by vm.appsLoading.collectAsStateWithLifecycle()
    val editorState by vm.editorState.collectAsStateWithLifecycle()
    val downloadDialog by vm.downloadDialog.collectAsStateWithLifecycle()
    val snackbarMessage by vm.snackbarMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(X140NTab.CONTROL) }
    var isEditorOpen by remember { mutableStateOf(false) }

    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasNotificationPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    // Re-check permissions when returning from Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = Settings.canDrawOverlays(context)
                hasNotificationPermission =
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                        PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    val safImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            vm.importLocalScript(uri)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            vm.consumeSnackbar()
        }
    }

    fun requestOverlayPermission() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        runCatching { context.startActivity(intent) }
    }

    fun startOverlay() {
        if (!Settings.canDrawOverlays(context)) {
            hasOverlayPermission = false
            vm.setOverlayPermissionHint(false)
            requestOverlayPermission()
            return
        }
        OverlayControlService.start(context)
    }

    if (isEditorOpen) {
        ScriptEditorScreen(
            state = editorState,
            onNameChange = vm::updateEditorName,
            onContentChange = vm::updateEditorContent,
            onInsertSnippet = vm::insertEditorSnippet,
            onSave = { vm.saveEditorScript(andLoad = false) },
            onRun = vm::runEditorScript,
            onBack = { isEditorOpen = false }
        )
        return
    }

    // Secondary tabs return to CONTROL on back press
    BackHandler(enabled = currentTab != X140NTab.CONTROL) {
        currentTab = X140NTab.CONTROL
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        X140NTab.entries.forEach { tab ->
                            val selected = tab == currentTab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NeonGreen,
                                    selectedTextColor = NeonGreen,
                                    indicatorColor = NeonGreenContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        X140NTab.entries.forEach { tab ->
                            val selected = tab == currentTab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = NeonGreen,
                                    selectedTextColor = NeonGreen,
                                    indicatorColor = NeonGreenContainer
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        X140NTab.CONTROL -> ControlScreen(
                            runtime = runtime,
                            scripts = scripts,
                            hasOverlayPermission = hasOverlayPermission,
                            hasNotificationPermission = hasNotificationPermission,
                            onToggleMaster = vm::setMasterEnabled,
                            onStart = vm::startActiveScript,
                            onStop = vm::stopActiveScript,
                            onSelectScript = vm::selectActiveScript,
                            onOpenTargetPicker = { currentTab = X140NTab.TARGET },
                            onOpenScripts = { currentTab = X140NTab.SCRIPTS },
                            onOpenSandbox = { currentTab = X140NTab.SANDBOX },
                            onRequestOverlayPermission = ::requestOverlayPermission,
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onStartOverlayService = ::startOverlay,
                            onStopOverlayService = { OverlayControlService.stop(context) }
                        )
                        X140NTab.SCRIPTS -> ScriptsScreen(
                            scripts = scripts,
                            activeScriptId = runtime.activeScriptId,
                            downloadDialog = downloadDialog,
                            onImportSaf = {
                                safImportLauncher.launch(
                                    arrayOf("text/plain", "text/x-lua", "application/octet-stream", "*/*")
                                )
                            },
                            onOpenDownloadDialog = vm::openDownloadDialog,
                            onDismissDownloadDialog = vm::dismissDownloadDialog,
                            onDownloadUrlChange = vm::updateDownloadUrl,
                            onDownloadNameChange = vm::updateDownloadName,
                            onConfirmDownload = vm::confirmHttpsDownload,
                            onRetryDownload = vm::retryDownload,
                            onToggleLoaded = vm::toggleScriptLoaded,
                            onSelectAndRun = { script ->
                                vm.selectActiveScript(script.id)
                                vm.startActiveScript()
                            },
                            onEditScript = { script ->
                                vm.openScriptInEditor(script) { isEditorOpen = true }
                            },
                            onDeleteScript = vm::deleteScript,
                            onCreateNewScript = { name ->
                                vm.createNewScript(name) { isEditorOpen = true }
                            }
                        )
                        X140NTab.SANDBOX -> SandboxScreen(
                            entries = memoryEntries,
                            searchHits = memorySearchHits,
                            logs = logs,
                            onSearch = vm::searchMockMemory,
                            onRefine = vm::refineMockMemory,
                            onClearSearch = vm::clearMockSearch,
                            onEditValue = vm::editMockMemoryValue,
                            onToggleFreeze = vm::toggleMockMemoryFreeze,
                            onResetMemory = vm::resetSandboxMemory,
                            onClearLogs = vm::clearLogs
                        )
                        X140NTab.TARGET -> TargetAppScreen(
                            apps = installedApps,
                            isLoading = appsLoading,
                            selectedPackage = runtime.selectedPackage,
                            onSelectApp = vm::selectTargetApp,
                            onRefresh = vm::refreshInstalledApps
                        )
                    }
                }
            }
        }
    }
}
