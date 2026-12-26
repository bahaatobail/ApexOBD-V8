package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.domain.model.AppSettings
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.domain.model.ObdConnectionState
import com.example.domain.model.VehicleProfile
import com.example.ui.components.CockpitTopBar
import com.example.ui.components.ConnectionHealthBanner
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Clean, high-contrast Car Scanner Pro-inspired hub menu with large easy-to-tap options.
 */
@Composable
fun MenuHubScreen(
    connection: ObdConnectionState,
    activeProfile: VehicleProfile,
    settings: AppSettings,
    activeSensorCount: Int,
    terminalLineCount: Int,
    dtcCount: Int,
    fuelEcoScore: Int = 88,
    overdueServiceCount: Int = 0,
    customPidCount: Int = 4,
    onOpenGarage: () -> Unit,
    onOpenFuel: () -> Unit = {},
    onOpenBatteryTest: () -> Unit = {},
    onOpenCustomPids: () -> Unit = {},
    onOpenMaintenance: () -> Unit = {},
    onOpenSensors: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenSettings: () -> Unit,
    onSaveUnifiedLog: () -> Result<String> = { Result.failure(IllegalStateException("Save unavailable")) },
    onRetryConnection: () -> Unit,
    onGoHome: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var logSaveStatus by remember { mutableStateOf<String?>(null) }
    var logSaveIsError by remember { mutableStateOf(false) }

    fun performLogSave() {
        logSaveIsError = false
        logSaveStatus = "Saving unified log..."
        scope.launch {
            val res = withContext(Dispatchers.IO) { onSaveUnifiedLog() }
            res.fold(
                onSuccess = { msg ->
                    logSaveIsError = false
                    logSaveStatus = msg
                },
                onFailure = { err ->
                    logSaveIsError = true
                    logSaveStatus = "Save error: ${err.message ?: err.javaClass.simpleName}"
                }
            )
        }
    }

    val storagePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) performLogSave() else {
            logSaveIsError = true
            logSaveStatus = "Storage permission denied."
        }
    }

    fun requestSaveLog() {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) performLogSave() else storagePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            performLogSave()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitVoid)
    ) {
        CockpitTopBar(
            title = "Pro Menu",
            subtitle = "All tools, vehicles & settings in one place",
            connection = connection,
            onConnectionClick = onOpenGarage,
            onHomeClick = onGoHome
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassCard(
                    borderColor = NeonEmerald.copy(alpha = 0.5f),
                    contentPadding = 12.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Save,
                            contentDescription = "Save Unified Log",
                            tint = NeonEmerald,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Unified Log",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = TextPrimary
                            )
                            Text(
                                "Save APP + DIAG + OBD + Trip summaries",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Button(
                            onClick = { requestSaveLog() },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald),
                            modifier = Modifier.height(48.dp).testTag("menu_save_unified_log_button")
                        ) {
                            Text("SAVE LOG", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CockpitVoid, maxLines = 1, softWrap = false)
                        }
                    }
                    if (!logSaveStatus.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = logSaveStatus.orEmpty(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = if (logSaveIsError) NeonAmber else NeonEmerald
                        )
                    }
                }
            }

            item {
                ConnectionHealthBanner(
                    connection = connection,
                    onRetry = onRetryConnection,
                    onOpenGarage = onOpenGarage
                )
            }

            item {
                MenuTileCard(
                    title = "Connection & Vehicle Garage",
                    subtitle = "${activeProfile.name} · 6,861 cars & vans",
                    badge = "GARAGE",
                    accent = NeonCyan,
                    icon = Icons.Rounded.DirectionsCar,
                    testTag = "menu_garage_tile",
                    onClick = onOpenGarage
                )
            }

            item {
                MenuTileCard(
                    title = "Fuel Data & Economy",
                    subtitle = "Consumption, idle waste, fuel trims & saving tips",
                    badge = "ECO $fuelEcoScore",
                    accent = NeonEmerald,
                    icon = Icons.Rounded.LocalGasStation,
                    testTag = "menu_fuel_tile",
                    onClick = onOpenFuel
                )
            }

            item {
                MenuTileCard(
                    title = "All Live Sensors",
                    subtitle = "Browse every OBD-II PID with live values & N/A status",
                    badge = "$activeSensorCount LIVE",
                    accent = NeonCyan,
                    icon = Icons.Rounded.Sensors,
                    testTag = "menu_sensors_tile",
                    onClick = onOpenSensors
                )
            }

            item {
                MenuTileCard(
                    title = "Diagnostics & Code Lookup",
                    subtitle = "Scan Mode $02/$03/$06/$07/$0A & search any DTC code",
                    badge = if (dtcCount == 0) "CLEAR" else "$dtcCount DTC",
                    accent = if (dtcCount == 0) NeonEmerald else NeonAmber,
                    icon = Icons.Rounded.MedicalServices,
                    testTag = "menu_diag_tile",
                    onClick = onOpenDiagnostics
                )
            }

            item {
                MenuTileCard(
                    title = "Battery & Alternator Test",
                    subtitle = "One-tap resting, cranking & charging health check",
                    badge = "HEALTH",
                    accent = NeonEmerald,
                    icon = Icons.Rounded.BatteryChargingFull,
                    testTag = "menu_battery_tile",
                    onClick = onOpenBatteryTest
                )
            }

            item {
                MenuTileCard(
                    title = "Service & Maintenance",
                    subtitle = "Oil, filters, spark plugs, brakes & odometer reminders",
                    badge = if (overdueServiceCount > 0) "$overdueServiceCount DUE" else "OK",
                    accent = if (overdueServiceCount > 0) NeonAmber else NeonEmerald,
                    icon = Icons.Rounded.Build,
                    testTag = "menu_maintenance_tile",
                    onClick = onOpenMaintenance
                )
            }

            item {
                MenuTileCard(
                    title = "Custom PID Builder",
                    subtitle = "Add & live-test custom OBD-II commands & formulas",
                    badge = "$customPidCount PIDS",
                    accent = NeonViolet,
                    icon = Icons.Rounded.Science,
                    testTag = "menu_custom_pids_tile",
                    onClick = onOpenCustomPids
                )
            }

            item {
                MenuTileCard(
                    title = "Settings & Display",
                    subtitle = "${settings.unitSystem.speedUnit} · ${settings.pollingSpeed.label} · ${settings.backgroundRefreshMode.label}",
                    badge = "SETUP",
                    accent = NeonViolet,
                    icon = Icons.Rounded.Settings,
                    testTag = "menu_settings_tile",
                    onClick = onOpenSettings
                )
            }

            item {
                MenuTileCard(
                    title = "ELM327 AT Terminal",
                    subtitle = "Standalone console for raw AT & OBD-II hex commands",
                    badge = "$terminalLineCount LOGS",
                    accent = NeonAmber,
                    icon = Icons.Rounded.Terminal,
                    testTag = "menu_terminal_tile",
                    onClick = onOpenTerminal
                )
            }

            item {
                GlassCard(
                    borderColor = NeonCyan.copy(alpha = 0.25f),
                    contentPadding = 16.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Bluetooth,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            "Quick Connection Tip",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "For the most stable live gauges, turn ignition ON first, pair your adapter once in Android Bluetooth settings, then choose your car brand inside Garage.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun MenuTileCard(
    title: String,
    subtitle: String,
    badge: String,
    accent: Color,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    GlassCard(
        borderColor = accent.copy(alpha = 0.42f),
        contentPadding = 16.dp,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(26.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StatusPill(badge, accent, leadingDot = false)
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Open $title",
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
