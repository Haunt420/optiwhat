package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val OptiHauntDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = ObsidianBg,
    primaryContainer = EmeraldSurface,
    onPrimaryContainer = EmeraldPrimary,
    secondary = CobaltAccent,
    onSecondary = TextPrimary,
    secondaryContainer = CobaltSurface,
    onSecondaryContainer = CobaltSoft,
    tertiary = VioletSteer,
    onTertiary = TextPrimary,
    tertiaryContainer = VioletSurface,
    onTertiaryContainer = VioletSoft,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SurfacePanel,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SurfacePanel,
    surfaceContainer = SurfaceCard,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfaceOverlay,
    outline = BorderSubtle,
    outlineVariant = BorderMuted,
    error = CrimsonDanger,
    onError = TextPrimary,
    errorContainer = CrimsonSurface,
    onErrorContainer = CrimsonAnti
)

val OptiHauntShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun OptiHauntTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = OptiHauntDarkColorScheme,
        typography = OptiHauntTypography,
        shapes = OptiHauntShapes,
        content = content
    )
}

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) = OptiHauntTheme(content = content)
