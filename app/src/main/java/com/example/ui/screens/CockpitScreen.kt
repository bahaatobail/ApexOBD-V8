package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.AppSettings
import com.example.domain.model.ConnectionStatus
import com.example.domain.model.GaugeCardId
import com.example.domain.model.ObdConnectionState
import com.example.domain.model.SimDriveMode
import com.example.domain.model.TelemetrySnapshot
import com.example.domain.model.TransportType
import com.example.domain.model.UnitSystem
import com.example.domain.model.VehicleProfile
import com.example.domain.model.displaySpeed
import com.example.domain.model.displaySpeedMph
import com.example.ui.components.BoostLoadBar
import com.example.ui.components.CockpitTopBar
import com.example.ui.components.ConnectionHealthBanner
import com.example.ui.components.GlassCard
import com.example.ui.components.RadialMiniGauge
import com.example.ui.components.RpmTachometer
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.ApexObdTheme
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
import java.util.Locale

@Composable
fun CockpitScreen(
    telemetry: TelemetrySnapshot,
    connection: ObdConnectionState,
    profile: VehicleProfile,
    settings: AppSettings = AppSettings(),
    gaugeOrder: List<GaugeCardId>,
    simDriveMode: SimDriveMode,
    dtcCount: Int,
    onMoveGauge: (from: Int, to: Int) -> Unit,
    onToggleHud: () -> Unit,
    onSetDriveMode: (SimDriveMode) -> Unit,
    onTriggerWot: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenSensors: () -> Unit = {},
    onToggleMatchSpeedometer: (Boolean) -> Unit = {},
    onRetryConnection: () -> Unit,
    onOpenGarage: () -> Unit
) {
    var editMode by remember { mutableStateOf(false) }
    val imperial = settings.unitSystem == UnitSystem.IMPERIAL
    val adjustedSpeedKmh = settings.displaySpeed(telemetry.speedKmh)
    val displaySpeed = if (imperial) settings.displaySpeedMph(telemetry.speedKmh) else adjustedSpeedKmh
    val displayCoolant = if (imperial) (telemetry.coolantTempC * 9 / 5) + 32 else telemetry.coolantTempC
    val tempUnit = if (imperial) "°F" else "°C"
    val showNaForMissing = connection.transportType != TransportType.SIMULATOR && connection.packetsReceived > 2

    val gearLabel = when {
        telemetry.speedKmh < 3 -> "N · IDLE"
        telemetry.speedKmh < 28 -> "D1"
        telemetry.speedKmh < 54 -> "D2"
        telemetry.speedKmh < 82 -> "D3"
        telemetry.speedKmh < 112 -> "D4"
        telemetry.speedKmh < 146 -> "D5"
        else -> "D6"
    }

    val coolantColor = when {
        telemetry.coolantTempC >= 104 -> NeonCrimson
        telemetry.coolantTempC >= 98 -> NeonAmber
        else -> NeonCyan
    }
    val voltageColor = when {
        telemetry.batteryVoltage < 11.8f -> NeonCrimson
        telemetry.batteryVoltage < 12.4f -> NeonAmber
        else -> NeonEmerald
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF162238), CockpitVoid, CockpitVoid)
                )
            )
    ) {
        val isLandscape = maxWidth > maxHeight
        if (isLandscape) {
            var editPage by remember { mutableStateOf(0) }
            val pageSize = 6
            val totalEditPages = ((gaugeOrder.size + pageSize - 1) / pageSize).coerceAtLeast(1)
            val safeEditPage = editPage.coerceIn(0, totalEditPages - 1)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CockpitTopBar(
                    title = "ApexOBD",
                    subtitle = profile.name,
                    connection = connection,
                    onConnectionClick = onOpenGarage,
                    compact = true,
                    trailingAction = {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("hud_toggle_button")
                                .clickable(onClick = onToggleHud),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = NeonCyan.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.5f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Rounded.FlipToFront, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(13.dp))
                                    Text("HUD", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = NeonCyan)
                                }
                            }
                        }
                    }
                )

                if (dtcCount > 0) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenDiagnostics),
                        shape = RoundedCornerShape(6.dp),
                        color = NeonAmber.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, NeonAmber)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, tint = NeonAmber, modifier = Modifier.size(14.dp))
                                Text("$dtcCount Fault Code(s) Detected — Tap to Inspect", style = MaterialTheme.typography.labelSmall, fontSize = 12.sp, color = NeonAmber, fontWeight = FontWeight.Bold)
                            }
                            StatusPill("VIEW", NeonAmber, leadingDot = false)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.fillMaxHeight().weight(0.45f)) {
                        GlassCard(
                            borderColor = if (telemetry.rpm >= profile.shiftLightRpm) NeonAmber.copy(alpha = 0.6f) else NeonCyan.copy(alpha = 0.25f),
                            cornerRadius = 18.dp,
                            contentPadding = 8.dp,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                                RpmTachometer(
                                    rpm = telemetry.rpm,
                                    speedKmh = displaySpeed,
                                    redlineRpm = profile.redlineRpm,
                                    shiftLightRpm = profile.shiftLightRpm,
                                    gearLabel = gearLabel,
                                    milOn = telemetry.milOn,
                                    isLive = connection.status == ConnectionStatus.CONNECTED && connection.isDataLive,
                                    speedUnit = if (imperial) "MPH" else "KM/H",
                                    shiftAlertEnabled = settings.shiftAlertEnabled,
                                    fillAvailableHeight = true,
                                    modifier = Modifier.weight(1f).fillMaxWidth()
                                )

                                if (connection.transportType == TransportType.SIMULATOR && connection.status == ConnectionStatus.CONNECTED) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        listOf(
                                            SimDriveMode.AUTO_CYCLE to "Auto",
                                            SimDriveMode.IDLE to "Idle",
                                            SimDriveMode.CITY to "City",
                                            SimDriveMode.HIGHWAY to "Hwy"
                                        ).forEach { (mode, label) ->
                                            val selected = simDriveMode == mode
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .minimumInteractiveComponentSize()
                                                    .height(48.dp)
                                                    .clickable { onSetDriveMode(mode) },
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (selected) NeonCyan.copy(alpha = 0.2f) else CockpitSurfaceElevated,
                                                border = BorderStroke(1.dp, if (selected) NeonCyan else Color.Transparent)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Text(label, fontSize = 12.sp, color = if (selected) NeonCyan else TextSecondary, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                                }
                                            }
                                        }
                                        Surface(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .height(48.dp)
                                                .clickable(onClick = onTriggerWot),
                                            shape = RoundedCornerShape(8.dp),
                                            color = NeonAmber.copy(alpha = 0.2f),
                                            border = BorderStroke(1.dp, NeonAmber)
                                        ) {
                                            Box(modifier = Modifier.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                                                Text("WOT", fontSize = 12.sp, color = NeonAmber, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(0.55f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (editMode) {
                            // Dedicated paged reorder panel so EVERY tile in gaugeOrder can be moved without scrolling
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clickable { editMode = false; editPage = 0 },
                                    shape = RoundedCornerShape(10.dp),
                                    color = NeonCyan.copy(alpha = 0.25f),
                                    border = BorderStroke(1.dp, NeonCyan)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(Icons.Rounded.DashboardCustomize, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("DONE REORDERING", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NeonCyan, maxLines = 1, softWrap = false)
                                    }
                                }
                            }

                            val startIdx = safeEditPage * pageSize
                            val pageGauges = gaugeOrder.drop(startIdx).take(pageSize).chunked(3)
                            Column(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                pageGauges.forEachIndexed { rowIdx, rowGauges ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        rowGauges.forEachIndexed { colIdx, gaugeId ->
                                            val globalIdx = startIdx + rowIdx * 3 + colIdx
                                            DraggableKpiTile(
                                                id = gaugeId,
                                                telemetry = telemetry,
                                                imperial = imperial,
                                                showNaForMissing = showNaForMissing,
                                                index = globalIdx,
                                                total = gaugeOrder.size,
                                                editMode = true,
                                                onSwap = { delta -> onMoveGauge(globalIdx, (globalIdx + delta).coerceIn(0, gaugeOrder.lastIndex)) },
                                                modifier = Modifier.weight(1f).fillMaxHeight()
                                            )
                                        }
                                        repeat(3 - rowGauges.size) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }

                            if (totalEditPages > 1) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clickable(enabled = safeEditPage > 0) { editPage = (safeEditPage - 1).coerceAtLeast(0) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = CockpitSurfaceElevated,
                                        border = BorderStroke(1.dp, if (safeEditPage > 0) NeonCyan else TextMuted.copy(alpha = 0.3f))
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("PREV", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (safeEditPage > 0) NeonCyan else TextMuted)
                                        }
                                    }
                                    Text(
                                        text = "PAGE ${safeEditPage + 1} / $totalEditPages",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextSecondary,
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    )
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clickable(enabled = safeEditPage < totalEditPages - 1) { editPage = (safeEditPage + 1).coerceAtMost(totalEditPages - 1) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = CockpitSurfaceElevated,
                                        border = BorderStroke(1.dp, if (safeEditPage < totalEditPages - 1) NeonCyan else TextMuted.copy(alpha = 0.3f))
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("NEXT", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (safeEditPage < totalEditPages - 1) NeonCyan else TextMuted)
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth().weight(0.95f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                RadialMiniGauge(
                                    label = "COOLANT",
                                    valueText = if (showNaForMissing && "0105" !in telemetry.updatedPids) "N/A" else "$displayCoolant",
                                    unit = tempUnit,
                                    value = telemetry.coolantTempC.toFloat(),
                                    minValue = 20f,
                                    maxValue = 120f,
                                    accentColor = coolantColor,
                                    compact = true,
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                                RadialMiniGauge(
                                    label = "BATTERY",
                                    valueText = if (showNaForMissing && "ATRV" !in telemetry.updatedPids && "0142" !in telemetry.updatedPids) "N/A" else String.format(Locale.US, "%.1f", telemetry.batteryVoltage),
                                    unit = "VOLTS",
                                    value = telemetry.batteryVoltage,
                                    minValue = 10.5f,
                                    maxValue = 15.5f,
                                    accentColor = voltageColor,
                                    compact = true,
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                            }

                            BoostLoadBar(
                                loadPct = telemetry.engineLoadPct,
                                boostBar = telemetry.boostBar,
                                throttlePct = telemetry.throttlePct,
                                useImperial = imperial,
                                compact = true
                            )

                            // Compact single row: small EDIT, small ALL SENSORS, and +5 km/h speedometer switch
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("cockpit_edit_button")
                                        .clickable { editMode = true; editPage = 0 },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = CockpitSurfaceElevated,
                                        border = BorderStroke(1.dp, TextMuted.copy(alpha = 0.45f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Rounded.DashboardCustomize, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                                            Text("EDIT", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextSecondary, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("cockpit_all_sensors_button")
                                        .clickable(onClick = onOpenSensors),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = CockpitSurfaceElevated,
                                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.45f))
                                    ) {
                                        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                                            Text("SENSORS", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = NeonCyan, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }

                                Spacer(Modifier.weight(1f))

                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("cockpit_speed_offset_toggle")
                                        .clickable { onToggleMatchSpeedometer(!settings.matchCarSpeedometer) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (settings.matchCarSpeedometer) NeonEmerald.copy(alpha = 0.22f) else CockpitSurfaceElevated,
                                        border = BorderStroke(1.dp, if (settings.matchCarSpeedometer) NeonEmerald else TextMuted.copy(alpha = 0.45f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Speed,
                                                contentDescription = "Match car speedometer +5 km/h",
                                                tint = if (settings.matchCarSpeedometer) NeonEmerald else TextSecondary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                if (settings.matchCarSpeedometer) "SPD +5 ON" else "SPD +5 OFF",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (settings.matchCarSpeedometer) NeonEmerald else TextSecondary,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }

                            val firstSixGauges = gaugeOrder.take(6).chunked(3)
                            firstSixGauges.forEachIndexed { rowIdx, rowGauges ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().weight(0.72f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rowGauges.forEachIndexed { colIdx, gaugeId ->
                                        val globalIdx = rowIdx * 3 + colIdx
                                        DraggableKpiTile(
                                            id = gaugeId,
                                            telemetry = telemetry,
                                            imperial = imperial,
                                            showNaForMissing = showNaForMissing,
                                            index = globalIdx,
                                            total = gaugeOrder.size,
                                            editMode = false,
                                            compact = true,
                                            onSwap = { delta -> onMoveGauge(globalIdx, (globalIdx + delta).coerceIn(0, gaugeOrder.lastIndex)) },
                                            modifier = Modifier.weight(1f).fillMaxHeight()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Portrait fallback
            Column(modifier = Modifier.fillMaxSize()) {
            CockpitTopBar(
                title = "ApexOBD Cockpit",
                subtitle = "${profile.yearRange} ${profile.name} · ${profile.engine.substringBefore("(").trim()}",
                connection = connection,
                onConnectionClick = onOpenGarage,
                trailingAction = {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("hud_toggle_button")
                            .clickable(onClick = onToggleHud),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = NeonCyan.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.FlipToFront,
                                    contentDescription = "Open HUD Mode",
                                    tint = NeonCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    "HUD",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = NeonCyan
                                )
                            }
                        }
                    }
                }
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live Connection Health Strip (always shown on real adapters or if stalled/disconnected)
                if (connection.transportType != TransportType.SIMULATOR ||
                    connection.status != ConnectionStatus.CONNECTED ||
                    !connection.isDataLive
                ) {
                    item {
                        ConnectionHealthBanner(
                            connection = connection,
                            onRetry = onRetryConnection,
                            onOpenGarage = onOpenGarage
                        )
                    }
                }

                // Active MIL Banner when DTCs present
                if (dtcCount > 0) {
                    item {
                        GlassCard(
                            borderColor = NeonAmber.copy(alpha = 0.65f),
                            contentPadding = 12.dp,
                            onClick = onOpenDiagnostics,
                            modifier = Modifier.testTag("mil_banner_card")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Warning,
                                        contentDescription = "Fault warning",
                                        tint = NeonAmber,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            "$dtcCount Diagnostic Code${if (dtcCount > 1) "s" else ""} Detected",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = NeonAmber
                                        )
                                        Text(
                                            "Tap to inspect Mode $03/$07 & Mode $06 results",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                StatusPill("VIEW", NeonAmber, leadingDot = false)
                            }
                        }
                    }
                }

                // Hero 60fps Sweeping RPM Tachometer + Speed Cluster
                item {
                    GlassCard(
                        borderColor = if (telemetry.rpm >= profile.shiftLightRpm) NeonAmber.copy(alpha = 0.6f) else NeonCyan.copy(alpha = 0.25f),
                        cornerRadius = 24.dp,
                        contentPadding = 12.dp
                    ) {
                        RpmTachometer(
                            rpm = telemetry.rpm,
                            speedKmh = displaySpeed,
                            redlineRpm = profile.redlineRpm,
                            shiftLightRpm = profile.shiftLightRpm,
                            gearLabel = gearLabel,
                            milOn = telemetry.milOn,
                            isLive = connection.status == ConnectionStatus.CONNECTED && connection.isDataLive,
                            speedUnit = if (imperial) "MPH" else "KM/H",
                            shiftAlertEnabled = settings.shiftAlertEnabled
                        )

                        // Quick Simulator Drive Mode Controls (only when actively running Demo Simulator)
                        AnimatedVisibility(
                            visible = connection.transportType == TransportType.SIMULATOR &&
                                connection.status == ConnectionStatus.CONNECTED
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(
                                    SimDriveMode.AUTO_CYCLE to "Auto",
                                    SimDriveMode.IDLE to "Idle",
                                    SimDriveMode.CITY to "City",
                                    SimDriveMode.HIGHWAY to "Hwy"
                                ).forEach { (mode, label) ->
                                    val selected = simDriveMode == mode
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .clickable { onSetDriveMode(mode) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selected) NeonCyan.copy(alpha = 0.18f) else CockpitSurfaceElevated,
                                            border = BorderStroke(
                                                1.dp,
                                                if (selected) NeonCyan else Color.Transparent
                                            )
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selected) NeonCyan else TextSecondary,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("wot_pull_button")
                                        .clickable(onClick = onTriggerWot),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = NeonAmber.copy(alpha = 0.18f),
                                        border = BorderStroke(1.dp, NeonAmber.copy(alpha = 0.65f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(Icons.Rounded.FlashOn, contentDescription = "WOT Pull", tint = NeonAmber, modifier = Modifier.size(14.dp))
                                            Text("WOT", style = MaterialTheme.typography.labelSmall, color = NeonAmber, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Dual Radial Mini Gauges (Coolant & Battery Voltage)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RadialMiniGauge(
                            label = "COOLANT TEMP",
                            valueText = if (showNaForMissing && "0105" !in telemetry.updatedPids) "N/A" else "$displayCoolant",
                            unit = tempUnit,
                            value = telemetry.coolantTempC.toFloat(),
                            minValue = 20f,
                            maxValue = 120f,
                            accentColor = coolantColor,
                            modifier = Modifier.weight(1f)
                        )
                        RadialMiniGauge(
                            label = "BATTERY BUS",
                            valueText = if (showNaForMissing && "ATRV" !in telemetry.updatedPids && "0142" !in telemetry.updatedPids) {
                                "N/A"
                            } else {
                                String.format(Locale.US, "%.1f", telemetry.batteryVoltage)
                            },
                            unit = "VOLTS",
                            value = telemetry.batteryVoltage,
                            minValue = 10.5f,
                            maxValue = 15.5f,
                            accentColor = voltageColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Boost / Load Animated Spring Bar
                item {
                    BoostLoadBar(
                        loadPct = telemetry.engineLoadPct,
                        boostBar = telemetry.boostBar,
                        throttlePct = telemetry.throttlePct,
                        useImperial = imperial
                    )
                }

                // Customizable Drag-and-Drop KPI Gauge Grid
                item {
                    SectionHeader(
                        title = "Live KPI Grid",
                        subtitle = if (editMode) "Long-press drag or use arrows to reorder" else "Tap Customize to rearrange tiles",
                        trailing = {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("customize_grid_button")
                                    .clickable { editMode = !editMode },
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (editMode) NeonCyan.copy(alpha = 0.2f) else CockpitSurfaceElevated,
                                    border = BorderStroke(1.dp, if (editMode) NeonCyan else TextMuted.copy(alpha = 0.3f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.DashboardCustomize,
                                            contentDescription = "Customize grid",
                                            tint = if (editMode) NeonCyan else TextSecondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            if (editMode) "DONE" else "EDIT",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (editMode) NeonCyan else TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    )
                }

                val rows = gaugeOrder.chunked(2)
                items(rows.size) { rowIdx ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rows[rowIdx].forEachIndexed { colIdx, gaugeId ->
                            val globalIdx = rowIdx * 2 + colIdx
                            DraggableKpiTile(
                                id = gaugeId,
                                telemetry = telemetry,
                                imperial = imperial,
                                showNaForMissing = showNaForMissing,
                                index = globalIdx,
                                total = gaugeOrder.size,
                                editMode = editMode,
                                onSwap = { delta -> onMoveGauge(globalIdx, (globalIdx + delta).coerceIn(0, gaugeOrder.lastIndex)) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rows[rowIdx].size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }

                item {
                    GlassCard(
                        borderColor = NeonCyan.copy(alpha = 0.35f),
                        contentPadding = 14.dp,
                        onClick = onOpenSensors,
                        modifier = Modifier.testTag("cockpit_all_sensors_link")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("View All 23 Live Sensors", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(
                                    "${telemetry.updatedPids.size} reporting live right now · Tap to inspect all PIDs",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            StatusPill("OPEN", NeonCyan, leadingDot = false)
                        }
                    }
                }

                item { Spacer(Modifier.height(12.dp)) }
            }
        }
      }
    }
}

@Composable
private fun DraggableKpiTile(
    id: GaugeCardId,
    telemetry: TelemetrySnapshot,
    imperial: Boolean,
    showNaForMissing: Boolean,
    index: Int,
    total: Int,
    editMode: Boolean,
    compact: Boolean = false,
    onSwap: (delta: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var dragY by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }

    val pidKey = when (id) {
        GaugeCardId.COOLANT -> "0105"
        GaugeCardId.LOAD -> "0104"
        GaugeCardId.STFT -> "0106"
        GaugeCardId.LTFT -> "0107"
        GaugeCardId.BATTERY -> "ATRV"
        GaugeCardId.MAF -> "0110"
        GaugeCardId.MAP -> "010B"
        GaugeCardId.TIMING -> "010E"
        GaugeCardId.THROTTLE -> "0111"
        GaugeCardId.IAT -> "010F"
    }
    val hasLiveValue = !showNaForMissing || pidKey in telemetry.updatedPids || (id == GaugeCardId.BATTERY && "0142" in telemetry.updatedPids)

    val unitLabel = when (id) {
        GaugeCardId.COOLANT, GaugeCardId.IAT -> if (imperial) "°F" else "°C"
        GaugeCardId.MAP -> if (imperial) "psi" else "kPa"
        else -> id.unit
    }

    val (rawValueText, accent, icon) = when (id) {
        GaugeCardId.COOLANT -> Triple(
            "${if (imperial) (telemetry.coolantTempC * 9 / 5) + 32 else telemetry.coolantTempC}",
            if (telemetry.coolantTempC >= 100) NeonAmber else NeonCyan,
            Icons.Rounded.Thermostat
        )
        GaugeCardId.LOAD -> Triple(
            String.format(Locale.US, "%.0f", telemetry.engineLoadPct),
            if (telemetry.engineLoadPct >= 82f) NeonAmber else NeonCyan,
            Icons.Rounded.Speed
        )
        GaugeCardId.STFT -> Triple(
            String.format(Locale.US, "%+.1f", telemetry.stftB1Pct),
            if (kotlin.math.abs(telemetry.stftB1Pct) > 10f) NeonAmber else NeonEmerald,
            Icons.Rounded.LocalGasStation
        )
        GaugeCardId.LTFT -> Triple(
            String.format(Locale.US, "%+.1f", telemetry.ltftB1Pct),
            if (kotlin.math.abs(telemetry.ltftB1Pct) > 8f) NeonAmber else NeonEmerald,
            Icons.Rounded.LocalGasStation
        )
        GaugeCardId.BATTERY -> Triple(
            String.format(Locale.US, "%.2f", telemetry.batteryVoltage),
            if (telemetry.batteryVoltage < 12.2f) NeonAmber else NeonEmerald,
            Icons.Rounded.Bolt
        )
        GaugeCardId.MAF -> Triple(
            String.format(Locale.US, "%.1f", telemetry.mafGs),
            NeonCyan,
            Icons.Rounded.Speed
        )
        GaugeCardId.MAP -> Triple(
            if (imperial) String.format(Locale.US, "%.1f", telemetry.mapKpa * 0.145038f) else "${telemetry.mapKpa}",
            NeonCyan,
            Icons.Rounded.Speed
        )
        GaugeCardId.TIMING -> Triple(
            String.format(Locale.US, "%+.1f", telemetry.timingAdvanceDeg),
            NeonCyan,
            Icons.Rounded.Bolt
        )
        GaugeCardId.THROTTLE -> Triple(
            String.format(Locale.US, "%.0f", telemetry.throttlePct),
            if (telemetry.throttlePct > 80f) NeonAmber else NeonCyan,
            Icons.Rounded.FlashOn
        )
        GaugeCardId.IAT -> Triple(
            "${if (imperial) (telemetry.intakeAirTempC * 9 / 5) + 32 else telemetry.intakeAirTempC}",
            if (telemetry.intakeAirTempC > 55) NeonAmber else NeonCyan,
            Icons.Rounded.Thermostat
        )
    }
    val valueText = if (hasLiveValue) rawValueText else "N/A"
    val displayAccent = if (hasLiveValue) accent else TextMuted

    GlassCard(
        modifier = modifier
            .graphicsLayer {
                translationY = dragY
                scaleX = if (dragging) 1.04f else 1f
                scaleY = if (dragging) 1.04f else 1f
            }
            .pointerInput(index, editMode) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { dragging = true },
                    onDragEnd = {
                        when {
                            dragY > 45f -> onSwap(2)
                            dragY < -45f -> onSwap(-2)
                        }
                        dragY = 0f
                        dragging = false
                    },
                    onDragCancel = {
                        dragY = 0f
                        dragging = false
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragY += dragAmount.y
                    }
                )
            },
        borderColor = if (dragging || editMode) NeonCyan.copy(alpha = 0.6f) else accent.copy(alpha = 0.28f),
        cornerRadius = if (compact) 12.dp else 16.dp,
        contentPadding = if (compact) 8.dp else 12.dp
    ) {
        Column(
            modifier = if (compact) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
            verticalArrangement = if (compact) Arrangement.Center else Arrangement.Top
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(icon, contentDescription = id.title, tint = displayAccent, modifier = Modifier.size(if (compact) 15.dp else 16.dp))
                    Text(
                        id.title,
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = if (compact) 12.sp else 12.sp,
                        fontWeight = if (compact) FontWeight.SemiBold else FontWeight.Medium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (editMode) {
                    Icon(Icons.Rounded.DragIndicator, contentDescription = "Drag handle", tint = NeonCyan, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(if (compact) 2.dp else 6.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = valueText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 26.sp else 26.sp,
                    color = if (hasLiveValue) TextPrimary else TextMuted,
                    maxLines = 1,
                    softWrap = false
                )
                if (hasLiveValue) {
                    Text(
                        text = unitLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 12.sp,
                        color = displayAccent,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }
        }
        if (editMode) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { onSwap(-1) },
                    enabled = index > 0
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Move earlier",
                        tint = if (index > 0) NeonCyan else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { onSwap(1) },
                    enabled = index < total - 1
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Move later",
                        tint = if (index < total - 1) NeonCyan else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Preview(widthDp = 930, heightDp = 550, name = "Cockpit Screen Landscape 930x550")
@Composable
fun CockpitScreenLandscapePreview() {
    ApexObdTheme {
        CockpitScreen(
            connection = ObdConnectionState(status = ConnectionStatus.CONNECTED, transportType = TransportType.SIMULATOR, endpointLabel = "Simulator", packetsReceived = 42, isDataLive = true),
            telemetry = TelemetrySnapshot(rpm = 2500, speedKmh = 60, coolantTempC = 90, batteryVoltage = 14.2f, engineLoadPct = 45f),
            profile = VehicleProfile("test", "Apex Sedan", "2020-2024", "2.0L Turbo", "CAN", "6", 6500, 7000, 200),
            settings = AppSettings(),
            gaugeOrder = listOf(GaugeCardId.COOLANT, GaugeCardId.LOAD, GaugeCardId.STFT, GaugeCardId.LTFT, GaugeCardId.BATTERY, GaugeCardId.MAF),
            simDriveMode = SimDriveMode.CITY,
            dtcCount = 0,
            onMoveGauge = { _, _ -> },
            onToggleHud = {},
            onSetDriveMode = {},
            onTriggerWot = {},
            onOpenDiagnostics = {},
            onOpenSensors = {},
            onRetryConnection = {},
            onOpenGarage = {}
        )
    }
}
