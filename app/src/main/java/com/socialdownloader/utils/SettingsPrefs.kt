package com.socialdownloader.utils

import android.content.Context

object SettingsPrefs {

    private const val PREF = "settings"

    const val THEME_SYSTEM = "system"
    const val THEME_DARK   = "dark"
    const val THEME_LIGHT  = "light"

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun getTheme(ctx: Context): String =
        prefs(ctx).getString("theme", THEME_SYSTEM) ?: THEME_SYSTEM

    fun setTheme(ctx: Context, theme: String) =
        prefs(ctx).edit().putString("theme", theme).apply()

    fun useGlobalPath(ctx: Context): Boolean =
        prefs(ctx).getBoolean("use_global_path", true)

    fun setUseGlobalPath(ctx: Context, v: Boolean) =
        prefs(ctx).edit().putBoolean("use_global_path", v).apply()

    fun getGlobalPath(ctx: Context): String? = prefs(ctx).getString("path_global", null)
    fun setGlobalPath(ctx: Context, uri: String?) =
        prefs(ctx).edit().putString("path_global", uri).apply()

    fun getInstagramPath(ctx: Context): String? = prefs(ctx).getString("path_instagram", null)
    fun setInstagramPath(ctx: Context, uri: String?) =
        prefs(ctx).edit().putString("path_instagram", uri).apply()

    fun getFacebookPath(ctx: Context): String? = prefs(ctx).getString("path_facebook", null)
    fun setFacebookPath(ctx: Context, uri: String?) =
        prefs(ctx).edit().putString("path_facebook", uri).apply()

    fun getTikTokPath(ctx: Context): String? = prefs(ctx).getString("path_tiktok", null)
    fun setTikTokPath(ctx: Context, uri: String?) =
        prefs(ctx).edit().putString("path_tiktok", uri).apply()

    fun getXPath(ctx: Context): String? = prefs(ctx).getString("path_x", null)
    fun setXPath(ctx: Context, uri: String?) =
        prefs(ctx).edit().putString("path_x", uri).apply()

    fun getRedditPath(ctx: Context): String? = prefs(ctx).getString("path_reddit", null)
    fun setRedditPath(ctx: Context, uri: String?) =
        prefs(ctx).edit().putString("path_reddit", uri).apply()

    fun isQuickShareMode(ctx: Context): Boolean =
        prefs(ctx).getBoolean("quick_share_mode", false)

    fun setQuickShareMode(ctx: Context, enabled: Boolean) =
        prefs(ctx).edit().putBoolean("quick_share_mode", enabled).apply()

    fun showAudioButton(ctx: Context): Boolean =
        prefs(ctx).getBoolean("show_audio_button", true)

    fun setShowAudioButton(ctx: Context, show: Boolean) =
        prefs(ctx).edit().putBoolean("show_audio_button", show).apply()

    fun showCopyCaptionButton(ctx: Context): Boolean =
        prefs(ctx).getBoolean("show_copy_caption_button", true)

    fun setShowCopyCaptionButton(ctx: Context, show: Boolean) =
        prefs(ctx).edit().putBoolean("show_copy_caption_button", show).apply()
}
