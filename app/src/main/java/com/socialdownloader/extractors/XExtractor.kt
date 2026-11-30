package com.socialdownloader.extractors

import com.socialdownloader.utils.UrlUtils
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

class XExtractor(private val client: OkHttpClient) : VideoExtractor {

    override suspend fun extract(url: String): Result<VideoInfo> = runCatching {
        val tweetId = UrlUtils.extractXTweetId(url)
            ?: throw Exception("Could not read post ID from this X/Twitter URL")

        tryFxTwitter(tweetId)
            ?: tryVxTwitter(tweetId)
            ?: trySyndication(tweetId)
            ?: throw Exception("No video found — make sure the post is public and contains a video")
    }

    // Strategy 1: FxTwitter JSON API (reliable, returns highest-quality MP4)
    private fun tryFxTwitter(tweetId: String): VideoInfo? {
        return try {
            val req = Request.Builder()
                .url("https://api.fxtwitter.com/status/$tweetId")
                .addHeader("User-Agent", USER_AGENT)
                .addHeader("Accept", "application/json")
                .build()

            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            } ?: return null

            val tweet = JSONObject(body).optJSONObject("tweet") ?: return null
            val media = tweet.optJSONObject("media") ?: return null
            val videos = media.optJSONArray("videos") ?: return null
            val video = videos.optJSONObject(0) ?: return null

            val videoUrl = video.optString("url").takeIf { it.isNotEmpty() } ?: return null
            val thumbnail = video.optString("thumbnail_url").takeIf { it.isNotEmpty() }
            val duration = video.optDouble("duration", 0.0).toInt().takeIf { it > 0 }
            val fullText = tweet.optString("text", "").trim()

            VideoInfo(
                videoUrl     = videoUrl,
                title        = fullText.take(120).ifBlank { "X Video" },
                thumbnailUrl = thumbnail,
                platform     = Platform.X,
                duration     = duration,
                caption      = fullText.ifBlank { null }
            )
        } catch (_: Exception) {
            null
        }
    }

    // Strategy 2: VxTwitter JSON API
    private fun tryVxTwitter(tweetId: String): VideoInfo? {
        return try {
            val req = Request.Builder()
                .url("https://api.vxtwitter.com/Twitter/status/$tweetId")
                .addHeader("User-Agent", USER_AGENT)
                .addHeader("Accept", "application/json")
                .build()

            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            } ?: return null

            val root = JSONObject(body)
            val mediaExtended = root.optJSONArray("media_extended") ?: return null
            var videoObj: JSONObject? = null
            for (i in 0 until mediaExtended.length()) {
                val item = mediaExtended.optJSONObject(i) ?: continue
                val type = item.optString("type")
                if (type == "video" || type == "gif") {
                    videoObj = item
                    break
                }
            }
            if (videoObj == null) return null

            val videoUrl = videoObj.optString("url").takeIf { it.isNotEmpty() } ?: return null
            val thumbnail = videoObj.optString("thumbnail_url").takeIf { it.isNotEmpty() }
            val duration = (videoObj.optLong("duration_millis", 0L) / 1000L).toInt().takeIf { it > 0 }
            val fullText = root.optString("text", "").trim()

            VideoInfo(
                videoUrl     = videoUrl,
                title        = fullText.take(120).ifBlank { "X Video" },
                thumbnailUrl = thumbnail,
                platform     = Platform.X,
                duration     = duration,
                caption      = fullText.ifBlank { null }
            )
        } catch (_: Exception) {
            null
        }
    }

    // Strategy 3: Twitter public Syndication API
    private fun trySyndication(tweetId: String): VideoInfo? {
        return try {
            val req = Request.Builder()
                .url("https://cdn.syndication.twimg.com/tweet-result?id=$tweetId&token=1")
                .addHeader("User-Agent", USER_AGENT)
                .addHeader("Accept", "application/json")
                .build()

            val body = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            } ?: return null

            val root = JSONObject(body)
            val mediaDetails = root.optJSONArray("mediaDetails") ?: return null

            var bestUrl: String? = null
            var bestBitrate = -1
            var thumbnail: String? = null
            var duration: Int? = null

            for (i in 0 until mediaDetails.length()) {
                val media = mediaDetails.optJSONObject(i) ?: continue
                val videoInfo = media.optJSONObject("video_info") ?: continue
                val variants = videoInfo.optJSONArray("variants") ?: continue

                for (j in 0 until variants.length()) {
                    val v = variants.optJSONObject(j) ?: continue
                    if (v.optString("content_type") == "video/mp4") {
                        val bitrate = v.optInt("bitrate", 0)
                        val vUrl = v.optString("url")
                        if (vUrl.isNotEmpty() && bitrate >= bestBitrate) {
                            bestBitrate = bitrate
                            bestUrl = vUrl
                            thumbnail = media.optString("media_url_https").takeIf { it.isNotEmpty() }
                            duration = (videoInfo.optLong("duration_millis", 0L) / 1000L)
                                .toInt().takeIf { it > 0 }
                        }
                    }
                }
                if (bestUrl != null) break
            }

            if (bestUrl == null) return null
            val fullText = root.optString("text", "").trim()

            VideoInfo(
                videoUrl     = bestUrl,
                title        = fullText.take(120).ifBlank { "X Video" },
                thumbnailUrl = thumbnail,
                platform     = Platform.X,
                duration     = duration,
                caption      = fullText.ifBlank { null }
            )
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    }
}
