package com.socialdownloader.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class AppColors(
    val background   : Color,
    val surface      : Color,
    val glassFill    : Color,
    val glassBorder  : Color,
    val accent       : Color,   // primary action color (button fill)
    val onAccent     : Color,   // text / icon on top of accent
    val textPrimary  : Color,
    val textSecondary: Color,
    val textMuted    : Color,
    val success      : Color,
    val error        : Color,
)

val DarkColors = AppColors(
    background    = Color(0xFF000000),
    surface       = Color(0xFF1E1E1E),   // lifted from 11 → 1E so button stands out
    glassFill     = Color(0x1AFFFFFF),   // 10% white (was 6%)
    glassBorder   = Color(0x33FFFFFF),   // 20% white (was 10%)
    accent        = Color(0xFFFFFFFF),
    onAccent      = Color(0xFF000000),
    textPrimary   = Color(0xFFFFFFFF),
    textSecondary = Color(0xFF9E9E9E),
    textMuted     = Color(0xFF616161),
    success       = Color(0xFF4CAF50),
    error         = Color(0xFFEF5350),
)

val LightColors = AppColors(
    background    = Color(0xFFFFFFFF),
    surface       = Color(0xFFF0F0F0),
    glassFill     = Color(0x0F000000), // 6% black
    glassBorder   = Color(0x1A000000), // 10% black
    accent        = Color(0xFF000000),
    onAccent      = Color(0xFFFFFFFF),
    textPrimary   = Color(0xFF000000),
    textSecondary = Color(0xFF616161),
    textMuted     = Color(0xFF9E9E9E),
    success       = Color(0xFF2E7D32),
    error         = Color(0xFFC62828),
)

val LocalAppColors = staticCompositionLocalOf { DarkColors }
