package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val FocusLightColors = lightColorScheme(
    primary = FocusIndigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8E7FF),
    onPrimaryContainer = Color(0xFF1F1668),
    secondary = FocusCyan,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8F6FB),
    onSecondaryContainer = Color(0xFF00363F),
    tertiary = FocusOrange,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEAD9),
    onTertiaryContainer = Color(0xFF5A2100),
    background = FocusBgLight,
    onBackground = FocusOnSurfaceLight,
    surface = FocusSurfaceLight,
    onSurface = FocusOnSurfaceLight,
    surfaceVariant = FocusSurfaceVariantLight,
    onSurfaceVariant = FocusOnSurfaceMutedLight,
    outline = FocusOutlineLight,
    error = FocusDangerRed,
    onError = Color.White
)

private val FocusDarkColors = darkColorScheme(
    primary = Color(0xFF818CF8),
    onPrimary = Color(0xFF130E4A),
    primaryContainer = Color(0xFF312E81),
    onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFF22D3EE),
    onSecondary = Color(0xFF002A32),
    secondaryContainer = Color(0xFF0E4B5A),
    onSecondaryContainer = Color(0xFFCFFAFE),
    tertiary = Color(0xFFFB923C),
    onTertiary = Color(0xFF421800),
    tertiaryContainer = Color(0xFF6B2A00),
    onTertiaryContainer = Color(0xFFFFEDD5),
    background = FocusBgDark,
    onBackground = FocusOnSurfaceDark,
    surface = FocusSurfaceDark,
    onSurface = FocusOnSurfaceDark,
    surfaceVariant = FocusSurfaceVariantDark,
    onSurfaceVariant = FocusOnSurfaceMutedDark,
    outline = FocusOutlineDark,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A)
)

val FocusShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FocusTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) FocusDarkColors else FocusLightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = FocusTypography,
        shapes = FocusShapes,
        content = content
    )
}
