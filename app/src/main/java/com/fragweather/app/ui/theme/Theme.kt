package com.fragweather.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Mist & Slate palette, aligned to the Figma tokens in Color.kt
 * (canvas #F7F8FC, ink #1A2238, steel #3B5284, sage #2E7D6B accent).
 * Wallpaper dynamic colour is DISABLED (dynamicColor = false): never call
 * dynamic*ColorScheme here. Follows system Light/Dark automatically.
 *
 * Light: figma canvas #F7F8FC, frosted white elevated surfaces,
 *        ice-blue tonal containers #DCE3F5, pill track #E3E7F2,
 *        slate-indigo primary #3B5284, sage tertiary #2E7D6B,
 *        ink #1A2238, muted slate #5A657D.
 * Dark:  midnight-slate canvas #10131C, indigo-charcoal cards #191E2C,
 *        periwinkle tonal containers #252D42, soft periwinkle primary
 *        #9EB4E8, mist ink #EEF1F8 (Figma prototype is light-only; the
 *        dark family is the established midnight extension of the tokens).
 */
private val MistCanvas = Figma.Canvas
private val IceContainer = Color(0xFFDCE3F5)
private val PillTrack = Color(0xFFE3E7F2)
private val SlatePrimary = Figma.Steel
private val ObsidianInk = Figma.Ink
private val SlateSecondary = Figma.Muted
private val SageAccent = Figma.Sage
private val SageContainer = Color(0xFFDDEAE5)

private val MidnightCanvas = Color(0xFF10131C)
private val IndigoCard = Color(0xFF191E2C)
private val PeriwinkleContainer = Color(0xFF252D42)
private val PeriwinklePrimary = Color(0xFF9EB4E8)
private val MistInk = Color(0xFFEEF1F8)
private val MutedPeriwinkle = Color(0xFFAEB8CE)

private val LightScheme = lightColorScheme(
    primary = SlatePrimary,
    onPrimary = Color.White,
    primaryContainer = IceContainer,
    onPrimaryContainer = Color(0xFF1F3358),
    secondary = SlateSecondary,
    onSecondary = Color.White,
    secondaryContainer = PillTrack,
    onSecondaryContainer = ObsidianInk,
    tertiary = SageAccent,
    onTertiary = Color.White,
    tertiaryContainer = SageContainer,
    onTertiaryContainer = ObsidianInk,
    error = Color(0xFFBA1C1C),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = MistCanvas,
    onBackground = ObsidianInk,
    surface = Color.White,
    onSurface = ObsidianInk,
    surfaceVariant = IceContainer,
    onSurfaceVariant = SlateSecondary,
    surfaceDim = Color(0xFFE6EAF3),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFBFD),
    surfaceContainer = Color(0xFFF1F3F9),
    surfaceContainerHigh = Color(0xFFE9EDF6),
    surfaceContainerHighest = Color(0xFFDFE4F0),
    outline = Color(0xFF7C869E),
    outlineVariant = Color(0xFFE7EAF1),
    inverseSurface = ObsidianInk,
    inverseOnSurface = MistCanvas,
    inversePrimary = PeriwinklePrimary
)

private val DarkScheme = darkColorScheme(
    primary = PeriwinklePrimary,
    onPrimary = MidnightCanvas,
    primaryContainer = PeriwinkleContainer,
    onPrimaryContainer = IceContainer,
    secondary = MutedPeriwinkle,
    onSecondary = MidnightCanvas,
    secondaryContainer = PeriwinkleContainer,
    onSecondaryContainer = MistInk,
    tertiary = Color(0xFF6FAF9E),
    onTertiary = MidnightCanvas,
    tertiaryContainer = PeriwinkleContainer,
    onTertiaryContainer = MistInk,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = MidnightCanvas,
    onBackground = MistInk,
    surface = IndigoCard,
    onSurface = MistInk,
    surfaceVariant = PeriwinkleContainer,
    onSurfaceVariant = MutedPeriwinkle,
    surfaceDim = MidnightCanvas,
    surfaceBright = PeriwinkleContainer,
    surfaceContainerLowest = Color(0xFF0B0E16),
    surfaceContainerLow = Color(0xFF141926),
    surfaceContainer = IndigoCard,
    surfaceContainerHigh = Color(0xFF1F2639),
    surfaceContainerHighest = PeriwinkleContainer,
    outline = Color(0xFF66728F),
    outlineVariant = Color(0xFF39415A),
    inverseSurface = MistCanvas,
    inverseOnSurface = ObsidianInk,
    inversePrimary = SlatePrimary
)

/**
 * Locked Mist & Slate theme. dynamicColor = false by design — this function
 * must never consult wallpaper/dynamic schemes (AGENTS.md palette rule).
 * Follows system Light/Dark automatically.
 */
@Composable
fun FragWeatherTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = FragTypography,
        // Figma radii: controls 12dp, cards 22dp, hero/sheets 28dp, pills full.
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(22.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(28.dp)
        ),
        content = content
    )
}
