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
data class TradingColors(
    val bull: Color,
    val bullContainer: Color,
    val bear: Color,
    val bearContainer: Color,
    val neutral: Color,
    val neutralContainer: Color,
    val accent: Color,
    val accentContainer: Color,
    val border: Color,
    val surfaceElevated: Color,
    val textMuted: Color,
    val isDark: Boolean,
)

val LocalTradingColors = staticCompositionLocalOf {
    TradingColors(
        bull = DarkBullGreen,
        bullContainer = DarkBullContainer,
        bear = DarkBearRed,
        bearContainer = DarkBearContainer,
        neutral = DarkNeutralAmber,
        neutralContainer = DarkNeutralContainer,
        accent = DarkAccentCyan,
        accentContainer = DarkAccentContainer,
        border = DarkBorder,
        surfaceElevated = DarkSurfaceHigh,
        textMuted = DarkTextMuted,
        isDark = true,
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = DarkBullGreen,
    onPrimary = DarkBg,
    primaryContainer = DarkBullContainer,
    onPrimaryContainer = DarkBullGreen,
    secondary = DarkAccentCyan,
    onSecondary = DarkBg,
    secondaryContainer = DarkAccentContainer,
    onSecondaryContainer = DarkAccentCyan,
    tertiary = DarkNeutralAmber,
    onTertiary = DarkBg,
    tertiaryContainer = DarkNeutralContainer,
    onTertiaryContainer = DarkNeutralAmber,
    background = DarkBg,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    error = DarkBearRed,
    onError = Color.White,
    errorContainer = DarkBearContainer,
    onErrorContainer = DarkBearRed,
    outline = DarkBorder,
    outlineVariant = DarkSurfaceHigh,
)

private val LightColorScheme = lightColorScheme(
    primary = LightBullGreen,
    onPrimary = Color.White,
    primaryContainer = LightBullContainer,
    onPrimaryContainer = LightBullGreen,
    secondary = LightAccentCyan,
    onSecondary = Color.White,
    secondaryContainer = LightAccentContainer,
    onSecondaryContainer = LightAccentCyan,
    tertiary = LightNeutralAmber,
    onTertiary = Color.White,
    tertiaryContainer = LightNeutralContainer,
    onTertiaryContainer = LightNeutralAmber,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    error = LightBearRed,
    onError = Color.White,
    errorContainer = LightBearContainer,
    onErrorContainer = LightBearRed,
    outline = LightBorder,
    outlineVariant = LightSurfaceHigh,
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun PulseFXTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val tradingColors = if (darkTheme) {
        TradingColors(
            bull = DarkBullGreen,
            bullContainer = DarkBullContainer,
            bear = DarkBearRed,
            bearContainer = DarkBearContainer,
            neutral = DarkNeutralAmber,
            neutralContainer = DarkNeutralContainer,
            accent = DarkAccentCyan,
            accentContainer = DarkAccentContainer,
            border = DarkBorder,
            surfaceElevated = DarkSurfaceHigh,
            textMuted = DarkTextMuted,
            isDark = true,
        )
    } else {
        TradingColors(
            bull = LightBullGreen,
            bullContainer = LightBullContainer,
            bear = LightBearRed,
            bearContainer = LightBearContainer,
            neutral = LightNeutralAmber,
            neutralContainer = LightNeutralContainer,
            accent = LightAccentCyan,
            accentContainer = LightAccentContainer,
            border = LightBorder,
            surfaceElevated = LightSurfaceHigh,
            textMuted = LightTextMuted,
            isDark = false,
        )
    }

    CompositionLocalProvider(LocalTradingColors provides tradingColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}

object PulseTheme {
    val colors: TradingColors
        @Composable get() = LocalTradingColors.current
}
