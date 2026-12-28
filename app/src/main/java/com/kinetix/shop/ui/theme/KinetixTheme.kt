package com.kinetix.shop.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineDispatcher

val LocalIoDispatcher = staticCompositionLocalOf<CoroutineDispatcher?> { null }

private val KinetixDarkColorScheme = darkColorScheme(
    primary = KinetixPalette.Accent,
    onPrimary = KinetixPalette.Canvas,
    primaryContainer = KinetixPalette.AccentLow,
    onPrimaryContainer = KinetixPalette.AccentHigh,
    inversePrimary = KinetixPalette.Accent,
    secondary = KinetixPalette.InfoBlue,
    onSecondary = KinetixPalette.Canvas,
    secondaryContainer = KinetixPalette.InfoLow,
    onSecondaryContainer = KinetixPalette.TextPrimary,
    tertiary = KinetixPalette.SuccessMint,
    onTertiary = KinetixPalette.Canvas,
    tertiaryContainer = KinetixPalette.SuccessLow,
    onTertiaryContainer = KinetixPalette.SuccessMint,
    background = KinetixPalette.Canvas,
    onBackground = KinetixPalette.TextPrimary,
    surface = KinetixPalette.Surface,
    onSurface = KinetixPalette.TextPrimary,
    surfaceVariant = KinetixPalette.SurfaceRaised,
    onSurfaceVariant = KinetixPalette.TextSecondary,
    surfaceTint = Color.Transparent,
    inverseSurface = KinetixPalette.Tile,
    inverseOnSurface = KinetixPalette.Canvas,
    error = KinetixPalette.DangerRed,
    onError = KinetixPalette.Canvas,
    errorContainer = KinetixPalette.DangerLow,
    onErrorContainer = KinetixPalette.TextPrimary,
    outline = KinetixPalette.RuleStrong,
    outlineVariant = KinetixPalette.Rule,
    scrim = KinetixPalette.Canvas,
    surfaceBright = KinetixPalette.SurfaceHighest,
    surfaceDim = KinetixPalette.Canvas,
    surfaceContainerLowest = KinetixPalette.Canvas,
    surfaceContainerLow = KinetixPalette.Surface,
    surfaceContainer = KinetixPalette.SurfaceElevated,
    surfaceContainerHigh = KinetixPalette.SurfaceRaised,
    surfaceContainerHighest = KinetixPalette.SurfaceHighest,
)

@Composable
fun KinetixTheme(
    ioDispatcher: CoroutineDispatcher? = null,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalKinetixColors provides DefaultKinetixExtendedColors,
        LocalIoDispatcher provides ioDispatcher,
    ) {
        MaterialTheme(
            colorScheme = KinetixDarkColorScheme,
            typography = KinetixTypography.Value,
            shapes = KinetixShapes.Value,
            content = content,
        )
    }
}
