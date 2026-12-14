package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SplitToneDarkColorScheme = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = Color.White,
    primaryContainer = ElectricVioletDeep,
    onPrimaryContainer = Color.White,
    secondary = StemDrumsColor,
    onSecondary = CharcoalVoid,
    secondaryContainer = Color(0xFF123640),
    onSecondaryContainer = StemDrumsColor,
    tertiary = StemBassColor,
    onTertiary = CharcoalVoid,
    background = CharcoalVoid,
    onBackground = TextPrimaryDark,
    surface = CharcoalSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = CharcoalElevated,
    onSurfaceVariant = TextSecondaryDark,
    outline = CharcoalBorder,
    outlineVariant = Color(0xFF232332),
    error = ErrorRose,
    onError = CharcoalVoid
)

private val SplitToneLightColorScheme = lightColorScheme(
    primary = ElectricVioletDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = ElectricVioletDeep,
    secondary = Color(0xFF0891B2),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFFAFE),
    onSecondaryContainer = Color(0xFF164E63),
    tertiary = Color(0xFF059669),
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightElevated,
    onSurfaceVariant = TextSecondaryLight,
    outline = LightBorder,
    outlineVariant = Color(0xFFEAE6F7),
    error = Color(0xFFE11D48),
    onError = Color.White
)

val SplitToneShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun SplitToneTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SplitToneDarkColorScheme else SplitToneLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SplitToneTypography,
        shapes = SplitToneShapes,
        content = content
    )
}
