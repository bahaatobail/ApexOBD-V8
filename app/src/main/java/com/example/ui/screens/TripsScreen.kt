package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DiagHistorySummary
import com.example.domain.model.AccelStatus
import com.example.domain.model.AppSettings
import com.example.domain.model.ConnectionStatus
import com.example.domain.model.ObdConnectionState
import com.example.domain.model.ReportPeriod
import com.example.domain.model.TelemetrySnapshot
import com.example.domain.model.TransportType
import com.example.domain.model.TripRecord
import com.example.domain.model.UnitSystem
import com.example.domain.model.displaySpeed
import com.example.domain.model.displaySpeedMph
import com.example.ui.AccelTimerState
import com.example.ui.TripRecordingState
import com.example.ui.components.CockpitTopBar
import com.example.ui.components.EmptyHintCard
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.CockpitSurface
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TripsScreen(
    connection: ObdConnectionState,
    telemetry: TelemetrySnapshot,
    settings: AppSettings = AppSettings(),
    recording: TripRecordingState,
    accel: AccelTimerState,
    trips: List<TripRecord>,
    diagHistorySummary: DiagHistorySummary,
    onToggleRecording: () -> Unit,
    onArmAccel: () -> Unit,
    onTriggerWotLaunch: () -> Unit,
    onResetAccel: () -> Unit,
    onExportPeriodPdf: (ReportPeriod) -> Unit,
    onExportPeriodCsv: (ReportPeriod) -> Unit,
    onExportPeriodJson: (ReportPeriod) -> Unit,
    onExportAiDiagMarkdown: () -> Unit,
    onExportAiDiagJson: () -> Unit,
    onExportTripPdf: (TripRecord) -> Unit,
    onExportCsv: (TripRecord) -> Unit,
    onExportJson: (TripRecord) -> Unit,
    onDeleteTrip: (Long) -> Unit,
    onGoHome: () -> Unit,
    onOpenGarage: () -> Unit
) {
    var selectedPeriod by remember { mutableStateOf(ReportPeriod.TRIP) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitVoid)
    ) {
        CockpitTopBar(
            title = "Trips & Reports",
            subtitle = "Full Reports · Trip Logger · 0–100 Timer",
            connection = connection,
            onConnectionClick = onOpenGarage,
            onHomeClick = onGoHome
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Full Detailed Period Report Exporter (Trip / Day / Week / Month / Year)
            item {
                GlassCard(borderColor = NeonCyan.copy(alpha = 0.5f), contentPadding = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                "Full Detailed Report",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "All tests, fuel, battery, DTCs, readiness, Mode $06 & 23 sensors",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        StatusPill(selectedPeriod.label.uppercase(), NeonCyan, leadingDot = false)
                    }

                    Spacer(Modifier.height(12.dp))

                    // Period selector pills wrapped neatly so labels never clip or stack vertically
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReportPeriod.entries.forEach { period ->
                            val selected = selectedPeriod == period
                            Surface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("report_period_${period.name.lowercase()}")
                                    .clickable { selectedPeriod = period },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) NeonCyan.copy(alpha = 0.2f) else CockpitSurface,
                                border = BorderStroke(1.2.dp, if (selected) NeonCyan else TrackInactive)
                            ) {
                                Text(
                                    text = period.label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) NeonCyan else TextSecondary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Scope: ${selectedPeriod.subtitle}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(12.dp))

                    Button(
                        onClick = { onExportPeriodPdf(selectedPeriod) },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("export_pdf_button")
                    ) {
                        Icon(
                            Icons.Rounded.PictureAsPdf,
                            contentDescription = null,
                            tint = CockpitVoid,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "EXPORT ${selectedPeriod.label.uppercase()} PDF REPORT",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = CockpitVoid,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onExportPeriodCsv(selectedPeriod) },
                            border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonEmerald),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_period_csv_button")
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${selectedPeriod.label.uppercase()} CSV",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { onExportPeriodJson(selectedPeriod) },
                            border = BorderStroke(1.dp, NeonAmber.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonAmber),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_period_json_button")
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${selectedPeriod.label.uppercase()} JSON",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // AI-Ready Continuous Diagnostic History Report
            item {
                GlassCard(borderColor = NeonEmerald.copy(alpha = 0.45f), contentPadding = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(20.dp))
                            Column {
                                Text(
                                    "Continuous Diagnostic History",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "Full timeline formatted to upload to an AI model to find recurring problems",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        StatusPill("${diagHistorySummary.totalRecords} LOGS", NeonEmerald, leadingDot = false)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AccelStatTile("SCANS", "${diagHistorySummary.totalScans}", NeonCyan, Modifier.weight(1f))
                        AccelStatTile("ANOMALIES", "${diagHistorySummary.totalAnomalies}", NeonAmber, Modifier.weight(1f))
                        AccelStatTile("UNIQUE DTCS", "${diagHistorySummary.uniqueDtcCount}", NeonEmerald, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onExportAiDiagMarkdown,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald),
                            modifier = Modifier
                                .weight(1.35f)
                                .height(48.dp)
                                .testTag("export_ai_diag_md_button")
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = CockpitVoid, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "AI REPORT (.MD)",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = CockpitVoid,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onExportAiDiagJson,
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_ai_diag_json_button")
                        ) {
                            Text(
                                "JSON",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // 0–100 km/h & 1/4-Mile Acceleration Timer
            item {
                val statusColor = when (accel.status) {
                    AccelStatus.IDLE -> TextMuted
                    AccelStatus.ARMED -> NeonAmber
                    AccelStatus.RUNNING -> NeonCyan
                    AccelStatus.COMPLETE -> NeonEmerald
                }
                GlassCard(borderColor = statusColor.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Timer, contentDescription = null, tint = statusColor, modifier = Modifier.size(20.dp))
                            Text(
                                "Launch Timer",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        StatusPill(accel.status.name, statusColor)
                    }
                    Spacer(Modifier.height(12.dp))
                    // 2x2 grid prevents vertical character wrapping at Extra Large font scale
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AccelStatTile(
                                label = "0–100 KM/H",
                                value = accel.zeroToHundredSec?.let { String.format(Locale.US, "%.2fs", it) } ?: "—",
                                color = NeonCyan,
                                modifier = Modifier.weight(1f)
                            )
                            AccelStatTile(
                                label = "1/4 MILE",
                                value = accel.quarterMileSec?.let { String.format(Locale.US, "%.2fs", it) } ?: "—",
                                color = NeonEmerald,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AccelStatTile(
                                label = "ELAPSED",
                                value = String.format(Locale.US, "%.2fs", accel.elapsedSec),
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            val isImperial = settings.unitSystem == UnitSystem.IMPERIAL
                            AccelStatTile(
                                label = "SPEED",
                                value = if (isImperial) "${settings.displaySpeedMph(telemetry.speedKmh)} mph" else "${settings.displaySpeed(telemetry.speedKmh)} km/h",
                                color = NeonAmber,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (accel.status == AccelStatus.ARMED || accel.status == AccelStatus.RUNNING) {
                            OutlinedButton(
                                onClick = onResetAccel,
                                modifier = Modifier.weight(1f).height(48.dp),
                                border = BorderStroke(1.dp, TextMuted)
                            ) {
                                Text("RESET", color = TextSecondary, maxLines = 1, softWrap = false)
                            }
                        } else {
                            Button(
                                onClick = onArmAccel,
                                colors = ButtonDefaults.buttonColors(containerColor = NeonAmber),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("arm_accel_button")
                            ) {
                                Text(
                                    "ARM TIMER",
                                    color = CockpitVoid,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        if (connection.transportType == TransportType.SIMULATOR && connection.status == ConnectionStatus.CONNECTED) {
                            OutlinedButton(
                                onClick = onTriggerWotLaunch,
                                border = BorderStroke(1.dp, NeonCyan),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Rounded.FlashOn, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("SIM LAUNCH", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            // Live Trip Recorder
            item {
                val recColor = if (recording.isRecording) NeonCrimson else NeonEmerald
                GlassCard(borderColor = recColor.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                "Automatic Trip Logger",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (recording.isRecording) {
                                    "${recording.durationSec}s · ${String.format(Locale.US, "%.2f km", recording.distanceKm)} · ${recording.sampleCount} frames"
                                } else {
                                    "Records live PIDs to device DB for Trip / Day / Week / Month / Year reports"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (recording.isRecording) NeonCrimson else TextSecondary
                            )
                        }
                        Button(
                            onClick = onToggleRecording,
                            colors = ButtonDefaults.buttonColors(containerColor = recColor),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("toggle_trip_record_button")
                        ) {
                            Icon(
                                if (recording.isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                                contentDescription = null,
                                tint = CockpitVoid,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                if (recording.isRecording) "STOP" else "REC",
                                color = CockpitVoid,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Saved Trips Header
            item {
                SectionHeader(
                    title = "Saved Trip Logs (${trips.size})",
                    subtitle = "Export any individual trip as PDF, CSV, or JSON"
                )
            }

            if (trips.isEmpty()) {
                item {
                    EmptyHintCard(
                        icon = Icons.Rounded.Route,
                        title = "No Recorded Trips Yet",
                        message = "Tap REC above to log a drive session, then export it as PDF, CSV, or JSON."
                    )
                }
            } else {
                items(trips, key = { it.id }) { trip ->
                    TripCard(
                        trip = trip,
                        onPdf = { onExportTripPdf(trip) },
                        onCsv = { onExportCsv(trip) },
                        onJson = { onExportJson(trip) },
                        onDelete = { onDeleteTrip(trip.id) }
                    )
                }
            }

            item { Spacer(Modifier.height(10.dp)) }
        }
    }
}

@Composable
private fun AccelStatTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, TrackInactive.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = color,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TripCard(
    trip: TripRecord,
    onPdf: () -> Unit,
    onCsv: () -> Unit,
    onJson: () -> Unit,
    onDelete: () -> Unit
) {
    val dateLabel = SimpleDateFormat("MMM dd · HH:mm", Locale.US).format(Date(trip.startTimeMs))
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                Text(
                    trip.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "$dateLabel · ${trip.vehicleName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete trip", tint = TextMuted)
            }
        }
        Spacer(Modifier.height(8.dp))
        // Clean 2x2 grid so values stay crisp and horizontal on every screen & text scale
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccelStatTile("DURATION", "${trip.durationSec}s", TextPrimary, Modifier.weight(1f))
                AccelStatTile("DISTANCE", String.format(Locale.US, "%.2f km", trip.distanceKm), NeonCyan, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccelStatTile("MAX SPEED", "${trip.maxSpeedKmh} km/h", NeonAmber, Modifier.weight(1f))
                AccelStatTile("MAX RPM", "${trip.maxRpm} rpm", NeonEmerald, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onPdf,
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = CockpitVoid, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("PDF", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = CockpitVoid, maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = onCsv,
                border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonEmerald),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("CSV", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = onJson,
                border = BorderStroke(1.dp, NeonAmber.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonAmber),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("JSON", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, softWrap = false)
            }
        }
    }
}
