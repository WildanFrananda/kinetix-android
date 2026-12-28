package com.kinetix.shop.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class KinetixExtendedColors(
    val textSubtle: Color,
    val textMuted: Color,
    val muted: Color,
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val accentHigh: Color,
    val tile: Color,
)

val DefaultKinetixExtendedColors = KinetixExtendedColors(
    textSubtle = KinetixPalette.TextSubtle,
    textMuted = KinetixPalette.TextMuted,
    muted = KinetixPalette.Muted,
    success = KinetixPalette.SuccessMint,
    successContainer = KinetixPalette.SuccessLow,
    warning = KinetixPalette.WarningAmber,
    warningContainer = KinetixPalette.WarningLow,
    info = KinetixPalette.InfoBlue,
    infoContainer = KinetixPalette.InfoLow,
    accentHigh = KinetixPalette.AccentHigh,
    tile = KinetixPalette.Tile,
)

val LocalKinetixColors = staticCompositionLocalOf { DefaultKinetixExtendedColors }
