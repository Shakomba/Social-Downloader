package com.socialdownloader.extractors

import android.app.Application
import com.socialdownloader.utils.HttpClients
import com.socialdownloader.utils.UrlUtils
import okhttp3.OkHttpClient

class ExtractorFactory(private val app: Application) {

    val client: OkHttpClient = HttpClients.api

    fun getExtractor(url: String): VideoExtractor? = when (UrlUtils.detectPlatform(url)) {
        Platform.INSTAGRAM -> InstagramExtractor(client, app)
        Platform.TIKTOK    -> TikTokExtractor(client)
        Platform.FACEBOOK  -> FacebookExtractor(client)
        Platform.X         -> XExtractor(client)
        Platform.REDDIT    -> RedditExtractor(client)
        null               -> null
    }
}
