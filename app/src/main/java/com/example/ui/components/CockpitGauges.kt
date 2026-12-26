package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackInactive
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hero 60fps sweeping Canvas RPM Tachometer with numeric scale markers (0..7),
 * shift-light pill strip, inner bezel ring, glowing spring-physics needle,
 * live heartbeat dot, and crisp digital speed readout.
 */
@Composable
fun RpmTachometer(
    rpm: Int,
    speedKmh: Int,
    redlineRpm: Int,
    shiftLightRpm: Int,
    gearLabel: String,
    milOn: Boolean,
    isLive: Boolean = true,
    speedUnit: String = "KM/H",
    shiftAlertEnabled: Boolean = true,
    fillAvailableHeight: Boolean = false,
    modifier: Modifier = Modifier
) {
    val maxRpm = (redlineRpm + 1000).coerceAtLeast(7000).toFloat()
    val animatedRpm by animateFloatAsState(
        targetValue = rpm.toFloat().coerceIn(0f, maxRpm),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "rpm_sweep"
    )
    val fraction = (animatedRpm / maxRpm).coerceIn(0f, 1f)
    val isShiftZone = shiftAlertEnabled && animatedRpm >= shiftLightRpm
    val isRedline = shiftAlertEnabled && animatedRpm >= redlineRpm

    val accentColor = when {
        isRedline -> NeonCrimson
        isShiftZone -> NeonAmber
        else -> NeonCyan
    }

    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }

    Box(
        modifier = if (fillAvailableHeight) {
            modifier.fillMaxWidth()
        } else {
            modifier
                .fillMaxWidth()
                .aspectRatio(1.10f)
        },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val startAngle = 140f
            val sweepAngle = 260f
            val minDim = minOf(size.width, size.height)
            val strokeW = minDim * 0.056f
            val radius = (minDim / 2f) - strokeW * 1.9f
            val center = Offset(size.width / 2f, size.height * 0.57f)
            val arcTopLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2f, radius * 2f)

            // Ambient radial glow behind tachometer
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accentColor.copy(alpha = if (isShiftZone) 0.28f else 0.14f), Color.Transparent),
                    center = center,
                    radius = radius * 1.28f
                ),
                radius = radius * 1.28f,
                center = center
            )

            // Subtle inner recessed bezel ring
            val innerBezelR = radius - strokeW * 1.85f
            drawCircle(
                color = TrackInactive.copy(alpha = 0.28f),
                radius = innerBezelR,
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Outer hairline technical ring
            drawArc(
                color = NeonCyan.copy(alpha = 0.22f),
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = Offset(center.x - (radius + strokeW * 0.65f), center.y - (radius + strokeW * 0.65f)),
                size = Size((radius + strokeW * 0.65f) * 2f, (radius + strokeW * 0.65f) * 2f),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
            )

            // Base arc track
            drawArc(
                color = TrackInactive,
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Butt)
            )

            // Amber warning & Crimson redline zones along track
            val shiftFrac = (shiftLightRpm / maxRpm).coerceIn(0f, 1f)
            val redlineFrac = (redlineRpm / maxRpm).coerceIn(0f, 1f)
            drawArc(
                color = NeonAmber.copy(alpha = 0.35f),
                startAngle = startAngle + sweepAngle * shiftFrac,
                sweepAngle = sweepAngle * (redlineFrac - shiftFrac),
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Butt)
            )
            drawArc(
                color = NeonCrimson.copy(alpha = 0.48f),
                startAngle = startAngle + sweepAngle * redlineFrac,
                sweepAngle = sweepAngle * (1f - redlineFrac),
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Butt)
            )

            // Active luminous sweep arc (multi-pass bloom)
            val activeSweep = sweepAngle * fraction
            val sweepBrush = Brush.sweepGradient(
                0.0f to NeonCyan,
                0.65f to NeonCyan,
                0.85f to NeonAmber,
                1.0f to NeonCrimson,
                center = center
            )
            if (activeSweep > 1f) {
                drawArc(
                    color = accentColor.copy(alpha = 0.28f),
                    startAngle = startAngle,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW * 1.5f, cap = StrokeCap.Round)
                )
                drawArc(
                    brush = sweepBrush,
                    startAngle = startAngle,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeW * 0.92f, cap = StrokeCap.Round)
                )
            }

            // Graduated tick marks & numeric scale labels (0, 1, 2, 3, 4, 5, 6, 7...)
            val majorCount = (maxRpm / 1000f).toInt()
            val totalTicks = majorCount * 4
            labelPaint.textSize = minDim * 0.044f
            val numRadius = radius - strokeW * 1.62f

            for (i in 0..totalTicks) {
                val t = i.toFloat() / totalTicks
                val angleDeg = startAngle + sweepAngle * t
                val rad = angleDeg * (PI / 180.0)
                val isMajor = i % 4 == 0
                val innerR = radius - strokeW * (if (isMajor) 1.15f else 0.85f)
                val outerR = radius - strokeW * 0.55f
                val tickRpm = t * maxRpm
                val tickColor = when {
                    tickRpm >= redlineRpm -> NeonCrimson
                    tickRpm >= shiftLightRpm -> NeonAmber
                    t <= fraction -> NeonCyan
                    else -> TextMuted.copy(alpha = 0.5f)
                }
                drawLine(
                    color = tickColor,
                    start = Offset(center.x + (innerR * cos(rad)).toFloat(), center.y + (innerR * sin(rad)).toFloat()),
                    end = Offset(center.x + (outerR * cos(rad)).toFloat(), center.y + (outerR * sin(rad)).toFloat()),
                    strokeWidth = if (isMajor) 3.dp.toPx() else 1.4.dp.toPx(),
                    cap = StrokeCap.Round
                )

                if (isMajor) {
                    val label = (i / 4).toString()
                    val lx = center.x + (numRadius * cos(rad)).toFloat()
                    val ly = center.y + (numRadius * sin(rad)).toFloat() + (labelPaint.textSize * 0.35f)
                    labelPaint.color = tickColor.toArgb()
                    drawContext.canvas.nativeCanvas.drawText(label, lx, ly, labelPaint)
                }
            }

            // Sweeping glowing needle (starts outside center readout zone)
            val needleAngle = startAngle + activeSweep
            rotate(degrees = needleAngle, pivot = center) {
                drawLine(
                    color = accentColor.copy(alpha = 0.4f),
                    start = Offset(center.x + radius * 0.62f, center.y),
                    end = Offset(center.x + radius * 0.96f, center.y),
                    strokeWidth = 9.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color.White,
                    start = Offset(center.x + radius * 0.64f, center.y),
                    end = Offset(center.x + radius * 0.97f, center.y),
                    strokeWidth = 2.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Shift-light pill LED strip cleanly above the outer hairline ring
            val ledCount = 7
            val pillW = minDim * 0.048f
            val pillH = 5.5.dp.toPx()
            val gap = minDim * 0.018f
            val totalW = ledCount * pillW + (ledCount - 1) * gap
            val startX = center.x - totalW / 2f
            val ledTopY = center.y - (radius + strokeW * 1.55f)
            for (idx in 0 until ledCount) {
                val threshold = shiftLightRpm * 0.72f + (idx.toFloat() / (ledCount - 1)) * (redlineRpm - shiftLightRpm * 0.72f)
                val lit = animatedRpm >= threshold
                val ledColor = when {
                    idx >= 5 -> NeonCrimson
                    idx >= 3 -> NeonAmber
                    else -> NeonEmerald
                }
                val x = startX + idx * (pillW + gap)
                if (lit) {
                    drawRoundRect(
                        color = ledColor.copy(alpha = 0.35f),
                        topLeft = Offset(x - 2.dp.toPx(), ledTopY - 2.dp.toPx()),
                        size = Size(pillW + 4.dp.toPx(), pillH + 4.dp.toPx()),
                        cornerRadius = CornerRadius(pillH, pillH)
                    )
                }
                drawRoundRect(
                    color = if (lit) ledColor else TrackInactive,
                    topLeft = Offset(x, ledTopY),
                    size = Size(pillW, pillH),
                    cornerRadius = CornerRadius(pillH, pillH)
                )
            }
        }

        // Digital Center Readout (Live Pulse + Gear + Speed + RPM + Status)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 34.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                LivePulseDot(
                    color = if (isLive) NeonEmerald else NeonAmber,
                    isPulsing = isLive,
                    size = 5.dp
                )
                Text(
                    text = gearLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = if (milOn) NeonCrimson else accentColor
                    )
                )
            }
            Text(
                text = speedKmh.toString(),
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 52.sp,
                lineHeight = 52.sp,
                color = TextPrimary
            )
            Text(
                text = speedUnit,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Spacer(Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "%,d", rpm),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = accentColor
                )
                Text(
                    text = "RPM",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
            if (isShiftZone) {
                Spacer(Modifier.height(4.dp))
                StatusPill(
                    label = if (isRedline) "HIGH RPM" else "SHIFT UP",
                    color = accentColor
                )
            } else if (milOn) {
                Spacer(Modifier.height(4.dp))
                StatusPill(label = "MIL ACTIVE", color = NeonCrimson)
            }
        }
    }
}

