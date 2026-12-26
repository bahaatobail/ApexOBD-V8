package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AppSettings
import com.example.domain.model.DiagScanState
import com.example.domain.model.DiagnosticFilter
import com.example.domain.model.DtcRecord
import com.example.domain.model.DtcSeverity
import com.example.domain.model.EcuTarget
import com.example.domain.model.FreezeFrame
import com.example.domain.model.Mode06Result
import com.example.domain.model.ConnectionStatus
import com.example.domain.model.ObdConnectionState
import com.example.domain.model.ReadinessMonitor
import com.example.domain.model.TelemetrySnapshot
import com.example.domain.model.TransportType
import com.example.domain.model.UnitSystem
import com.example.domain.model.VehicleCatalog
import com.example.obd.DtcDictionary
import com.example.ui.components.CockpitTopBar
import com.example.ui.components.EmptyHintCard
import com.example.ui.components.GlassCard
import com.example.ui.components.MetricChipRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.CockpitGlassBorder
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitSurfaceElevated
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackInactive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsScreen(
    connection: ObdConnectionState,
    telemetry: TelemetrySnapshot = TelemetrySnapshot(),
    settings: AppSettings = AppSettings(),
    dtcs: List<DtcRecord>,
    freezeFrame: FreezeFrame?,
    readiness: List<ReadinessMonitor>,
    mode06: List<Mode06Result>,
    scanState: DiagScanState,
    onSelectEcu: (EcuTarget) -> Unit,
    onRefresh: () -> Unit,
    onClearDtcs: () -> Unit,
    onInjectFault: () -> Unit,
    onExportPdfReport: () -> Unit = {},
    onGoHome: () -> Unit,
    onOpenGarage: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf(DiagnosticFilter.ALL) }
    var filterMenuExpanded by remember { mutableStateOf(false) }

    // Collapsible dropdown section states
    var expandDtcs by remember { mutableStateOf(true) }
    var expandFreeze by remember { mutableStateOf(false) }
    var expandReadiness by remember { mutableStateOf(false) }
    var expandMode06 by remember { mutableStateOf(false) }
    var lookupQuery by remember { mutableStateOf("") }

    var showClearDialog by remember { mutableStateOf(false) }
    val imperial = settings.unitSystem == UnitSystem.IMPERIAL
    val activePidCount = telemetry.updatedPids.size
    val totalCatalogPids = VehicleCatalog.SENSOR_CATALOG.size

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = CockpitSurface,
            title = { Text("Clear Trouble Codes (Mode $04)?", color = TextPrimary) },
            text = {
                Text(
                    "This clears stored (Mode $03) and pending (Mode $07) DTCs, resets Freeze Frame data, and resets I/M readiness monitors. Permanent codes (Mode $0A) remain until the ECU verifies the repair.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDialog = false
                        onClearDtcs()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCrimson),
                    modifier = Modifier.testTag("confirm_clear_dtc_button")
                ) {
                    Text("CLEAR CODES", color = CockpitVoid, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("CANCEL", color = TextSecondary)
                }
            }
        )
    }

    val passCount = mode06.count { it.passed }
    val failCount = mode06.count { !it.passed }
    val supportedReadiness = readiness.filter { it.supported }
    val readyCount = supportedReadiness.count { it.complete }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitVoid)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isLandscape = maxWidth > maxHeight
            Column(modifier = Modifier.fillMaxSize()) {
                CockpitTopBar(
                    title = "Diagnostics",
                    subtitle = "Multi-ECU Scanner",
                    connection = connection,
                    onConnectionClick = onOpenGarage,
                    onHomeClick = onGoHome,
                    compact = isLandscape
                )

                val controlsContent: @Composable () -> Unit = {
                    // ECU Header Selector (0x7E8 ECM / 0x7E9 TCM / 0x7EA SCM)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (isLandscape) 8.dp else 16.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EcuTarget.entries.forEach { ecu ->
                            val active = connection.activeEcu == ecu
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("ecu_chip_${ecu.shortName.lowercase()}")
                                    .clickable { onSelectEcu(ecu) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) NeonCyan.copy(alpha = 0.16f) else CockpitSurface,
                                border = BorderStroke(1.dp, if (active) NeonCyan else TrackInactive)
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.Memory,
                                        contentDescription = ecu.fullName,
                                        tint = if (active) NeonCyan else TextMuted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        if (isLandscape) ecu.shortName else "${ecu.shortName} 0x${ecu.headerHex}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 12.sp,
                                        color = if (active) NeonCyan else TextSecondary,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

        // Dropdown Filter Box (clean diagnostic test picker)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("diag_filter_dropdown")
                    .clickable { filterMenuExpanded = true },
                shape = RoundedCornerShape(14.dp),
                color = CockpitSurfaceElevated,
                border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "VIEW DIAGNOSTIC CATEGORY",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            fontSize = 10.sp
                        )
                        Text(
                            selectedFilter.label,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = NeonCyan
                        )
                        Text(
                            selectedFilter.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Icon(
                        Icons.Rounded.ArrowDropDown,
                        contentDescription = "Choose diagnostic category",
                        tint = NeonCyan,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = filterMenuExpanded,
                onDismissRequest = { filterMenuExpanded = false },
                containerColor = CockpitSurfaceElevated
            ) {
                DiagnosticFilter.entries.forEach { option ->
                    val badge = when (option) {
                        DiagnosticFilter.ALL -> "${dtcs.size} DTC · $readyCount/${supportedReadiness.size} IM"
                        DiagnosticFilter.DTCS -> "${dtcs.size} found"
                        DiagnosticFilter.FREEZE_FRAME -> if (freezeFrame != null) freezeFrame.dtcCode else "Empty"
                        DiagnosticFilter.READINESS -> "$readyCount/${supportedReadiness.size} ready"
                        DiagnosticFilter.MODE_06 -> "$passCount pass / $failCount fail"
                    }
                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        option.label,
                                        color = if (selectedFilter == option) NeonCyan else TextPrimary,
                                        fontWeight = if (selectedFilter == option) FontWeight.Bold else FontWeight.Medium
                                    )
                                    Text(
                                        badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                            }
                        },
                        onClick = {
                            selectedFilter = option
                            filterMenuExpanded = false
                            when (option) {
                                DiagnosticFilter.DTCS -> expandDtcs = true
                                DiagnosticFilter.FREEZE_FRAME -> expandFreeze = true
                                DiagnosticFilter.READINESS -> expandReadiness = true
                                DiagnosticFilter.MODE_06 -> expandMode06 = true
                                DiagnosticFilter.ALL -> Unit
                            }
                        }
                    )
                }
            }
        }

        // Action controls: full-width primary scan button + roomy secondary action row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onRefresh,
                enabled = !scanState.isScanning,
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("scan_dtc_button")
            ) {
                if (scanState.isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = CockpitVoid
                    )
                } else {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = CockpitVoid,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (scanState.isScanning) "SCANNING..." else "RUN FULL SCAN",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = CockpitVoid,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showClearDialog = true },
                    enabled = !scanState.isScanning,
                    border = BorderStroke(1.dp, NeonCrimson.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCrimson),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("clear_dtc_button")
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "CLEAR",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onExportPdfReport,
                    border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonEmerald),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("diag_export_pdf_button")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Export PDF Report", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "PDF",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (connection.transportType == TransportType.SIMULATOR && connection.status == ConnectionStatus.CONNECTED) {
                    OutlinedButton(
                        onClick = onInjectFault,
                        border = BorderStroke(1.dp, NeonAmber.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonAmber),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("inject_fault_button")
                    ) {
                        Icon(Icons.Rounded.BugReport, contentDescription = "Inject sample fault", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "DEMO",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        } // end controlsContent

        // Results list lambda (placed beside controls in landscape, below controls in portrait)
        val resultsContent: @Composable (Modifier) -> Unit = { listModifier ->
        LazyColumn(
            modifier = listModifier,
            contentPadding = PaddingValues(horizontal = if (isLandscape) 8.dp else 16.dp, vertical = if (isLandscape) 4.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Compact diagnostic health & active sensor coverage summary
            item {
                GlassCard(borderColor = NeonCyan.copy(alpha = 0.35f), contentPadding = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Vehicle Sensor Coverage", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                "$activePidCount of $totalCatalogPids standard OBD-II sensors live",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        StatusPill("$activePidCount / $totalCatalogPids PIDs", NeonCyan, leadingDot = false)
                    }
                }
            }

            // Offline DTC Code Lookup Search Card
            item {
                GlassCard(borderColor = NeonAmber.copy(alpha = 0.35f), contentPadding = 12.dp) {
                    Text("Instant Code Lookup", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = lookupQuery,
                        onValueChange = { lookupQuery = it.uppercase(Locale.US).take(6) },
                        placeholder = { Text("Enter any code (e.g. P0420, P0301, U0100)") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("dtc_lookup_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeonCyan,
                            unfocusedBorderColor = CockpitGlassBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    val trimmed = lookupQuery.trim()
                    if (trimmed.length >= 4) {
                        val info = DtcDictionary.lookup(trimmed)
                        val sevLabel = when (info.severity) {
                            DtcSeverity.CRITICAL -> "ATTENTION"
                            DtcSeverity.WARNING -> "ADVISORY"
                            DtcSeverity.INFO -> "INFO"
                        }
                        val sevColor = when (info.severity) {
                            DtcSeverity.CRITICAL -> NeonCrimson
                            DtcSeverity.WARNING -> NeonAmber
                            DtcSeverity.INFO -> NeonCyan
                        }
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = CockpitSurface,
                            border = BorderStroke(1.dp, sevColor.copy(alpha = 0.5f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        trimmed,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = sevColor
                                    )
                                    StatusPill(sevLabel, sevColor, leadingDot = false)
                                }
                                Text(info.description, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text("Common causes: ${info.possibleCauses}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    }
                }
            }

            // Live Scan Progress or Clear "TEST ENDED" Completion Banner
            if (scanState.isScanning) {
                item {
                    GlassCard(borderColor = NeonCyan.copy(alpha = 0.6f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = NeonCyan
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Diagnostic Test In Progress", style = MaterialTheme.typography.titleSmall, color = NeonCyan)
                                Text(scanState.stepLabel, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            Text(
                                "${(scanState.progress * 100).toInt()}%",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = NeonCyan
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { scanState.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = NeonCyan,
                            trackColor = TrackInactive
                        )
                    }
                }
            } else if (!scanState.errorMessage.isNullOrBlank()) {
                item {
                    GlassCard(
                        borderColor = NeonCrimson.copy(alpha = 0.65f),
                        modifier = Modifier.testTag("diag_scan_error_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = NeonCrimson, modifier = Modifier.size(22.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("TEST INTERRUPTED", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = NeonCrimson)
                                Text(scanState.errorMessage, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    }
                }
            } else if (scanState.hasCompletedRun) {
                item {
                    val hasIssues = scanState.dtcCount > 0 || scanState.mode06FailCount > 0
                    val doneColor = if (hasIssues) NeonAmber else NeonEmerald
                    val timeLabel = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(scanState.completedAtMs))
                    val durSec = String.format(Locale.US, "%.1fs", scanState.durationMs / 1000f)

                    GlassCard(
                        borderColor = doneColor.copy(alpha = 0.65f),
                        modifier = Modifier.testTag("diag_scan_complete_banner")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.TaskAlt, contentDescription = "Test ended", tint = doneColor, modifier = Modifier.size(22.dp))
                                Column {
                                    Text(
                                        "TEST ENDED · SCAN COMPLETE",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = doneColor
                                    )
                                    Text(
                                        "Finished at $timeLabel ($durSec) · ${scanState.dtcCount} DTC${if (scanState.dtcCount == 1) "" else "s"} · ${scanState.mode06FailCount} Mode $06 fail${if (scanState.mode06FailCount == 1) "" else "s"} · Live gauges active",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                            StatusPill(if (hasIssues) "CHECK" else "PASS", doneColor)
                        }
                    }
                }
            }

            // Accordion Dropdown Section 1: Trouble Codes (Mode $03 / $07 / $0A)
            if (selectedFilter == DiagnosticFilter.ALL || selectedFilter == DiagnosticFilter.DTCS) {
                item {
                    CollapsibleDiagSection(
                        title = "Trouble Codes (Mode $03 / $07 / $0A)",
                        badgeText = if (dtcs.isEmpty()) "CLEAR" else "${dtcs.size} FOUND",
                        badgeColor = if (dtcs.isEmpty()) NeonEmerald else NeonAmber,
                        icon = if (dtcs.isEmpty()) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                        expanded = expandDtcs || selectedFilter == DiagnosticFilter.DTCS,
                        onToggle = { expandDtcs = !expandDtcs }
                    ) {
                        if (dtcs.isEmpty()) {
                            Text(
                                "No stored, pending, or permanent trouble codes returned by ${connection.activeEcu.fullName}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                dtcs.forEach { DtcCard(it) }
                            }
                        }
                    }
                }
            }

            // Accordion Dropdown Section 2: Freeze Frame (Mode $02)
            if (selectedFilter == DiagnosticFilter.ALL || selectedFilter == DiagnosticFilter.FREEZE_FRAME) {
                item {
                    CollapsibleDiagSection(
                        title = "Freeze Frame (Mode $02)",
                        badgeText = freezeFrame?.dtcCode ?: "EMPTY",
                        badgeColor = if (freezeFrame != null) NeonAmber else TextMuted,
                        icon = Icons.Rounded.History,
                        expanded = expandFreeze || selectedFilter == DiagnosticFilter.FREEZE_FRAME,
                        onToggle = { expandFreeze = !expandFreeze }
                    ) {
                        if (freezeFrame != null) {
                            Column {
                                MetricChipRow("Engine Speed", "${freezeFrame.rpm} RPM", NeonCyan)
                                MetricChipRow(
                                    "Vehicle Speed",
                                    if (imperial) "${(freezeFrame.speedKmh * 0.621371f).toInt()} mph" else "${freezeFrame.speedKmh} km/h",
                                    NeonCyan
                                )
                                MetricChipRow(
                                    "Coolant Temp",
                                    if (imperial) "${(freezeFrame.coolantTempC * 9 / 5) + 32} °F" else "${freezeFrame.coolantTempC} °C",
                                    if (freezeFrame.coolantTempC > 100) NeonAmber else TextPrimary
                                )
                                MetricChipRow("Calculated Load", String.format(Locale.US, "%.1f %%", freezeFrame.engineLoadPct))
                                MetricChipRow("STFT Bank 1", String.format(Locale.US, "%+.1f %%", freezeFrame.stftB1Pct), NeonAmber)
                                MetricChipRow("LTFT Bank 1", String.format(Locale.US, "%+.1f %%", freezeFrame.ltftB1Pct), NeonAmber)
                                MetricChipRow(
                                    "MAP Pressure",
                                    if (imperial) String.format(Locale.US, "%.1f psi", freezeFrame.mapKpa * 0.145038f) else "${freezeFrame.mapKpa} kPa"
                                )
                                MetricChipRow("Throttle / Timing", String.format(Locale.US, "%.1f%% · %+.1f°", freezeFrame.throttlePct, freezeFrame.timingAdvanceDeg))
                            }
                        } else {
                            Text(
                                "No Freeze Frame stored. The ECU captures this snapshot automatically when an emissions fault triggers.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            // Accordion Dropdown Section 3: I/M Readiness Monitors
            if (selectedFilter == DiagnosticFilter.ALL || selectedFilter == DiagnosticFilter.READINESS) {
                item {
                    val allReady = supportedReadiness.isNotEmpty() && readyCount == supportedReadiness.size
                    CollapsibleDiagSection(
                        title = "I/M Readiness Monitors",
                        badgeText = if (supportedReadiness.isEmpty()) "NONE" else "$readyCount/${supportedReadiness.size} READY",
                        badgeColor = if (allReady) NeonEmerald else NeonAmber,
                        icon = Icons.Rounded.VerifiedUser,
                        expanded = expandReadiness || selectedFilter == DiagnosticFilter.READINESS,
                        onToggle = { expandReadiness = !expandReadiness }
                    ) {
                        if (supportedReadiness.isEmpty()) {
                            Text(
                                "Tap RUN FULL SCAN to query Mode $01 PID $01 readiness status.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                supportedReadiness.chunked(2).forEach { pair ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        pair.forEach { m ->
                                            ReadinessTile(m, modifier = Modifier.weight(1f))
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Accordion Dropdown Section 4: Mode $06 On-Board Tests
            if (selectedFilter == DiagnosticFilter.ALL || selectedFilter == DiagnosticFilter.MODE_06) {
                item {
                    CollapsibleDiagSection(
                        title = "On-Board Tests (Mode $06)",
                        badgeText = if (mode06.isEmpty()) "EMPTY" else "$passCount PASS · $failCount FAIL",
                        badgeColor = when {
                            mode06.isEmpty() -> TextMuted
                            failCount > 0 -> NeonCrimson
                            else -> NeonEmerald
                        },
                        icon = Icons.Rounded.VerifiedUser,
                        expanded = expandMode06 || selectedFilter == DiagnosticFilter.MODE_06,
                        onToggle = { expandMode06 = !expandMode06 }
                    ) {
                        if (mode06.isEmpty()) {
                            EmptyHintCard(
                                icon = Icons.Rounded.VerifiedUser,
                                title = "No Mode $06 Records",
                                message = "Tap RUN FULL SCAN to query non-continuous monitor MID/TID test limits."
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                mode06.forEach { Mode06Card(it) }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
        } // end resultsContent

                if (isLandscape) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(0.38f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            controlsContent()
                        }
                        resultsContent(Modifier.weight(0.62f).fillMaxSize())
                    }
                } else {
                    controlsContent()
                    resultsContent(Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun CollapsibleDiagSection(
    title: String,
    badgeText: String,
    badgeColor: Color,
    icon: ImageVector,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    GlassCard(
        borderColor = if (expanded) badgeColor.copy(alpha = 0.55f) else CockpitGlassBorder,
        contentPadding = 12.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clickable(onClick = onToggle),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(badgeText, badgeColor, leadingDot = false)
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun DtcCard(dtc: DtcRecord) {
    val accent = when (dtc.severity) {
        DtcSeverity.CRITICAL -> NeonCrimson
        DtcSeverity.WARNING -> NeonAmber
        DtcSeverity.INFO -> NeonCyan
    }
    val sevLabel = when (dtc.severity) {
        DtcSeverity.CRITICAL -> "ATTENTION"
        DtcSeverity.WARNING -> "ADVISORY"
        DtcSeverity.INFO -> "INFO"
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Warning, contentDescription = sevLabel, tint = accent, modifier = Modifier.size(18.dp))
                    Text(
                        text = dtc.code,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = accent
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(sevLabel, accent, leadingDot = false)
                    StatusPill("0x${dtc.ecuHeader}", NeonCyan, leadingDot = false)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(dtc.description, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            if (dtc.possibleCauses.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text("Likely causes: ${dtc.possibleCauses}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun ReadinessTile(monitor: ReadinessMonitor, modifier: Modifier = Modifier) {
    val color = if (monitor.complete) NeonEmerald else NeonAmber
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(monitor.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (monitor.isContinuous) "Continuous" else "Non-Cont.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                StatusPill(if (monitor.complete) "READY" else "INC", color)
            }
        }
    }
}

@Composable
private fun Mode06Card(item: Mode06Result) {
    val color = if (item.passed) NeonEmerald else NeonCrimson
    val range = (item.maxLimit - item.minLimit).takeIf { it > 0.0001 } ?: 1.0
    val norm = ((item.value - item.minLimit) / range).toFloat().coerceIn(0f, 1f)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = CockpitSurfaceElevated,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = String.format(Locale.US, "MID %02X · TID %02X", item.mid, item.tid),
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Text("0x${item.ecuHeader}", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
                StatusPill(if (item.passed) "PASS" else "FAIL", color)
            }
            Spacer(Modifier.height(6.dp))
            Text(item.midName, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(item.tidName, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Spacer(Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(TrackInactive)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(norm)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(color)
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    String.format(Locale.US, "MIN %.3f", item.minLimit),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Text(
                    String.format(Locale.US, "VAL %.3f %s", item.value, item.unit),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = color
                )
                Text(
                    String.format(Locale.US, "MAX %.3f", item.maxLimit),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}
