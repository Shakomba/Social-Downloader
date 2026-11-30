package com.socialdownloader.extractors

import android.app.Application
import com.socialdownloader.utils.UrlUtils
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class ExtractorFactory(private val app: Application) {

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun getExtractor(url: String): VideoExtractor? = when (UrlUtils.detectPlatform(url)) {
        Platform.INSTAGRAM -> InstagramExtractor(client, app)
        Platform.TIKTOK    -> TikTokExtractor(client)
        Platform.FACEBOOK  -> FacebookExtractor(client)
        Platform.X         -> XExtractor(client)
        Platform.REDDIT    -> RedditExtractor(client)
        null               -> null
    }
}
