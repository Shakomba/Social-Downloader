package com.socialdownloader.utils

import com.socialdownloader.extractors.Platform

object UrlUtils {

    // Matches:
    //  - instagram.com/p/<shortcode>
    //  - instagram.com/reel/<shortcode>
    //  - instagram.com/reels/<shortcode>
    //  - instagram.com/tv/<shortcode>
    //  - instagram.com/<username>/p/<shortcode>
    //  - instagram.com/<username>/reel/<shortcode>
    //  - instagram.com/<username>/reels/<shortcode>
    //  - instagram.com/stories/<username>/<mediaId>
    private val INSTAGRAM_SHORTCODE_REGEX =
        Regex("instagram\\.com/(?:[^/?#]+/)?(?:p|reels?|tv)/([A-Za-z0-9_-]+)")

    private val INSTAGRAM_STORY_REGEX =
        Regex("instagram\\.com/stories/[^/?#]+/([0-9]+)")

    private val X_TWEET_ID_REGEX =
        Regex("(?:x\\.com|twitter\\.com|fxtwitter\\.com|vxtwitter\\.com)/(?:[^/?#]+/status|i/status)/([0-9]+)", RegexOption.IGNORE_CASE)

    fun detectPlatform(url: String): Platform? = when {
        url.contains("instagram.com", true) || url.contains("instagr.am", true) -> Platform.INSTAGRAM
        url.contains("tiktok.com", true) || url.contains("vm.tiktok.com", true)
                || url.contains("vt.tiktok.com", true)                          -> Platform.TIKTOK
        url.contains("facebook.com", true) || url.contains("fb.watch", true)
                || url.contains("fb.com", true)                                 -> Platform.FACEBOOK
        url.contains("x.com/", true) || url.contains("twitter.com/", true)
                || url.contains("vxtwitter.com/", true) || url.contains("fxtwitter.com/", true) -> Platform.X
        url.contains("reddit.com", true) || url.contains("redd.it", true)       -> Platform.REDDIT
        else                                                                    -> null
    }

    fun extractXTweetId(url: String): String? =
        X_TWEET_ID_REGEX.find(url)?.groupValues?.get(1)

    fun isInstagramShareUrl(url: String): Boolean =
        url.contains("instagram.com/share/") || url.contains("instagr.am/")

    fun extractInstagramShortcode(url: String): String? {
        if (isInstagramShareUrl(url)) return null
        return INSTAGRAM_SHORTCODE_REGEX.find(url)?.groupValues?.get(1)
            ?: INSTAGRAM_STORY_REGEX.find(url)?.groupValues?.get(1)
    }

    private val URL_REGEX = Regex("https?://\\S+", RegexOption.IGNORE_CASE)

    fun isSupportedUrl(url: String): Boolean = detectPlatform(url) != null

    /**
     * Extract the first supported social-media URL from arbitrary text (e.g. a share intent
     * or clipboard message that includes caption text around the link).
     */
    fun extractSupportedUrl(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("http", ignoreCase = true) && !trimmed.contains(' ') && isSupportedUrl(trimmed)) {
            return trimmed
        }
        return URL_REGEX.findAll(trimmed)
            .map { it.value.trimEnd('.', ',', ')', ']', '"', '\'', '!', '?') }
            .firstOrNull { isSupportedUrl(it) }
    }

    /** Strip characters unsafe for filenames, cap at 50 chars. */
    fun sanitizeFilename(title: String): String =
        title.replace(Regex("[^A-Za-z0-9._-]"), "_").take(50).trimEnd('_')
}
