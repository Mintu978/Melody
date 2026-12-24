package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val MelodyDarkColorScheme = darkColorScheme(
    primary = MelodyGreen,
    onPrimary = MelodyBlack,
    primaryContainer = Color(0xFF13331F),
    onPrimaryContainer = MelodyGreenBright,
    secondary = MelodyGreen,
    onSecondary = MelodyBlack,
    secondaryContainer = MelodySurfaceElevated,
    onSecondaryContainer = MelodyTextPrimary,
    tertiary = MelodyTextSecondary,
    onTertiary = MelodyBlack,
    background = MelodyCanvas,
    onBackground = MelodyTextPrimary,
    surface = MelodySurface,
    onSurface = MelodyTextPrimary,
    surfaceVariant = MelodySurfaceElevated,
    onSurfaceVariant = MelodyTextSecondary,
    surfaceContainerLowest = MelodyBlack,
    surfaceContainerLow = MelodyCanvas,
    surfaceContainer = MelodySurface,
    surfaceContainerHigh = MelodySurfaceElevated,
    surfaceContainerHighest = MelodySurfaceHighlight,
    outline = MelodyOutline,
    outlineVariant = MelodyDivider,
    error = MelodyRose,
    onError = MelodyBlack,
)

val MelodyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun MelodyTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = MelodyDarkColorScheme,
        typography = MelodyTypography,
        shapes = MelodyShapes,
        content = content,
    )
}
