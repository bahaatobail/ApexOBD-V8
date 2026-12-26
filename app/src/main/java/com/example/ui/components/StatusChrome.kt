package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.example.domain.model.ConnectionStatus
import com.example.domain.model.ObdConnectionState
import com.example.ui.theme.CockpitGlassBorder
import com.example.ui.theme.CockpitSurface
import com.example.ui.theme.CockpitSurfaceElevated
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

/**
 * Glassmorphic dark cockpit card with subtle gradient sheen & hairline border.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    borderColor: Color = CockpitGlassBorder,
    cornerRadius: Dp = 18.dp,
    contentPadding: Dp = 14.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val baseModifier = modifier
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(
                colors = listOf(
                    CockpitSurfaceElevated.copy(alpha = 0.88f),
                    CockpitSurface.copy(alpha = 0.94f)
                )
            )
        )
        .border(BorderStroke(1.dp, borderColor.copy(alpha = 0.7f)), shape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .padding(contentPadding)

    Column(modifier = baseModifier, content = content)
}

@Composable
fun LivePulseDot(
    color: Color,
    isPulsing: Boolean,
    size: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    // Pause infinite pulsing when app is backgrounded or screen not resumed to save GPU & battery
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val shouldAnimate = isPulsing && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    if (shouldAnimate) {
        val transition = rememberInfiniteTransition(label = "live_pulse")
        val scale by transition.animateFloat(
            initialValue = 0.9f,
            targetValue = 1.9f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "pulse_scale"
        )
        val alpha by transition.animateFloat(
            initialValue = 0.65f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "pulse_alpha"
        )
        Box(modifier = modifier.size(size * 2f), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(size)
                    .scale(scale)
                    .alpha(alpha)
                    .clip(CircleShape)
                    .background(color)
            )
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    } else {
        Box(
            modifier = modifier
                .size(size * 2f),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    leadingDot: Boolean = true
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingDot) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(color)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = color
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) trailing()
    }
}

fun connectionVisuals(connection: ObdConnectionState): Triple<Color, String, Boolean> {
    return when (connection.status) {
        ConnectionStatus.CONNECTED -> {
            if (connection.isDataLive) {
                Triple(NeonEmerald, "LIVE · ${connection.latencyMs}ms", true)
            } else if (connection.packetsReceived == 0) {
                Triple(NeonAmber, "WAIT ECU", true)
            } else {
                Triple(NeonAmber, "STALLED", true)
            }
        }
        ConnectionStatus.CONNECTING -> Triple(NeonAmber, "LINKING", true)
        ConnectionStatus.INITIALIZING -> Triple(NeonAmber, "AT INIT", true)
        ConnectionStatus.RECONNECTING -> Triple(NeonAmber, "RETRY ${connection.reconnectAttempt}/3", true)
        ConnectionStatus.ERROR -> Triple(NeonCrimson, "LOST", false)
        ConnectionStatus.DISCONNECTED -> Triple(TextMuted, "OFFLINE", false)
    }
}

@Composable
fun CockpitTopBar(
    title: String,
    subtitle: String,
    connection: ObdConnectionState,
    onConnectionClick: () -> Unit,
    modifier: Modifier = Modifier,
    onHomeClick: (() -> Unit)? = null,
    compact: Boolean = false,
    trailingAction: @Composable (() -> Unit)? = null
) {
    val (statusColor, statusLabel, isPulsing) = connectionVisuals(connection)
    val iconBoxSize = if (compact) 30.dp else 38.dp
    val iconSize = if (compact) 16.dp else 20.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (compact) 8.dp else 14.dp,
                vertical = if (compact) 2.dp else 10.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            if (onHomeClick != null) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("top_home_button")
                        .clickable(onClick = onHomeClick),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(iconBoxSize)
                            .clip(RoundedCornerShape(9.dp))
                            .background(NeonCyan.copy(alpha = 0.16f))
                            .border(1.dp, NeonCyan.copy(alpha = 0.45f), RoundedCornerShape(9.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = "Go Home to Cockpit",
                            tint = NeonCyan,
                            modifier = Modifier.size(iconSize)
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(iconBoxSize)
                        .clip(RoundedCornerShape(9.dp))
                        .background(NeonCyan.copy(alpha = 0.14f))
                        .border(1.dp, NeonCyan.copy(alpha = 0.35f), RoundedCornerShape(9.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = "ApexOBD",
                        tint = NeonCyan,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
            Spacer(Modifier.width(if (compact) 6.dp else 8.dp))
            if (compact) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                        color = TextPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = "· $subtitle",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 18.sp),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("connection_status_chip")
                    .clickable(onClick = onConnectionClick),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = statusColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.50f))
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = if (compact) 8.dp else 9.dp,
                            vertical = if (compact) 3.dp else 5.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LivePulseDot(color = statusColor, isPulsing = isPulsing, size = 6.dp)
                        Text(
                            text = statusLabel,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compact) 11.sp else 10.sp,
                            color = statusColor,
                            maxLines = 1
                        )
                    }
                }
            }
            if (trailingAction != null) trailingAction()
        }
    }
}

/**
 * Unmistakable live link-health strip showing whether adapter & ECU data are actively flowing.
 */
