package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.CatalogMakeSummary
import com.example.data.CatalogVehicleEntity
import com.example.data.VehiclesDbRepository
import com.example.domain.model.ConnectionStatus
import com.example.domain.model.ObdConnectionState
import com.example.domain.model.TerminalLogLine
import com.example.domain.model.TransportType
import com.example.domain.model.VehicleInfo
import com.example.domain.model.VehicleProfile
import com.example.obd.DiscoveredObdDevice
import com.example.ui.components.CockpitTopBar
import com.example.ui.components.ConnectionHealthBanner
import com.example.ui.components.GlassCard
import com.example.ui.components.MetricChipRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.CockpitGlassBorder
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackInactive
import java.util.Locale
import java.util.UUID

@Composable
fun GarageScreen(
    connection: ObdConnectionState,
    activeProfile: VehicleProfile,
    profiles: List<VehicleProfile>,
    vehicleInfo: VehicleInfo,
    terminalLogs: List<TerminalLogLine>,
    discoveredDevices: List<DiscoveredObdDevice>,
    isScanningDevices: Boolean,
    deviceScanMessage: String?,
    hasBluetoothPermissions: Boolean,
    catalogCount: Int,
    isCatalogImporting: Boolean,
    catalogKindFilter: String,
    catalogSelectedMakeSlug: String?,
    catalogSearchQuery: String,
    catalogMakes: List<CatalogMakeSummary>,
    catalogModels: List<CatalogVehicleEntity>,
    onCatalogKindChange: (String) -> Unit,
    onCatalogMakeChange: (String?) -> Unit,
    onCatalogSearchChange: (String) -> Unit,
    onClearCatalogFilters: () -> Unit,
    onSelectCatalogVehicle: (CatalogVehicleEntity) -> Unit,
    onRequestBluetoothPermissions: () -> Unit,
    onRefreshPairedDevices: () -> Unit,
    onStartBleScan: () -> Unit,
    onStopBleScan: () -> Unit,
    onClearDiscoveredDevices: () -> Unit,
    onSelectProfile: (VehicleProfile) -> Unit,
    onAddProfile: (VehicleProfile) -> Unit,
    onConnect: (TransportType, String) -> Unit,
    onRetry: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenTerminal: () -> Unit,
    onGoHome: () -> Unit
) {
    val initialTransport = if (connection.transportType == TransportType.SIMULATOR || connection.transportType == TransportType.BLUETOOTH_CLASSIC) {
        connection.transportType
    } else {
        TransportType.BLUETOOTH_CLASSIC
    }
    var selectedTransport by remember { mutableStateOf(initialTransport) }
    var endpointInput by remember { mutableStateOf(connection.endpointLabel.takeIf { it.contains(":") } ?: "") }
    var showAddProfile by remember { mutableStateOf(false) }
    var showCatalogBrowser by remember { mutableStateOf(false) }

    val catalogCountLabel = remember(catalogCount) {
        if (catalogCount > 0) String.format(Locale.US, "%,d", catalogCount) else "6,861"
    }

    if (showCatalogBrowser) {
        VehicleCatalogDialog(
            catalogCount = catalogCount,
            isImporting = isCatalogImporting,
            kindFilter = catalogKindFilter,
            selectedMakeSlug = catalogSelectedMakeSlug,
            searchQuery = catalogSearchQuery,
            makes = catalogMakes,
            models = catalogModels,
            onKindChange = onCatalogKindChange,
            onMakeChange = onCatalogMakeChange,
            onSearchChange = onCatalogSearchChange,
            onClearFilters = onClearCatalogFilters,
            onDismiss = { showCatalogBrowser = false },
            onSelectVehicle = { vehicle ->
                showCatalogBrowser = false
                onSelectCatalogVehicle(vehicle)
            }
        )
    }

    if (showAddProfile) {
        AddProfileDialog(
            onDismiss = { showAddProfile = false },
            onSave = { p ->
                showAddProfile = false
                onAddProfile(p)
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitVoid)
    ) {
        CockpitTopBar(
            title = "Connection & Garage",
            subtitle = "ELM327 Multi-Transport & Vehicle Profiles",
            connection = connection,
            onConnectionClick = {},
            onHomeClick = onGoHome
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Unmistakable live connection status & heartbeat card
            item {
                ConnectionHealthBanner(
                    connection = connection,
                    onRetry = onRetry,
                    onOpenGarage = {}
                )
            }
            // Hero Active Vehicle Card with Generated Studio Illustration
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .border(1.dp, NeonCyan.copy(alpha = 0.4f), RoundedCornerShape(22.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_garage_suv_1797633537413),
                        contentDescription = activeProfile.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        CockpitVoid.copy(alpha = 0.94f),
                                        CockpitVoid.copy(alpha = 0.55f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StatusPill(activeProfile.yearRange, NeonCyan, leadingDot = false)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            activeProfile.name,
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPrimary
                        )
                        Text(
                            activeProfile.engine,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "ECM ${activeProfile.ecmAddress} · TCM ${activeProfile.tcmAddress} · SCM ${activeProfile.scmAddress}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCyan
                        )
                        Text(
                            "VIN: ${vehicleInfo.vin}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }

            // Mode 09 ECU Identification Readout
            item {
                GlassCard {
                    Text("ECU Identity (Mode $09)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Spacer(Modifier.height(6.dp))
                    MetricChipRow("VIN (09 02)", vehicleInfo.vin, NeonCyan)
                    MetricChipRow("Calibration ID (09 04)", vehicleInfo.calibrationId, TextPrimary)
                    MetricChipRow("CVN Checksum (09 06)", vehicleInfo.cvn, NeonEmerald)
                    MetricChipRow("Locked Protocol", connection.protocolLabel, TextSecondary)
                }
            }

            // Adapter Transport Manager
            item {
                SectionHeader(
                    title = "Adapter Transport",
                    subtitle = connection.lastError ?: connection.initProgress.ifBlank { "Choose ELM327 interface" }
                )
            }

            item {
                GlassCard {
                    val visibleTransports = listOf(TransportType.SIMULATOR, TransportType.BLUETOOTH_CLASSIC)
                    visibleTransports.forEach { t ->
                        val selected = selectedTransport == t
                        val icon = when (t) {
                            TransportType.SIMULATOR -> Icons.Rounded.DirectionsCar
                            else -> Icons.Rounded.Bluetooth
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) NeonCyan.copy(alpha = 0.12f) else Color.Transparent)
                                .clickable {
                                    selectedTransport = t
                                    onClearDiscoveredDevices()
                                    endpointInput = ""
                                    if (t == TransportType.BLUETOOTH_CLASSIC && hasBluetoothPermissions) {
                                        onRefreshPairedDevices()
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(icon, contentDescription = t.label, tint = if (selected) NeonCyan else TextMuted, modifier = Modifier.size(20.dp))
                                Column {
                                    Text(t.label, style = MaterialTheme.typography.titleSmall, color = if (selected) NeonCyan else TextPrimary)
                                    Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                                }
                            }
                            if (selected) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = NeonCyan, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    // Paired Classic BT Device Picker
                    if (selectedTransport == TransportType.BLUETOOTH_CLASSIC) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Paired Bluetooth Adapters",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            OutlinedButton(
                                onClick = onRefreshPairedDevices,
                                border = BorderStroke(1.dp, NeonCyan),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan),
                                modifier = Modifier.testTag("refresh_paired_bt_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh paired devices", modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("REFRESH", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                            }
                        }

                        if (!deviceScanMessage.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(deviceScanMessage, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }

                        if (discoveredDevices.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                discoveredDevices.forEach { dev ->
                                    val chosen = endpointInput.equals(dev.address, ignoreCase = true)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (chosen) NeonCyan.copy(alpha = 0.14f) else CockpitSurface)
                                            .border(1.dp, if (chosen) NeonCyan else TrackInactive, RoundedCornerShape(10.dp))
                                            .clickable { endpointInput = dev.address }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    dev.name,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (chosen) NeonCyan else TextPrimary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                if (dev.isLikelyObd) {
                                                    StatusPill("OBD", NeonEmerald, leadingDot = false)
                                                }
                                            }
                                            Text(
                                                buildString {
                                                    append(dev.address)
                                                    if (dev.rssi != null) append(" · ${dev.rssi} dBm")
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted
                                            )
                                        }
                                        if (chosen) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected adapter", tint = NeonCyan, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Runtime Bluetooth permission reminder for Android 12–17
                    if (selectedTransport == TransportType.BLUETOOTH_CLASSIC && !hasBluetoothPermissions) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onRequestBluetoothPermissions,
                            border = BorderStroke(1.dp, NeonAmber),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonAmber),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("GRANT BLUETOOTH PERMISSIONS")
                        }
                    }

                    if (!connection.lastError.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(connection.lastError, style = MaterialTheme.typography.bodySmall, color = NeonCrimson)
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val ep = when (selectedTransport) {
                                    TransportType.SIMULATOR -> ""
                                    else -> endpointInput
                                }
                                onConnect(selectedTransport, ep)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("connect_adapter_button")
                        ) {
                            Text(
                                if (connection.status == ConnectionStatus.CONNECTED && connection.transportType == selectedTransport) {
                                    "RECONNECT"
                                } else {
                                    "CONNECT"
                                },
                                color = CockpitVoid,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (connection.status == ConnectionStatus.CONNECTED) {
                            OutlinedButton(
                                onClick = onDisconnect,
                                border = BorderStroke(1.dp, NeonCrimson),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCrimson),
                                modifier = Modifier.testTag("disconnect_adapter_button")
                            ) {
                                Text("DISCONNECT", fontWeight = FontWeight.Bold)
                            }
                        } else if (connection.status == ConnectionStatus.CONNECTING || connection.status == ConnectionStatus.INITIALIZING) {
                            OutlinedButton(
                                onClick = onDisconnect,
                                border = BorderStroke(1.dp, NeonAmber),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonAmber)
                            ) {
                                Text("CANCEL", fontWeight = FontWeight.Bold)
                            }
                        }
                    }


                    // Paired Classic BT / Live BLE Device Picker
                    if (selectedTransport == TransportType.BLUETOOTH_CLASSIC || selectedTransport == TransportType.BLUETOOTH_LE) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                if (selectedTransport == TransportType.BLUETOOTH_LE) "Nearby BLE Adapters" else "Paired Bluetooth Adapters",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (selectedTransport == TransportType.BLUETOOTH_LE) {
                                OutlinedButton(
                                    onClick = { if (isScanningDevices) onStopBleScan() else onStartBleScan() },
                                    border = BorderStroke(1.dp, if (isScanningDevices) NeonAmber else NeonCyan),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = if (isScanningDevices) NeonAmber else NeonCyan
                                    ),
                                    modifier = Modifier.testTag("ble_scan_button")
                                ) {
                                    if (isScanningDevices) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = NeonAmber
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Icon(Icons.Rounded.Stop, contentDescription = "Stop scan", modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("STOP", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                                    } else {
                                        Icon(Icons.AutoMirrored.Rounded.BluetoothSearching, contentDescription = "Scan BLE", modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("SCAN BLE", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                                    }
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onRefreshPairedDevices,
                                    border = BorderStroke(1.dp, NeonCyan),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan),
                                    modifier = Modifier.testTag("refresh_paired_bt_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh paired devices", modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("REFRESH", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                                }
                            }
                        }

                        if (!deviceScanMessage.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(deviceScanMessage, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }

                        if (discoveredDevices.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                discoveredDevices.forEach { dev ->
                                    val chosen = endpointInput.equals(dev.address, ignoreCase = true)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (chosen) NeonCyan.copy(alpha = 0.14f) else CockpitSurface)
                                            .border(1.dp, if (chosen) NeonCyan else TrackInactive, RoundedCornerShape(10.dp))
                                            .clickable { endpointInput = dev.address }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    dev.name,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (chosen) NeonCyan else TextPrimary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                if (dev.isLikelyObd) {
                                                    StatusPill("OBD", NeonEmerald, leadingDot = false)
                                                }
                                            }
                                            Text(
                                                buildString {
                                                    append(dev.address)
                                                    if (dev.rssi != null) append(" · ${dev.rssi} dBm")
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted
                                            )
                                        }
                                        if (chosen) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected adapter", tint = NeonCyan, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Endpoint input for Wi-Fi / BLE / Classic BT manual MAC
                    if (selectedTransport == TransportType.TCP_WIFI || selectedTransport == TransportType.BLUETOOTH_LE) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = endpointInput,
                            onValueChange = { endpointInput = it },
                            label = {
                                Text(
                                    if (selectedTransport == TransportType.TCP_WIFI) "Host:Port (e.g. 192.168.0.10:35000)"
                                    else "BLE Adapter MAC (AA:BB:CC:11:22:33)"
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NeonCyan,
                                unfocusedBorderColor = CockpitGlassBorder,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )
                    }

                    // Runtime Bluetooth permission reminder for Android 12–17
                    if ((selectedTransport == TransportType.BLUETOOTH_CLASSIC || selectedTransport == TransportType.BLUETOOTH_LE) &&
                        !hasBluetoothPermissions
                    ) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onRequestBluetoothPermissions,
                            border = BorderStroke(1.dp, NeonAmber),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonAmber),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("GRANT BLUETOOTH PERMISSIONS")
                        }
                    }

                    if (!connection.lastError.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(connection.lastError, style = MaterialTheme.typography.bodySmall, color = NeonCrimson)
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val ep = when (selectedTransport) {
                                    TransportType.SIMULATOR -> ""
                                    else -> endpointInput
                                }
                                onConnect(selectedTransport, ep)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("connect_adapter_button")
                        ) {
                            Text(
                                if (connection.status == ConnectionStatus.CONNECTED && connection.transportType == selectedTransport) {
                                    "RECONNECT"
                                } else {
                                    "CONNECT"
                                },
                                color = CockpitVoid,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (connection.status == ConnectionStatus.CONNECTED) {
                            OutlinedButton(
                                onClick = onDisconnect,
                                border = BorderStroke(1.dp, NeonCrimson.copy(alpha = 0.65f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCrimson)
                            ) {
                                Icon(Icons.Rounded.LinkOff, contentDescription = "Disconnect", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // Vehicle Profile Selector
            item {
                SectionHeader(
                    title = "Vehicle Profiles",
                    subtitle = "${profiles.size} saved · Offline catalog of $catalogCountLabel cars & vans",
                    trailing = {
                        IconButton(onClick = { showAddProfile = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add custom vehicle profile", tint = NeonCyan)
                        }
                    }
                )
            }

            item {
                Button(
                    onClick = { showCatalogBrowser = true },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("browse_vehicle_catalog_button")
                ) {
                    Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = CockpitVoid, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "BROWSE $catalogCountLabel CARS & VANS",
                        color = CockpitVoid,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    profiles.forEach { p ->
                        val active = p.id == activeProfile.id
                        GlassCard(
                            borderColor = if (active) NeonCyan else TrackInactive,
                            contentPadding = 12.dp,
                            onClick = { onSelectProfile(p) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${p.yearRange} ${p.name}", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Text("${p.engine} · ${p.protocolCode}", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                                }
                                StatusPill(
                                    if (active) "ACTIVE" else "SELECT",
                                    if (active) NeonEmerald else TextMuted,
                                    leadingDot = active
                                )
                            }
                        }
                    }
                    VehiclesDbAttributionLink(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp)
                    )
                }
            }

            // Standalone AT Terminal launcher card
            item {
                GlassCard(
                    borderColor = NeonCyan.copy(alpha = 0.35f),
                    onClick = onOpenTerminal,
                    modifier = Modifier.testTag("open_terminal_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Terminal, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(22.dp))
                            Column {
                                Text("ELM327 AT Terminal", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(
                                    "Open dedicated console (${terminalLogs.size} log lines)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Open terminal", tint = NeonCyan)
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun AddProfileDialog(
    onDismiss: () -> Unit,
    onSave: (VehicleProfile) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("2018–2024") }
    var engine by remember { mutableStateOf("2.0 MPI") }
    var redline by remember { mutableStateOf("6500") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CockpitSurface,
        title = { Text("Add Vehicle Profile", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Make & Model") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = year,
                    onValueChange = { year = it },
                    label = { Text("Year Range") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = engine,
                    onValueChange = { engine = it },
                    label = { Text("Engine") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = redline,
                    onValueChange = { redline = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Redline RPM") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val rl = redline.toIntOrNull()?.coerceIn(4000, 10000) ?: 6500
                    onSave(
                        VehicleProfile(
                            id = UUID.randomUUID().toString(),
                            name = name.ifBlank { "Custom Vehicle" },
                            yearRange = year.ifBlank { "OBD-II" },
                            engine = engine.ifBlank { "Standard" },
                            protocol = "Auto Protocol (ATSP0)",
                            protocolCode = "ATSP0",
                            redlineRpm = rl,
                            shiftLightRpm = (rl * 0.88f).toInt(),
                            maxSpeedKmh = 240
                        )
                    )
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

@Composable
private fun VehiclesDbAttributionLink(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(VehiclesDbRepository.ATTRIBUTION_URL))
                    context.startActivity(intent)
                }
            }
            .padding(vertical = 8.dp, horizontal = 4.dp)
            .testTag("vehiclesdb_attribution_link"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = "${VehiclesDbRepository.ATTRIBUTION_TEXT} (CC BY 4.0 · v${VehiclesDbRepository.DATASET_VERSION})",
            style = MaterialTheme.typography.bodySmall.copy(
                color = NeonCyan,
                textDecoration = TextDecoration.Underline,
                fontWeight = FontWeight.Medium
            )
        )
        Spacer(Modifier.width(5.dp))
        Icon(
            imageVector = Icons.Rounded.OpenInNew,
            contentDescription = "Open VehiclesDB website",
            tint = NeonCyan,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun VehicleCatalogDialog(
    catalogCount: Int,
    isImporting: Boolean,
    kindFilter: String,
    selectedMakeSlug: String?,
    searchQuery: String,
    makes: List<CatalogMakeSummary>,
    models: List<CatalogVehicleEntity>,
    onKindChange: (String) -> Unit,
    onMakeChange: (String?) -> Unit,
    onSearchChange: (String) -> Unit,
    onClearFilters: () -> Unit,
    onDismiss: () -> Unit,
    onSelectVehicle: (CatalogVehicleEntity) -> Unit
) {
    var makeMenuExpanded by remember { mutableStateOf(false) }

    val selectedMakeSummary = remember(makes, selectedMakeSlug) {
        makes.find { it.makeSlug == selectedMakeSlug }
    }
    val totalMakesLabel = remember(makes.size) {
        if (makes.isNotEmpty()) "All Makes (${makes.size})" else "All Makes"
    }
    val countLabel = remember(catalogCount, models.size, searchQuery, selectedMakeSlug, kindFilter) {
        when {
            isImporting -> "Loading offline catalog…"
            models.size >= 250 -> "Showing top 250 matches · pick a make or search to narrow"
            else -> "${models.size} matching ${if (models.size == 1) "vehicle" else "vehicles"}"
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 720.dp),
            shape = RoundedCornerShape(22.dp),
            color = CockpitSurface,
            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.4f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Vehicle Catalog",
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            countLabel,
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_catalog_dialog_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close vehicle catalog",
                            tint = TextSecondary
                        )
                    }
                }

                // Kind filter pills: All / Cars / Vans
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "ALL" to "All",
                        "car" to "Cars",
                        "van" to "Vans"
                    ).forEach { (key, label) ->
                        val active = kindFilter == key
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clickable { onKindChange(key) }
                                .testTag("catalog_kind_${key.lowercase()}"),
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) NeonCyan.copy(alpha = 0.22f) else CockpitVoid,
                            border = BorderStroke(1.dp, if (active) NeonCyan else TrackInactive)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 10.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) NeonCyan else TextSecondary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Make dropdown selector
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable { makeMenuExpanded = true }
                            .testTag("catalog_make_dropdown"),
                        shape = RoundedCornerShape(12.dp),
                        color = CockpitVoid,
                        border = BorderStroke(
                            1.dp,
                            if (selectedMakeSummary != null) NeonCyan else CockpitGlassBorder
                        )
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
                                    "Make / Brand",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                                Text(
                                    text = if (selectedMakeSummary != null) {
                                        "${selectedMakeSummary.makeName} (${selectedMakeSummary.modelCount})"
                                    } else {
                                        totalMakesLabel
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selectedMakeSummary != null) NeonCyan else TextPrimary
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Open make list",
                                tint = NeonCyan
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = makeMenuExpanded,
                        onDismissRequest = { makeMenuExpanded = false },
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .heightIn(max = 340.dp)
                            .background(CockpitSurface)
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    totalMakesLabel,
                                    color = if (selectedMakeSlug == null) NeonCyan else TextPrimary,
                                    fontWeight = if (selectedMakeSlug == null) FontWeight.Bold else FontWeight.Medium,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            },
                            onClick = {
                                makeMenuExpanded = false
                                onMakeChange(null)
                            },
                            modifier = Modifier.testTag("catalog_make_option_all")
                        )
                        makes.forEach { make ->
                            val isSelected = make.makeSlug == selectedMakeSlug
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            make.makeName,
                                            color = if (isSelected) NeonCyan else TextPrimary,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            style = MaterialTheme.typography.bodyLarge,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            "${make.modelCount}",
                                            color = TextMuted,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                },
                                onClick = {
                                    makeMenuExpanded = false
                                    onMakeChange(make.makeSlug)
                                }
                            )
                        }
                    }
                }

                // Search bar (matches name, make, alias, former ID, body type, or canonical ID)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = {
                        Text(
                            "Search model, alias, SUV, Rabbit, ix35...",
                            color = TextMuted
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = NeonCyan)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onSearchChange("") },
                                modifier = Modifier.testTag("catalog_search_clear_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = TextSecondary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("catalog_search_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonCyan,
                        unfocusedBorderColor = CockpitGlassBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = CockpitVoid,
                        unfocusedContainerColor = CockpitVoid
                    )
                )

                // Model list / Importing / Empty states
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 180.dp, max = 380.dp)
                ) {
                    when {
                        isImporting && models.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 40.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = NeonCyan)
                                Text(
                                    "Preparing offline vehicle catalog…",
                                    color = TextPrimary,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    "Loading cars & vans once for instant offline search",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        models.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    "No matching vehicles found",
                                    color = TextPrimary,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    "Try clearing your search or choosing All Makes.",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                OutlinedButton(
                                    onClick = onClearFilters,
                                    border = BorderStroke(1.dp, NeonCyan),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan),
                                    modifier = Modifier.testTag("catalog_clear_filters_button")
                                ) {
                                    Text("CLEAR FILTERS", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        else -> {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("catalog_model_list"),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(models, key = { it.id }) { vehicle ->
                                    val isVan = vehicle.kind == "van"
                                    val aliasDisplay = vehicle.aliases
                                        .split("|")
                                        .map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                        .take(3)
                                        .joinToString(", ")

                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .clickable { onSelectVehicle(vehicle) },
                                        shape = RoundedCornerShape(14.dp),
                                        color = CockpitVoid,
                                        border = BorderStroke(1.dp, CockpitGlassBorder)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    "${vehicle.makeName} ${vehicle.modelName}",
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = TextPrimary,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                StatusPill(
                                                    label = if (isVan) "VAN" else "CAR",
                                                    color = if (isVan) NeonAmber else NeonCyan,
                                                    leadingDot = false
                                                )
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                StatusPill(
                                                    label = vehicle.displayBodyType(),
                                                    color = NeonEmerald,
                                                    leadingDot = false
                                                )
                                                Text(
                                                    vehicle.displayYearRange(),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary
                                                )
                                            }
                                            if (aliasDisplay.isNotEmpty()) {
                                                Text(
                                                    "Also: $aliasDisplay",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary
                                                )
                                            }
                                            Text(
                                                vehicle.id,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Required CC BY 4.0 linked attribution footer
                VehiclesDbAttributionLink(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
