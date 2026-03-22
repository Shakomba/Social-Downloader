package com.socialdownloader.utils

import android.content.Context

object InstagramPrefs {

    private const val PREF_NAME = "instagram_session"
    private const val KEY_COOKIES = "cookies"

    fun saveCookies(context: Context, cookies: String) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_COOKIES, cookies).apply()
    }

    fun getCookies(context: Context): String? =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_COOKIES, null)
            ?.takeIf { it.contains("sessionid") }

    fun isLoggedIn(context: Context): Boolean = getCookies(context) != null

    fun clear(context: Context) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit().clear().apply()
    }
}
