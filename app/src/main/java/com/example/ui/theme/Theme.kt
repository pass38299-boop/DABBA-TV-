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
data class GlassPalette(
    val isDark: Boolean,
    val glassFill: Color,
    val glassFillStrong: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val backdropTop: Color,
    val backdropBottom: Color,
    val glowCyan: Color,
    val glowViolet: Color,
    val glowPink: Color,
    val success: Color,
    val warning: Color
)

val LocalGlassPalette = staticCompositionLocalOf {
    GlassPalette(
        isDark = true,
        glassFill = GlassTintDark,
        glassFillStrong = GlassTintDarkStrong,
        glassBorder = GlassBorderDark,
        glassHighlight = GlassBorderHighlight,
        backdropTop = ObsidianSurface,
        backdropBottom = ObsidianVoid,
        glowCyan = ElectricCyan.copy(alpha = 0.20f),
        glowViolet = AuroraViolet.copy(alpha = 0.18f),
        glowPink = NeonPink.copy(alpha = 0.14f),
        success = NeonEmerald,
        warning = SolarAmber
    )
}

private val AniGlassDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = Color(0xFF0A3F45),
    onPrimaryContainer = Color(0xFFBFF7FB),
    secondary = AuroraViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF3E194D),
    onSecondaryContainer = Color(0xFFF3DCFC),
    tertiary = NeonPink,
    onTertiary = Color.White,
    background = ObsidianVoid,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF3D5255),
    outline = GlassBorderDark,
    outlineVariant = Color(0x1FFFFFFF),
    error = CoralEmber,
    onError = ObsidianVoid
)

private val AniGlassLightColorScheme = lightColorScheme(
    primary = ElectricCyanDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F7FA),
    onPrimaryContainer = Color(0xFF004D55),
    secondary = AuroraViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF5E8FB),
    onSecondaryContainer = Color(0xFF51176B),
    tertiary = NeonPink,
    onTertiary = Color.White,
    background = MistBackground,
    onBackground = TextPrimaryLight,
    surface = MistSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = MistSurfaceElevated,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = MistSurface,
    surfaceContainerLow = Color(0xFFF8FAFF),
    surfaceContainer = MistSurfaceElevated,
    surfaceContainerHigh = MistSurfaceHighest,
    surfaceContainerHighest = Color(0xFFD0DDF2),
    outline = GlassBorderLight,
    outlineVariant = Color(0x1F0F172A),
    error = Color(0xFFE11D48),
    onError = Color.White
)

private val AniGlassShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun AniGlassTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AniGlassDarkColorScheme else AniGlassLightColorScheme
    val glassPalette = if (darkTheme) {
        GlassPalette(
            isDark = true,
            glassFill = GlassTintDark,
            glassFillStrong = GlassTintDarkStrong,
            glassBorder = GlassBorderDark,
            glassHighlight = GlassBorderHighlight,
            backdropTop = ObsidianSurface,
            backdropBottom = ObsidianVoid,
            glowCyan = ElectricCyan.copy(alpha = 0.20f),
            glowViolet = AuroraViolet.copy(alpha = 0.18f),
            glowPink = NeonPink.copy(alpha = 0.14f),
            success = NeonEmerald,
            warning = SolarAmber
        )
    } else {
        GlassPalette(
            isDark = false,
            glassFill = GlassTintLight,
            glassFillStrong = Color(0xE6FFFFFF),
            glassBorder = GlassBorderLight,
            glassHighlight = Color(0xFFFFFFFF),
            backdropTop = Color(0xFFFFFFFF),
            backdropBottom = MistBackground,
            glowCyan = ElectricCyan.copy(alpha = 0.14f),
            glowViolet = AuroraViolet.copy(alpha = 0.12f),
            glowPink = NeonPink.copy(alpha = 0.08f),
            success = Color(0xFF059669),
            warning = Color(0xFFD97706)
        )
    }

    CompositionLocalProvider(LocalGlassPalette provides glassPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AniGlassShapes,
            content = content
        )
    }
}
