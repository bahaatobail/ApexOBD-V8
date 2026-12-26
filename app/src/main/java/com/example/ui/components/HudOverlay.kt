package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AppSettings
import com.example.domain.model.ConnectionStatus
import com.example.domain.model.ObdConnectionState
import com.example.domain.model.TelemetrySnapshot
import com.example.domain.model.TransportType
import com.example.domain.model.UnitSystem
import com.example.domain.model.displaySpeed
import com.example.domain.model.displaySpeedMph
import com.example.ui.FuelStatsState
import com.example.ui.theme.ApexObdTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.SpaceGroteskFontFamily
import java.util.Locale

/**
 * Full-screen true-black windshield reflection Heads-Up Display (HUD).
 * Mirrors horizontally (`scaleX = -1f`) for placing the phone flat on the dashboard at night.
 * Displays speed, RPM shift bar, core engine metrics, and all 4 dashboard fuel readings.
 */
@Composable
fun HudOverlay(
    telemetry: TelemetrySnapshot,
    connection: ObdConnectionState,
    fuelStats: FuelStatsState,
    settings: AppSettings,
    shiftLightRpm: Int,
    onExit: () -> Unit
) {
    var mirrored by remember { mutableStateOf(false) }
    var useCyan by remember { mutableStateOf(true) }
    val imperial = settings.unitSystem == UnitSystem.IMPERIAL
    val realAdapter = connection.transportType != TransportType.SIMULATOR && connection.packetsReceived > 2
    val fuelLevelLive = !realAdapter || "012F" in telemetry.updatedPids

    val fg = when {
        telemetry.rpm >= shiftLightRpm -> NeonCrimson
        useCyan -> NeonCyan
        else -> Color.White
    }
    val fuelCutAccent = if (fuelStats.isFuelCutOff) NeonEmerald else fg

    val adjustedSpeedKmh = settings.displaySpeed(telemetry.speedKmh)
    val displaySpeed = if (imperial) settings.displaySpeedMph(telemetry.speedKmh) else adjustedSpeedKmh
    val speedUnit = if (imperial) "MPH" else "KM/H"
    val displayCoolant = if (imperial) (telemetry.coolantTempC * 9 / 5) + 32 else telemetry.coolantTempC
    val tempUnit = if (imperial) "°F" else "°C"

    // Exact 4 car dashboard fuel readings
    val rateVal = if (fuelStats.isFuelCutOff) {
        "0.00"
    } else {
        String.format(
            Locale.US,
            "%.2f",
            if (imperial) fuelStats.instantRateLph * 0.264172 else fuelStats.instantRateLph
        )
    }
    val rateUnit = if (imperial) "gal/h" else "L/h"

    val instantConsVal = when {
        fuelStats.isFuelCutOff -> "0.0"
        telemetry.speedKmh < 3 -> "—"
        imperial -> {
            val mpg = if (fuelStats.instantLPer100Km > 0.1) 235.215 / fuelStats.instantLPer100Km else 0.0
            String.format(Locale.US, "%.1f", mpg.coerceIn(0.0, 99.9))
        }
        else -> String.format(Locale.US, "%.1f", fuelStats.instantLPer100Km.coerceIn(0.0, 49.9))
    }
    val consUnit = if (imperial) "MPG" else "L/100km"

    val avgConsVal = when {
        fuelStats.distanceKm < 0.05 -> "—"
        imperial -> {
            val mpg = if (fuelStats.avgLPer100Km > 0.1) 235.215 / fuelStats.avgLPer100Km else 0.0
            String.format(Locale.US, "%.1f", mpg.coerceIn(0.0, 99.9))
        }
        else -> String.format(Locale.US, "%.1f", fuelStats.avgLPer100Km.coerceIn(0.0, 49.9))
    }

    val tankCapL = settings.fuelTankCapacityL.toDouble().coerceIn(20.0, 150.0)
    val estRangeKm = if (fuelLevelLive && fuelStats.avgLPer100Km > 2.0) {
        val remainingLiters = tankCapL * (telemetry.fuelLevelPct / 100.0)
        (remainingLiters / fuelStats.avgLPer100Km) * 100.0
    } else if (fuelLevelLive) {
        val remainingLiters = tankCapL * (telemetry.fuelLevelPct / 100.0)
        (remainingLiters / 8.5) * 100.0
    } else null

    val rangeVal = if (estRangeKm != null) {
        val r = if (imperial) estRangeKm * 0.621371 else estRangeKm
        String.format(Locale.US, "%.0f", r)
    } else "N/A"
    val rangeUnit = if (estRangeKm != null) {
        if (imperial) "mi" else "km"
    } else ""

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        val isCompactHeight = maxHeight < 640.dp
        val speedFontSize = if (isCompactHeight) 88.sp else 112.sp
        val speedLineHeight = if (isCompactHeight) 84.sp else 106.sp

        // Mirrored Telemetry Display
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 52.dp)
                .verticalScroll(rememberScrollState())
                .graphicsLayer { scaleX = if (mirrored) -1f else 1f },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = when {
                    telemetry.milOn -> "CHECK ENGINE"
                    fuelStats.isFuelCutOff -> "FUEL CUT"
                    else -> "APEX HUD"
                },
                style = MaterialTheme.typography.labelLarge.copy(
                    letterSpacing = 4.sp,
                    color = when {
                        telemetry.milOn -> NeonCrimson
                        fuelStats.isFuelCutOff -> NeonEmerald
                        else -> fg.copy(alpha = 0.72f)
                    }
                )
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = displaySpeed.toString(),
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = speedFontSize,
                lineHeight = speedLineHeight,
                color = fg
            )
            Text(
                text = speedUnit,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 6.sp,
                color = fg.copy(alpha = 0.8f)
            )
            Spacer(Modifier.height(if (isCompactHeight) 14.dp else 20.dp))

            // Simple RPM segment bar
            Row(
                modifier = Modifier.fillMaxWidth(0.92f),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val activeBars = ((telemetry.rpm / shiftLightRpm.coerceAtLeast(3000).toFloat()) * 14).toInt().coerceIn(0, 14)
                for (i in 0 until 14) {
                    val lit = i < activeBars
                    val barColor = when {
                        !lit -> fg.copy(alpha = 0.14f)
                        i >= 11 -> NeonCrimson
                        i >= 9 -> NeonAmber
                        else -> fg
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(barColor)
                    )
                }
            }

            Spacer(Modifier.height(if (isCompactHeight) 16.dp else 22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(0.96f),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                HudMetric("RPM", String.format(Locale.US, "%,d", telemetry.rpm), fg)
                HudMetric("ECT", "$displayCoolant$tempUnit", if (telemetry.coolantTempC > 102) NeonAmber else fg)
                HudMetric("VOLT", String.format(Locale.US, "%.1fV", telemetry.batteryVoltage), fg)
            }

            Spacer(Modifier.height(if (isCompactHeight) 16.dp else 24.dp))

            // 2×2 Car Dashboard Fuel Readings Grid
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HudFuelTile(
                        label = "INSTANT FUEL RATE",
                        value = rateVal,
                        unit = rateUnit,
                        color = fuelCutAccent,
                        compact = isCompactHeight,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hud_fuel_rate")
                    )
                    HudFuelTile(
                        label = "INSTANT FUEL",
                        value = instantConsVal,
                        unit = consUnit,
                        color = fuelCutAccent,
                        compact = isCompactHeight,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hud_fuel_instant")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HudFuelTile(
                        label = "AVERAGE FUEL",
                        value = avgConsVal,
                        unit = consUnit,
                        color = NeonAmber,
                        compact = isCompactHeight,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hud_fuel_avg")
                    )
                    HudFuelTile(
                        label = "DISTANCE REMAINING",
                        value = rangeVal,
                        unit = rangeUnit,
                        color = NeonEmerald,
                        compact = isCompactHeight,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hud_fuel_range")
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // Unmirrored control strip at top
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .border(1.dp, fg.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                        .clickable { mirrored = !mirrored }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("hud_mirror_toggle")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Flip, contentDescription = "Toggle mirror", tint = fg)
                        Text(
                            if (mirrored) "MIRROR ON" else "MIRROR OFF",
                            style = MaterialTheme.typography.labelSmall,
                            color = fg
                        )
                    }
                }
                IconButton(onClick = { useCyan = !useCyan }) {
                    Icon(Icons.Rounded.Palette, contentDescription = "Toggle color", tint = fg)
                }
            }
            IconButton(
                onClick = onExit,
                modifier = Modifier.testTag("hud_exit_button")
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Exit HUD", tint = fg)
            }
        }
    }
}

