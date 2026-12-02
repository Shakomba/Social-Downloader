package com.socialdownloader.extractors

import com.socialdownloader.utils.HttpClients
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup

class TikTokExtractor(private val client: OkHttpClient) : VideoExtractor {

    override suspend fun extract(url: String): Result<VideoInfo> = runCatching {
        // tikwm API accepts vm/vt short URLs directly in ~300ms (no redirect + no HTML parse)
        tryTikwmApi(url)
            ?: tryNextDataExtract(resolveShortUrl(url))
            ?: throw Exception("Could not extract TikTok video — make sure the link is public")
    }

    private fun resolveShortUrl(url: String): String {
        if (!url.contains("vm.tiktok.com") && !url.contains("vt.tiktok.com")) return url
        return try {
            var current = url
            repeat(4) {
                val req = Request.Builder().url(current).addHeader("User-Agent", USER_AGENT).build()
                HttpClients.noRedirect.newCall(req).execute().use { resp ->
                    val location = resp.header("Location")
                    if (location.isNullOrBlank()) return current
                    current = location
                }
            }
            current
        } catch (_: Exception) {
            url
        }
    }

    private fun tryNextDataExtract(url: String): VideoInfo? {
        try {
            val request = Request.Builder()
                .url(url)
                .addHeader("User-Agent", USER_AGENT)
                .addHeader("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .addHeader("Accept-Language", "en-US,en;q=0.9")
                .addHeader("Referer", "https://www.tiktok.com/")
                .build()

            val body = client.newCall(request).execute().use { it.body?.string() } ?: return null
            val doc  = Jsoup.parse(body)

            val scriptData = doc.selectFirst("script#__NEXT_DATA__")?.data()
                ?: doc.select("script[type=application/json]")
                    .firstOrNull { it.data().contains("playAddr") || it.data().contains("videoUrl") }
                    ?.data()
                ?: return null

            val root       = JSONObject(scriptData)
            val itemStruct = root.optJSONObject("props")
                ?.optJSONObject("pageProps")
                ?.optJSONObject("itemInfo")
                ?.optJSONObject("itemStruct") ?: return null

            val video = itemStruct.optJSONObject("video") ?: return null

            val videoUrl = video.optString("playAddr").takeIf { it.isNotEmpty() }
                ?: video.optString("downloadAddr").takeIf { it.isNotEmpty() }
                ?: return null

            val fullDesc  = itemStruct.optString("desc", "").trim()
            val title     = fullDesc.take(100)
            val thumbnail = video.optString("cover").takeIf { it.isNotEmpty() }
                ?: video.optString("dynamicCover")
            val duration  = video.optInt("duration", 0).takeIf { it > 0 }
            val audioUrl  = itemStruct.optJSONObject("music")
                ?.optString("playUrl")
                ?.takeIf { it.isNotEmpty() }

            return VideoInfo(
                videoUrl     = videoUrl,
                title        = title.ifEmpty { "TikTok Video" },
                thumbnailUrl = thumbnail,
                platform     = Platform.TIKTOK,
                duration     = duration,
                caption      = fullDesc.ifEmpty { null },
                audioUrl     = audioUrl
            )
        } catch (_: Exception) {
            return null
        }
    }

    private fun tryTikwmApi(url: String): VideoInfo? {
        try {
            val body = FormBody.Builder()
                .add("url", url)
                .build()

            val request = Request.Builder()
                .url("https://www.tikwm.com/api/")
                .addHeader("User-Agent", USER_AGENT)
                .post(body)
                .build()

            val responseBody = client.newCall(request).execute().use { it.body?.string() } ?: return null
            val json = JSONObject(responseBody)

            if (json.optInt("code", -1) != 0) return null

            val data = json.optJSONObject("data") ?: return null
            val videoUrl = data.optString("play").takeIf { it.isNotEmpty() }
                ?: data.optString("wmplay").takeIf { it.isNotEmpty() }
                ?: return null

            val fullTitle = data.optString("title", "").trim()
            val audioUrl  = data.optString("music").takeIf { it.isNotEmpty() }
                ?: data.optJSONObject("music_info")?.optString("play")?.takeIf { it.isNotEmpty() }

            return VideoInfo(
                videoUrl     = videoUrl,
                title        = fullTitle.take(100).ifEmpty { "TikTok Video" },
                thumbnailUrl = data.optString("cover").takeIf { it.isNotEmpty() },
                platform     = Platform.TIKTOK,
                duration     = data.optInt("duration", 0).takeIf { it > 0 },
                caption      = fullTitle.ifEmpty { null },
                audioUrl     = audioUrl
            )
        } catch (_: Exception) {
            return null
        }
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }
}
