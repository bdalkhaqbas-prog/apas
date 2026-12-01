package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.model.ThemeMode

@Immutable
data class LiquidGlassColors(
    val isDark: Boolean,
    val isAmoled: Boolean,
    val canvasBg: Color,
    val glassFill: Color,
    val glassFillStrong: Color,
    val glassHighlight: Color,
    val hairlineBorder: Color,
    val divider: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val accentViolet: Color,
    val activeGreen: Color,
    val warningAmber: Color,
    val dangerRed: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val meshBlob1: Color,
    val meshBlob2: Color,
    val meshBlob3: Color
)

val LocalLiquidColors = staticCompositionLocalOf {
    darkLiquidPalette(amoled = false)
}

private fun darkLiquidPalette(amoled: Boolean) = LiquidGlassColors(
    isDark = true,
    isAmoled = amoled,
    canvasBg = if (amoled) AmoledCanvasBg else DarkCanvasBg,
    glassFill = if (amoled) AmoledGlassFill else DarkGlassFill,
    glassFillStrong = if (amoled) AmoledGlassFillStrong else DarkGlassFillStrong,
    glassHighlight = DarkGlassHighlight,
    hairlineBorder = if (amoled) AmoledHairline else DarkHairline,
    divider = DarkDivider,
    accentPrimary = IosBlueDark,
    accentSecondary = LiquidCyan,
    accentViolet = LiquidViolet,
    activeGreen = IosGreenDark,
    warningAmber = IosAmber,
    dangerRed = IosRed,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    textMuted = DarkTextMuted,
    meshBlob1 = Color(0x4D0A84FF),
    meshBlob2 = Color(0x45BF5AF2),
    meshBlob3 = Color(0x3B32D4FF)
)

private fun lightLiquidPalette() = LiquidGlassColors(
    isDark = false,
    isAmoled = false,
    canvasBg = LightCanvasBg,
    glassFill = LightGlassFill,
    glassFillStrong = LightGlassFillStrong,
    glassHighlight = LightGlassHighlight,
    hairlineBorder = LightHairline,
    divider = LightDivider,
    accentPrimary = IosBlueLight,
    accentSecondary = LiquidCyanLight,
    accentViolet = LiquidVioletLight,
    activeGreen = IosGreenLight,
    warningAmber = IosAmber,
    dangerRed = IosRed,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    textMuted = LightTextMuted,
    meshBlob1 = Color(0x3D60A5FA),
    meshBlob2 = Color(0x36C084FC),
    meshBlob3 = Color(0x3338BDF8)
)

private fun buildDarkScheme(amoled: Boolean) = darkColorScheme(
    primary = IosBlueDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF102A4C),
    onPrimaryContainer = Color(0xFFD6E9FF),
    secondary = LiquidViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF2B1845),
    onSecondaryContainer = Color(0xFFF3E2FF),
    tertiary = LiquidCyan,
    onTertiary = Color(0xFF002029),
    background = if (amoled) AmoledCanvasBg else DarkCanvasBg,
    onBackground = DarkTextPrimary,
    surface = if (amoled) AmoledGlassSurface else DarkGlassSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = if (amoled) AmoledGlassFillStrong else DarkGlassFillStrong,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkHairline,
    outlineVariant = DarkDivider,
    error = IosRed,
    onError = Color.White
)

private val LightLiquidScheme = lightColorScheme(
    primary = IosBlueLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = Color(0xFF002B5C),
    secondary = LiquidVioletLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF3E8FF),
    onSecondaryContainer = Color(0xFF3B0764),
    tertiary = LiquidCyanLight,
    onTertiary = Color.White,
    background = LightCanvasBg,
    onBackground = LightTextPrimary,
    surface = LightGlassSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = Color(0xFFE6EBF5),
    onSurfaceVariant = LightTextSecondary,
    outline = LightHairline,
    outlineVariant = LightDivider,
    error = IosRed,
    onError = Color.White
)

val LiquidShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun EmaaTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    amoledMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.AUTO -> systemDark
    }

    val colorScheme = if (useDark) buildDarkScheme(amoledMode) else LightLiquidScheme
    val liquidColors = if (useDark) darkLiquidPalette(amoledMode) else lightLiquidPalette()

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalLiquidColors provides liquidColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = EmaaTypography,
            shapes = LiquidShapes,
            content = content
        )
    }
}
