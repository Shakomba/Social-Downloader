package com.socialdownloader.extractors

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

class RedditExtractor(private val client: OkHttpClient) : VideoExtractor {

    override suspend fun extract(url: String): Result<VideoInfo> = runCatching {
        val resolvedUrl = resolveRedditUrl(url)
        val jsonUrl = buildJsonUrl(resolvedUrl)
            ?: throw Exception("Could not read Reddit post URL")

        val req = Request.Builder()
            .url(jsonUrl)
            .addHeader("User-Agent", REDDIT_UA)
            .addHeader("Accept", "application/json")
            .build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw Exception("Reddit returned HTTP ${resp.code}")
            resp.body?.string()
        } ?: throw Exception("Empty response from Reddit")

        val listings = JSONArray(body)
        val postData = listings.optJSONObject(0)
            ?.optJSONObject("data")
            ?.optJSONArray("children")
            ?.optJSONObject(0)
            ?.optJSONObject("data")
            ?: throw Exception("Could not parse Reddit post")

        // Check post itself or crosspost parent for reddit_video
        val mediaSource = findVideoSource(postData)
            ?: throw Exception("No video found in this Reddit post")

        val redditVideo = mediaSource.optJSONObject("secure_media")?.optJSONObject("reddit_video")
            ?: mediaSource.optJSONObject("media")?.optJSONObject("reddit_video")
            ?: throw Exception("No Reddit video stream found")

        val fallbackUrl = redditVideo.optString("fallback_url")
            .replace("&amp;", "&")
            .takeIf { it.isNotEmpty() }
            ?: throw Exception("No downloadable video URL found")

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
    }

    /** Resolve redd.it, v.redd.it, and /s/<shareId> links to the canonical /comments/ URL. */
    private fun resolveRedditUrl(url: String): String {
        val needsResolve = url.contains("redd.it", true) || url.contains("/s/", true)
        if (!needsResolve) return url
        return try {
            val req = Request.Builder()
                .url(url)
                .addHeader("User-Agent", REDDIT_UA)
                .build()
            client.newCall(req).execute().use { it.request.url.toString() }
        } catch (_: Exception) {
            url
        }
    }

    private fun buildJsonUrl(url: String): String? {
        val clean = url.substringBefore('?').trimEnd('/')
        if (!clean.contains("reddit.com", true)) return null
        val base = clean
            .replace("old.reddit.com", "www.reddit.com", true)
            .replace("m.reddit.com", "www.reddit.com", true)
        return if (base.endsWith(".json")) "$base?raw_json=1" else "$base.json?raw_json=1"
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
     * Probe the known audio filenames with HEAD requests and return the first that exists.
     */
    private fun probeRedditAudioUrl(fallbackUrl: String): String? {
        val base = fallbackUrl.substringBefore('?').substringBeforeLast('/')
        val candidates = listOf(
            "$base/DASH_AUDIO_128.mp4",
            "$base/DASH_AUDIO_64.mp4",
            "$base/DASH_audio.mp4",
            "$base/audio"
        )
        for (candidate in candidates) {
            try {
                val req = Request.Builder()
                    .url(candidate)
                    .head()
                    .addHeader("User-Agent", REDDIT_UA)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) return candidate
                }
            } catch (_: Exception) {
                // try next candidate
            }
        }
        return null
    }

    companion object {
        private const val REDDIT_UA =
            "android:com.socialdownloader:v1.1.0 (by /u/socialdownloader)"
    }
}
