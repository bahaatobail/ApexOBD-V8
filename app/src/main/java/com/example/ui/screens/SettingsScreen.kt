package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppLogSummary
import com.example.data.DiagHistorySummary
import com.example.domain.model.AppSettings
import com.example.domain.model.BackgroundRefreshMode
import com.example.domain.model.ObdConnectionState
import com.example.domain.model.PollingSpeed
import com.example.domain.model.TextScaleOption
import com.example.domain.model.UnitSystem
import com.example.ui.components.CockpitTopBar
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackInactive

/**
 * Dedicated Settings menu featuring Demo Simulator toggle (off by default),
 * eye-comfort text controls, units, battery & background refresh,
 * continuous diagnostic history export, and App Error & Event Log.
 */
@Composable
fun SettingsScreen(
    connection: ObdConnectionState,
    settings: AppSettings,
    appLogSummary: AppLogSummary,
    diagHistorySummary: DiagHistorySummary,
    onUpdateSettings: (AppSettings) -> Unit,
    onToggleDemoMode: (Boolean) -> Unit,
    onGetUnifiedLogLines: () -> List<String>,
    onSaveUnifiedLog: () -> Result<java.io.File>,
    onShareUnifiedLog: () -> Unit,
    onClearUnifiedLog: () -> Unit,
    onClearCharts: () -> Unit,
    onResetGaugeLayout: () -> Unit,
    onExportAiDiagMarkdown: () -> Unit,
    onClearDiagHistory: () -> Unit,
    onBack: () -> Unit,
    onGoHome: () -> Unit,
    onOpenGarage: () -> Unit
) {
    var showUnifiedLogDialog by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var unifiedLogLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var saveResultText by remember { mutableStateOf<String?>(null) }

    if (showUnifiedLogDialog) {
        AlertDialog(
            onDismissRequest = { showUnifiedLogDialog = false },
            containerColor = CockpitSurface,
            title = {
                Text(
                    "ApexOBD Unified Log (${unifiedLogLines.size} lines)",
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                if (unifiedLogLines.isEmpty()) {
                    Text("No log entries yet.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(unifiedLogLines) { line ->
                            val color = when {
                                line.contains("[APP]") -> NeonCyan
                                line.contains("[DIAG]") -> NeonAmber
                                line.contains("[OBD]") -> NeonEmerald
                                else -> TextSecondary
                            }
                            Text(
                                text = line,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                color = color
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnifiedLogDialog = false
                        onShareUnifiedLog()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan)
                ) {
                    Text("SHARE", color = CockpitVoid, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnifiedLogDialog = false }) {
                    Text("CLOSE", color = TextSecondary)
                }
            }
        )
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            containerColor = CockpitSurface,
            title = { Text("Clear All Logs?", color = TextPrimary, style = MaterialTheme.typography.titleMedium) },
            text = { Text("Are you sure you want to clear app logs, terminal logs, and diagnostic history? Saved trips will be preserved.", color = TextSecondary, style = MaterialTheme.typography.bodySmall) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirmDialog = false
                        onClearUnifiedLog()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = com.example.ui.theme.NeonCrimson)
                ) {
                    Text("CLEAR", color = CockpitVoid, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("CANCEL", color = TextSecondary)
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
            title = "Settings",
            subtitle = "Demo mode, logs, units & battery comfort",
            connection = connection,
            onConnectionClick = onOpenGarage,
            onHomeClick = onGoHome
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                    Text("BACK TO MENU", style = MaterialTheme.typography.labelLarge, color = NeonCyan, maxLines = 1, softWrap = false)
                }
            }

            // Demo Simulator Mode (OFF by default — user turns it on only when previewing)
            item {
                GlassCard(
                    borderColor = if (settings.demoModeEnabled) NeonAmber.copy(alpha = 0.55f) else NeonCyan.copy(alpha = 0.35f),
                    contentPadding = 16.dp
                ) {
                    SettingSectionTitle(
                        "Demo Simulator Mode",
                        Icons.Rounded.PlayCircleOutline,
                        "Off by default so the app waits for your real car adapter"
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingSwitchRow(
                        title = "Enable Demo Simulator",
                        subtitle = if (settings.demoModeEnabled) {
                            "Active — showing simulated live engine data"
                        } else {
                            "Turn on anytime to preview gauges without a car adapter"
                        },
                        checked = settings.demoModeEnabled,
                        onCheckedChange = onToggleDemoMode
                    )
                }
            }

            // Speedometer Calibration (Match car speedometer)
            item {
                GlassCard(
                    borderColor = NeonCyan.copy(alpha = 0.35f),
                    contentPadding = 16.dp
                ) {
                    SettingSectionTitle(
                        "Speedometer Calibration",
                        Icons.Rounded.Speed,
                        "Adjust live speed display to match your car dashboard"
                    )
                    Spacer(Modifier.height(8.dp))
                    SettingSwitchRow(
                        title = "Match car speedometer (+5 km/h)",
                        subtitle = if (settings.matchCarSpeedometer) {
                            "Active — adding +5 km/h to live speed displays (when speed > 0)"
                        } else {
                            "Off — showing raw OBD-II vehicle speed"
                        },
                        checked = settings.matchCarSpeedometer,
                        onCheckedChange = { checked ->
                            onUpdateSettings(settings.copy(matchCarSpeedometer = checked))
                        }
                    )
                }
            }

            // ApexOBD Unified Log (Part 4)
            item {
                GlassCard(
                    borderColor = NeonCyan.copy(alpha = 0.5f),
                    contentPadding = 16.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.BugReport, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(22.dp))
                            Column {
                                Text("ApexOBD Unified Log", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text("Merged App, Diagnostic, OBD Terminal & Trip Summary log", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    }
                    if (!saveResultText.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = saveResultText.orEmpty(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = NeonEmerald
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                unifiedLogLines = onGetUnifiedLogLines()
                                showUnifiedLogDialog = true
                            },
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("view_unified_log_button")
                        ) {
                            Text("VIEW", maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                val res = onSaveUnifiedLog()
                                saveResultText = res.fold(
                                    onSuccess = { "Saved to:\n${it.absolutePath}" },
                                    onFailure = { "Error: ${it.message}" }
                                )
                            },
                            border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonEmerald),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("save_unified_log_button")
                        ) {
                            Text("SAVE", maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = onShareUnifiedLog,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("share_unified_log_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = CockpitVoid, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("SHARE", color = CockpitVoid, maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { showClearConfirmDialog = true },
                            border = BorderStroke(1.dp, NeonAmber.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonAmber),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("CLEAR", maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Continuous Diagnostic History Management
            item {
                GlassCard(borderColor = NeonEmerald.copy(alpha = 0.4f), contentPadding = 16.dp) {
                    SettingSectionTitle(
                        "Continuous Diagnostic Record",
                        Icons.Rounded.AutoAwesome,
                        "${diagHistorySummary.totalRecords} records · ${diagHistorySummary.totalScans} scans · ${diagHistorySummary.totalAnomalies} anomalies"
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onExportAiDiagMarkdown,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald),
                            modifier = Modifier.weight(1.3f).height(48.dp)
                        ) {
                            Text("AI REPORT (.MD)", color = CockpitVoid, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onClearDiagHistory,
                            border = BorderStroke(1.dp, NeonAmber.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonAmber),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("CLEAR", maxLines = 1, softWrap = false, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Text Size Control (45+ friendly)
            item {
                GlassCard(borderColor = NeonCyan.copy(alpha = 0.35f), contentPadding = 16.dp) {
                    SettingSectionTitle("Display Text Size", Icons.Rounded.TextFields, "Instant clarity across every screen")
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextScaleOption.entries.forEach { option ->
                            val selected = settings.textScale == option
                            OptionSelectRow(
                                label = option.label,
                                subtitle = option.subtitle,
                                selected = selected,
                                onClick = { onUpdateSettings(settings.copy(textScale = option)) },
                                testTag = "text_scale_${option.name.lowercase()}"
                            )
                        }
                    }
                }
            }

            // Units System (Metric vs Imperial)
            item {
                GlassCard(borderColor = NeonEmerald.copy(alpha = 0.35f), contentPadding = 16.dp) {
                    SettingSectionTitle("Measurement Units", Icons.Rounded.Straighten, "Applies to gauges, sensors & speed")
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        UnitSystem.entries.forEach { unit ->
                            OptionSelectRow(
                                label = unit.label,
                                subtitle = if (unit == UnitSystem.METRIC) "Recommended for Europe / Middle East / Asia" else "Recommended for US / UK",
                                selected = settings.unitSystem == unit,
                                onClick = { onUpdateSettings(settings.copy(unitSystem = unit)) },
                                testTag = "unit_${unit.name.lowercase()}"
                            )
                        }
                    }
                }
            }

            // Live Polling Speed
            item {
                GlassCard(borderColor = NeonAmber.copy(alpha = 0.35f), contentPadding = 16.dp) {
                    SettingSectionTitle("OBD-II Polling Speed", Icons.Rounded.Speed, "Choose Balanced or Eco Saver for best battery")
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PollingSpeed.entries.forEach { speed ->
                            OptionSelectRow(
                                label = "${speed.label} (${speed.delayMs} ms)",
                                subtitle = speed.subtitle,
                                selected = settings.pollingSpeed == speed,
                                onClick = { onUpdateSettings(settings.copy(pollingSpeed = speed)) },
                                testTag = "poll_${speed.name.lowercase()}"
                            )
                        }
                    }
                }
            }

            // Battery & Background Refresh (instant resume from Google Maps)
            item {
                GlassCard(borderColor = NeonEmerald.copy(alpha = 0.4f), contentPadding = 16.dp) {
                    SettingSectionTitle(
                        "Battery & Background Refresh",
                        Icons.Rounded.BatterySaver,
                        "Keeps link alive while using Maps for instant return"
                    )
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BackgroundRefreshMode.entries.forEach { mode ->
                            OptionSelectRow(
                                label = mode.label,
                                subtitle = mode.subtitle,
                                selected = settings.backgroundRefreshMode == mode,
                                onClick = { onUpdateSettings(settings.copy(backgroundRefreshMode = mode)) },
                                testTag = "bg_refresh_${mode.name.lowercase()}"
                            )
                        }
                    }
                }
            }

            // Behavior Toggles
            item {
                GlassCard(contentPadding = 16.dp) {
                    SettingSectionTitle("Connection & Safety", Icons.Rounded.Tune, "Comfort & stability while driving")
                    Spacer(Modifier.height(8.dp))
                    SettingSwitchRow(
                        title = "Auto-Reconnect on Drop",
                        subtitle = "Retry up to 3 times if Bluetooth drops",
                        checked = settings.autoReconnect,
                        onCheckedChange = { onUpdateSettings(settings.copy(autoReconnect = it)) }
                    )
                    SettingSwitchRow(
                        title = "Keep Screen Awake",
                        subtitle = "Prevent screen sleep while monitoring live gauges",
                        checked = settings.keepScreenOn,
                        onCheckedChange = { onUpdateSettings(settings.copy(keepScreenOn = it)) }
                    )
                    SettingSwitchRow(
                        title = "Skip Unsupported PIDs",
                        subtitle = "Stop polling sensors that return NO DATA 3 times",
                        checked = settings.autoSkipUnsupportedPids,
                        onCheckedChange = { onUpdateSettings(settings.copy(autoSkipUnsupportedPids = it)) }
                    )
                    SettingSwitchRow(
                        title = "Shift-Up Visual Alert",
                        subtitle = "Highlight tachometer in warm gold near shift RPM",
                        checked = settings.shiftAlertEnabled,
                        onCheckedChange = { onUpdateSettings(settings.copy(shiftAlertEnabled = it)) }
                    )
                }
            }

            // Maintenance Actions
            item {
                GlassCard(contentPadding = 16.dp) {
                    Text("Display Maintenance", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onClearCharts,
                            border = BorderStroke(1.dp, NeonAmber.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonAmber),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Clear Charts", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        Button(
                            onClick = onResetGaugeLayout,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = CockpitVoid, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Reset Grid", color = CockpitVoid, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SettingSectionTitle(title: String, icon: ImageVector, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

@Composable
private fun OptionSelectRow(
    label: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag(testTag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) NeonCyan.copy(alpha = 0.16f) else CockpitSurface,
        border = BorderStroke(1.5.dp, if (selected) NeonCyan else TrackInactive)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = if (selected) NeonCyan else TextPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .background(
                        color = if (selected) NeonCyan else TrackInactive,
                        shape = RoundedCornerShape(999.dp)
                    )
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CockpitVoid,
                checkedTrackColor = NeonEmerald,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = TrackInactive
            )
        )
    }
}
