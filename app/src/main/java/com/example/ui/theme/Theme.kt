package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

private val ApexDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = Color(0xFF001C20),
    primaryContainer = Color(0xFF003B44),
    onPrimaryContainer = Color(0xFFB8FBFF),
    secondary = NeonMagenta,
    onSecondary = Color(0xFF2B0015),
    secondaryContainer = Color(0xFF4D0028),
    onSecondaryContainer = Color(0xFFFFD9E7),
    tertiary = NeonLime,
    onTertiary = Color(0xFF062100),
    tertiaryContainer = Color(0xFF0E3D00),
    onTertiaryContainer = Color(0xFFC8FFBA),
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianCardElevated,
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF1A253B),
    error = NeonCoralRed,
    onError = Color(0xFF2E000A)
)

private val ApexLightColorScheme = lightColorScheme(
    primary = StudioDayPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFF2F5),
    onPrimaryContainer = Color(0xFF002022),
    secondary = StudioDaySecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD9E4),
    onSecondaryContainer = Color(0xFF3E001A),
    tertiary = Color(0xFF1B7F1E),
    onTertiary = Color.White,
    background = StudioDayBg,
    onBackground = StudioDayText,
    surface = StudioDaySurface,
    onSurface = StudioDayText,
    surfaceVariant = StudioDayCard,
    onSurfaceVariant = Color(0xFF44526A),
    outline = Color(0xFFC2CEDF),
    error = Color(0xFFC9184A),
    onError = Color.White
)

val ApexShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ApexTuneTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ApexDarkColorScheme else ApexLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = ApexShapes,
        content = content
    )
}
