package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.EditorUiState
import com.example.ui.components.SignalBadge
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberTeal
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.OnNeonDark
import com.example.ui.theme.TacticalBorder

@Composable
fun ScriptEditorScreen(
    state: EditorUiState,
    onNameChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onInsertSnippet: (String) -> Unit,
    onSave: () -> Unit,
    onRun: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val snippets = listOf(
        "search" to "gg.searchNumber(100, gg.TYPE_DWORD)",
        "refine" to "gg.refineNumber(100, gg.TYPE_DWORD)",
        "editAll" to "gg.editAll(999, gg.TYPE_DWORD)",
        "mem.write" to "mem.write(\"0x1000A004\", 500)",
        "mem.freeze" to "mem.freeze(\"0x1000A030\", true)",
        "toast" to "gg.toast(\"Sandbox updated\")"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // Editor Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to Scripts",
                    tint = NeonGreen
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "LUA SCRIPT EDITOR",
                    style = MaterialTheme.typography.titleMedium,
                    color = NeonGreen
                )
                Text(
                    text = "Dedicated workspace — isolated from floating control",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (state.isDirty) {
                SignalBadge(label = "UNSAVED", color = CyberTeal)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = state.scriptName,
            onValueChange = onNameChange,
            label = { Text("Script Name") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("editor_name_input")
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Quick API Snippet Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            snippets.forEach { (label, code) ->
                AssistChip(
                    onClick = { onInsertSnippet(code) },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    colors = AssistChipDefaults.assistChipColors(
                        labelColor = CyberTeal,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    border = BorderStroke(1.dp, TacticalBorder)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Code Editor Canvas with Line Number Gutter
        if (state.isLoading) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = NeonGreen)
            }
        } else {
            val scrollState = rememberScrollState()
            val lineCount = state.content.count { it == '\n' } + 1
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .verticalScroll(scrollState)
                    .padding(10.dp)
            ) {
                val gutterText = (1..lineCount).joinToString("\n")
                Text(
                    text = gutterText,
                    style = TextStyle(
                        fontFamily = MonoFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 19.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.padding(end = 10.dp)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height((lineCount * 19).dp)
                        .background(TacticalBorder)
                )
                Spacer(modifier = Modifier.width(10.dp))
                BasicTextField(
                    value = state.content,
                    onValueChange = onContentChange,
                    textStyle = TextStyle(
                        fontFamily = MonoFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(NeonGreen),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_code_input")
                )
            }
        }

        if (state.message != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = state.message,
                style = MaterialTheme.typography.bodySmall,
                color = if (state.isError) AlertCrimson else NeonGreen
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onSave,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("editor_save_button"),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, CyberTeal),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = CyberTeal)
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("SAVE", style = MaterialTheme.typography.labelLarge)
            }

            Button(
                onClick = onRun,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("editor_run_button"),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = OnNeonDark)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("RUN SANDBOX", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
