package com.socialdownloader.utils

import android.content.ClipboardManager
import android.content.Context

object ClipboardUtils {

    /**
     * Returns the first clipboard text item if it is a supported social-media URL,
     * or null otherwise.
     */
    fun getSocialMediaUrl(context: Context): String? {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = clipboard.primaryClip ?: return null
        if (clip.itemCount == 0) return null

        val text = clip.getItemAt(0).coerceToText(context).toString().trim()
        return if (UrlUtils.isSupportedUrl(text)) text else null
    }
}
