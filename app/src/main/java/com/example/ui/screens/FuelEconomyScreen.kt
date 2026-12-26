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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AppSettings
import com.example.domain.model.FuelFillUpRecord
import com.example.domain.model.FuelType
import com.example.domain.model.ObdConnectionState
import com.example.domain.model.TelemetrySnapshot
import com.example.domain.model.TransportType
import com.example.domain.model.UnitSystem
import com.example.ui.FuelStatsState
import com.example.ui.components.CockpitTopBar
import com.example.ui.components.GlassCard
import com.example.ui.components.MetricChipRow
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/**
 * Dedicated Car Scanner Pro-style Fuel Data & Economy screen.
 * Presents all fuel-related OBD-II PIDs, instant & trip consumption statistics,
 * eco driving score, idle waste tracking, and actionable fuel-saving tips.
 * High-contrast, large 45+-friendly typography, zero red colors.
 */
@Composable
fun FuelEconomyScreen(
    connection: ObdConnectionState,
    telemetry: TelemetrySnapshot,
    settings: AppSettings,
    fuelStats: FuelStatsState,
    fillUps: List<FuelFillUpRecord> = emptyList(),
    currentOdometerKm: Double = 0.0,
    onUpdateFuelPrice: (Double, String) -> Unit = { _, _ -> },
    onUpdateFuelCalibration: (FuelType, Float, Float, Float) -> Unit = { _, _, _, _ -> },
    onMatchDashboard: (Double, Boolean) -> Boolean = { _, _ -> false },
    onAddFillUp: (FuelFillUpRecord) -> Unit = {},
    onDeleteFillUp: (String) -> Unit = {},
    onResetFuelStats: () -> Unit,
    onBack: () -> Unit,
    onGoHome: () -> Unit,
    onOpenGarage: () -> Unit
) {
    val imperial = settings.unitSystem == UnitSystem.IMPERIAL
    val realAdapter = connection.transportType != TransportType.SIMULATOR && connection.packetsReceived > 2
    var showPriceDialog by remember { mutableStateOf(false) }
    var showFillUpDialog by remember { mutableStateOf(false) }
    var showCalibrationDialog by remember { mutableStateOf(false) }

    val curr = settings.currencySymbol
    val liveTripCost = fuelStats.fuelUsedLiters * settings.fuelPricePerLiter
    val totalLoggedSpend = fillUps.sumOf { it.totalCost }
    val totalLoggedLiters = fillUps.sumOf { it.liters }

    if (showPriceDialog) {
        FuelPriceDialog(
            pricePerLiter = settings.fuelPricePerLiter,
            currency = curr,
            imperial = imperial,
            onDismiss = { showPriceDialog = false },
            onSave = { p, c ->
                showPriceDialog = false
                onUpdateFuelPrice(p, c)
            }
        )
    }

    if (showFillUpDialog) {
        AddFillUpDialog(
            currentOdometerKm = currentOdometerKm,
            pricePerLiter = settings.fuelPricePerLiter,
            currency = curr,
            imperial = imperial,
            onDismiss = { showFillUpDialog = false },
            onSave = {
                showFillUpDialog = false
                onAddFillUp(it)
            }
        )
    }

    if (showCalibrationDialog) {
        FuelCalibrationDialog(
            settings = settings,
            currentAvgL100 = fuelStats.avgLPer100Km,
            imperial = imperial,
            onDismiss = { showCalibrationDialog = false },
            onSave = { fuelType, dispL, tankL, factor ->
                showCalibrationDialog = false
                onUpdateFuelCalibration(fuelType, dispL, tankL, factor ?: settings.fuelCalibrationFactor)
            },
            onMatchDashboard = { dashVal ->
                val ok = onMatchDashboard(dashVal, imperial)
                if (ok) showCalibrationDialog = false
                ok
            }
        )
    }

    val mafLive = !realAdapter || "0110" in telemetry.updatedPids
    val fuelLevelLive = !realAdapter || "012F" in telemetry.updatedPids
    val frpLive = !realAdapter || "0123" in telemetry.updatedPids
    val stftLive = !realAdapter || "0106" in telemetry.updatedPids
    val ltftLive = !realAdapter || "0107" in telemetry.updatedPids
    val tpsLive = !realAdapter || "0111" in telemetry.updatedPids
    val loadLive = !realAdapter || "0104" in telemetry.updatedPids
    val o2s1NarrowLive = !realAdapter || "0114" in telemetry.updatedPids
    val o2s1WideLive = realAdapter && "0114" !in telemetry.updatedPids && telemetry.o2B1S1Lambda != null
    val o2s2NarrowLive = !realAdapter || "0115" in telemetry.updatedPids
    val o2s2WideLive = realAdapter && "0115" !in telemetry.updatedPids && telemetry.o2B1S2Lambda != null

    val instantRateGalH = fuelStats.instantRateLph * 0.264172
    val tripFuelGal = fuelStats.fuelUsedLiters * 0.264172
    val idleFuelGal = fuelStats.idleFuelLiters * 0.264172
    val tripDistDisplay = if (imperial) fuelStats.distanceKm * 0.621371 else fuelStats.distanceKm
    val distUnit = if (imperial) "mi" else "km"
    val volUnit = if (imperial) "gal" else "L"

    val instantConsumptionText = when {
        fuelStats.isFuelCutOff -> "0.0"
        telemetry.speedKmh < 3 -> if (imperial) {
            String.format(Locale.US, "%.2f", instantRateGalH)
        } else {
            String.format(Locale.US, "%.2f", fuelStats.instantRateLph)
        }
        imperial -> {
            val mpg = if (fuelStats.instantLPer100Km > 0.1) 235.215 / fuelStats.instantLPer100Km else 0.0
            String.format(Locale.US, "%.1f", mpg.coerceIn(0.0, 99.9))
        }
        else -> String.format(Locale.US, "%.1f", fuelStats.instantLPer100Km.coerceIn(0.0, 49.9))
    }
    val instantConsumptionUnit = when {
        fuelStats.isFuelCutOff -> "FUEL CUT"
        telemetry.speedKmh < 3 -> if (imperial) "gal/h (IDLE)" else "L/h (IDLE)"
        imperial -> "MPG"
        else -> "L/100 km"
    }

    val avgConsumptionText = when {
        fuelStats.distanceKm < 0.05 -> "—"
        imperial -> {
            val mpg = if (fuelStats.avgLPer100Km > 0.1) 235.215 / fuelStats.avgLPer100Km else 0.0
            String.format(Locale.US, "%.1f MPG", mpg.coerceIn(0.0, 99.9))
        }
        else -> String.format(Locale.US, "%.1f L/100km", fuelStats.avgLPer100Km.coerceIn(0.0, 49.9))
    }

    val ecoColor = when {
        fuelStats.ecoScore >= 78 -> NeonEmerald
        fuelStats.ecoScore >= 55 -> NeonCyan
        else -> NeonAmber
    }
    val ecoLabel = when {
        fuelStats.ecoScore >= 85 -> "EXCELLENT"
        fuelStats.ecoScore >= 70 -> "GOOD ECO"
        fuelStats.ecoScore >= 50 -> "MODERATE"
        else -> "CAN IMPROVE"
    }

    val idlePct = if (fuelStats.totalTimeSec > 0.0) {
        ((fuelStats.idleTimeSec * 100.0) / fuelStats.totalTimeSec).toFloat().coerceIn(0f, 100f)
    } else 0f

    val tankCapL = settings.fuelTankCapacityL.toDouble().coerceIn(20.0, 150.0)
    val estRangeKm = if (fuelLevelLive && fuelStats.avgLPer100Km > 2.0) {
        val remainingLiters = tankCapL * (telemetry.fuelLevelPct / 100.0)
        (remainingLiters / fuelStats.avgLPer100Km) * 100.0
    } else if (fuelLevelLive) {
        val remainingLiters = tankCapL * (telemetry.fuelLevelPct / 100.0)
        (remainingLiters / 8.5) * 100.0
    } else null

    val tips = buildFuelSavingTips(telemetry, fuelStats, idlePct)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitVoid)
    ) {
        CockpitTopBar(
            title = "Fuel & Economy",
            subtitle = "${settings.fuelType.label} · ${String.format(Locale.US, "%.1fL", settings.engineDisplacementL)} · Trim ${String.format(Locale.US, "%+.0f%%", (settings.fuelCalibrationFactor - 1f) * 100f)}",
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
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showCalibrationDialog = true },
                            border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonEmerald),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("calibrate_fuel_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Match dashboard fuel", tint = NeonEmerald, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CALIBRATE", color = NeonEmerald, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = onResetFuelStats,
                            colors = ButtonDefaults.buttonColors(containerColor = CockpitSurface),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.55f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("reset_fuel_trip_button")
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset fuel trip", tint = NeonCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("RESET", color = NeonCyan, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            // Car Dashboard 4-Reading Live Comparison Grid (L/h, Instant L/100km, Avg L/100km, Distance Remaining)
            item {
                val instantLphValue = String.format(
                    Locale.US,
                    "%.2f",
                    if (imperial) instantRateGalH else fuelStats.instantRateLph
                )
                val instantLphUnit = if (imperial) "gal/h" else "L/h"
                val instantConsValue = when {
                    fuelStats.isFuelCutOff -> "0.0"
                    telemetry.speedKmh < 3 -> "—"
                    imperial -> {
                        val mpg = if (fuelStats.instantLPer100Km > 0.1) 235.215 / fuelStats.instantLPer100Km else 0.0
                        String.format(Locale.US, "%.1f", mpg.coerceIn(0.0, 99.9))
                    }
                    else -> String.format(Locale.US, "%.1f", fuelStats.instantLPer100Km.coerceIn(0.0, 49.9))
                }
                val instantConsUnit = if (imperial) "MPG" else "L/100km"
                val avgConsValue = when {
                    fuelStats.distanceKm < 0.05 -> "—"
                    imperial -> {
                        val mpg = if (fuelStats.avgLPer100Km > 0.1) 235.215 / fuelStats.avgLPer100Km else 0.0
                        String.format(Locale.US, "%.1f", mpg.coerceIn(0.0, 99.9))
                    }
                    else -> String.format(Locale.US, "%.1f", fuelStats.avgLPer100Km.coerceIn(0.0, 49.9))
                }
                val rangeValue = if (estRangeKm != null) {
                    val r = if (imperial) estRangeKm * 0.621371 else estRangeKm
                    String.format(Locale.US, "%.0f", r)
                } else "N/A"
                val rangeSub = if (fuelLevelLive) {
                    String.format(Locale.US, "Tank %.0f%% · %.0fL", telemetry.fuelLevelPct, tankCapL)
                } else {
                    "Needs PID 012F"
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FuelStatTile(
                            label = "INSTANT FUEL RATE",
                            value = if (fuelStats.isFuelCutOff) "0.00" else instantLphValue,
                            unit = instantLphUnit,
                            subtitle = when {
                                fuelStats.isFuelCutOff -> "Fuel cut (coasting)"
                                telemetry.speedKmh < 3 -> "Idle burn"
                                else -> "Live flow rate"
                            },
                            accent = if (fuelStats.isFuelCutOff) NeonEmerald else NeonCyan,
                            modifier = Modifier.weight(1f)
                        )
                        FuelStatTile(
                            label = "INSTANT FUEL",
                            value = instantConsValue,
                            unit = instantConsUnit,
                            subtitle = when {
                                fuelStats.isFuelCutOff -> "Fuel cut (coasting)"
                                telemetry.speedKmh < 3 -> "Moving ≥ 3 km/h"
                                else -> "Smoothed cluster"
                            },
                            accent = if (fuelStats.isFuelCutOff) NeonEmerald else NeonCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FuelStatTile(
                            label = "AVERAGE FUEL",
                            value = avgConsValue,
                            unit = instantConsUnit,
                            subtitle = String.format(Locale.US, "Trip %.2f %s", tripDistDisplay, distUnit),
                            accent = NeonAmber,
                            modifier = Modifier.weight(1f)
                        )
                        FuelStatTile(
                            label = "DISTANCE REMAINING",
                            value = rangeValue,
                            unit = if (estRangeKm != null) distUnit else "",
                            subtitle = rangeSub,
                            accent = NeonEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Compact Eco Score & Active Calculation Mode Card
            item {
                GlassCard(
                    borderColor = ecoColor.copy(alpha = 0.45f),
                    contentPadding = 14.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Eco, contentDescription = "Eco Score", tint = ecoColor, modifier = Modifier.size(20.dp))
                            Text(
                                "Eco Score: ${fuelStats.ecoScore}/100",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = ecoColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        StatusPill(
                            fuelStats.calcMethodLabel,
                            if (fuelStats.isFuelCutOff || fuelStats.usingMafSensor) NeonEmerald else NeonAmber,
                            leadingDot = fuelStats.usingMafSensor && !fuelStats.isFuelCutOff
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (fuelStats.ecoScore / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = ecoColor,
                        trackColor = TrackInactive
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(ecoLabel, ecoColor, leadingDot = false)
                        Text(
                            String.format(Locale.US, "Trim %+.0f%%", (settings.fuelCalibrationFactor - 1f) * 100f),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Trip Fuel Statistics Grid (2x2)
            item {
                val trimSum = telemetry.stftB1Pct + telemetry.ltftB1Pct
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FuelStatTile(
                            label = "FUEL USED",
                            value = String.format(Locale.US, "%.2f", if (imperial) tripFuelGal else fuelStats.fuelUsedLiters),
                            unit = volUnit,
                            subtitle = String.format(Locale.US, "%.2f %s distance", tripDistDisplay, distUnit),
                            accent = NeonCyan,
                            modifier = Modifier.weight(1f)
                        )
                        FuelStatTile(
                            label = "IDLE WASTE",
                            value = String.format(Locale.US, "%.2f", if (imperial) idleFuelGal else fuelStats.idleFuelLiters),
                            unit = volUnit,
                            subtitle = String.format(Locale.US, "%.0f%% of trip time", idlePct),
                            accent = if (idlePct > 25f) NeonAmber else NeonEmerald,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FuelStatTile(
                            label = "TOTAL FUEL TRIM",
                            value = if (stftLive || ltftLive) String.format(Locale.US, "%+.1f", trimSum) else "N/A",
                            unit = if (stftLive || ltftLive) "%" else "",
                            subtitle = if (stftLive || ltftLive) {
                                String.format(Locale.US, "STFT %+.1f · LTFT %+.1f", telemetry.stftB1Pct, telemetry.ltftB1Pct)
                            } else "Needs PID 0106/07",
                            accent = if (abs(trimSum) > 10f) NeonAmber else NeonEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        FuelStatTile(
                            label = "HARD ACCEL",
                            value = "${fuelStats.hardAccelCount}",
                            unit = "events",
                            subtitle = "Throttle above 65%",
                            accent = if (fuelStats.hardAccelCount > 3) NeonAmber else NeonCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Fuel Flow & Efficiency Timing Bar
            item {
                GlassCard(contentPadding = 14.dp) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                        Text("Driving Habits Breakdown", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    Spacer(Modifier.height(8.dp))
                    val mins = (fuelStats.totalTimeSec / 60.0).toInt()
                    val secs = (fuelStats.totalTimeSec % 60.0).toInt()
                    val idleMins = (fuelStats.idleTimeSec / 60.0).toInt()
                    val idleSecs = (fuelStats.idleTimeSec % 60.0).toInt()
                    MetricChipRow("Trip Duration", "${mins}m ${secs}s", TextPrimary)
                    MetricChipRow("Idle Time", "${idleMins}m ${idleSecs}s (${String.format(Locale.US, "%.0f%%", idlePct)})", if (idlePct > 25f) NeonAmber else NeonEmerald)
                    MetricChipRow(
                        "Instant Fuel Flow",
                        if (imperial) String.format(Locale.US, "%.2f gal/h", instantRateGalH) else String.format(Locale.US, "%.2f L/h", fuelStats.instantRateLph),
                        NeonCyan
                    )
                    MetricChipRow(
                        "Coolant Warmup",
                        if (telemetry.coolantTempC >= 80) "Optimal (Warm)" else "Cold (${if (imperial) "${(telemetry.coolantTempC * 9 / 5) + 32}°F" else "${telemetry.coolantTempC}°C"})",
                        if (telemetry.coolantTempC >= 80) NeonEmerald else NeonAmber
                    )
                }
            }

            // All Raw Fuel-Related Sensors Card
            item {
                GlassCard(borderColor = NeonCyan.copy(alpha = 0.35f), contentPadding = 14.dp) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                        Text("All Fuel-Related Sensors (OBD-II)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    Spacer(Modifier.height(8.dp))

                    MetricChipRow(
                        "Fuel Tank Level (012F)",
                        if (fuelLevelLive) String.format(Locale.US, "%.0f %%", telemetry.fuelLevelPct) else "N/A",
                        if (fuelLevelLive && telemetry.fuelLevelPct < 15f) NeonAmber else TextPrimary
                    )
                    MetricChipRow(
                        "Short Term Trim STFT (0106)",
                        if (stftLive) "${String.format(Locale.US, "%+.1f %%", telemetry.stftB1Pct)} · ${trimStatus(telemetry.stftB1Pct)}" else "N/A",
                        if (stftLive && abs(telemetry.stftB1Pct) > 8f) NeonAmber else NeonEmerald
                    )
                    MetricChipRow(
                        "Long Term Trim LTFT (0107)",
                        if (ltftLive) "${String.format(Locale.US, "%+.1f %%", telemetry.ltftB1Pct)} · ${trimStatus(telemetry.ltftB1Pct)}" else "N/A",
                        if (ltftLive && abs(telemetry.ltftB1Pct) > 8f) NeonAmber else NeonEmerald
                    )
                    MetricChipRow(
                        "Fuel Rail Pressure (0123)",
                        if (frpLive) {
                            if (imperial) String.format(Locale.US, "%.1f psi", telemetry.fuelRailPressureKpa * 0.145038f)
                            else "${telemetry.fuelRailPressureKpa} kPa"
                        } else "N/A",
                        NeonCyan
                    )
                    MetricChipRow(
                        "Mass Air Flow MAF (0110)",
                        if (mafLive) String.format(Locale.US, "%.1f g/s", telemetry.mafGs) else "N/A",
                        NeonCyan
                    )
                    MetricChipRow(
                        "Throttle Position TPS (0111)",
                        if (tpsLive) String.format(Locale.US, "%.0f %%", telemetry.throttlePct) else "N/A",
                        if (tpsLive && telemetry.throttlePct > 65f) NeonAmber else TextPrimary
                    )
                    MetricChipRow(
                        "Engine Load (0104)",
                        if (loadLive) String.format(Locale.US, "%.0f %%", telemetry.engineLoadPct) else "N/A",
                        if (loadLive && telemetry.engineLoadPct > 80f) NeonAmber else TextPrimary
                    )
                    MetricChipRow(
                        if (o2s1WideLive) "Wideband O2 B1S1 (AFR/λ)" else "O2 Upstream B1S1 (0114)",
                        when {
                            o2s1NarrowLive -> String.format(Locale.US, "%.2f V", telemetry.o2B1S1Voltage)
                            o2s1WideLive -> {
                                val extra = telemetry.o2B1S1WideVoltage?.let { String.format(Locale.US, " · %.2f V", it) }
                                    ?: telemetry.o2B1S1CurrentMa?.let { String.format(Locale.US, " · %+.2f mA", it) } ?: ""
                                String.format(Locale.US, "λ %.3f%s", telemetry.o2B1S1Lambda, extra)
                            }
                            else -> "N/A"
                        },
                        TextSecondary
                    )
                    MetricChipRow(
                        if (o2s2WideLive) "Wideband O2 B1S2 (AFR/λ)" else "O2 Downstream B1S2 (0115)",
                        when {
                            o2s2NarrowLive -> String.format(Locale.US, "%.2f V", telemetry.o2B1S2Voltage)
                            o2s2WideLive -> {
                                val extra = telemetry.o2B1S2WideVoltage?.let { String.format(Locale.US, " · %.2f V", it) }
                                    ?: telemetry.o2B1S2CurrentMa?.let { String.format(Locale.US, " · %+.2f mA", it) } ?: ""
                                String.format(Locale.US, "λ %.3f%s", telemetry.o2B1S2Lambda, extra)
                            }
                            else -> "N/A"
                        },
                        TextSecondary
                    )
                }
            }

            // Fuel Cost Calculator & Fill-Up Log (OBD Fusion style)
            item {
                GlassCard(borderColor = NeonCyan.copy(alpha = 0.45f), contentPadding = 14.dp) {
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
                            Icon(Icons.Rounded.Payments, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(20.dp))
                            Text(
                                "Fuel Cost & Fill-Up Log",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { showPriceDialog = true },
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Set fuel price", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PRICE", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, softWrap = false)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    val displayUnitPrice = if (imperial) settings.fuelPricePerLiter * 3.78541 else settings.fuelPricePerLiter
                    MetricChipRow("Current Fuel Price", String.format(Locale.US, "%s%.2f / %s", curr, displayUnitPrice, volUnit), NeonCyan)
                    MetricChipRow("Live Trip Fuel Cost", String.format(Locale.US, "%s%.2f", curr, liveTripCost), NeonEmerald)
                    MetricChipRow(
                        "Total Logged Refills",
                        String.format(
                            Locale.US,
                            "%s%.2f (%.1f %s)",
                            curr,
                            totalLoggedSpend,
                            if (imperial) totalLoggedLiters * 0.264172 else totalLoggedLiters,
                            volUnit
                        ),
                        TextPrimary
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { showFillUpDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("log_fillup_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = CockpitVoid, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("LOG FUEL FILL-UP", color = CockpitVoid, fontWeight = FontWeight.Bold)
                    }

                    if (fillUps.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        val fmt = SimpleDateFormat("MMM d, yyyy", Locale.US)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            fillUps.take(8).forEach { rec ->
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = CockpitSurface,
                                    border = BorderStroke(1.dp, TrackInactive)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                String.format(
                                                    Locale.US,
                                                    "%s%.2f · %.1f %s",
                                                    curr,
                                                    rec.totalCost,
                                                    if (imperial) rec.liters * 0.264172 else rec.liters,
                                                    volUnit
                                                ),
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = TextPrimary
                                            )
                                            Text(
                                                "${fmt.format(Date(rec.timestampMs))}${if (rec.odometerKm > 0) " · %,.0f %s".format(Locale.US, if (imperial) rec.odometerKm * 0.621371 else rec.odometerKm, distUnit) else ""}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                        }
                                        IconButton(onClick = { onDeleteFillUp(rec.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete refill", tint = NeonAmber)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Smart Driver Tips to Reduce Fuel Consumption
            item {
                GlassCard(borderColor = NeonEmerald.copy(alpha = 0.45f), contentPadding = 14.dp) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = NeonAmber, modifier = Modifier.size(22.dp))
                        Text("How to Reduce Fuel Consumption", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        tips.forEach { tip ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = CockpitSurface,
                                border = BorderStroke(1.dp, tip.accent.copy(alpha = 0.4f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        tip.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = tip.accent
                                    )
                                    Text(
                                        tip.body,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun FuelStatTile(
    label: String,
    value: String,
    unit: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier,
        borderColor = accent.copy(alpha = 0.38f),
        contentPadding = 14.dp
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        Spacer(Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                color = TextPrimary
            )
            if (unit.isNotBlank()) {
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
    }
}

private data class FuelTip(val title: String, val body: String, val accent: Color)

private fun trimStatus(pct: Float): String = when {
    pct > 10f -> "Running Lean"
    pct < -10f -> "Running Rich"
    abs(pct) > 5f -> "Slight Drift"
    else -> "Optimal"
}

private fun buildFuelSavingTips(
    t: TelemetrySnapshot,
    stats: FuelStatsState,
    idlePct: Float
): List<FuelTip> {
    val tips = mutableListOf<FuelTip>()
    if (idlePct > 20f) {
        tips.add(
            FuelTip(
                "High Idle Time Detected (${idlePct.toInt()}%)",
                "Shutting off the engine during stops longer than 60 seconds saves more fuel than restarting.",
                NeonAmber
            )
        )
    }
    if (stats.hardAccelCount >= 2 || t.throttlePct > 65f) {
        tips.add(
            FuelTip(
                "Ease Off Hard Acceleration",
                "Keeping throttle below 45% and shifting between 2,200–2,800 RPM can reduce fuel use by 10–15%.",
                NeonAmber
            )
        )
    }
    if (abs(t.ltftB1Pct) > 8f || abs(t.stftB1Pct) > 10f) {
        tips.add(
            FuelTip(
                "Check Fuel Trim Drift (${String.format(Locale.US, "%+.1f%%", t.ltftB1Pct)})",
                "Elevated fuel trims often point to a clogged air filter, small vacuum leak, or dirty injectors — fixing this improves MPG.",
                NeonAmber
            )
        )
    }
    if (t.coolantTempC in 1..74) {
        tips.add(
            FuelTip(
                "Engine Is Still Warming Up",
                "Cold engines inject extra fuel. Avoid revving hard until coolant reaches normal operating temperature.",
                NeonCyan
            )
        )
    }
    tips.add(
        FuelTip(
            "Use Engine Braking & Coasting",
            "Lift off the gas early before red lights or downhill grades. Modern ECUs cut fuel injection completely while coasting in gear.",
            NeonEmerald
        )
    )
    tips.add(
        FuelTip(
            "Sweet-Spot Highway Speed",
            "Aerodynamic drag rises sharply above 100 km/h (62 mph). Steady cruise and properly inflated tires maximize range.",
            NeonCyan
        )
    )
    return tips.take(5)
}

@Composable
private fun FuelPriceDialog(
    pricePerLiter: Double,
    currency: String,
    imperial: Boolean,
    onDismiss: () -> Unit,
    onSave: (Double, String) -> Unit
) {
    val initPrice = if (imperial) pricePerLiter * 3.78541 else pricePerLiter
    var priceText by remember { mutableStateOf(String.format(Locale.US, "%.2f", initPrice)) }
    var currText by remember { mutableStateOf(currency) }
    val unit = if (imperial) "gal" else "L"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CockpitSurface,
        title = { Text("Set Fuel Price", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Price per $unit") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonCyan, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                )
                OutlinedTextField(
                    value = currText,
                    onValueChange = { currText = it.take(3) },
                    label = { Text("Currency symbol ($, €, £, JOD)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonCyan, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val p = priceText.toDoubleOrNull()?.coerceIn(0.01, 200.0) ?: initPrice
                    val perL = if (imperial) p / 3.78541 else p
                    onSave(perL, currText.ifBlank { "$" })
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan)
            ) { Text("SAVE", color = CockpitVoid, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", color = TextSecondary) } }
    )
}

@Composable
private fun AddFillUpDialog(
    currentOdometerKm: Double,
    pricePerLiter: Double,
    currency: String,
    imperial: Boolean,
    onDismiss: () -> Unit,
    onSave: (FuelFillUpRecord) -> Unit
) {
    val volUnit = if (imperial) "gal" else "L"
    val distUnit = if (imperial) "mi" else "km"
    var volumeText by remember { mutableStateOf(if (imperial) "12.0" else "45.0") }
    var costText by remember {
        val defCost = 45.0 * pricePerLiter
        mutableStateOf(String.format(Locale.US, "%.2f", defCost))
    }
    var odoText by remember {
        val initOdo = if (currentOdometerKm > 0) (if (imperial) currentOdometerKm * 0.621371 else currentOdometerKm).toInt().toString() else ""
        mutableStateOf(initOdo)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CockpitSurface,
        title = { Text("Log Fuel Fill-Up", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = volumeText,
                    onValueChange = { volumeText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Volume ($volUnit)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonCyan, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                )
                OutlinedTextField(
                    value = costText,
                    onValueChange = { costText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Total Cost ($currency)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonCyan, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                )
                OutlinedTextField(
                    value = odoText,
                    onValueChange = { odoText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Odometer ($distUnit, optional)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonCyan, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val v = volumeText.toDoubleOrNull()?.coerceAtLeast(0.1) ?: 0.0
                    val liters = if (imperial) v * 3.78541 else v
                    val cost = costText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: (liters * pricePerLiter)
                    val rawOdo = odoText.toDoubleOrNull() ?: 0.0
                    val odoKm = if (imperial) rawOdo / 0.621371 else rawOdo
                    if (liters > 0.0) {
                        onSave(
                            FuelFillUpRecord(
                                id = UUID.randomUUID().toString(),
                                timestampMs = System.currentTimeMillis(),
                                odometerKm = odoKm,
                                liters = liters,
                                totalCost = cost
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan)
            ) { Text("SAVE", color = CockpitVoid, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", color = TextSecondary) } }
    )
}

@Composable
private fun FuelCalibrationDialog(
    settings: AppSettings,
    currentAvgL100: Double,
    imperial: Boolean,
    onDismiss: () -> Unit,
    onSave: (FuelType, Float, Float, Float?) -> Unit,
    onMatchDashboard: (Double) -> Boolean
) {
    var selectedFuel by remember { mutableStateOf(settings.fuelType) }
    var dispText by remember { mutableStateOf(String.format(Locale.US, "%.1f", settings.engineDisplacementL)) }
    var tankText by remember { mutableStateOf(String.format(Locale.US, "%.0f", settings.fuelTankCapacityL)) }
    var trimPctText by remember { mutableStateOf(String.format(Locale.US, "%.1f", (settings.fuelCalibrationFactor - 1f) * 100f)) }
    var dashMatchText by remember { mutableStateOf("") }
    var matchError by remember { mutableStateOf<String?>(null) }

    val avgLabel = if (currentAvgL100 >= 1.0) {
        if (imperial) String.format(Locale.US, "%.1f MPG", 235.215 / currentAvgL100)
        else String.format(Locale.US, "%.1f L/100km", currentAvgL100)
    } else "Drive briefly first"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CockpitSurface,
        title = { Text("Match Car Dashboard Fuel", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Set your fuel type, engine size, and tank size. You can also enter your dashboard's current trip average to auto-calibrate.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(FuelType.GASOLINE_E0, FuelType.GASOLINE_E10, FuelType.DIESEL).forEach { ft ->
                        val active = selectedFuel == ft
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clickable { selectedFuel = ft },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) NeonCyan.copy(alpha = 0.2f) else CockpitVoid,
                            border = BorderStroke(1.dp, if (active) NeonCyan else TrackInactive)
                        ) {
                            Text(
                                text = when (ft) {
                                    FuelType.GASOLINE_E0 -> "Gas E0"
                                    FuelType.GASOLINE_E10 -> "Gas E10"
                                    FuelType.DIESEL -> "Diesel"
                                    else -> ft.label
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (active) NeonCyan else TextSecondary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(FuelType.E85, FuelType.LPG).forEach { ft ->
                        val active = selectedFuel == ft
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clickable { selectedFuel = ft },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) NeonCyan.copy(alpha = 0.2f) else CockpitVoid,
                            border = BorderStroke(1.dp, if (active) NeonCyan else TrackInactive)
                        ) {
                            Text(
                                text = ft.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (active) NeonCyan else TextSecondary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dispText,
                        onValueChange = { dispText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Engine (L)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonCyan, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                    )
                    OutlinedTextField(
                        value = tankText,
                        onValueChange = { tankText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Tank (L)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonCyan, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                    )
                }
                OutlinedTextField(
                    value = trimPctText,
                    onValueChange = { trimPctText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' || ch == '+' } },
                    label = { Text("Manual Trim % (e.g. -8 or +6)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonCyan, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                )
                OutlinedTextField(
                    value = dashMatchText,
                    onValueChange = {
                        dashMatchText = it.filter { ch -> ch.isDigit() || ch == '.' }
                        matchError = null
                    },
                    label = {
                        Text(if (imperial) "Dashboard Avg MPG (app: $avgLabel)" else "Dashboard L/100km (app: $avgLabel)")
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonEmerald, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                )
                if (matchError != null) {
                    Text(matchError!!, style = MaterialTheme.typography.bodySmall, color = NeonAmber)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val dashVal = dashMatchText.toDoubleOrNull()
                    val disp = dispText.toFloatOrNull()?.coerceIn(0.6f, 8.0f) ?: settings.engineDisplacementL
                    val tank = tankText.toFloatOrNull()?.coerceIn(20.0f, 150.0f) ?: settings.fuelTankCapacityL
                    if (dashVal != null && dashVal > 0.1) {
                        val ok = onMatchDashboard(dashVal)
                        if (!ok) {
                            matchError = "Drive at least 0.1 km so ApexOBD has a trip average to match."
                        }
                    } else {
                        val trimPct = trimPctText.toFloatOrNull()?.coerceIn(-40f, 50f) ?: 0f
                        onSave(selectedFuel, disp, tank, (1f + trimPct / 100f).coerceIn(0.60f, 1.50f))
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan)
            ) { Text("APPLY", color = CockpitVoid, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", color = TextSecondary) } }
    )
}

