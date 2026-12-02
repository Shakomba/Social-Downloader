package com.socialdownloader.extractors

import android.app.Application
import com.socialdownloader.utils.HttpClients
import com.socialdownloader.utils.InstagramPrefs
import com.socialdownloader.utils.UrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.math.BigInteger
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicBoolean

class InstagramExtractor(
    private val client: OkHttpClient,
    private val app: Application
) : VideoExtractor {

    override suspend fun extract(url: String): Result<VideoInfo> = runCatching {
        val cookies = InstagramPrefs.getCookies(app)
            ?: throw Exception("INSTAGRAM_LOGIN_REQUIRED")

        // Resolve /share/... or instagr.am/... redirect URLs before reading the shortcode
        val resolvedUrl = if (UrlUtils.isInstagramShareUrl(url) || UrlUtils.extractInstagramShortcode(url) == null) {
            resolveInstagramUrl(url, cookies)
        } else {
            url
        }

        val shortcode = UrlUtils.extractInstagramShortcode(resolvedUrl)
            ?: throw Exception("Could not read shortcode from this Instagram URL")

        val csrfToken = extractCookieValue(cookies, "csrftoken")
        val sessionExpired = AtomicBoolean(false)

        // Race GraphQL and Web REST API in parallel — whichever succeeds first wins immediately
        val fastResult = coroutineScope {
            val graphQl = async(Dispatchers.IO) {
                tryGraphQl(shortcode, cookies, csrfToken) { sessionExpired.set(true) }
            }
            val webApi = async(Dispatchers.IO) {
                tryWebApi(shortcode, cookies, csrfToken) { sessionExpired.set(true) }
            }

            val first = select<Pair<VideoInfo?, Boolean>> {
                graphQl.onAwait { it to true }
                webApi.onAwait  { it to false }
            }
            val winner = if (first.first != null) {
                if (first.second) webApi.cancel() else graphQl.cancel()
                first.first
            } else {
                if (first.second) webApi.await() else graphQl.await()
            }
            winner
        }

        fastResult
            ?: tryPageHtml(resolvedUrl, shortcode, cookies) { sessionExpired.set(true) }
            ?: if (sessionExpired.get()) {
                InstagramPrefs.clear(app)
                throw Exception("INSTAGRAM_LOGIN_REQUIRED")
            } else {
                throw Exception("No video found — make sure the post is public and contains a video")
            }
    }

    /**
     * Follow redirects for Instagram share links (e.g. instagram.com/share/reel/...,
     * instagram.com/share/p/..., instagr.am/...) using zero-body Location hops first.
     */
    private fun resolveInstagramUrl(url: String, cookies: String): String {
        return try {
            // Fast path: follow HTTP 3xx Location headers without downloading HTML
            var current = url
            repeat(5) {
                val req = Request.Builder()
                    .url(current)
                    .addHeader("User-Agent", CHROME_UA)
                    .addHeader("Cookie", cookies)
                    .build()
                HttpClients.noRedirect.newCall(req).execute().use { resp ->
                    val location = resp.header("Location")
                    if (location.isNullOrBlank()) return@repeat
                    val nextUrl = if (location.startsWith("http")) location else "https://www.instagram.com$location"
                    if (UrlUtils.extractInstagramShortcode(nextUrl) != null) return nextUrl

                    // Check ?next=%2Freel%2F<shortcode>%2F on login redirect
                    val nextParam = nextUrl.substringAfter("next=", "")
                        .substringBefore('&')
                        .takeIf { it.isNotBlank() }
                    if (nextParam != null) {
                        val decoded = runCatching { URLDecoder.decode(nextParam, "UTF-8") }.getOrDefault(nextParam)
                        val candidate = if (decoded.startsWith("http")) decoded else "https://www.instagram.com$decoded"
                        if (UrlUtils.extractInstagramShortcode(candidate) != null) return candidate
                    }
                    current = nextUrl
                }
            }
            if (UrlUtils.extractInstagramShortcode(current) != null) return current

            // Slow fallback: GET page and inspect final URL / canonical / og:url
            val request = Request.Builder()
                .url(current)
                .addHeader("User-Agent", CHROME_UA)
                .addHeader("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .addHeader("Accept-Language", "en-US,en;q=0.9")
                .addHeader("Cookie", cookies)
                .build()

            client.newCall(request).execute().use { resp ->
                val finalUrl = resp.request.url.toString()
                if (UrlUtils.extractInstagramShortcode(finalUrl) != null) return finalUrl

                val nextParam = resp.request.url.queryParameter("next")
                if (!nextParam.isNullOrBlank()) {
                    val decoded = runCatching { URLDecoder.decode(nextParam, "UTF-8") }.getOrDefault(nextParam)
                    val candidate = if (decoded.startsWith("http")) decoded else "https://www.instagram.com$decoded"
                    if (UrlUtils.extractInstagramShortcode(candidate) != null) return candidate
                }

                val body = resp.body?.string() ?: return finalUrl
                val doc = Jsoup.parse(body)
                val canonical = doc.selectFirst("link[rel=canonical]")?.attr("href")
                    ?: doc.selectFirst("meta[property=og:url]")?.attr("content")
                if (!canonical.isNullOrBlank() && UrlUtils.extractInstagramShortcode(canonical) != null) {
                    return canonical
                }

                finalUrl
            }
        } catch (_: Exception) {
            url
        }
    }

    // Strategy 1: Instagram Web GraphQL persisted query (Polaris shortcode media)
    private fun tryGraphQl(
        shortcode: String,
        cookies: String,
        csrfToken: String?,
        onSessionExpired: () -> Unit,
    ): VideoInfo? {
        return try {
            val variables = JSONObject().apply {
                put("shortcode", shortcode)
                put("fetch_tagged_user_count", JSONObject.NULL)
                put("hoisted_comment_id", JSONObject.NULL)
                put("hoisted_reply_id", JSONObject.NULL)
            }.toString()

            val formBody = FormBody.Builder()
                .add("variables", variables)
                .add("doc_id", GRAPHQL_DOC_ID)
                .build()

            val reqBuilder = Request.Builder()
                .url("https://www.instagram.com/graphql/query")
                .addHeader("User-Agent", CHROME_UA)
                .addHeader("X-IG-App-ID", IG_WEB_APP_ID)
                .addHeader("X-Requested-With", "XMLHttpRequest")
                .addHeader("Accept", "*/*")
                .addHeader("Referer", "https://www.instagram.com/p/$shortcode/")
                .addHeader("Origin", "https://www.instagram.com")
                .addHeader("Cookie", cookies)
                .post(formBody)

            if (!csrfToken.isNullOrBlank()) {
                reqBuilder.addHeader("X-CSRFToken", csrfToken)
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 401) {
                    onSessionExpired()
                    return null
                }
                val body = resp.body?.string() ?: return null
                if (body.contains("\"require_login\":true") || body.contains("\"login_required\"")) {
                    onSessionExpired()
                    return null
                }

                val root = JSONObject(body)
                val media = root.optJSONObject("data")?.optJSONObject("xdt_shortcode_media")
                    ?: return null

                var videoUrl = media.optString("video_url").takeIf { it.isNotEmpty() }
                var thumbnail = media.optString("thumbnail_src").takeIf { it.isNotEmpty() }
                    ?: media.optString("display_url").takeIf { it.isNotEmpty() }

                // Carousel post: find the first video child
                if (videoUrl == null) {
                    val edges = media.optJSONObject("edge_sidecar_to_children")?.optJSONArray("edges")
                    if (edges != null) {
                        for (i in 0 until edges.length()) {
                            val node = edges.optJSONObject(i)?.optJSONObject("node") ?: continue
                            val childVideo = node.optString("video_url").takeIf { it.isNotEmpty() }
                            if (childVideo != null) {
                                videoUrl = childVideo
                                thumbnail = thumbnail ?: node.optString("display_url").takeIf { it.isNotEmpty() }
                                break
                            }
                        }
                    }
                }

                if (videoUrl == null) return null

                val caption = media.optJSONObject("edge_media_to_caption")
                    ?.optJSONArray("edges")
                    ?.optJSONObject(0)
                    ?.optJSONObject("node")
                    ?.optString("text")
                    ?: ""

                VideoInfo(
                    videoUrl     = videoUrl,
                    title        = caption.take(120).ifBlank { "Instagram Video" },
                    thumbnailUrl = thumbnail,
                    platform     = Platform.INSTAGRAM,
                    caption      = caption.trim().ifBlank { null }
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    // Strategy 2: Instagram Web REST API (/api/v1/media/{mediaId}/info/) with matching Web UA + CSRF
    private fun tryWebApi(
        shortcode: String,
        cookies: String,
        csrfToken: String?,
        onSessionExpired: () -> Unit,
    ): VideoInfo? {
        return try {
            val mediaId = shortcodeToMediaId(shortcode) ?: return null
            val reqBuilder = Request.Builder()
                .url("https://www.instagram.com/api/v1/media/$mediaId/info/")
                .addHeader("User-Agent", CHROME_UA)
                .addHeader("X-IG-App-ID", IG_WEB_APP_ID)
                .addHeader("X-Requested-With", "XMLHttpRequest")
                .addHeader("Accept", "application/json")
                .addHeader("Referer", "https://www.instagram.com/p/$shortcode/")
                .addHeader("Cookie", cookies)

            if (!csrfToken.isNullOrBlank()) {
                reqBuilder.addHeader("X-CSRFToken", csrfToken)
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 401) {
                    onSessionExpired()
                    return null
                }
                val body = resp.body?.string() ?: return null
                if (body.contains("\"require_login\":true") || body.contains("\"login_required\"")) {
                    onSessionExpired()
                    return null
                }

                val items = JSONObject(body).optJSONArray("items") ?: return null
                val item = items.optJSONObject(0) ?: return null

                val videoUrl = extractVideoVersionUrl(item.optJSONArray("video_versions"))
                    ?: extractCarouselVideoUrl(item.optJSONArray("carousel_media"))
                    ?: return null

                val thumbnail = item.optJSONObject("image_versions2")
                    ?.optJSONArray("candidates")
                    ?.optJSONObject(0)?.optString("url")

                val caption = item.optJSONObject("caption")?.optString("text") ?: ""

                VideoInfo(
                    videoUrl     = videoUrl,
                    title        = caption.take(120).ifBlank { "Instagram Video" },
                    thumbnailUrl = thumbnail,
                    platform     = Platform.INSTAGRAM,
                    caption      = caption.trim().ifBlank { null }
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    // Strategy 3: Page SSR HTML JSON + og:video meta tag fallback
    private fun tryPageHtml(
        originalUrl: String,
        shortcode: String,
        cookies: String,
        onSessionExpired: () -> Unit,
    ): VideoInfo? {
        return try {
            val targetUrl = if (originalUrl.contains("/reel/") || originalUrl.contains("/reels/")) {
                "https://www.instagram.com/reel/$shortcode/"
            } else {
                "https://www.instagram.com/p/$shortcode/"
            }

            val request = Request.Builder()
                .url(targetUrl)
                .addHeader("User-Agent", CHROME_UA)
                .addHeader("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .addHeader("Accept-Language", "en-US,en;q=0.9")
                .addHeader("Cookie", cookies)
                .build()

            client.newCall(request).execute().use { resp ->
                val finalUrl = resp.request.url.toString()
                if (finalUrl.contains("accounts/login")) {
                    onSessionExpired()
                    return null
                }

                val body = resp.body?.string() ?: return null

                // Try embedded JSON (video_versions or video_url)
                val rawVideoUrl = VIDEO_VERSIONS_REGEX.find(body)?.groupValues?.get(1)
                    ?: VIDEO_URL_REGEX.find(body)?.groupValues?.get(1)

                if (rawVideoUrl != null) {
                    val decoded = unescapeJsonUrl(rawVideoUrl)
                    if (decoded.startsWith("http")) {
                        val thumbnail = DISPLAY_URL_REGEX.find(body)?.groupValues?.get(1)
                            ?.let(::unescapeJsonUrl)
                        val title = CAPTION_REGEX.find(body)?.groupValues?.get(1)
                            ?.replace("\\n", " ")?.take(120)?.ifBlank { null } ?: "Instagram Video"

                        return VideoInfo(
                            videoUrl     = decoded,
                            title        = title,
                            thumbnailUrl = thumbnail,
                            platform     = Platform.INSTAGRAM
                        )
                    }
                }

                // Fallback: og:video meta tags
                val doc = Jsoup.parse(body)
                val ogVideo = doc.selectFirst("meta[property=og:video:secure_url]")?.attr("content")
                    ?: doc.selectFirst("meta[property=og:video]")?.attr("content")
                    ?: return null

                val title = doc.selectFirst("meta[property=og:title]")?.attr("content") ?: "Instagram Video"
                val thumbnail = doc.selectFirst("meta[property=og:image]")?.attr("content")

                VideoInfo(
                    videoUrl     = ogVideo,
                    title        = title,
                    thumbnailUrl = thumbnail,
                    platform     = Platform.INSTAGRAM
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractVideoVersionUrl(videoVersions: JSONArray?): String? =
        videoVersions?.optJSONObject(0)?.optString("url")?.takeIf { it.isNotEmpty() }

    private fun extractCarouselVideoUrl(carouselMedia: JSONArray?): String? {
        if (carouselMedia == null) return null
        for (i in 0 until carouselMedia.length()) {
            val child = carouselMedia.optJSONObject(i) ?: continue
            val url = extractVideoVersionUrl(child.optJSONArray("video_versions"))
            if (url != null) return url
        }
        return null
    }

    companion object {
        private const val IG_WEB_APP_ID = "936619743392459"
        private const val GRAPHQL_DOC_ID = "8845758582119845"

        private val VIDEO_VERSIONS_REGEX =
            Regex(""""video_versions"\s*:\s*\[\s*\{[^}]*?"url"\s*:\s*"(https?[^"]+)"""")
        private val VIDEO_URL_REGEX   = Regex(""""video_url"\s*:\s*"(https?[^"]+)"""")
        private val DISPLAY_URL_REGEX = Regex(""""display_url"\s*:\s*"(https?[^"]+)"""")
        private val CAPTION_REGEX     = Regex(""""text"\s*:\s*"([^"]{1,200})"""")

        private const val CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

        private fun unescapeJsonUrl(raw: String): String = raw
            .replace("\\/", "/")
            .replace("\\u0026", "&")
            .replace("\\u003d", "=")
            .replace("\\u0025", "%")

        private fun extractCookieValue(cookies: String, name: String): String? =
            cookies.split(';')
                .map { it.trim() }
                .firstOrNull { it.startsWith("$name=") }
                ?.substringAfter('=')
                ?.takeIf { it.isNotBlank() }

        /** Convert Instagram shortcode to numeric media ID using BigInteger (safe against 64-bit overflow). */
        private fun shortcodeToMediaId(shortcode: String): String? {
            if (shortcode.all { it.isDigit() }) return shortcode
            val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
            val base = BigInteger.valueOf(64)
            var id = BigInteger.ZERO
            for (c in shortcode) {
                val idx = alphabet.indexOf(c)
                if (idx == -1) return null
                id = id.multiply(base).add(BigInteger.valueOf(idx.toLong()))
            }
            return id.toString()
        }
    }
}
