package com.socialdownloader.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val M3Dark = darkColorScheme(
    background       = DarkColors.background,
    surface          = DarkColors.surface,
    primary          = DarkColors.accent,
    onPrimary        = DarkColors.onAccent,
    onBackground     = DarkColors.textPrimary,
    onSurface        = DarkColors.textPrimary,
    onSurfaceVariant = DarkColors.textSecondary,
    error            = DarkColors.error,
    onError          = Color.White,
    outline          = DarkColors.glassBorder,
)

private val M3Light = lightColorScheme(
    background       = LightColors.background,
    surface          = LightColors.surface,
    primary          = LightColors.accent,
    onPrimary        = LightColors.onAccent,
    onBackground     = LightColors.textPrimary,
    onSurface        = LightColors.textPrimary,
    onSurfaceVariant = LightColors.textSecondary,
    error            = LightColors.error,
    onError          = Color.White,
    outline          = LightColors.glassBorder,
)

@Composable
fun SocialDownloaderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content  : @Composable () -> Unit,
) {
    val dark   = darkTheme
    val colors = if (dark) DarkColors else LightColors

    // Keep status-bar and nav-bar icons in sync with the current theme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars     = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    CompositionLocalProvider(LocalAppColors provides colors) {
        MaterialTheme(
            colorScheme = if (dark) M3Dark else M3Light,
            typography  = AppTypography,
            content     = content
        )
    }
}
