package com.socialdownloader

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import com.socialdownloader.ui.MainScreen
import com.socialdownloader.ui.SettingsScreen
import com.socialdownloader.ui.SettingsViewModel
import com.socialdownloader.ui.theme.SocialDownloaderTheme
import com.socialdownloader.utils.SettingsPrefs
import com.socialdownloader.utils.ShareUtils

class MainActivity : ComponentActivity() {

    private val requestPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* notification permission — silently accepted or denied */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        ShareUtils.cleanupTempDir(this)
        enableEdgeToEdge()
        requestNotificationPermission()
        setContent {
            val settingsVm: SettingsViewModel = viewModel()
            val settings by settingsVm.state.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (settings.theme) {
                SettingsPrefs.THEME_DARK  -> true
                SettingsPrefs.THEME_LIGHT -> false
                else                      -> systemDark
            }

            SocialDownloaderTheme(darkTheme = darkTheme) {
                // Surface fills the window with the theme background, preventing the dark
                // window background from bleeding through during navigation transitions.
                Surface {
                    var screen by remember { mutableStateOf("main") }

                    AnimatedContent(
                        targetState = screen,
                        transitionSpec = {
                            if (targetState == "settings") {
                                slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 5 } +
                                fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                                slideOutHorizontally(tween(180, easing = FastOutLinearInEasing)) { -it / 8 } +
                                fadeOut(tween(140, easing = FastOutLinearInEasing))
                            } else {
                                slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 5 } +
                                fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                                slideOutHorizontally(tween(180, easing = FastOutLinearInEasing)) { it / 8 } +
                                fadeOut(tween(140, easing = FastOutLinearInEasing))
                            }
                        },
                        label = "nav"
                    ) { s ->
                        when (s) {
                            "settings" -> SettingsScreen(settingsVm) { screen = "main" }
                            else       -> MainScreen(
                                settings       = settings,
                                onOpenSettings = { screen = "settings" }
                            )
                        }
                    }
                }
            }
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
