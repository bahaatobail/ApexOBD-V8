package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.CUSTOM_PID_PRESETS
import com.example.domain.model.CustomPid
import com.example.domain.model.ObdConnectionState
import com.example.ui.components.CockpitTopBar
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.CockpitGlassBorder
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.UUID

/**
 * OBD Fusion / Torque Pro-style Custom PID Builder & Live Tester.
 * Add custom hex commands + math formulas using A, B, C, D bytes and test them live.
 */
@Composable
fun CustomPidsScreen(
    connection: ObdConnectionState,
    customPids: List<CustomPid>,
    onAddPid: (CustomPid) -> Unit,
    onDeletePid: (String) -> Unit,
    onTestPid: (CustomPid) -> Unit,
    onBack: () -> Unit,
    onGoHome: () -> Unit,
    onOpenGarage: () -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var showPresetsDialog by remember { mutableStateOf(false) }

    if (showAddDialog) {
        AddCustomPidDialog(
            onDismiss = { showAddDialog = false },
            onSave = {
                showAddDialog = false
                onAddPid(it)
            }
        )
    }

    if (showPresetsDialog) {
        AlertDialog(
            onDismissRequest = { showPresetsDialog = false },
            containerColor = CockpitSurface,
            title = { Text("Popular PID Presets", color = TextPrimary) },
            text = {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(CUSTOM_PID_PRESETS, key = { it.id }) { preset ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    onAddPid(preset.copy(id = UUID.randomUUID().toString()))
                                    showPresetsDialog = false
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = CockpitVoid,
                            border = BorderStroke(1.dp, CockpitGlassBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(preset.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                                    StatusPill(preset.command, NeonCyan, leadingDot = false)
                                }
                                Text("Formula: ${preset.formula}  ·  Unit: ${preset.unit}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPresetsDialog = false }) {
                    Text("CLOSE", color = NeonCyan, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitVoid)
    ) {
        CockpitTopBar(
            title = "Custom PIDs",
            subtitle = "Build & test custom hex commands with formulas",
            connection = connection,
            onConnectionClick = onOpenGarage,
            onHomeClick = onGoHome
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onBack),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Menu", tint = NeonCyan, modifier = Modifier.size(18.dp))
                    Text("BACK TO MENU", style = MaterialTheme.typography.labelLarge, color = NeonCyan)
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { showAddDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("add_custom_pid_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = CockpitVoid, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("NEW PID", color = CockpitVoid, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { showPresetsDialog = true },
                        border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonEmerald),
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("preset_pids_button")
                    ) {
                        Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("PRESETS", fontWeight = FontWeight.Bold)
                    }
                }
            }

            items(customPids, key = { it.id }) { pid ->
                GlassCard(
                    borderColor = if (pid.lastValue != "—" && pid.lastValue != "ERR" && pid.lastValue != "N/A") {
                        NeonEmerald.copy(alpha = 0.45f)
                    } else {
                        CockpitGlassBorder
                    },
                    contentPadding = 14.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(pid.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                            Text("CMD ${pid.command}  ·  ${pid.formula}", style = MaterialTheme.typography.bodySmall, color = TextSecondary, fontFamily = JetBrainsMonoFontFamily)
                        }
                        Text(
                            text = if (pid.lastValue == "—") "—" else "${pid.lastValue} ${pid.unit}".trim(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            color = when (pid.lastValue) {
                                "—" -> TextMuted
                                "ERR", "N/A" -> NeonAmber
                                else -> NeonCyan
                            }
                        )
                    }
                    if (pid.lastRawHex.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text("RX: ${pid.lastRawHex}", style = MaterialTheme.typography.labelSmall, color = TextMuted, fontFamily = JetBrainsMonoFontFamily)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { onTestPid(pid) },
                            enabled = !pid.isTesting,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald.copy(alpha = 0.2f)),
                            border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.7f)),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            if (pid.isTesting) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = NeonEmerald)
                            } else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Test PID", tint = NeonEmerald, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(if (pid.isTesting) "TESTING..." else "TEST LIVE", color = NeonEmerald, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = { onDeletePid(pid.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${pid.name}", tint = NeonAmber)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun AddCustomPidDialog(
    onDismiss: () -> Unit,
    onSave: (CustomPid) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var command by remember { mutableStateOf("015C") }
    var formula by remember { mutableStateOf("A-40") }
    var unit by remember { mutableStateOf("°C") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CockpitSurface,
        title = { Text("Add Custom PID", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Sensor Name") },
                    placeholder = { Text("e.g. Transmission Fluid Temp") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonCyan, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                )
                OutlinedTextField(
                    value = command,
                    onValueChange = { command = it.uppercase().filter { ch -> ch.isLetterOrDigit() || ch == ' ' }.take(8) },
                    label = { Text("OBD Hex Command") },
                    placeholder = { Text("e.g. 015C or 2101") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonCyan, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                )
                OutlinedTextField(
                    value = formula,
                    onValueChange = { formula = it },
                    label = { Text("Formula (uses A, B, C, D)") },
                    placeholder = { Text("e.g. ((A*256)+B)/1000") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonCyan, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it.take(8) },
                    label = { Text("Unit") },
                    placeholder = { Text("e.g. °C, %, V, kPa") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonCyan, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && command.isNotBlank() && formula.isNotBlank()) {
                        onSave(
                            CustomPid(
                                id = UUID.randomUUID().toString(),
                                name = name.trim(),
                                command = command.replace(" ", "").uppercase(),
                                formula = formula.trim(),
                                unit = unit.trim()
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan)
            ) {
                Text("SAVE", color = CockpitVoid, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = TextSecondary)
            }
        }
    )
}
