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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppSettings
import com.example.domain.model.ObdConnectionState
import com.example.domain.model.SensorCatalogItem
import com.example.domain.model.TelemetrySnapshot
import com.example.domain.model.UnitSystem
import com.example.domain.model.VehicleCatalog
import com.example.domain.model.displaySpeed
import com.example.domain.model.displaySpeedMph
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
import com.example.ui.theme.TrackInactive
import java.util.Locale

private val SENSOR_CATEGORIES = listOf("All", "Live Only", "Engine", "Thermal", "Air / Fuel", "Emissions", "Electrical", "Trip")

/**
 * Full Car Scanner Pro-style live OBD-II sensor browser showing every Mode $01 PID,
 * real values in Metric/Imperial, and clear N/A status when the ECU doesn't support a sensor.
 */
@Composable
fun AllSensorsScreen(
    connection: ObdConnectionState,
    telemetry: TelemetrySnapshot,
    settings: AppSettings,
    onBack: () -> Unit,
    onGoHome: () -> Unit,
    onOpenGarage: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    val imperial = settings.unitSystem == UnitSystem.IMPERIAL
    val sensors = VehicleCatalog.SENSOR_CATALOG
    val liveCount = sensors.count { it.pid in telemetry.updatedPids }

    val filtered = remember(query, selectedCategory, telemetry.updatedPids) {
        sensors.filter { item ->
            val catOk = when (selectedCategory) {
                "All" -> true
                "Live Only" -> item.pid in telemetry.updatedPids
                else -> item.category == selectedCategory
            }
            val qOk = query.isBlank() ||
                item.name.contains(query, ignoreCase = true) ||
                item.pid.contains(query, ignoreCase = true) ||
                item.shortCode.contains(query, ignoreCase = true)
            catOk && qOk
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitVoid)
    ) {
        CockpitTopBar(
            title = "All Sensors",
            subtitle = "$liveCount / ${sensors.size} sensors reporting live",
            connection = connection,
            onConnectionClick = onOpenGarage,
            onHomeClick = onGoHome
        )

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onBack),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = NeonCyan, modifier = Modifier.size(18.dp))
                Text("BACK TO MENU", style = MaterialTheme.typography.labelLarge, color = NeonCyan)
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search sensor name or PID (e.g. Oil, 010C)") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonCyan,
                    unfocusedBorderColor = CockpitGlassBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SENSOR_CATEGORIES.forEach { cat ->
                    val active = selectedCategory == cat
                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { selectedCategory = cat },
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) NeonCyan.copy(alpha = 0.2f) else CockpitSurface,
                        border = BorderStroke(1.dp, if (active) NeonCyan else TrackInactive)
                    ) {
                        Text(
                            text = cat,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) NeonCyan else TextSecondary,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filtered, key = { it.pid }) { item ->
                val isLive = item.pid in telemetry.updatedPids
                val isSupported = telemetry.supportedPids.isEmpty() || item.pid == "ATRV" || item.pid in telemetry.supportedPids
                val valueStr = if (isLive) formatSensorValue(item, telemetry, settings, imperial) else if (!isSupported) "N/A" else "—"
                val badgeLabel = when {
                    isLive -> "LIVE"
                    !isSupported -> "NOT SUPPORTED"
                    else -> "WAITING"
                }
                val badgeColor = when {
                    isLive -> NeonEmerald
                    !isSupported -> TextMuted
                    else -> NeonAmber
                }

                GlassCard(
                    borderColor = if (isLive) NeonEmerald.copy(alpha = 0.35f) else TrackInactive,
                    contentPadding = 14.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(item.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                            }
                            Spacer(Modifier.height(2.dp))
                            Text("${item.pid} · ${item.category} · ${item.description}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Spacer(Modifier.height(6.dp))
                            StatusPill(badgeLabel, badgeColor, leadingDot = isLive)
                        }
                        Text(
                            text = valueStr,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isLive) NeonCyan else TextMuted,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

private fun formatSensorValue(item: SensorCatalogItem, t: TelemetrySnapshot, settings: AppSettings, imperial: Boolean): String {
    fun fmtTemp(c: Int) = if (imperial) "${(c * 9 / 5) + 32} °F" else "$c °C"
    fun fmtPress(kpa: Int) = if (imperial) String.format(Locale.US, "%.1f psi", kpa * 0.145038f) else "$kpa kPa"
    return when (item.pid) {
        "010C" -> String.format(Locale.US, "%,d rpm", t.rpm)
        "010D" -> if (imperial) "${settings.displaySpeedMph(t.speedKmh)} mph" else "${settings.displaySpeed(t.speedKmh)} km/h"
        "0105" -> fmtTemp(t.coolantTempC)
        "0104" -> String.format(Locale.US, "%.0f %%", t.engineLoadPct)
        "0111" -> String.format(Locale.US, "%.0f %%", t.throttlePct)
        "0106" -> String.format(Locale.US, "%+.1f %%", t.stftB1Pct)
        "0107" -> String.format(Locale.US, "%+.1f %%", t.ltftB1Pct)
        "010B" -> fmtPress(t.mapKpa)
        "0110" -> String.format(Locale.US, "%.1f g/s", t.mafGs)
        "010E" -> String.format(Locale.US, "%+.1f °", t.timingAdvanceDeg)
        "010F" -> fmtTemp(t.intakeAirTempC)
        "0114" -> String.format(Locale.US, "%.2f V", t.o2B1S1Voltage)
        "0115" -> String.format(Locale.US, "%.2f V", t.o2B1S2Voltage)
        "0124" -> t.o2B1S1Lambda?.let { l ->
            val v = t.o2B1S1WideVoltage?.let { String.format(Locale.US, " · %.2f V", it) } ?: ""
            String.format(Locale.US, "λ %.3f%s", l, v)
        } ?: "—"
        "0125" -> t.o2B1S2Lambda?.let { l ->
            val v = t.o2B1S2WideVoltage?.let { String.format(Locale.US, " · %.2f V", it) } ?: ""
            String.format(Locale.US, "λ %.3f%s", l, v)
        } ?: "—"
        "0134" -> t.o2B1S1Lambda?.let { l ->
            val ma = t.o2B1S1CurrentMa?.let { String.format(Locale.US, " · %+.2f mA", it) } ?: ""
            String.format(Locale.US, "λ %.3f%s", l, ma)
        } ?: "—"
        "0135" -> t.o2B1S2Lambda?.let { l ->
            val ma = t.o2B1S2CurrentMa?.let { String.format(Locale.US, " · %+.2f mA", it) } ?: ""
            String.format(Locale.US, "λ %.3f%s", l, ma)
        } ?: "—"
        "0142", "ATRV" -> String.format(Locale.US, "%.2f V", t.batteryVoltage)
        "011F" -> "${t.runTimeSec / 60}m ${t.runTimeSec % 60}s"
        "0123" -> fmtPress(t.fuelRailPressureKpa)
        "012C" -> String.format(Locale.US, "%.0f %%", t.commandedEgrPct)
        "012F" -> String.format(Locale.US, "%.0f %%", t.fuelLevelPct)
        "0131" -> if (imperial) "${(t.distanceSinceClearKm * 0.621371f).toInt()} mi" else "${t.distanceSinceClearKm} km"
        "0133" -> fmtPress(t.barometricKpa)
        "0146" -> fmtTemp(t.ambientTempC)
        "015C" -> fmtTemp(t.oilTempC)
        else -> "—"
    }
}
