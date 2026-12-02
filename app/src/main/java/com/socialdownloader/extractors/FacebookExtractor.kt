package com.socialdownloader.extractors

import com.socialdownloader.utils.HttpClients
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.net.URLDecoder

class FacebookExtractor(private val client: OkHttpClient) : VideoExtractor {

    override suspend fun extract(url: String): Result<VideoInfo> = runCatching {
        // Resolve fb.watch / fb.com short links to the real facebook.com URL first
        val resolvedUrl = if (url.contains("fb.watch") || url.contains("fb.com/"))
            resolveFbUrl(url) else url

        tryDesktopExtract(resolvedUrl)
            ?: tryMobileExtract(resolvedUrl)
            ?: tryHtmlExtract(resolvedUrl)
            ?: throw Exception("Could not extract Facebook video — make sure the video is public")
    }

    /** Follow redirects to turn fb.watch / fb.com short URLs into full facebook.com URLs. */
    private fun resolveFbUrl(url: String): String {
        return try {
            var current = url
            repeat(5) {
                val req = Request.Builder()
                    .url(current)
                    .addHeader("User-Agent", CHROME_UA)
                    .build()
                HttpClients.noRedirect.newCall(req).execute().use { resp ->
                    val location = resp.header("Location")
                    if (location.isNullOrBlank()) return current
                    current = location
                }
            }
            current
        } catch (_: Exception) { url }
    }

    // Strategy 1: desktop Chrome UA — looks for playable_url and similar patterns
    private fun tryDesktopExtract(url: String): VideoInfo? {
        return try {
            val request = Request.Builder()
                .url(url)
                .addHeader("User-Agent", CHROME_UA)
                .addHeader("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .addHeader("Accept-Language", "en-US,en;q=0.9")
                .addHeader("Sec-Fetch-Site", "none")
                .addHeader("Sec-Fetch-Mode", "navigate")
                .build()

            val body = client.newCall(request).execute().use { it.body?.string() } ?: return null
            val videoUrl = extractFromSource(body) ?: return null

            val title     = extractMeta(body, "og:title") ?: "Facebook Video"
            val desc      = extractMeta(body, "og:description")?.trim()
            val thumbnail = extractMeta(body, "og:image")

            VideoInfo(
                videoUrl     = videoUrl,
                title        = title,
                thumbnailUrl = thumbnail,
                platform     = Platform.FACEBOOK,
                caption      = desc?.ifBlank { null } ?: title.takeIf { it != "Facebook Video" }
            )
        } catch (_: Exception) { null }
    }

    // Strategy 2: mbasic.facebook.com — simpler HTML, sometimes has <video> tags
    private fun tryMobileExtract(url: String): VideoInfo? {
        return try {
            val mobileUrl = url
                .replace("www.facebook.com", "mbasic.facebook.com")
                .replace("m.facebook.com", "mbasic.facebook.com")
                .replace("web.facebook.com", "mbasic.facebook.com")

            val request = Request.Builder()
                .url(mobileUrl)
                .addHeader("User-Agent", MOBILE_UA)
                .addHeader("Accept", "text/html,application/xhtml+xml")
                .build()

            val body = client.newCall(request).execute().use { it.body?.string() } ?: return null
            val videoUrl = extractFromSource(body) ?: extractVideoTag(body) ?: return null

            val doc       = Jsoup.parse(body)
            val title     = doc.selectFirst("meta[property=og:title]")?.attr("content") ?: "Facebook Video"
            val desc      = doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()
            val thumbnail = doc.selectFirst("meta[property=og:image]")?.attr("content")

            VideoInfo(
                videoUrl     = videoUrl,
                title        = title,
                thumbnailUrl = thumbnail,
                platform     = Platform.FACEBOOK,
                caption      = desc?.ifBlank { null } ?: title.takeIf { it != "Facebook Video" }
            )
        } catch (_: Exception) { null }
    }

    // Strategy 3: og:video meta tag — last resort
    private fun tryHtmlExtract(url: String): VideoInfo? {
        return try {
            val request = Request.Builder()
                .url(url)
                .addHeader("User-Agent", CHROME_UA)
                .addHeader("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .build()

            val body = client.newCall(request).execute().use { it.body?.string() } ?: return null
            val doc  = Jsoup.parse(body)

            val videoUrl = doc.selectFirst("meta[property=og:video:secure_url]")?.attr("content")
                ?: doc.selectFirst("meta[property=og:video]")?.attr("content")
                ?: return null

            val title     = doc.selectFirst("meta[property=og:title]")?.attr("content") ?: "Facebook Video"
            val thumbnail = doc.selectFirst("meta[property=og:image]")?.attr("content")

            VideoInfo(videoUrl = videoUrl, title = title, thumbnailUrl = thumbnail, platform = Platform.FACEBOOK)
        } catch (_: Exception) { null }
    }

    private fun extractFromSource(source: String): String? {
        for (pattern in URL_PATTERNS) {
            val raw = pattern.find(source)?.groupValues?.get(1) ?: continue
            val decoded = raw.replace("\\/", "/")
            if (decoded.startsWith("http")) return decoded
            return try { URLDecoder.decode(decoded, "UTF-8") } catch (_: Exception) { continue }
        }
        return null
    }

    private fun extractMeta(html: String, property: String): String? =
        Regex("""<meta[^>]+property=["']${Regex.escape(property)}["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.get(1)
            ?.replace("&amp;", "&")
            ?.replace("&quot;", "\"")

    private fun extractVideoTag(source: String): String? =
        Regex("""<(?:video|source)[^>]+src=["']([^"']+\.mp4[^"']*)["']""")
            .find(source)?.groupValues?.get(1)
            ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() ?: it }
            ?.takeIf { it.startsWith("http") }

    companion object {
        private val URL_PATTERNS = listOf(
            Regex(""""playable_url_quality_hd"\s*:\s*"([^"]+)""""),
            Regex(""""playable_url"\s*:\s*"([^"]+)""""),
            Regex(""""hd_src_no_ratelimit"\s*:\s*"([^"]+)""""),
            Regex(""""sd_src_no_ratelimit"\s*:\s*"([^"]+)""""),
            Regex(""""browser_native_hd_url"\s*:\s*"([^"]+)""""),
            Regex(""""browser_native_sd_url"\s*:\s*"([^"]+)""""),
            Regex(""""hd_src"\s*:\s*"([^"]+)""""),
            Regex(""""sd_src"\s*:\s*"([^"]+)"""")
        )

        private const val CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        private const val MOBILE_UA =
            "Mozilla/5.0 (Android 13; Mobile; rv:109.0) Gecko/111.0 Firefox/111.0"
    }
}
