package com.socialdownloader.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import com.socialdownloader.extractors.Platform
import com.socialdownloader.utils.SettingsPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SettingsState(
    val theme                : String  = SettingsPrefs.THEME_SYSTEM,
    val useGlobalPath        : Boolean = true,
    val globalPath           : String? = null,
    val instagramPath        : String? = null,
    val facebookPath         : String? = null,
    val tiktokPath           : String? = null,
    val xPath                : String? = null,
    val redditPath           : String? = null,
    val quickShareMode       : Boolean = false,
    val showAudioButton      : Boolean = true,
    val showCopyCaptionButton: Boolean = true,
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val ctx get() = getApplication<Application>()

    private val _state = MutableStateFlow(load())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    private fun load() = SettingsState(
        theme                 = SettingsPrefs.getTheme(ctx),
        useGlobalPath         = SettingsPrefs.useGlobalPath(ctx),
        globalPath            = SettingsPrefs.getGlobalPath(ctx),
        instagramPath         = SettingsPrefs.getInstagramPath(ctx),
        facebookPath          = SettingsPrefs.getFacebookPath(ctx),
        tiktokPath            = SettingsPrefs.getTikTokPath(ctx),
        xPath                 = SettingsPrefs.getXPath(ctx),
        redditPath            = SettingsPrefs.getRedditPath(ctx),
        quickShareMode        = SettingsPrefs.isQuickShareMode(ctx),
        showAudioButton       = SettingsPrefs.showAudioButton(ctx),
        showCopyCaptionButton = SettingsPrefs.showCopyCaptionButton(ctx),
    )

    fun setQuickShareMode(enabled: Boolean) {
        SettingsPrefs.setQuickShareMode(ctx, enabled)
        _state.update { it.copy(quickShareMode = enabled) }
    }

    fun setShowAudioButton(show: Boolean) {
        SettingsPrefs.setShowAudioButton(ctx, show)
        _state.update { it.copy(showAudioButton = show) }
    }

    fun setShowCopyCaptionButton(show: Boolean) {
        SettingsPrefs.setShowCopyCaptionButton(ctx, show)
        _state.update { it.copy(showCopyCaptionButton = show) }
    }

    fun setTheme(theme: String) {
        SettingsPrefs.setTheme(ctx, theme)
        _state.update { it.copy(theme = theme) }
    }

    fun setUseGlobalPath(v: Boolean) {
        SettingsPrefs.setUseGlobalPath(ctx, v)
        _state.update { it.copy(useGlobalPath = v) }
    }

    fun setGlobalPath(uri: Uri) {
        persist(uri)
        val s = uri.toString()
        SettingsPrefs.setGlobalPath(ctx, s)
        _state.update { it.copy(globalPath = s) }
    }

    fun setPlatformPath(platform: Platform, uri: Uri) {
        persist(uri)
        val s = uri.toString()
        when (platform) {
            Platform.INSTAGRAM -> { SettingsPrefs.setInstagramPath(ctx, s); _state.update { it.copy(instagramPath = s) } }
            Platform.FACEBOOK  -> { SettingsPrefs.setFacebookPath(ctx, s);  _state.update { it.copy(facebookPath = s) } }
            Platform.TIKTOK    -> { SettingsPrefs.setTikTokPath(ctx, s);    _state.update { it.copy(tiktokPath = s) } }
            Platform.X         -> { SettingsPrefs.setXPath(ctx, s);         _state.update { it.copy(xPath = s) } }
            Platform.REDDIT    -> { SettingsPrefs.setRedditPath(ctx, s);    _state.update { it.copy(redditPath = s) } }
        }
    }

    private fun persist(uri: Uri) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            ctx.contentResolver.takePersistableUriPermission(uri, flags)
        }
    }
}
