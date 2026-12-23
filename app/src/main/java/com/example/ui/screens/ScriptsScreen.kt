package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DownloadStatus
import com.example.data.ScriptRecord
import com.example.data.ScriptSource
import com.example.ui.DownloadDialogState
import com.example.ui.components.CyberPanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.SignalBadge
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberTeal
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.OnNeonDark
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TacticalBorder

@Composable
fun ScriptsScreen(
    scripts: List<ScriptRecord>,
    activeScriptId: Long?,
    downloadDialog: DownloadDialogState,
    onImportSaf: () -> Unit,
    onOpenDownloadDialog: () -> Unit,
    onDismissDownloadDialog: () -> Unit,
    onDownloadUrlChange: (String) -> Unit,
    onDownloadNameChange: (String) -> Unit,
    onConfirmDownload: () -> Unit,
    onRetryDownload: (Long) -> Unit,
    onToggleLoaded: (ScriptRecord) -> Unit,
    onSelectAndRun: (ScriptRecord) -> Unit,
    onEditScript: (ScriptRecord) -> Unit,
    onDeleteScript: (ScriptRecord) -> Unit,
    onCreateNewScript: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showNewDialog by remember { mutableStateOf(false) }
    var newScriptName by remember { mutableStateOf("custom_test.lua") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Lua Script Manager",
                trailing = {
                    SignalBadge(label = "${scripts.size} TOTAL", color = CyberTeal)
                }
            )
            Spacer(modifier = Modifier.height(10.dp))

            // Primary Import & Download Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onImportSaf,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("import_saf_button"),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonGreen,
                        contentColor = OnNeonDark
                    )
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("IMPORT .LUA", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = onOpenDownloadDialog,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("download_https_button"),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, CyberTeal.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CyberTeal)
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("HTTPS URL", style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showNewDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("new_script_button"),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, TacticalBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("CREATE NEW SANDBOX SCRIPT", style = MaterialTheme.typography.labelLarge)
            }
        }

        if (scripts.isEmpty()) {
            item {
                CyberPanel {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Code,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No Lua scripts imported yet.",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Import via SAF or download from an HTTPS URL.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        items(scripts, key = { it.id }) { script ->
            val isActive = script.id == activeScriptId
            val statusColor = when (script.downloadStatus) {
                DownloadStatus.READY -> NeonGreen
                DownloadStatus.DOWNLOADING, DownloadStatus.PENDING -> SignalAmber
                DownloadStatus.FAILED -> AlertCrimson
            }

            CyberPanel(
                borderColor = when {
                    isActive -> NeonGreen
                    script.downloadStatus == DownloadStatus.FAILED -> AlertCrimson.copy(alpha = 0.7f)
                    else -> TacticalBorder
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = script.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isActive) NeonGreen else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SignalBadge(label = script.source.label, color = CyberTeal)
                            SignalBadge(label = script.downloadStatus.label, color = statusColor)
                            SignalBadge(label = script.formattedSize, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (script.isLoaded) {
                        SignalBadge(label = "LOADED", color = NeonGreen)
                    }
                }

                if (!script.sourceUrl.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = script.sourceUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!script.lastError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Error: ${script.lastError}",
                        style = MaterialTheme.typography.bodySmall,
                        color = AlertCrimson
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (script.downloadStatus == DownloadStatus.READY) {
                            OutlinedButton(
                                onClick = { onToggleLoaded(script) },
                                modifier = Modifier.height(40.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (script.isLoaded) SignalAmber.copy(alpha = 0.7f) else NeonGreen.copy(alpha = 0.7f)
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (script.isLoaded) SignalAmber else NeonGreen
                                )
                            ) {
                                Text(
                                    text = if (script.isLoaded) "UNLOAD" else "LOAD",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }

                            Button(
                                onClick = { onSelectAndRun(script) },
                                modifier = Modifier.height(40.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(6.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonGreen,
                                    contentColor = OnNeonDark
                                )
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("RUN", style = MaterialTheme.typography.labelSmall)
                            }
                        } else if (script.downloadStatus == DownloadStatus.FAILED && script.source == ScriptSource.HTTPS) {
                            OutlinedButton(
                                onClick = { onRetryDownload(script.id) },
                                modifier = Modifier.height(40.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, SignalAmber),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SignalAmber)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("RETRY", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (script.downloadStatus == DownloadStatus.READY) {
                            IconButton(
                                onClick = { onEditScript(script) },
                                modifier = Modifier.testTag("edit_script_${script.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit ${script.name}",
                                    tint = CyberTeal,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (script.source != ScriptSource.BUILTIN) {
                            IconButton(
                                onClick = { onDeleteScript(script) },
                                modifier = Modifier.testTag("delete_script_${script.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete ${script.name}",
                                    tint = AlertCrimson,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (downloadDialog.isOpen) {
        AlertDialog(
            onDismissRequest = { if (!downloadDialog.isDownloading) onDismissDownloadDialog() },
            title = {
                Text("Download Lua Script (HTTPS)", style = MaterialTheme.typography.titleLarge, color = NeonGreen)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Only verified HTTPS URLs are permitted (max 512 KB, private/local hosts blocked).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = downloadDialog.url,
                        onValueChange = onDownloadUrlChange,
                        label = { Text("HTTPS Script URL") },
                        placeholder = { Text("https://example.com/test.lua") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("https_url_input")
                    )
                    OutlinedTextField(
                        value = downloadDialog.customName,
                        onValueChange = onDownloadNameChange,
                        label = { Text("Save As (optional)") },
                        placeholder = { Text("remote_probe.lua") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (downloadDialog.error != null) {
                        Text(
                            text = downloadDialog.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = AlertCrimson
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmDownload,
                    enabled = !downloadDialog.isDownloading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonGreen,
                        contentColor = OnNeonDark
                    ),
                    modifier = Modifier.testTag("confirm_https_download_button")
                ) {
                    if (downloadDialog.isDownloading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = OnNeonDark)
                    } else {
                        Text("DOWNLOAD")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onDismissDownloadDialog,
                    enabled = !downloadDialog.isDownloading
                ) {
                    Text("CANCEL")
                }
            }
        )
    }

    if (showNewDialog) {
        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            title = {
                Text("New Sandbox Script", style = MaterialTheme.typography.titleLarge, color = NeonGreen)
            },
            text = {
                OutlinedTextField(
                    value = newScriptName,
                    onValueChange = { newScriptName = it },
                    label = { Text("Filename (.lua)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNewDialog = false
                        onCreateNewScript(newScriptName)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = OnNeonDark)
                ) {
                    Text("CREATE")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewDialog = false }) { Text("CANCEL") }
            }
        )
    }
}
