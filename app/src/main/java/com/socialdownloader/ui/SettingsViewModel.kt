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
    val theme        : String  = SettingsPrefs.THEME_SYSTEM,
    val useGlobalPath: Boolean = true,
    val globalPath   : String? = null,
    val instagramPath: String? = null,
    val facebookPath : String? = null,
    val tiktokPath   : String? = null,
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val ctx get() = getApplication<Application>()

    private val _state = MutableStateFlow(load())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    private fun load() = SettingsState(
        theme         = SettingsPrefs.getTheme(ctx),
        useGlobalPath = SettingsPrefs.useGlobalPath(ctx),
        globalPath    = SettingsPrefs.getGlobalPath(ctx),
        instagramPath = SettingsPrefs.getInstagramPath(ctx),
        facebookPath  = SettingsPrefs.getFacebookPath(ctx),
        tiktokPath    = SettingsPrefs.getTikTokPath(ctx),
    )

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
        }
    }

    private fun persist(uri: Uri) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            ctx.contentResolver.takePersistableUriPermission(uri, flags)
        }
    }
}