@Composable
fun ConnectionHealthBanner(
    connection: ObdConnectionState,
    onRetry: () -> Unit,
    onOpenGarage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (color, _, isPulsing) = connectionVisuals(connection)
    val headline = when (connection.status) {
        ConnectionStatus.CONNECTED -> if (connection.isDataLive) {
            "Connected & Streaming Live"
        } else if (connection.packetsReceived == 0) {
            "Adapter Linked · Waiting for ECU"
        } else {
            "Data Stream Stalled"
        }
        ConnectionStatus.CONNECTING -> "Connecting to Adapter..."
        ConnectionStatus.INITIALIZING -> connection.initProgress.ifBlank { "Initializing ELM327..." }
        ConnectionStatus.RECONNECTING -> "Connection Dropped · Reconnecting (${connection.reconnectAttempt}/3)..."
        ConnectionStatus.ERROR -> "Connection Lost"
        ConnectionStatus.DISCONNECTED -> "Not Connected"
    }

    val ageText = if (connection.lastDataTimestampMs == 0L) {
        "no frames yet"
    } else {
        String.format(Locale.US, "%.1fs ago", connection.dataAgeMs / 1000f)
    }

    val detail = when (connection.status) {
        ConnectionStatus.CONNECTED -> "${connection.endpointLabel} · ${connection.packetsReceived} frames · $ageText"
        ConnectionStatus.ERROR -> connection.lastError ?: "Check adapter power & ignition ON"
        ConnectionStatus.DISCONNECTED -> "Tap to connect your adapter in Garage, or enable Demo Mode in Settings"
        else -> "${connection.endpointLabel} · ${connection.initProgress.ifBlank { "Please wait..." }}"
    }

    val showRetry = connection.status == ConnectionStatus.ERROR ||
        (connection.status == ConnectionStatus.CONNECTED && !connection.isDataLive && connection.packetsReceived > 0)

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("connection_health_banner"),
        borderColor = color.copy(alpha = 0.5f),
        contentPadding = 11.dp,
        onClick = onOpenGarage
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LivePulseDot(color = color, isPulsing = isPulsing, size = 8.dp)
                Column {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = color,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (showRetry) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("retry_connection_button")
                        .clickable(onClick = onRetry),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = color.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, color.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Retry connection",
                                tint = color,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                "RETRY",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = color
                            )
                        }
                    }
                }
            } else if (connection.status == ConnectionStatus.CONNECTED && connection.isDataLive) {
                StatusPill("${connection.activeEcu.shortName}", NeonEmerald, leadingDot = false)
            }
        }
    }
}

@Composable
fun MetricChipRow(
    label: String,
    value: String,
    valueColor: Color = TextPrimary,
    icon: ImageVector? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1.05f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = TextMuted,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
            color = valueColor,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.95f)
        )
    }
}

@Composable
fun EmptyHintCard(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Default.DirectionsCar
) {
    GlassCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = NeonCyan.copy(alpha = 0.7f),
                modifier = Modifier.size(30.dp)
            )
            Spacer(Modifier.height(2.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(message, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}
