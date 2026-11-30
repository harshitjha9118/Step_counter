package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.preferences.ThemeMode

@Immutable
data class FitnessSemanticColors(
    val stepAccent: Color,
    val stepContainer: Color,
    val calorieAccent: Color,
    val calorieContainer: Color,
    val distanceAccent: Color,
    val distanceContainer: Color,
    val durationAccent: Color,
    val durationContainer: Color,
    val goldAccent: Color,
    val ringTrack: Color,
    val ringGlow: Color,
    val chartGrid: Color,
    val surfaceElevated: Color
)

private val DarkFitnessColors = FitnessSemanticColors(
    stepAccent = EmeraldNeon,
    stepContainer = EmeraldNeonContainer,
    calorieAccent = SolarAmberDark,
    calorieContainer = SolarAmberContainerDark,
    distanceAccent = CobaltSkyDark,
    distanceContainer = CobaltSkyContainerDark,
    durationAccent = Color(0xFFB388FF),
    durationContainer = Color(0xFF281C45),
    goldAccent = TrophyGoldDark,
    ringTrack = Color(0xFF1F2B38),
    ringGlow = Color(0x3310E5A1),
    chartGrid = Color(0xFF243140),
    surfaceElevated = ObsidianSurfaceContainerHigh
)

private val LightFitnessColors = FitnessSemanticColors(
    stepAccent = EmeraldDeep,
    stepContainer = EmeraldLightContainer,
    calorieAccent = SolarAmberLight,
    calorieContainer = SolarAmberContainerLight,
    distanceAccent = CobaltSkyLight,
    distanceContainer = CobaltSkyContainerLight,
    durationAccent = Color(0xFF6B3FD1),
    durationContainer = Color(0xFFECE3FF),
    goldAccent = TrophyGoldLight,
    ringTrack = Color(0xFFDCE5EE),
    ringGlow = Color(0x22008A5E),
    chartGrid = Color(0xFFD9E2EC),
    surfaceElevated = AlpineSurfaceContainerHigh
)

val LocalFitnessColors = staticCompositionLocalOf { DarkFitnessColors }

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldNeon,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldNeonContainer,
    onPrimaryContainer = EmeraldOnContainer,
    secondary = SolarAmberDark,
    onSecondary = Color(0xFF331800),
    secondaryContainer = SolarAmberContainerDark,
    onSecondaryContainer = SolarAmberOnContainerDark,
    tertiary = CobaltSkyDark,
    onTertiary = Color(0xFF002447),
    tertiaryContainer = CobaltSkyContainerDark,
    onTertiaryContainer = CobaltSkyOnContainerDark,
    background = ObsidianBackground,
    onBackground = ObsidianOnBackground,
    surface = ObsidianSurface,
    onSurface = ObsidianOnBackground,
    surfaceVariant = ObsidianSurfaceContainer,
    onSurfaceVariant = ObsidianOnSurfaceVariant,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceContainerHigh,
    surfaceContainerLow = ObsidianSurface,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = CoralErrorDark,
    onError = Color(0xFF420812),
    errorContainer = CoralErrorContainerDark,
    onErrorContainer = Color(0xFFFFD9DE)
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = EmeraldLightOnPrimary,
    primaryContainer = EmeraldLightContainer,
    onPrimaryContainer = EmeraldLightOnContainer,
    secondary = SolarAmberLight,
    onSecondary = Color.White,
    secondaryContainer = SolarAmberContainerLight,
    onSecondaryContainer = SolarAmberOnContainerLight,
    tertiary = CobaltSkyLight,
    onTertiary = Color.White,
    tertiaryContainer = CobaltSkyContainerLight,
    onTertiaryContainer = CobaltSkyOnContainerLight,
    background = AlpineBackground,
    onBackground = AlpineOnBackground,
    surface = AlpineSurface,
    onSurface = AlpineOnBackground,
    surfaceVariant = AlpineSurfaceContainer,
    onSurfaceVariant = AlpineOnSurfaceVariant,
    surfaceContainer = AlpineSurfaceContainer,
    surfaceContainerHigh = AlpineSurfaceContainerHigh,
    surfaceContainerLow = AlpineSurface,
    outline = AlpineOutline,
    outlineVariant = AlpineOutlineVariant,
    error = CoralErrorLight,
    onError = Color.White,
    errorContainer = CoralErrorContainerLight,
    onErrorContainer = Color(0xFF5C0A16)
)

val HarshStepShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun HarshStepTrackerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val fitnessColors = if (darkTheme) DarkFitnessColors else LightFitnessColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalFitnessColors provides fitnessColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = HarshStepTypography,
            shapes = HarshStepShapes,
            content = content
        )
    }
}