@Composable
private fun HudMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            color = color,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp),
            color = color.copy(alpha = 0.65f),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun HudFuelTile(
    label: String,
    value: String,
    unit: String,
    color: Color,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, color.copy(alpha = 0.38f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = if (compact) 10.dp else 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                letterSpacing = 1.sp
            ),
            color = color.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 22.sp else 28.sp,
                color = color,
                maxLines = 1,
                softWrap = false
            )
            if (unit.isNotBlank()) {
                Text(
                    text = unit,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = color.copy(alpha = 0.8f),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }
        }
    }
}

@Preview(widthDp = 930, heightDp = 550, name = "HUD Landscape 930x550")
@Composable
fun HudOverlayLandscapePreview() {
    ApexObdTheme {
        HudOverlay(
            telemetry = TelemetrySnapshot(
                rpm = 2400,
                speedKmh = 80,
                coolantTempC = 90,
                batteryVoltage = 14.0f,
                fuelLevelPct = 62f,
                updatedPids = setOf("010C", "010D", "0105", "ATRV", "012F")
            ),
            connection = ObdConnectionState(
                status = ConnectionStatus.CONNECTED,
                transportType = TransportType.SIMULATOR,
                packetsReceived = 30,
                isDataLive = true
            ),
            fuelStats = FuelStatsState(
                instantRateLph = 6.2,
                instantLPer100Km = 7.8,
                avgLPer100Km = 8.4,
                distanceKm = 18.5
            ),
            settings = AppSettings(),
            shiftLightRpm = 5800,
            onExit = {}
        )
    }
}