/**
 * Compact 60fps Canvas radial gauge with hairline outer bezel and ticks for Coolant & Battery.
 */
@Composable
fun RadialMiniGauge(
    label: String,
    valueText: String,
    unit: String,
    value: Float,
    minValue: Float,
    maxValue: Float,
    accentColor: Color,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val norm = ((value - minValue) / (maxValue - minValue)).coerceIn(0f, 1f)
    val animatedNorm by animateFloatAsState(
        targetValue = norm,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "mini_gauge_$label"
    )

    GlassCard(
        modifier = modifier,
        borderColor = accentColor.copy(alpha = 0.38f),
        cornerRadius = 16.dp,
        contentPadding = if (compact) 6.dp else 10.dp
    ) {
        Box(
            modifier = if (compact) {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.12f)
            },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val startAngle = 135f
                val sweep = 270f
                val minDim = minOf(size.width, size.height)
                val strokeW = minDim * 0.11f
                val r = (minDim / 2f) - strokeW * 1.15f
                val center = Offset(size.width / 2f, size.height * 0.54f)
                val tl = Offset(center.x - r, center.y - r)
                val sz = Size(r * 2f, r * 2f)

                // Hairline outer bezel ring
                val outerR = r + strokeW * 0.85f
                drawArc(
                    color = accentColor.copy(alpha = 0.22f),
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(center.x - outerR, center.y - outerR),
                    size = Size(outerR * 2f, outerR * 2f),
                    style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
                )

                drawArc(
                    color = TrackInactive,
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = tl,
                    size = sz,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
                drawArc(
                    color = accentColor.copy(alpha = 0.26f),
                    startAngle = startAngle,
                    sweepAngle = sweep * animatedNorm,
                    useCenter = false,
                    topLeft = tl,
                    size = sz,
                    style = Stroke(width = strokeW * 1.4f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = accentColor,
                    startAngle = startAngle,
                    sweepAngle = sweep * animatedNorm,
                    useCenter = false,
                    topLeft = tl,
                    size = sz,
                    style = Stroke(width = strokeW * 0.85f, cap = StrokeCap.Round)
                )

                // Subtle quadrant ticks
                for (i in 0..4) {
                    val t = i / 4f
                    val rad = (startAngle + sweep * t) * (PI / 180.0)
                    val p0 = r - strokeW * 0.9f
                    val p1 = r - strokeW * 0.6f
                    drawLine(
                        color = if (t <= animatedNorm) accentColor else TextMuted.copy(alpha = 0.45f),
                        start = Offset(center.x + (p0 * cos(rad)).toFloat(), center.y + (p0 * sin(rad)).toFloat()),
                        end = Offset(center.x + (p1 * cos(rad)).toFloat(), center.y + (p1 * sin(rad)).toFloat()),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 6.dp)
            ) {
                Text(
                    text = valueText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 22.sp else 18.sp,
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = unit,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = if (compact) 11.sp else 12.sp,
                    color = accentColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        Spacer(Modifier.height(if (compact) 0.dp else 2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 12.sp,
            color = TextSecondary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

/**
 * Animated linear Boost / Vacuum & Engine Load bar with spring physics and glowing indicator tip.
 */
@Composable
fun BoostLoadBar(
    loadPct: Float,
    boostBar: Float,
    throttlePct: Float,
    useImperial: Boolean = false,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val animLoad by animateFloatAsState(
        targetValue = (loadPct / 100f).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "load_bar"
    )
    val loadColor = when {
        loadPct >= 88f -> NeonCrimson
        loadPct >= 70f -> NeonAmber
        else -> NeonCyan
    }

    GlassCard(modifier = modifier.fillMaxWidth(), contentPadding = if (compact) 6.dp else 12.dp) {
        if (compact) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "LOAD / MAP",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 12.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false
                )
                val boostText = if (useImperial) {
                    String.format(Locale.US, "%+.1f psi", boostBar * 14.5038f)
                } else {
                    String.format(Locale.US, "%+.2f bar", boostBar)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = boostText,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (boostBar >= 0f) NeonAmber else NeonCyan,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = String.format(Locale.US, "TPS %.0f%%", throttlePct),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = String.format(Locale.US, "LD %.0f%%", loadPct),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = loadColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "ENGINE LOAD / MAP",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 12.sp,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val boostText = if (useImperial) {
                        String.format(Locale.US, "%+.1f psi", boostBar * 14.5038f)
                    } else {
                        String.format(Locale.US, "%+.2f bar", boostBar)
                    }
                    Text(
                        text = boostText,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (boostBar >= 0f) NeonAmber else NeonCyan,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = String.format(Locale.US, "TPS %.0f%%", throttlePct),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = String.format(Locale.US, "LD %.0f%%", loadPct),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = loadColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        Spacer(Modifier.height(if (compact) 4.dp else 10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 11.dp else 16.dp)
        ) {
            val h = size.height
            drawRoundRect(
                color = TrackInactive,
                size = size,
                cornerRadius = CornerRadius(h / 2f, h / 2f)
            )
            val fillW = (size.width * animLoad).coerceAtLeast(h)
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(NeonCyan, loadColor)
                ),
                size = Size(fillW, h),
                cornerRadius = CornerRadius(h / 2f, h / 2f)
            )
            // Glowing cap indicator
            drawCircle(
                color = Color.White.copy(alpha = 0.9f),
                radius = h * 0.24f,
                center = Offset(fillW - h * 0.42f, h / 2f)
            )
            // Segment ticks
            val segs = 10
            for (i in 1 until segs) {
                val x = size.width * (i.toFloat() / segs)
                drawLine(
                    color = CockpitSurface.copy(alpha = 0.72f),
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }
        if (!compact) {
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (useImperial) "VAC -10 psi" else "VAC -0.7 bar", style = MaterialTheme.typography.labelSmall, fontSize = 12.sp, color = TextMuted)
                Text(if (useImperial) "ATM 0 psi" else "ATM 0.0 bar", style = MaterialTheme.typography.labelSmall, fontSize = 12.sp, color = TextMuted)
                Text("LOAD 100%", style = MaterialTheme.typography.labelSmall, fontSize = 12.sp, color = TextMuted)
            }
        }
    }
}
