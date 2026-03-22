package com.socialdownloader.utils

import com.socialdownloader.extractors.Platform

object UrlUtils {

    private val INSTAGRAM_SHORTCODE_REGEX =
        Regex("instagram\\.com/(?:p|reel|tv|stories/[^/]+)/([A-Za-z0-9_-]+)")

    fun detectPlatform(url: String): Platform? = when {
        url.contains("instagram.com")                              -> Platform.INSTAGRAM
        url.contains("tiktok.com") || url.contains("vm.tiktok.com")
                || url.contains("vt.tiktok.com")                  -> Platform.TIKTOK
        url.contains("facebook.com") || url.contains("fb.watch")
                || url.contains("fb.com")                         -> Platform.FACEBOOK
        else                                                       -> null
    }

    fun extractInstagramShortcode(url: String): String? =
        INSTAGRAM_SHORTCODE_REGEX.find(url)?.groupValues?.get(1)

    fun isSupportedUrl(url: String): Boolean = detectPlatform(url) != null

    /** Strip characters unsafe for filenames, cap at 50 chars. */
    fun sanitizeFilename(title: String): String =
        title.replace(Regex("[^A-Za-z0-9._-]"), "_").take(50).trimEnd('_')
}
