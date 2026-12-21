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
import androidx.compose.ui.unit.dp

@Immutable
data class MacroColors(
    val protein: Color,
    val proteinTrack: Color,
    val carbs: Color,
    val carbsTrack: Color,
    val fat: Color,
    val fatTrack: Color,
    val calorieAccent: Color
)

val LocalMacroColors = staticCompositionLocalOf {
    MacroColors(
        protein = MacroProteinLight,
        proteinTrack = MacroProteinTrack,
        carbs = MacroCarbsLight,
        carbsTrack = MacroCarbsTrack,
        fat = MacroFatLight,
        fatTrack = MacroFatTrack,
        calorieAccent = CitrusCoral
    )
}

private val LightColors = lightColorScheme(
    primary = ForestPrimary,
    onPrimary = OnForestPrimary,
    primaryContainer = SageContainer,
    onPrimaryContainer = OnSageContainer,
    secondary = CitrusCoral,
    onSecondary = OnCitrusCoral,
    secondaryContainer = CoralContainer,
    onSecondaryContainer = OnCoralContainer,
    tertiary = HerbTeal,
    onTertiary = OnHerbTeal,
    tertiaryContainer = HerbContainer,
    onTertiaryContainer = OnHerbContainer,
    background = CreamCanvas,
    onBackground = EspressoInk,
    surface = PureCard,
    onSurface = EspressoInk,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = MutedMoss,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF8F5EF),
    surfaceContainer = Color(0xFFF2EFE8),
    surfaceContainerHigh = Color(0xFFECE8E0),
    surfaceContainerHighest = Color(0xFFE6E1D7),
    outline = StrongHairline,
    outlineVariant = SubtleHairline,
    error = ErrorBrick,
    onError = Color.White,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight
)

private val DarkColors = darkColorScheme(
    primary = MintPrimaryDark,
    onPrimary = OnMintPrimaryDark,
    primaryContainer = ForestContainerDark,
    onPrimaryContainer = OnForestContainerDark,
    secondary = ApricotCoralDark,
    onSecondary = OnApricotCoralDark,
    secondaryContainer = CoralContainerDark,
    onSecondaryContainer = OnCoralContainerDark,
    tertiary = SeafoamDark,
    onTertiary = OnSeafoamDark,
    tertiaryContainer = SeafoamContainerDark,
    onTertiaryContainer = OnSeafoamContainerDark,
    background = PineCanvasDark,
    onBackground = LinenInkDark,
    surface = ElevatedPineDark,
    onSurface = LinenInkDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = MutedSageDark,
    surfaceContainerLowest = Color(0xFF0C100D),
    surfaceContainerLow = Color(0xFF151C18),
    surfaceContainer = Color(0xFF1B231E),
    surfaceContainerHigh = Color(0xFF222B25),
    surfaceContainerHighest = Color(0xFF2A342D),
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = ErrorDark,
    onError = Color(0xFF690005),
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun CalorieLensTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val macroColors = if (darkTheme) {
        MacroColors(
            protein = Color(0xFF7AD6A6),
            proteinTrack = Color(0xFF1D3A2A),
            carbs = Color(0xFFF2B366),
            carbsTrack = Color(0xFF3A2C19),
            fat = Color(0xFFE58EB0),
            fatTrack = Color(0xFF3B212D),
            calorieAccent = ApricotCoralDark
        )
    } else {
        MacroColors(
            protein = MacroProteinLight,
            proteinTrack = MacroProteinTrack,
            carbs = MacroCarbsLight,
            carbsTrack = MacroCarbsTrack,
            fat = MacroFatLight,
            fatTrack = MacroFatTrack,
            calorieAccent = CitrusCoral
        )
    }

    CompositionLocalProvider(LocalMacroColors provides macroColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
