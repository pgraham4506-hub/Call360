package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SphereCastColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianBg,
    primaryContainer = ElectricCyanContainer,
    onPrimaryContainer = ElectricCyanOnContainer,
    secondary = CoffeeAmber,
    onSecondary = ObsidianBg,
    secondaryContainer = CoffeeAmberContainer,
    onSecondaryContainer = CoffeeAmberOnContainer,
    tertiary = VerifiedEmerald,
    onTertiary = ObsidianBg,
    tertiaryContainer = VerifiedEmeraldContainer,
    onTertiaryContainer = StudioInk,
    background = ObsidianBg,
    onBackground = StudioInk,
    surface = ObsidianSurface,
    onSurface = StudioInk,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = StudioInkMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurfaceLow,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianBorder,
    outlineVariant = ColorTokens.SubtleDivider,
    error = SignalCoral,
    onError = StudioInk,
    errorContainer = SignalCoralContainer,
    onErrorContainer = SignalCoralOnContainer,
)

private object ColorTokens {
    val SubtleDivider = androidx.compose.ui.graphics.Color(0xFF1D2736)
}

val SphereCastShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SphereCastTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = SphereCastColorScheme,
        typography = AppTypography,
        shapes = SphereCastShapes,
        content = content,
    )
}
