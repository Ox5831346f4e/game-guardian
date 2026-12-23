package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DownloadStatus
import com.example.data.ExecutionStatus
import com.example.data.RuntimeSnapshot
import com.example.data.ScriptRecord
import com.example.ui.components.CyberPanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.SignalBadge
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.AlertCrimsonContainer
import com.example.ui.theme.CyberTeal
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OnNeonDark
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TacticalBorder

@Composable
fun ControlScreen(
    runtime: RuntimeSnapshot,
    scripts: List<ScriptRecord>,
    hasOverlayPermission: Boolean,
    hasNotificationPermission: Boolean,
    onToggleMaster: (Boolean) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onSelectScript: (Long) -> Unit,
    onOpenTargetPicker: () -> Unit,
    onOpenScripts: () -> Unit,
    onOpenSandbox: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onStartOverlayService: () -> Unit,
    onStopOverlayService: () -> Unit,
    modifier: Modifier = Modifier
) {
    val readyScripts = remember(scripts) { scripts.filter { it.downloadStatus == DownloadStatus.READY } }
    var scriptMenuExpanded by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Telemetry Deck
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_cyber_banner_1797997192168),
                    contentDescription = stringResource(R.string.cd_hero_banner),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    ObsidianVoid.copy(alpha = 0.55f),
                                    ObsidianVoid.copy(alpha = 0.88f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_x140n_fg_1797997190766),
                                contentDescription = stringResource(R.string.cd_app_emblem),
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "X140N INJECTOR",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = NeonGreen
                                )
                                Text(
                                    text = "com.x140n.injector // SANDBOX v1.0",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        StatusPill(status = runtime.status, masterEnabled = runtime.masterEnabled)
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ENGINE STATUS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = runtime.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        SignalBadge(
                            label = "MOCK SANDBOX",
                            color = CyberTeal,
                            icon = Icons.Default.Security
                        )
                    }
                }
            }
        }

        // Error banner if present
        if (runtime.lastError != null) {
            item {
                CyberPanel(
                    borderColor = AlertCrimson,
                    containerColor = AlertCrimsonContainer
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = "Error",
                            tint = AlertCrimson,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = runtime.lastError,
                            style = MaterialTheme.typography.bodySmall,
                            color = AlertCrimson
                        )
                    }
                }
            }
        }

        // Primary Control Panel (ON/OFF + Script Selector + Start/Stop)
        item {
            SectionHeader(title = "Control Panel")
            Spacer(modifier = Modifier.height(8.dp))
            CyberPanel(
                showCornerTicks = true,
                borderColor = if (runtime.status == ExecutionStatus.RUNNING) NeonGreen else TacticalBorder
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Master Engine Toggle",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (runtime.masterEnabled) "Armed — ready to execute Lua in sandbox" else "Disarmed — execution locked",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = runtime.masterEnabled,
                        onCheckedChange = onToggleMaster,
                        modifier = Modifier.testTag("master_toggle_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = OnNeonDark,
                            checkedTrackColor = NeonGreen,
                            uncheckedBorderColor = TacticalBorder
                        )
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Active Script Selector
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { scriptMenuExpanded = true }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .testTag("active_script_selector"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Code,
                            contentDescription = "Selected script",
                            tint = NeonGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ACTIVE LUA SCRIPT",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = runtime.activeScriptName ?: "Tap to choose script",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    DropdownMenu(
                        expanded = scriptMenuExpanded,
                        onDismissRequest = { scriptMenuExpanded = false }
                    ) {
                        if (readyScripts.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("No ready scripts — open Scripts tab") },
                                onClick = {
                                    scriptMenuExpanded = false
                                    onOpenScripts()
                                }
                            )
                        } else {
                            readyScripts.forEach { script ->
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = script.name,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = script.formattedSize,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    onClick = {
                                        scriptMenuExpanded = false
                                        onSelectScript(script.id)
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Start / Stop Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onStart,
                        enabled = runtime.masterEnabled && runtime.status != ExecutionStatus.RUNNING,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("start_script_button"),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonGreen,
                            contentColor = OnNeonDark
                        )
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("START", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = onStop,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("stop_script_button"),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = AlertCrimson
                        )
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("STOP", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Floating Overlay Service Card
        item {
            SectionHeader(title = "Floating Overlay")
            Spacer(modifier = Modifier.height(8.dp))
            CyberPanel(
                borderColor = if (runtime.overlayRunning) NeonGreen.copy(alpha = 0.75f) else TacticalBorder
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.Layers,
                            contentDescription = "Floating overlay",
                            tint = if (runtime.overlayRunning) NeonGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Movable Floating Button",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (runtime.overlayRunning) "Foreground service active — compact menu ready" else "Stopped — launch overlay over apps",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    SignalBadge(
                        label = if (runtime.overlayRunning) "ACTIVE" else "IDLE",
                        color = if (runtime.overlayRunning) NeonGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Permission Checklist
                PermissionStatusRow(
                    label = "Overlay Permission (SYSTEM_ALERT_WINDOW)",
                    granted = hasOverlayPermission,
                    onGrantClick = onRequestOverlayPermission,
                    testTag = "grant_overlay_button"
                )
                Spacer(modifier = Modifier.height(6.dp))
                PermissionStatusRow(
                    label = "Foreground Notification Permission",
                    granted = hasNotificationPermission,
                    onGrantClick = onRequestNotificationPermission,
                    testTag = "grant_notification_button"
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (runtime.overlayRunning) {
                    OutlinedButton(
                        onClick = onStopOverlayService,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("stop_overlay_button"),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, AlertCrimson.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCrimson)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("STOP FLOATING OVERLAY", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    Button(
                        onClick = {
                            if (hasOverlayPermission) onStartOverlayService() else onRequestOverlayPermission()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("launch_overlay_button"),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (hasOverlayPermission) NeonGreen else SignalAmber,
                            contentColor = OnNeonDark
                        )
                    ) {
                        Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (hasOverlayPermission) "LAUNCH FLOATING OVERLAY" else "ENABLE OVERLAY PERMISSION",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        // Quick Telemetry Cards (Target App + Sandbox Snapshot)
        item {
            SectionHeader(title = "Active Session")
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CyberPanel(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenTargetPicker() }
                        .testTag("target_summary_card")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Apps, contentDescription = null, tint = CyberTeal, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("TARGET APP", style = MaterialTheme.typography.labelSmall, color = CyberTeal)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = runtime.selectedAppLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = runtime.selectedPackage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                CyberPanel(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenSandbox() }
                        .testTag("sandbox_summary_card")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = NeonGreen, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("SANDBOX HITS", style = MaterialTheme.typography.labelSmall, color = NeonGreen)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${runtime.lastRunMatchCount} MATCHES",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${scripts.count { it.isLoaded }} script(s) loaded",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Safety Notice Footer
        item {
            CyberPanel(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = CyberTeal,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.sandbox_disclaimer),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    onGrantClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(enabled = !granted) { onGrantClick() }
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = if (granted) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = if (granted) NeonGreen else SignalAmber,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = if (granted) "GRANTED" else "GRANT",
            style = MaterialTheme.typography.labelSmall,
            color = if (granted) NeonGreen else SignalAmber
        )
    }
}
