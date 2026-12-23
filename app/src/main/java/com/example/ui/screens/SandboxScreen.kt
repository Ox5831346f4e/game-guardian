package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.LogLevel
import com.example.data.MockMemoryEntry
import com.example.data.MockMemoryType
import com.example.data.SandboxLogEntry
import com.example.ui.components.CyberPanel
import com.example.ui.components.SectionHeader
import com.example.ui.components.SignalBadge
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberTeal
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.OnNeonDark
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TacticalBorder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SandboxScreen(
    entries: List<MockMemoryEntry>,
    searchHits: List<Long>,
    logs: List<SandboxLogEntry>,
    onSearch: (String, MockMemoryType?) -> Unit,
    onRefine: (String, MockMemoryType?) -> Unit,
    onClearSearch: () -> Unit,
    onEditValue: (Long, String) -> Unit,
    onToggleFreeze: (MockMemoryEntry) -> Unit,
    onResetMemory: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Memory, 1 = Console Logs
    var searchQuery by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf<MockMemoryType?>(null) }
    var editingEntry by remember { mutableStateOf<MockMemoryEntry?>(null) }
    var editDraft by remember { mutableStateOf("") }

    val hitSet = remember(searchHits) { searchHits.toSet() }
    val visibleEntries = remember(entries, hitSet) {
        if (hitSet.isEmpty()) entries else entries.filter { it.address in hitSet }
    }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        SectionHeader(
            title = if (modeTab == 0) "Mock Memory Sandbox" else "Script Console Log",
            trailing = {
                SignalBadge(
                    label = if (modeTab == 0) "${visibleEntries.size} SLOTS" else "${logs.size} LINES",
                    color = if (modeTab == 0) NeonGreen else CyberTeal
                )
            }
        )
        Spacer(modifier = Modifier.height(10.dp))

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = modeTab == 0,
                onClick = { modeTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
                modifier = Modifier.testTag("sandbox_tab_memory")
            ) {
                Text("MOCK MEMORY", style = MaterialTheme.typography.labelLarge)
            }
            SegmentedButton(
                selected = modeTab == 1,
                onClick = { modeTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
                modifier = Modifier.testTag("sandbox_tab_console")
            ) {
                Text("CONSOLE LOGS", style = MaterialTheme.typography.labelLarge)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (modeTab == 0) {
            // Search & Refine Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search value (e.g. 100, 1.5)") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty() || searchHits.isNotEmpty()) {
                            IconButton(onClick = {
                                searchQuery = ""
                                onClearSearch()
                            }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sandbox_search_input")
                )
                IconButton(onClick = onResetMemory, modifier = Modifier.testTag("reset_sandbox_button")) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = "Reset sandbox memory",
                        tint = SignalAmber
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Type Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = selectedType == null,
                    onClick = { selectedType = null },
                    label = { Text("ALL", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NeonGreen.copy(alpha = 0.2f),
                        selectedLabelColor = NeonGreen
                    )
                )
                MockMemoryType.entries.forEach { t ->
                    FilterChip(
                        selected = selectedType == t,
                        onClick = { selectedType = t },
                        label = { Text(t.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CyberTeal.copy(alpha = 0.2f),
                            selectedLabelColor = CyberTeal
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onSearch(searchQuery, selectedType) },
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("sandbox_new_search_button"),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = OnNeonDark)
                ) {
                    Text("NEW SEARCH", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = { onRefine(searchQuery, selectedType) },
                    enabled = searchHits.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("sandbox_refine_button"),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, CyberTeal.copy(alpha = 0.7f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CyberTeal)
                ) {
                    Text("REFINE (${searchHits.size})", style = MaterialTheme.typography.labelLarge)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                items(visibleEntries, key = { it.address }) { entry ->
                    val modified = entry.value != entry.defaultValue
                    CyberPanel(
                        borderColor = when {
                            entry.frozen -> CyberTeal
                            modified -> NeonGreen
                            else -> TacticalBorder
                        },
                        modifier = Modifier.clickable {
                            editingEntry = entry
                            editDraft = entry.value
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = entry.addressHex,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CyberTeal,
                                        fontWeight = FontWeight.Bold
                                    )
                                    SignalBadge(label = entry.type.label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (entry.frozen) {
                                        SignalBadge(label = "FROZEN", color = CyberTeal, icon = Icons.Default.AcUnit)
                                    }
                                    if (modified) {
                                        SignalBadge(label = "EDITED", color = NeonGreen)
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${entry.label} · ${entry.category}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = entry.value,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = if (modified) NeonGreen else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "def: ${entry.defaultValue}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(
                                    onClick = { onToggleFreeze(entry) },
                                    modifier = Modifier.testTag("freeze_slot_${entry.addressHex}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AcUnit,
                                        contentDescription = "Toggle freeze for ${entry.label}",
                                        tint = if (entry.frozen) CyberTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Verbose internal Lua console output (kept strictly separate from compact floating overlay!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Isolated from floating overlay menu",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = onClearLogs,
                    modifier = Modifier.testTag("clear_logs_button")
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp), tint = AlertCrimson)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("CLEAR", color = AlertCrimson, style = MaterialTheme.typography.labelSmall)
                }
            }

            if (logs.isEmpty()) {
                CyberPanel {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("No console output yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(logs.asReversed(), key = { it.id }) { line ->
                        val color = when (line.level) {
                            LogLevel.INFO -> MaterialTheme.colorScheme.onSurface
                            LogLevel.TOAST -> NeonGreen
                            LogLevel.ALERT -> CyberTeal
                            LogLevel.WARN -> SignalAmber
                            LogLevel.ERROR -> AlertCrimson
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "[${timeFmt.format(Date(line.timestampMs))}] ",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "[${line.level.name}] ",
                                style = MaterialTheme.typography.bodySmall,
                                color = color,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = line.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = color,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }

    editingEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { editingEntry = null },
            title = {
                Text("Edit ${entry.label}", style = MaterialTheme.typography.titleLarge, color = NeonGreen)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${entry.addressHex} · ${entry.type.label} (Mock Sandbox)",
                        style = MaterialTheme.typography.bodySmall,
                        color = CyberTeal
                    )
                    OutlinedTextField(
                        value = editDraft,
                        onValueChange = { editDraft = it },
                        label = { Text("New Value") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEditValue(entry.address, editDraft)
                        editingEntry = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = OnNeonDark)
                ) {
                    Text("WRITE")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingEntry = null }) { Text("CANCEL") }
            }
        )
    }
}
