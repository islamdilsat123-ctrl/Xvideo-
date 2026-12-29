package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val XVideoDarkColorScheme = darkColorScheme(
    primary = NeonBlue,
    onPrimary = Color(0xFF00141A),
    primaryContainer = NeonBlueDim,
    onPrimaryContainer = Color(0xFF8BEAFF),
    secondary = NeonPurple,
    onSecondary = Color(0xFF1A062E),
    secondaryContainer = NeonPurpleDim,
    onSecondaryContainer = Color(0xFFE5CCFF),
    tertiary = StatusEmerald,
    onTertiary = Color(0xFF002016),
    tertiaryContainer = StatusEmeraldDim,
    onTertiaryContainer = Color(0xFF9DF5D6),
    error = StatusCrimson,
    onError = Color(0xFF2B0609),
    errorContainer = StatusCrimsonDim,
    onErrorContainer = Color(0xFFFFB4B4),
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SurfaceLevel1,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceLevel2,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SurfaceLevel1,
    surfaceContainer = SurfaceLevel2,
    surfaceContainerHigh = SurfaceLevel3,
    surfaceContainerHighest = Color(0xFF1D2842),
    outline = BorderHairline,
    outlineVariant = Color(0xFF161F34),
)

val XVideoShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun XVideoAppTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = XVideoDarkColorScheme,
        typography = AppTypography,
        shapes = XVideoShapes,
        content = content,
    )
}
