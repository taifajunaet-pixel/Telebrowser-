package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val TeleBrowseDarkColorScheme = darkColorScheme(
    primary = TelegramCyan,
    onPrimary = TelegramCyanDark,
    primaryContainer = TelegramCyanContainer,
    onPrimaryContainer = TelegramCyanBright,
    secondary = SkyPulse,
    onSecondary = TelegramCyanDark,
    secondaryContainer = GraphiteSurface,
    onSecondaryContainer = TextPrimary,
    tertiary = EmeraldSignal,
    onTertiary = EmeraldContainer,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = EmeraldSignal,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = MidnightSlate,
    onSurface = TextPrimary,
    surfaceVariant = SteelSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = MidnightSlate,
    surfaceContainer = GraphiteSurface,
    surfaceContainerHigh = SteelSurface,
    surfaceContainerHighest = SurfaceHighlight,
    outline = BorderHairline,
    outlineVariant = BorderBright,
    error = CoralError,
    onError = CoralContainer,
    errorContainer = CoralContainer,
    onErrorContainer = CoralError,
)

private val TeleBrowseShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun TeleBrowseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TeleBrowseDarkColorScheme,
        typography = AppTypography,
        shapes = TeleBrowseShapes,
        content = content,
    )
}
