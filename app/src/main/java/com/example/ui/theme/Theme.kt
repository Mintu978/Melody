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
    onPrimary = MelodyOnPrimary,
    primaryContainer = MelodyGreenSoft,
    onPrimaryContainer = MelodyGreenBright,
    secondary = MelodyGreenBright,
    onSecondary = MelodyOnPrimary,
    secondaryContainer = MelodySurfaceElevated,
    onSecondaryContainer = MelodyTextPrimary,
    tertiary = MelodyBlueGlow,
    onTertiary = MelodyOnPrimary,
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
    onError = Color.White,
)

val MelodyShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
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
