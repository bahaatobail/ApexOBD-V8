package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppSettings
import com.example.domain.model.MaintenanceItem
import com.example.domain.model.MaintenanceStatus
import com.example.domain.model.ObdConnectionState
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
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Service & Maintenance Reminders screen (inspired by Car Scanner Pro / InfoCar).
 * Tracks oil, filters, spark plugs, brake fluid, and tires by odometer & months.
 */
@Composable
fun MaintenanceScreen(
    connection: ObdConnectionState,
    settings: AppSettings,
    currentOdometerKm: Double,
    items: List<MaintenanceItem>,
    onUpdateOdometerKm: (Double) -> Unit,
    onMarkDone: (String) -> Unit,
    onAddItem: (MaintenanceItem) -> Unit,
    onDeleteItem: (String) -> Unit,
    onBack: () -> Unit,
    onGoHome: () -> Unit,
    onOpenGarage: () -> Unit
) {
    val imperial = settings.unitSystem == UnitSystem.IMPERIAL
    val distUnit = if (imperial) "mi" else "km"
    var showAddDialog by remember { mutableStateOf(false) }
    var showOdoDialog by remember { mutableStateOf(false) }

    val overdueCount = items.count { it.evaluateStatus(currentOdometerKm) == MaintenanceStatus.OVERDUE }
    val dueSoonCount = items.count { it.evaluateStatus(currentOdometerKm) == MaintenanceStatus.DUE_SOON }

    if (showOdoDialog) {
        EditOdometerDialog(
            currentKm = currentOdometerKm,
            imperial = imperial,
            onDismiss = { showOdoDialog = false },
            onSave = {
                showOdoDialog = false
                onUpdateOdometerKm(it)
            }
        )
    }

    if (showAddDialog) {
        AddMaintenanceDialog(
            currentOdometerKm = currentOdometerKm,
            imperial = imperial,
            onDismiss = { showAddDialog = false },
            onSave = {
                showAddDialog = false
                onAddItem(it)
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitVoid)
    ) {
        CockpitTopBar(
            title = "Service & Reminders",
            subtitle = "Track oil, filters, brakes & maintenance intervals",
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
                    Button(
                        onClick = { showAddDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("add_maintenance_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = CockpitVoid, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ADD", color = CockpitVoid, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Odometer & Summary Banner
            item {
                GlassCard(
                    borderColor = if (overdueCount > 0 || dueSoonCount > 0) NeonAmber.copy(alpha = 0.55f) else NeonEmerald.copy(alpha = 0.45f),
                    contentPadding = 16.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("CURRENT ODOMETER", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            val displayOdo = if (imperial) currentOdometerKm * 0.621371 else currentOdometerKm
                            Text(
                                text = if (currentOdometerKm > 0) String.format(Locale.US, "%,.0f %s", displayOdo, distUnit) else "Tap Edit to Set",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusPill(
                                    label = if (overdueCount > 0) "$overdueCount OVERDUE" else "0 OVERDUE",
                                    color = if (overdueCount > 0) NeonAmber else NeonEmerald,
                                    leadingDot = false
                                )
                                if (dueSoonCount > 0) {
                                    StatusPill("$dueSoonCount DUE SOON", NeonCyan, leadingDot = false)
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { showOdoDialog = true },
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("edit_odometer_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit odometer", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("EDIT", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            items(items, key = { it.id }) { item ->
                val status = item.evaluateStatus(currentOdometerKm)
                val accent = when (status) {
                    MaintenanceStatus.OVERDUE -> NeonAmber
                    MaintenanceStatus.DUE_SOON -> NeonCyan
                    MaintenanceStatus.OK -> NeonEmerald
                }
                val remKm = item.remainingKm(currentOdometerKm)
                val remDisplay = if (imperial) (remKm * 0.621371).toInt() else remKm
                val intDisplay = if (imperial) (item.intervalKm * 0.621371).toInt() else item.intervalKm
                val lastDate = SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(item.lastDoneTimeMs))

                GlassCard(
                    borderColor = accent.copy(alpha = 0.4f),
                    contentPadding = 14.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Build, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                            Column {
                                Text(item.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = TextPrimary)
                                Text("Every %,d %s or %d mo · Last: %s".format(Locale.US, intDisplay, distUnit, item.intervalMonths, lastDate), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                        StatusPill(status.label, accent, leadingDot = false)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (currentOdometerKm <= 0) {
                            "Set your odometer above to calculate remaining distance."
                        } else if (remKm <= 0) {
                            "Service overdue by %,d %s".format(Locale.US, -remDisplay, distUnit)
                        } else {
                            "Due in %,d %s".format(Locale.US, remDisplay, distUnit)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (status == MaintenanceStatus.OVERDUE) NeonAmber else TextPrimary
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { onMarkDone(item.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald.copy(alpha = 0.18f)),
                            border = BorderStroke(1.dp, NeonEmerald.copy(alpha = 0.65f)),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Mark done", tint = NeonEmerald, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("MARK DONE", color = NeonEmerald, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        IconButton(onClick = { onDeleteItem(item.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ${item.title}", tint = NeonAmber)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun EditOdometerDialog(
    currentKm: Double,
    imperial: Boolean,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit
) {
    val init = if (currentKm > 0) {
        val v = if (imperial) currentKm * 0.621371 else currentKm
        v.toInt().toString()
    } else ""
    var input by remember { mutableStateOf(init) }
    val unit = if (imperial) "miles" else "km"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CockpitSurface,
        title = { Text("Update Odometer", color = TextPrimary) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.filter { ch -> ch.isDigit() } },
                label = { Text("Current reading ($unit)") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonCyan, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val v = input.toDoubleOrNull() ?: 0.0
                    val km = if (imperial) v / 0.621371 else v
                    onSave(km)
                },
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan)
            ) { Text("SAVE", color = CockpitVoid, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", color = TextSecondary) } }
    )
}

@Composable
private fun AddMaintenanceDialog(
    currentOdometerKm: Double,
    imperial: Boolean,
    onDismiss: () -> Unit,
    onSave: (MaintenanceItem) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var intervalDist by remember { mutableStateOf(if (imperial) "6000" else "10000") }
    var intervalMonths by remember { mutableStateOf("12") }
    val unit = if (imperial) "mi" else "km"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CockpitSurface,
        title = { Text("Add Service Reminder", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Service Name") },
                    placeholder = { Text("e.g. Transmission Fluid") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonCyan, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                )
                OutlinedTextField(
                    value = intervalDist,
                    onValueChange = { intervalDist = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Interval ($unit)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonCyan, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                )
                OutlinedTextField(
                    value = intervalMonths,
                    onValueChange = { intervalMonths = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Interval (months)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = NeonCyan, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val rawD = intervalDist.toIntOrNull()?.coerceAtLeast(500) ?: 10_000
                    val intKm = if (imperial) (rawD / 0.621371).toInt() else rawD
                    val intMo = intervalMonths.toIntOrNull()?.coerceAtLeast(1) ?: 12
                    if (title.isNotBlank()) {
                        onSave(
                            MaintenanceItem(
                                id = UUID.randomUUID().toString(),
                                title = title.trim(),
                                category = "Custom",
                                intervalKm = intKm,
                                intervalMonths = intMo,
                                lastDoneKm = currentOdometerKm.toInt(),
                                lastDoneTimeMs = System.currentTimeMillis()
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
