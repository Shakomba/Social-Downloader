package com.socialdownloader.extractors

interface VideoExtractor {
    suspend fun extract(url: String): Result<VideoInfo>
}

data class VideoInfo(
    val videoUrl: String,
    val title: String,
    val thumbnailUrl: String?,
    val platform: Platform,
    val duration: Int? = null,  // seconds
    val caption: String? = null,
    val audioUrl: String? = null,
    val hasSeparateAudio: Boolean = false
)

enum class Platform(val displayName: String) {
    INSTAGRAM("Instagram"),
    TIKTOK("TikTok"),
    FACEBOOK("Facebook"),
    X("X"),
    REDDIT("Reddit")
}
