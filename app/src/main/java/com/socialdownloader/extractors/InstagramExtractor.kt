package com.socialdownloader.extractors

import android.app.Application
import com.socialdownloader.utils.InstagramPrefs
import com.socialdownloader.utils.UrlUtils
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup

class InstagramExtractor(
    private val client: OkHttpClient,
    private val app: Application
) : VideoExtractor {

    override suspend fun extract(url: String): Result<VideoInfo> = runCatching {
        val shortcode = UrlUtils.extractInstagramShortcode(url)
            ?: throw Exception("Could not read shortcode from this Instagram URL")

        val cookies = InstagramPrefs.getCookies(app)
            ?: throw Exception("INSTAGRAM_LOGIN_REQUIRED")

        tryInternalApi(shortcode, cookies)
            ?: tryPageJson(shortcode, cookies)
            ?: tryOgVideo(url, cookies)
            ?: throw Exception("No video found — make sure the post is public and contains a video")
    }

    // Strategy 1: Instagram's internal app API endpoint (most reliable with session)
    private fun tryInternalApi(shortcode: String, cookies: String): VideoInfo? {
        return try {
            val mediaId = shortcodeToMediaId(shortcode)
            val request = Request.Builder()
                .url("https://i.instagram.com/api/v1/media/$mediaId/info/")
                .addHeader("User-Agent", IG_APP_UA)
                .addHeader("X-IG-App-ID", "936619743392459")
                .addHeader("Accept", "application/json")
                .addHeader("Cookie", cookies)
                .build()

            val body = client.newCall(request).execute().use { it.body?.string() } ?: return null
            val items = JSONObject(body).optJSONArray("items") ?: return null
            val item = items.optJSONObject(0) ?: return null

            val videoVersions = item.optJSONArray("video_versions") ?: return null
            val videoUrl = videoVersions.optJSONObject(0)?.optString("url")
                ?.takeIf { it.isNotEmpty() } ?: return null

            val thumbnail = item.optJSONObject("image_versions2")
                ?.optJSONArray("candidates")
                ?.optJSONObject(0)?.optString("url")

            val caption = item.optJSONObject("caption")?.optString("text") ?: ""

            VideoInfo(
                videoUrl     = videoUrl,
                title        = caption.take(120).ifEmpty { "Instagram Video" },
                thumbnailUrl = thumbnail,
                platform     = Platform.INSTAGRAM
            )
        } catch (_: Exception) { null }
    }

    // Strategy 2: Page JSON regex with session cookie (Chrome UA)
    private fun tryPageJson(shortcode: String, cookies: String): VideoInfo? {
        return try {
            val request = Request.Builder()
                .url("https://www.instagram.com/p/$shortcode/")
                .addHeader("User-Agent", CHROME_UA)
                .addHeader("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .addHeader("Accept-Language", "en-US,en;q=0.9")
                .addHeader("Cookie", cookies)
                .build()

            val body = client.newCall(request).execute().use { it.body?.string() } ?: return null

            val videoUrl = VIDEO_URL_REGEX.find(body)?.groupValues?.get(1)
                ?.replace("\\/", "/") ?: return null
            if (!videoUrl.startsWith("http")) return null

            val thumbnail = DISPLAY_URL_REGEX.find(body)?.groupValues?.get(1)
                ?.replace("\\/", "/")
            val title = CAPTION_REGEX.find(body)?.groupValues?.get(1)
                ?.replace("\\n", " ")?.take(120)?.ifBlank { null } ?: "Instagram Video"

            VideoInfo(
                videoUrl     = videoUrl,
                title        = title,
                thumbnailUrl = thumbnail,
                platform     = Platform.INSTAGRAM
            )
        } catch (_: Exception) { null }
    }

    // Strategy 3: og:video meta tag (authenticated session increases chance of success)
    private fun tryOgVideo(url: String, cookies: String): VideoInfo? {
        return try {
            val request = Request.Builder()
                .url(url)
                .addHeader("User-Agent", CHROME_UA)
                .addHeader("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .addHeader("Cookie", cookies)
                .build()

            val body = client.newCall(request).execute().use { it.body?.string() } ?: return null
            val doc  = Jsoup.parse(body)

            val videoUrl = doc.selectFirst("meta[property=og:video:secure_url]")?.attr("content")
                ?: doc.selectFirst("meta[property=og:video]")?.attr("content")
                ?: return null

            val title     = doc.selectFirst("meta[property=og:title]")?.attr("content") ?: "Instagram Video"
            val thumbnail = doc.selectFirst("meta[property=og:image]")?.attr("content")

            VideoInfo(
                videoUrl     = videoUrl,
                title        = title,
                thumbnailUrl = thumbnail,
                platform     = Platform.INSTAGRAM
            )
        } catch (_: Exception) { null }
    }

    companion object {
        private val VIDEO_URL_REGEX   = Regex(""""video_url"\s*:\s*"(https?[^"]+)"""")
        private val DISPLAY_URL_REGEX = Regex(""""display_url"\s*:\s*"(https?[^"]+)"""")
        private val CAPTION_REGEX     = Regex(""""text"\s*:\s*"([^"]{1,200})"""")

        private const val CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        private const val IG_APP_UA =
            "Instagram 275.0.0.27.98 Android (33/13; 420dpi; 1080x2400; samsung; SM-G998B; p3s; exynos2100; en_US; 458229258)"

        /** Convert Instagram shortcode to numeric media ID (standard base64 decode). */
        private fun shortcodeToMediaId(shortcode: String): Long {
            val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
            var id = 0L
            for (c in shortcode) {
                val idx = alphabet.indexOf(c)
                if (idx == -1) return -1L
                id = id * 64 + idx
            }
            return id
        }
    }
}
