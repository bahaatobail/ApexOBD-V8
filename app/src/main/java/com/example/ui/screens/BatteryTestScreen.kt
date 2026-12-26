package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.BatteryTestPhase
import com.example.domain.model.BatteryTestState
import com.example.domain.model.ObdConnectionState
import com.example.domain.model.TelemetrySnapshot
import com.example.ui.components.CockpitTopBar
import com.example.ui.components.GlassCard
import com.example.ui.components.MetricChipRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackInactive
import java.util.Locale

/**
 * Guided Battery Cranking & Alternator Charging Health Test.
 * Uses live adapter voltage (ATRV / PID 0142) to check resting state,
 * starter cranking dip, and charging output. Zero red colors.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun BatteryTestScreen(
    connection: ObdConnectionState,
    telemetry: TelemetrySnapshot,
    testState: BatteryTestState,
    onStartTest: () -> Unit,
    onCancelTest: () -> Unit,
    onBack: () -> Unit,
    onGoHome: () -> Unit,
    onOpenGarage: () -> Unit
) {
    val isRunning = testState.phase == BatteryTestPhase.RESTING ||
        testState.phase == BatteryTestPhase.CRANKING ||
        testState.phase == BatteryTestPhase.CHARGING

    val liveV = telemetry.batteryVoltage
    val liveColor = when {
        liveV >= 13.4f -> NeonEmerald
        liveV >= 12.3f -> NeonCyan
        else -> NeonAmber
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitVoid)
    ) {
        CockpitTopBar(
            title = "Battery & Alternator",
            subtitle = "One-tap cranking & charging voltage check",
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

            // Live Voltage Hero Card
            item {
                GlassCard(borderColor = liveColor.copy(alpha = 0.5f), contentPadding = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = liveColor, modifier = Modifier.size(20.dp))
                                Text(
                                    "SYSTEM VOLTAGE",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = String.format(Locale.US, "%.2f", liveV),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 40.sp,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "V",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = liveColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                            }
                        }
                        StatusPill(
                            label = when {
                                liveV >= 13.4f -> "CHARGING"
                                liveV >= 12.3f -> "NORMAL"
                                else -> "LOW"
                            },
                            color = liveColor,
                            leadingDot = true
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    VoltageWaveform(
                        samples = if (testState.samples.isNotEmpty()) testState.samples else listOf(liveV, liveV),
                        lineColor = liveColor
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("8.0 V", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        Text("12.6 V Resting", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Text("16.0 V", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                }
            }

            // Guided Step Card & Action Button
            item {
                val phaseAccent = when (testState.phase) {
                    BatteryTestPhase.COMPLETE -> NeonEmerald
                    BatteryTestPhase.IDLE -> NeonCyan
                    else -> NeonAmber
                }
                GlassCard(borderColor = phaseAccent.copy(alpha = 0.45f), contentPadding = 16.dp) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.BatteryChargingFull, contentDescription = null, tint = phaseAccent, modifier = Modifier.size(22.dp))
                        Text(testState.phase.label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = phaseAccent)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(testState.phase.instruction, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)

                    if (isRunning) {
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { testState.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = phaseAccent,
                            trackColor = TrackInactive
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    if (!isRunning) {
                        Button(
                            onClick = onStartTest,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("start_battery_test_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = CockpitVoid, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (testState.phase == BatteryTestPhase.COMPLETE) "RUN TEST AGAIN" else "START HEALTH TEST",
                                color = CockpitVoid,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onCancelTest,
                            border = BorderStroke(1.dp, NeonAmber.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonAmber),
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("CANCEL TEST", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Results Summary Card
            if (testState.restingVoltage != null || testState.minCrankVoltage != null || testState.avgChargeVoltage != null) {
                item {
                    GlassCard(borderColor = NeonEmerald.copy(alpha = 0.45f), contentPadding = 16.dp) {
                        Text("Health Test Results", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Spacer(Modifier.height(8.dp))
                        MetricChipRow(
                            "Resting Battery Voltage",
                            testState.restingVoltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "—",
                            if ((testState.restingVoltage ?: 12.6f) >= 12.3f) NeonEmerald else NeonAmber
                        )
                        MetricChipRow(
                            "Lowest Cranking Dip",
                            testState.minCrankVoltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "—",
                            if ((testState.minCrankVoltage ?: 10.5f) >= 9.6f) NeonEmerald else NeonAmber
                        )
                        MetricChipRow(
                            "Alternator Avg Charge",
                            testState.avgChargeVoltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "—",
                            if ((testState.avgChargeVoltage ?: 14.0f) in 13.5f..14.8f) NeonEmerald else NeonAmber
                        )
                        MetricChipRow(
                            "Alternator Peak Charge",
                            testState.maxChargeVoltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "—",
                            NeonCyan
                        )
                        Spacer(Modifier.height(10.dp))
                        androidx.compose.foundation.layout.FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatusPill(
                                "BATTERY: ${testState.batteryHealthLabel}",
                                if (testState.batteryHealthLabel == "HEALTHY") NeonEmerald else NeonAmber,
                                leadingDot = false
                            )
                            StatusPill(
                                "ALT: ${testState.alternatorHealthLabel}",
                                if (testState.alternatorHealthLabel == "HEALTHY") NeonEmerald else NeonAmber,
                                leadingDot = false
                            )
                        }
                        if (testState.recommendation.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(testState.recommendation, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                    }
                }
            }

            // Reference Ranges Guide
            item {
                GlassCard(contentPadding = 14.dp) {
                    Text("Quick Voltage Reference Guide", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Spacer(Modifier.height(6.dp))
                    MetricChipRow("Resting (Engine OFF)", "12.4 – 12.8 V = Healthy", NeonEmerald)
                    MetricChipRow("Cranking Minimum", "Above 9.6 V = Good starter/battery", NeonCyan)
                    MetricChipRow("Charging (Engine ON)", "13.5 – 14.7 V = Healthy alternator", NeonEmerald)
                    MetricChipRow("Overcharging Warning", "Above 14.9 V = Check regulator", NeonAmber)
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun VoltageWaveform(samples: List<Float>, lineColor: Color) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0A111D))
    ) {
        val minV = 8f
        val maxV = 16f
        val h = size.height
        val w = size.width

        // Reference line at 12.6V and 14.2V
        listOf(12.6f to TextMuted.copy(alpha = 0.35f), 14.2f to NeonEmerald.copy(alpha = 0.28f)).forEach { (v, col) ->
            val y = h - ((v - minV) / (maxV - minV)) * h
            drawLine(col, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
        }

        if (samples.size < 2) return@Canvas
        val path = Path()
        samples.forEachIndexed { idx, v ->
            val x = (idx.toFloat() / (samples.size - 1).coerceAtLeast(1)) * w
            val y = h - (((v.coerceIn(minV, maxV) - minV) / (maxV - minV)) * h)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}
