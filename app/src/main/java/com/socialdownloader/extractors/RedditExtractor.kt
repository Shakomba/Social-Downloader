package com.socialdownloader.extractors

import com.socialdownloader.utils.HttpClients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup

class RedditExtractor(private val client: OkHttpClient) : VideoExtractor {

    override suspend fun extract(url: String): Result<VideoInfo> = runCatching {
        val resolvedUrl = resolveRedditUrl(url)

        tryOldRedditJson(resolvedUrl)
            ?: tryRxdditEmbed(resolvedUrl)
            ?: tryRedditHtml(resolvedUrl)
            ?: throw Exception("Could not extract Reddit video — make sure the post is public and contains a video")
    }

    // Strategy 1: old.reddit.com .json endpoint (avoids www.reddit.com 403 blocks)
    private suspend fun tryOldRedditJson(resolvedUrl: String): VideoInfo? {
        return try {
            val jsonUrl = buildOldJsonUrl(resolvedUrl) ?: return null
            val req = Request.Builder()
                .url(jsonUrl)
                .addHeader("User-Agent", CHROME_UA)
                .addHeader("Accept", "application/json, text/plain, */*")
                .addHeader("Accept-Language", "en-US,en;q=0.9")
                .build()

            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            } ?: return null

            val listings = JSONArray(body)
            val postData = listings.optJSONObject(0)
                ?.optJSONObject("data")
                ?.optJSONArray("children")
                ?.optJSONObject(0)
                ?.optJSONObject("data")
                ?: return null

            val mediaSource = findVideoSource(postData) ?: return null
            val redditVideo = mediaSource.optJSONObject("secure_media")?.optJSONObject("reddit_video")
                ?: mediaSource.optJSONObject("media")?.optJSONObject("reddit_video")
                ?: return null

            val fallbackUrl = redditVideo.optString("fallback_url")
                .replace("&amp;", "&")
                .takeIf { it.isNotEmpty() }
                ?: return null

            val isGif = redditVideo.optBoolean("is_gif", false)
            val audioUrl = if (!isGif) probeRedditAudioUrl(fallbackUrl) else null
            val duration = redditVideo.optInt("duration", 0).takeIf { it > 0 }

            val title = postData.optString("title", "").trim()
            val selftext = postData.optString("selftext", "").trim()
            val caption = buildString {
                if (title.isNotEmpty()) append(title)
                if (selftext.isNotEmpty()) {
                    if (isNotEmpty()) append("\n\n")
                    append(selftext)
                }
            }.ifBlank { null }

            val thumbnail = postData.optJSONObject("preview")
                ?.optJSONArray("images")
                ?.optJSONObject(0)
                ?.optJSONObject("source")
                ?.optString("url")
                ?.replace("&amp;", "&")
                ?.takeIf { it.startsWith("http") }
                ?: postData.optString("thumbnail").takeIf { it.startsWith("http") }

            VideoInfo(
                videoUrl         = fallbackUrl,
                title            = title.take(120).ifBlank { "Reddit Video" },
                thumbnailUrl     = thumbnail,
                platform         = Platform.REDDIT,
                duration         = duration,
                caption          = caption,
                audioUrl         = audioUrl,
                hasSeparateAudio = audioUrl != null
            )
        } catch (_: Exception) {
            null
        }
    }

    // Strategy 2: rxddit.com embed meta tags (provides pre-muxed MP4 with audio)
    private fun tryRxdditEmbed(resolvedUrl: String): VideoInfo? {
        return try {
            val rxUrl = resolvedUrl
                .replace("www.reddit.com", "www.rxddit.com", true)
                .replace("old.reddit.com", "www.rxddit.com", true)
                .replace("m.reddit.com", "www.rxddit.com", true)
                .replace("https://reddit.com", "https://www.rxddit.com", true)
            if (!rxUrl.contains("rxddit.com", true)) return null

            val req = Request.Builder()
                .url(rxUrl)
                .addHeader("User-Agent", DISCORD_BOT_UA)
                .addHeader("Accept", "text/html,application/xhtml+xml")
                .build()

            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            } ?: return null

            val doc = Jsoup.parse(body)
            val videoUrl = doc.selectFirst("meta[property=og:video:secure_url]")?.attr("content")
                ?.takeIf { it.startsWith("http") }
                ?: doc.selectFirst("meta[property=og:video]")?.attr("content")
                    ?.takeIf { it.startsWith("http") }
                ?: doc.selectFirst("meta[name=twitter:player:stream]")?.attr("content")
                    ?.takeIf { it.startsWith("http") }
                ?: return null

            val title = doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
                ?.ifBlank { null } ?: "Reddit Video"
            val desc = doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim()
            val thumbnail = doc.selectFirst("meta[property=og:image]")?.attr("content")
                ?.takeIf { it.startsWith("http") }

            VideoInfo(
                videoUrl     = videoUrl,
                title        = title.take(120),
                thumbnailUrl = thumbnail,
                platform     = Platform.REDDIT,
                caption      = desc?.ifBlank { null } ?: title.takeIf { it != "Reddit Video" }
            )
        } catch (_: Exception) {
            null
        }
    }

    // Strategy 3: www.reddit.com SSR HTML fallback (extracts v.redd.it DASH URL from page)
    private suspend fun tryRedditHtml(resolvedUrl: String): VideoInfo? {
        return try {
            val req = Request.Builder()
                .url(resolvedUrl)
                .addHeader("User-Agent", CHROME_UA)
                .addHeader("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .addHeader("Accept-Language", "en-US,en;q=0.9")
                .build()

            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            } ?: return null

            val dashUrl = VREDDIT_MP4_REGEX.find(body)?.value
                ?.replace("&amp;", "&")
                ?: return null

            val audioUrl = probeRedditAudioUrl(dashUrl)
            val doc = Jsoup.parse(body)
            val title = doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
                ?.ifBlank { null } ?: "Reddit Video"
            val thumbnail = doc.selectFirst("meta[property=og:image]")?.attr("content")
                ?.takeIf { it.startsWith("http") }

            VideoInfo(
                videoUrl         = dashUrl,
                title            = title.take(120),
                thumbnailUrl     = thumbnail,
                platform         = Platform.REDDIT,
                caption          = title.takeIf { it != "Reddit Video" },
                audioUrl         = audioUrl,
                hasSeparateAudio = audioUrl != null
            )
        } catch (_: Exception) {
            null
        }
    }

    /** Resolve redd.it, v.redd.it, and /s/<shareId> links via zero-body Location hops. */
    private fun resolveRedditUrl(url: String): String {
        val needsResolve = url.contains("redd.it", true) || url.contains("/s/", true)
        if (!needsResolve) return url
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
                    current = if (location.startsWith("http")) location else "https://www.reddit.com$location"
                    if (current.contains("/comments/", true)) return current
                }
            }
            current
        } catch (_: Exception) {
            url
        }
    }

    private fun buildOldJsonUrl(url: String): String? {
        val clean = url.substringBefore('?').trimEnd('/')
        if (!clean.contains("reddit.com", true)) return null
        val base = clean
            .replace("www.reddit.com", "old.reddit.com", true)
            .replace("m.reddit.com", "old.reddit.com", true)
            .replace("https://reddit.com", "https://old.reddit.com", true)
            .replace("http://reddit.com", "https://old.reddit.com", true)
        return if (base.endsWith(".json")) "$base?raw_json=1" else "$base/.json?raw_json=1"
    }

    private fun findVideoSource(postData: JSONObject): JSONObject? {
        if (hasRedditVideo(postData)) return postData
        val crossposts = postData.optJSONArray("crosspost_parent_list") ?: return null
        for (i in 0 until crossposts.length()) {
            val parent = crossposts.optJSONObject(i) ?: continue
            if (hasRedditVideo(parent)) return parent
        }
        return null
    }

    private fun hasRedditVideo(obj: JSONObject): Boolean =
        obj.optJSONObject("secure_media")?.optJSONObject("reddit_video") != null ||
            obj.optJSONObject("media")?.optJSONObject("reddit_video") != null

    /**
     * Reddit DASH videos store audio in a separate track alongside DASH_<res>.mp4.
     * Probe all known audio filenames in parallel (1 RTT instead of 4).
     */
    private suspend fun probeRedditAudioUrl(fallbackUrl: String): String? = coroutineScope {
        val base = fallbackUrl.substringBefore('?').substringBeforeLast('/')
        val candidates = listOf(
            "$base/DASH_AUDIO_128.mp4",
            "$base/DASH_AUDIO_64.mp4",
            "$base/DASH_audio.mp4",
            "$base/audio"
        )
        candidates.map { candidate ->
            async(Dispatchers.IO) {
                try {
                    val req = Request.Builder()
                        .url(candidate)
                        .head()
                        .addHeader("User-Agent", CHROME_UA)
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) candidate else null
                    }
                } catch (_: Exception) {
                    null
                }
            }
        }.awaitAll().firstOrNull { it != null }
    }

    companion object {
        private val VREDDIT_MP4_REGEX =
            Regex("""https://v\.redd\.it/[A-Za-z0-9]+/DASH_[0-9]+\.mp4(?:\?source=fallback)?""")

        private const val CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

        private const val DISCORD_BOT_UA =
            "Mozilla/5.0 (compatible; Discordbot/2.0; +https://discordapp.com)"
    }
}
