package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

private val ApexComfortColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = CockpitVoid,
    primaryContainer = NeonCyanGlow,
    onPrimaryContainer = NeonCyan,
    secondary = NeonEmerald,
    onSecondary = CockpitVoid,
    secondaryContainer = NeonEmeraldGlow,
    onSecondaryContainer = NeonEmerald,
    tertiary = NeonAmber,
    onTertiary = CockpitVoid,
    tertiaryContainer = NeonAmberGlow,
    onTertiaryContainer = NeonAmber,
    error = NeonAmber,               // Zero red — warm amber gold for alerts/errors
    onError = CockpitVoid,
    errorContainer = NeonAmberGlow,
    onErrorContainer = NeonAmber,
    background = CockpitVoid,
    onBackground = TextPrimary,
    surface = CockpitSurface,
    onSurface = TextPrimary,
    surfaceVariant = CockpitSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = CockpitGlassBorder,
    outlineVariant = CockpitDivider
)

val ApexShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ApexObdTheme(
    fontScaleMultiplier: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val baseDensity = LocalDensity.current
    val scaledDensity = Density(
        density = baseDensity.density,
        fontScale = (baseDensity.fontScale * fontScaleMultiplier).coerceIn(0.95f, 1.45f)
    )
    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        MaterialTheme(
            colorScheme = ApexComfortColorScheme,
            typography = ApexTypography,
            shapes = ApexShapes,
            content = content
        )
    }
}
