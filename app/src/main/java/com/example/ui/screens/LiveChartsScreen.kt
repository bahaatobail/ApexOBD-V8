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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ZoomOutMap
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.ChartSample
import com.example.domain.model.ObdConnectionState
import com.example.ui.components.ChartSeries
import com.example.ui.components.CockpitTopBar
import com.example.ui.components.GlassCard
import com.example.ui.components.MultiSeriesChartCanvas
import com.example.ui.components.StatusPill
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitVoid
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackInactive
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveChartsScreen(
    connection: ObdConnectionState,
    samples: List<ChartSample>,
    isPaused: Boolean,
    onTogglePause: () -> Unit,
    onClear: () -> Unit,
    onGoHome: () -> Unit,
    onOpenGarage: () -> Unit
) {
    var showO2S1 by remember { mutableStateOf(true) }
    var showO2S2 by remember { mutableStateOf(true) }
    var showRpm by remember { mutableStateOf(true) }
    var showStft by remember { mutableStateOf(true) }
    var showLtft by remember { mutableStateOf(false) }

    var zoomFactor by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableFloatStateOf(1f) }
    var cursorFraction by remember { mutableStateOf<Float?>(null) }

    val hasO2S1Data = samples.any { it.o2S1Live }
    val hasO2S2Data = samples.any { it.o2S2Live }
    val o2S1IsWide = samples.lastOrNull { it.o2S1Live }?.o2S1Wideband == true
    val o2S2IsWide = samples.lastOrNull { it.o2S2Live }?.o2S2Wideband == true
    val anyWide = o2S1IsWide || o2S2IsWide

    val o2Series = buildList {
        if (showO2S1 && hasO2S1Data) {
            val minV = if (o2S1IsWide) 0.65f else 0f
            val maxV = if (o2S1IsWide) 1.35f else 1.275f
            val unit = if (o2S1IsWide) "λ" else "V"
            add(ChartSeries("o2s1", "O2 B1S1", unit, NeonCyan, samples.map { it.o2B1S1 }, minV, maxV))
        }
        if (showO2S2 && hasO2S2Data) {
            val minV = if (o2S2IsWide) 0.65f else 0f
            val maxV = if (o2S2IsWide) 1.35f else 1.275f
            val unit = if (o2S2IsWide) "λ" else "V"
            add(ChartSeries("o2s2", "O2 B1S2", unit, NeonEmerald, samples.map { it.o2B1S2 }, minV, maxV))
        }
    }

    val engineSeries = buildList {
        if (showRpm) add(ChartSeries("rpm", "RPM", "rpm", NeonAmber, samples.map { it.rpm }, 500f, 7000f))
        if (showStft) add(ChartSeries("stft", "STFT B1", "%", NeonCyan, samples.map { it.stftPct }, -25f, 25f))
        if (showLtft) add(ChartSeries("ltft", "LTFT B1", "%", NeonViolet, samples.map { it.ltftPct }, -25f, 25f))
    }

    val inspectIdx = remember(samples.size, zoomFactor, panOffset, cursorFraction) {
        val total = samples.size
        if (total == 0) return@remember -1
        val cf = cursorFraction ?: return@remember total - 1
        val minVisible = minOf(8, total)
        val visible = (total / zoomFactor.coerceAtLeast(1f)).toInt().coerceIn(minVisible, total)
        val maxStart = (total - visible).coerceAtLeast(0)
        val start = (maxStart * panOffset).toInt().coerceIn(0, maxStart)
        (start + (cf * (visible - 1).coerceAtLeast(0)).toInt()).coerceIn(0, total - 1)
    }
    val inspected = if (inspectIdx in samples.indices) samples[inspectIdx] else null

    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CockpitVoid)
    ) {
        val isLandscape = maxWidth > maxHeight
        if (isLandscape) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CockpitTopBar(
                    title = "Charts",
                    subtitle = "Pinch zoom · Tap inspect",
                    connection = connection,
                    onConnectionClick = onOpenGarage,
                    onHomeClick = onGoHome,
                    compact = true
                )

                // Single compact controls + series toggle row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chart_pause_button")
                            .clickable(onClick = onTogglePause),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isPaused) NeonAmber.copy(alpha = 0.2f) else NeonCyan.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, if (isPaused) NeonAmber else NeonCyan)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (isPaused) "Resume chart" else "Pause chart",
                                tint = if (isPaused) NeonAmber else NeonCyan,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                if (isPaused) "RESUME" else "LIVE",
                                fontSize = 12.sp,
                                color = if (isPaused) NeonAmber else NeonCyan,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable {
                                zoomFactor = 1f
                                panOffset = 1f
                                cursorFraction = null
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = CockpitSurface,
                        border = BorderStroke(1.dp, TrackInactive)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.ZoomOutMap, contentDescription = "Reset zoom", tint = TextSecondary, modifier = Modifier.size(14.dp))
                            Text(
                                String.format(Locale.US, "%.1fx", zoomFactor),
                                fontSize = 12.sp,
                                color = TextSecondary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    SeriesChip("O2 S1", NeonCyan, showO2S1) { showO2S1 = !showO2S1 }
                    SeriesChip("O2 S2", NeonEmerald, showO2S2) { showO2S2 = !showO2S2 }
                    SeriesChip("RPM", NeonAmber, showRpm) { showRpm = !showRpm }
                    SeriesChip("STFT", NeonCyan, showStft) { showStft = !showStft }
                    SeriesChip("LTFT", NeonViolet, showLtft) { showLtft = !showLtft }

                    Spacer(Modifier.weight(1f))
                    StatusPill("${samples.size} PTS", NeonCyan, leadingDot = false)
                    IconButton(
                        onClick = {
                            zoomFactor = 1f
                            panOffset = 1f
                            cursorFraction = null
                            onClear()
                        },
                        modifier = Modifier.testTag("clear_chart_button")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear buffer", tint = TextMuted)
                    }
                }

                // Both charts side by side filling all remaining height — zero scrolling
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassCard(
                        borderColor = NeonCyan.copy(alpha = 0.35f),
                        contentPadding = 8.dp,
                        modifier = Modifier.weight(1f).fillMaxSize()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.AutoMirrored.Rounded.ShowChart, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                                Text("O2 Waveforms", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp), color = TextPrimary, maxLines = 1)
                            }
                            if (inspected != null) {
                                val s1Txt = when {
                                    !inspected.o2S1Live -> "S1 N/A"
                                    inspected.o2S1Wideband -> String.format(Locale.US, "λ%.3f", inspected.o2B1S1)
                                    else -> String.format(Locale.US, "%.2fV", inspected.o2B1S1)
                                }
                                val s2Txt = when {
                                    !inspected.o2S2Live -> "S2 N/A"
                                    inspected.o2S2Wideband -> String.format(Locale.US, "λ%.3f", inspected.o2B1S2)
                                    else -> String.format(Locale.US, "%.2fV", inspected.o2B1S2)
                                }
                                Text("$s1Txt · $s2Txt", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = NeonCyan, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        MultiSeriesChartCanvas(
                            seriesList = o2Series,
                            zoomFactor = zoomFactor,
                            panOffset = panOffset,
                            cursorFraction = cursorFraction,
                            onZoomPan = { z, p ->
                                zoomFactor = (zoomFactor * z).coerceIn(1f, 6f)
                                panOffset = (panOffset - p).coerceIn(0f, 1f)
                            },
                            onCursorMove = { frac -> cursorFraction = frac },
                            modifier = Modifier.fillMaxWidth().weight(1f)
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            if (o2S1IsWide) {
                                Text("0.65 λ", fontSize = 12.sp, color = TextMuted)
                                Text("1.00 λ", fontSize = 12.sp, color = TextMuted)
                                Text("1.35 λ", fontSize = 12.sp, color = TextMuted)
                            } else {
                                Text("0.0 V", fontSize = 12.sp, color = TextMuted)
                                Text("0.45 V", fontSize = 12.sp, color = TextMuted)
                                Text("1.275 V", fontSize = 12.sp, color = TextMuted)
                            }
                        }
                    }

                    GlassCard(
                        borderColor = NeonAmber.copy(alpha = 0.35f),
                        contentPadding = 8.dp,
                        modifier = Modifier.weight(1f).fillMaxSize()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("RPM vs Fuel Trim", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp), color = TextPrimary, maxLines = 1)
                            if (inspected != null) {
                                Text(
                                    String.format(Locale.US, "%.0f rpm · %+.1f%%", inspected.rpm, inspected.stftPct),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = NeonAmber,
                                    maxLines = 1
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        MultiSeriesChartCanvas(
                            seriesList = engineSeries,
                            zoomFactor = zoomFactor,
                            panOffset = panOffset,
                            cursorFraction = cursorFraction,
                            onZoomPan = { z, p ->
                                zoomFactor = (zoomFactor * z).coerceIn(1f, 6f)
                                panOffset = (panOffset - p).coerceIn(0f, 1f)
                            },
                            onCursorMove = { frac -> cursorFraction = frac },
                            modifier = Modifier.fillMaxWidth().weight(1f)
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("500 / -25%", fontSize = 12.sp, color = TextMuted)
                            Text("0% Ideal", fontSize = 12.sp, color = TextMuted)
                            Text("7k / +25%", fontSize = 12.sp, color = TextMuted)
                        }
                    }
                }

                // Single slim cursor readout strip at bottom
                if (inspected != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CursorValueTile("RPM", String.format(Locale.US, "%.0f", inspected.rpm), NeonAmber, Modifier.weight(1f))
                        CursorValueTile("SPEED", String.format(Locale.US, "%.0f km/h", inspected.speedKmh), TextPrimary, Modifier.weight(1f))
                        CursorValueTile(
                            "O2 S1",
                            when {
                                !inspected.o2S1Live -> "N/A"
                                inspected.o2S1Wideband -> String.format(Locale.US, "λ %.3f", inspected.o2B1S1)
                                else -> String.format(Locale.US, "%.2f V", inspected.o2B1S1)
                            },
                            NeonCyan,
                            Modifier.weight(1f)
                        )
                        CursorValueTile(
                            "O2 S2",
                            when {
                                !inspected.o2S2Live -> "N/A"
                                inspected.o2S2Wideband -> String.format(Locale.US, "λ %.3f", inspected.o2B1S2)
                                else -> String.format(Locale.US, "%.2f V", inspected.o2B1S2)
                            },
                            NeonEmerald,
                            Modifier.weight(1f)
                        )
                        CursorValueTile("STFT", String.format(Locale.US, "%+.1f%%", inspected.stftPct), NeonEmerald, Modifier.weight(1f))
                        CursorValueTile("LTFT", String.format(Locale.US, "%+.1f%%", inspected.ltftPct), NeonViolet, Modifier.weight(1f))
                        CursorValueTile("LOAD", String.format(Locale.US, "%.0f%%", inspected.loadPct), TextSecondary, Modifier.weight(1f))
                    }
                }
            }
        } else {
            // Portrait layout preserved
            Column(modifier = Modifier.fillMaxSize()) {
                CockpitTopBar(
                    title = "Live Oscilloscope",
                    subtitle = "Pinch to zoom · Tap graph to inspect",
                    connection = connection,
                    onConnectionClick = onOpenGarage,
                    onHomeClick = onGoHome
                )

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Controls Bar
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("chart_pause_button")
                                        .clickable(onClick = onTogglePause),
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isPaused) NeonAmber.copy(alpha = 0.2f) else NeonCyan.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, if (isPaused) NeonAmber else NeonCyan)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                            contentDescription = if (isPaused) "Resume chart" else "Pause chart",
                                            tint = if (isPaused) NeonAmber else NeonCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            if (isPaused) "RESUME" else "LIVE",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isPaused) NeonAmber else NeonCyan,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                Surface(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable {
                                            zoomFactor = 1f
                                            panOffset = 1f
                                            cursorFraction = null
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    color = CockpitSurface,
                                    border = BorderStroke(1.dp, TrackInactive)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(Icons.Rounded.ZoomOutMap, contentDescription = "Reset zoom", tint = TextSecondary, modifier = Modifier.size(15.dp))
                                        Text(
                                            String.format(Locale.US, "%.1fx", zoomFactor),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusPill("${samples.size} PTS", NeonCyan, leadingDot = false)
                                IconButton(
                                    onClick = {
                                        zoomFactor = 1f
                                        panOffset = 1f
                                        cursorFraction = null
                                        onClear()
                                    },
                                    modifier = Modifier.testTag("clear_chart_button")
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Clear buffer", tint = TextMuted)
                                }
                            }
                        }
                    }

                    // Series Toggle Chips
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SeriesChip("O2 B1S1", NeonCyan, showO2S1) { showO2S1 = !showO2S1 }
                            SeriesChip("O2 B1S2", NeonEmerald, showO2S2) { showO2S2 = !showO2S2 }
                            SeriesChip("RPM", NeonAmber, showRpm) { showRpm = !showRpm }
                            SeriesChip("STFT B1", NeonCyan, showStft) { showStft = !showStft }
                            SeriesChip("LTFT B1", NeonViolet, showLtft) { showLtft = !showLtft }
                        }
                    }

                    // O2 Sensor Waveform Plot (stacked 2-line header prevents vertical wrapping!)
                    item {
                        GlassCard(borderColor = NeonCyan.copy(alpha = 0.35f)) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.ShowChart, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                                    Text(
                                        "O2 Sensor Waveforms",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        when {
                                            !hasO2S1Data && !hasO2S2Data -> "Waiting for O2 PID"
                                            o2S1IsWide && o2S2IsWide -> "Range: 0.65–1.35 λ"
                                            anyWide -> "Narrow V / Wide λ"
                                            else -> "Range: 0.0–1.275 V"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (inspected != null) {
                                        val s1Txt = when {
                                            !inspected.o2S1Live -> "S1 N/A"
                                            inspected.o2S1Wideband -> String.format(Locale.US, "S1 λ%.3f", inspected.o2B1S1)
                                            else -> String.format(Locale.US, "S1 %.2fV", inspected.o2B1S1)
                                        }
                                        val s2Txt = when {
                                            !inspected.o2S2Live -> "S2 N/A"
                                            inspected.o2S2Wideband -> String.format(Locale.US, "S2 λ%.3f", inspected.o2B1S2)
                                            else -> String.format(Locale.US, "S2 %.2fV", inspected.o2B1S2)
                                        }
                                        Text(
                                            "$s1Txt · $s2Txt",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = NeonCyan,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            MultiSeriesChartCanvas(
                                seriesList = o2Series,
                                zoomFactor = zoomFactor,
                                panOffset = panOffset,
                                cursorFraction = cursorFraction,
                                onZoomPan = { z, p ->
                                    zoomFactor = (zoomFactor * z).coerceIn(1f, 6f)
                                    panOffset = (panOffset - p).coerceIn(0f, 1f)
                                },
                                onCursorMove = { frac -> cursorFraction = frac },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(175.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                if (o2S1IsWide) {
                                    Text("0.65 λ (Rich)", style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, softWrap = false)
                                    Text("1.00 λ (Stoich)", style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, softWrap = false)
                                    Text("1.35 λ (Lean)", style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, softWrap = false)
                                } else {
                                    Text("0.0 V (Lean)", style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, softWrap = false)
                                    Text("0.45 V (Stoich)", style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, softWrap = false)
                                    Text("1.275 V (Rich)", style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }

                    // RPM & Fuel Trim Plot (stacked 2-line header prevents vertical wrapping!)
                    item {
                        GlassCard(borderColor = NeonAmber.copy(alpha = 0.35f)) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "RPM vs STFT / LTFT",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "RPM 500–7k · Trim ±25%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (inspected != null) {
                                        Text(
                                            String.format(Locale.US, "%.0f rpm · %+.1f%%", inspected.rpm, inspected.stftPct),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = NeonAmber,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            MultiSeriesChartCanvas(
                                seriesList = engineSeries,
                                zoomFactor = zoomFactor,
                                panOffset = panOffset,
                                cursorFraction = cursorFraction,
                                onZoomPan = { z, p ->
                                    zoomFactor = (zoomFactor * z).coerceIn(1f, 6f)
                                    panOffset = (panOffset - p).coerceIn(0f, 1f)
                                },
                                onCursorMove = { frac -> cursorFraction = frac },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(175.dp)
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("500 rpm / -25%", style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, softWrap = false)
                                Text("0% Ideal", style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, softWrap = false)
                                Text("7k rpm / +25%", style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, softWrap = false)
                            }
                        }
                    }

                    // Cursor Readout Panel using FlowRow tiles so nothing stacks vertically
                    if (inspected != null) {
                        item {
                            GlassCard {
                                Text(
                                    if (cursorFraction != null) "CURSOR INSPECTION" else "LATEST FRAME",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonCyan,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Spacer(Modifier.height(10.dp))
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CursorValueTile("RPM", String.format(Locale.US, "%.0f", inspected.rpm), NeonAmber)
                                    CursorValueTile("SPEED", String.format(Locale.US, "%.0f km/h", inspected.speedKmh), TextPrimary)
                                    CursorValueTile(
                                        "O2 S1",
                                        when {
                                            !inspected.o2S1Live -> "N/A"
                                            inspected.o2S1Wideband -> String.format(Locale.US, "λ %.3f", inspected.o2B1S1)
                                            else -> String.format(Locale.US, "%.2f V", inspected.o2B1S1)
                                        },
                                        NeonCyan
                                    )
                                    CursorValueTile(
                                        "O2 S2",
                                        when {
                                            !inspected.o2S2Live -> "N/A"
                                            inspected.o2S2Wideband -> String.format(Locale.US, "λ %.3f", inspected.o2B1S2)
                                            else -> String.format(Locale.US, "%.2f V", inspected.o2B1S2)
                                        },
                                        NeonEmerald
                                    )
                                    CursorValueTile("STFT", String.format(Locale.US, "%+.1f%%", inspected.stftPct), NeonEmerald)
                                    CursorValueTile("LOAD", String.format(Locale.US, "%.0f%%", inspected.loadPct), TextSecondary)
                                }
                            }
                        }
                    }

                    item { Spacer(Modifier.height(10.dp)) }
                }
            }
        }
    }
}

@Composable
private fun SeriesChip(label: String, color: Color, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) color.copy(alpha = 0.16f) else CockpitSurface,
        border = BorderStroke(1.dp, if (selected) color else TrackInactive)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
            color = if (selected) color else TextMuted,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun CursorValueTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.widthIn(min = 82.dp),
        shape = RoundedCornerShape(10.dp),
        color = CockpitSurface,
        border = BorderStroke(1.dp, TrackInactive.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = color,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
