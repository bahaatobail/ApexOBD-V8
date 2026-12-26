package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.ConnectionStatus
import com.example.domain.model.ObdConnectionState
import com.example.domain.model.TerminalLogLine
import com.example.ui.components.CockpitTopBar
import com.example.ui.theme.CockpitGlassBorder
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

private val QUICK_AT_COMMANDS = listOf("ATRV", "ATDP", "ATI", "ATZ", "0100", "010C", "0105", "03", "0902")

/**
 * Dedicated standalone ELM327 AT & OBD-II hex command terminal screen.
 */
@Composable
fun TerminalScreen(
    connection: ObdConnectionState,
    terminalLogs: List<TerminalLogLine>,
    onSendRawCommand: (String) -> Unit,
    onClearLogs: () -> Unit,
    onBackToGarage: () -> Unit,
    onGoHome: () -> Unit
) {
    var rawCmdInput by remember { mutableStateOf("ATRV") }
    val listState = rememberLazyListState()
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    LaunchedEffect(terminalLogs.size) {
        if (terminalLogs.isNotEmpty()) {
            listState.animateScrollToItem(terminalLogs.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitVoid)
    ) {
        CockpitTopBar(
            title = "AT Terminal",
            subtitle = "Standalone ELM327 console · Tap Home anytime",
            connection = connection,
            onConnectionClick = onBackToGarage,
            onHomeClick = onGoHome,
            trailingAction = {
                IconButton(onClick = onClearLogs) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Clear terminal logs",
                        tint = TextMuted
                    )
                }
            }
        )

        // Sub-header row with Back to Garage button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onBackToGarage),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Garage",
                        tint = NeonCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        "BACK TO MENU",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = NeonCyan
                    )
                }
            }
            Text(
                "${terminalLogs.size} lines",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }

        // Scrollable full-height console output
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF06090F))
                .border(1.dp, TrackInactive, RoundedCornerShape(16.dp))
        ) {
            if (terminalLogs.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Terminal, contentDescription = null, tint = TextMuted, modifier = Modifier.size(28.dp))
                    Text("Terminal buffer empty", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(terminalLogs) { log ->
                        val dirColor = when (log.direction) {
                            "TX" -> NeonCyan
                            "RX" -> NeonEmerald
                            "ERR" -> NeonCrimson
                            else -> NeonAmber
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = timeFmt.format(Date(log.timestampMs)),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = TextMuted
                            )
                            Text(
                                text = "${log.direction}>",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = dirColor
                            )
                            Text(
                                text = log.text,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = if (log.direction == "ERR") NeonCrimson else TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Quick AT / OBD command chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QUICK_AT_COMMANDS.forEach { cmd ->
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(enabled = connection.status == ConnectionStatus.CONNECTED) {
                            rawCmdInput = cmd
                            onSendRawCommand(cmd)
                        },
                    shape = RoundedCornerShape(999.dp),
                    color = CockpitSurface,
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = cmd,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = if (connection.status == ConnectionStatus.CONNECTED) NeonCyan else TextMuted,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // Command input bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = rawCmdInput,
                onValueChange = { rawCmdInput = it.uppercase() },
                placeholder = { Text("Enter AT or OBD hex (e.g. ATRV, 010C)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonCyan,
                    unfocusedBorderColor = CockpitGlassBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )
            Surface(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("send_raw_cmd_button")
                    .clickable(enabled = connection.status == ConnectionStatus.CONNECTED && rawCmdInput.isNotBlank()) {
                        onSendRawCommand(rawCmdInput)
                    },
                shape = RoundedCornerShape(12.dp),
                color = if (connection.status == ConnectionStatus.CONNECTED) NeonCyan else TrackInactive
            ) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send AT command",
                        tint = if (connection.status == ConnectionStatus.CONNECTED) CockpitVoid else TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}
