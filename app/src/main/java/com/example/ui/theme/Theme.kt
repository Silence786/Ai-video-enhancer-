package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark Glass"),
    LIGHT("Light Studio")
}

data class UltraGlassTokens(
    val isDark: Boolean,
    val glassSurface: Color,
    val glassSurfaceElevated: Color,
    val glassBorder: Color,
    val accentCyan: Color,
    val accentViolet: Color,
    val success: Color,
    val warning: Color,
    val danger: Color
)

val LocalUltraGlass = staticCompositionLocalOf {
    UltraGlassTokens(
        isDark = true,
        glassSurface = ObsidianCard.copy(alpha = 0.78f),
        glassSurfaceElevated = ObsidianElevated.copy(alpha = 0.86f),
        glassBorder = GlassBorderDark,
        accentCyan = ElectricCyan,
        accentViolet = IndigoPrism,
        success = EmeraldSuccess,
        warning = AmberWarning,
        danger = CrimsonError
    )
}

private val UltraDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = IndigoPrism.copy(alpha = 0.28f),
    onPrimaryContainer = TextPrimaryDark,
    secondary = IndigoPrism,
    onSecondary = TextPrimaryDark,
    secondaryContainer = ObsidianElevated,
    onSecondaryContainer = TextPrimaryDark,
    tertiary = SystemBlue,
    onTertiary = TextPrimaryDark,
    background = ObsidianVoid,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondaryDark,
    outline = GlassBorderDark,
    error = CrimsonError,
    onError = TextPrimaryDark
)

private val UltraLightColorScheme = lightColorScheme(
    primary = SystemBlueLight,
    onPrimary = Color.White,
    primaryContainer = ElectricCyan.copy(alpha = 0.16f),
    onPrimaryContainer = TextPrimaryLight,
    secondary = IndigoPrism,
    onSecondary = Color.White,
    secondaryContainer = PearlCard,
    onSecondaryContainer = TextPrimaryLight,
    tertiary = DeepCyan,
    onTertiary = Color.White,
    background = PearlBackground,
    onBackground = TextPrimaryLight,
    surface = PearlSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = PearlCard,
    onSurfaceVariant = TextSecondaryLight,
    outline = GlassBorderLight,
    error = CrimsonError,
    onError = Color.White
)

val UltraShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun UltraAiTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val colorScheme = if (useDark) UltraDarkColorScheme else UltraLightColorScheme
    val glassTokens = if (useDark) {
        UltraGlassTokens(
            isDark = true,
            glassSurface = ObsidianCard.copy(alpha = 0.78f),
            glassSurfaceElevated = ObsidianElevated.copy(alpha = 0.88f),
            glassBorder = GlassBorderDark,
            accentCyan = ElectricCyan,
            accentViolet = IndigoPrism,
            success = EmeraldSuccess,
            warning = AmberWarning,
            danger = CrimsonError
        )
    } else {
        UltraGlassTokens(
            isDark = false,
            glassSurface = PearlSurface.copy(alpha = 0.88f),
            glassSurfaceElevated = PearlCard.copy(alpha = 0.95f),
            glassBorder = GlassBorderLight,
            accentCyan = SystemBlueLight,
            accentViolet = IndigoPrism,
            success = Color(0xFF1F9D45),
            warning = Color(0xFFD97706),
            danger = Color(0xFFDC2626)
        )
    }

    CompositionLocalProvider(LocalUltraGlass provides glassTokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = UltraTypography,
            shapes = UltraShapes,
            content = content
        )
    }
}
