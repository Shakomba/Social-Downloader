package com.socialdownloader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val M3Dark = darkColorScheme(
    background        = DarkColors.background,
    surface           = DarkColors.surface,
    primary           = DarkColors.accent,
    onPrimary         = DarkColors.onAccent,
    onBackground      = DarkColors.textPrimary,
    onSurface         = DarkColors.textPrimary,
    onSurfaceVariant  = DarkColors.textSecondary,
    error             = DarkColors.error,
    onError           = Color.White,
    outline           = DarkColors.glassBorder,
)

private val M3Light = lightColorScheme(
    background        = LightColors.background,
    surface           = LightColors.surface,
    primary           = LightColors.accent,
    onPrimary         = LightColors.onAccent,
    onBackground      = LightColors.textPrimary,
    onSurface         = LightColors.textPrimary,
    onSurfaceVariant  = LightColors.textSecondary,
    error             = LightColors.error,
    onError           = Color.White,
    outline           = LightColors.glassBorder,
)

@Composable
fun SocialDownloaderTheme(content: @Composable () -> Unit) {
    val dark   = isSystemInDarkTheme()
    val colors = if (dark) DarkColors else LightColors

    CompositionLocalProvider(LocalAppColors provides colors) {
        MaterialTheme(
            colorScheme = if (dark) M3Dark else M3Light,
            typography  = AppTypography,
            content     = content
        )
    }
}
