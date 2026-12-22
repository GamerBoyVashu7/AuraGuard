package com.example.ui.theme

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
import androidx.compose.ui.unit.dp

@Immutable
data class AuraSemanticColors(
    val isDark: Boolean,
    val electricBlue: Color,
    val cyberViolet: Color,
    val emerald: Color,
    val amber: Color,
    val crimson: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val canvasDeep: Color
)

private val DarkSemanticColors = AuraSemanticColors(
    isDark = true,
    electricBlue = ElectricBlue,
    cyberViolet = CyberViolet,
    emerald = ShieldEmerald,
    amber = ShieldAmber,
    crimson = ShieldCrimson,
    glassSurface = ObsidianGlass,
    glassBorder = ObsidianBorder,
    canvasDeep = ObsidianBlack
)

private val LightSemanticColors = AuraSemanticColors(
    isDark = false,
    electricBlue = ElectricBlueDark,
    cyberViolet = CyberVioletDark,
    emerald = ShieldEmeraldDark,
    amber = ShieldAmber,
    crimson = ShieldCrimsonDark,
    glassSurface = FrostGlass,
    glassBorder = FrostBorder,
    canvasDeep = FrostCanvas
)

val LocalAuraColors = staticCompositionLocalOf { DarkSemanticColors }

private val AuraDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF102A5C),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = CyberViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF281D4D),
    onSecondaryContainer = Color(0xFFE9DDFF),
    tertiary = ShieldEmerald,
    onTertiary = Color.White,
    background = ObsidianBlack,
    onBackground = TextPrimaryDark,
    surface = ObsidianCharcoal,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurface,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = Color(0xFF2A354D),
    outlineVariant = Color(0xFF1E2638),
    error = ShieldCrimson,
    onError = Color.White,
    errorContainer = Color(0xFF451218),
    onErrorContainer = Color(0xFFFFDAD9)
)

private val AuraLightColorScheme = lightColorScheme(
    primary = ElectricBlueDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBE7FF),
    onPrimaryContainer = Color(0xFF0B2358),
    secondary = CyberVioletDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE9FE),
    onSecondaryContainer = Color(0xFF2E1065),
    tertiary = ShieldEmeraldDark,
    onTertiary = Color.White,
    background = FrostCanvas,
    onBackground = TextPrimaryLight,
    surface = FrostWhite,
    onSurface = TextPrimaryLight,
    surfaceVariant = FrostSurfaceHigh,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainer = FrostWhite,
    surfaceContainerHigh = FrostSurfaceHigh,
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = ShieldCrimsonDark,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

val AuraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun AuraGuardTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AuraDarkColorScheme else AuraLightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalAuraColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AuraTypography,
            shapes = AuraShapes,
            content = content
        )
    }
}
