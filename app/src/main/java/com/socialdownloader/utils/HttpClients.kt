package com.socialdownloader.utils

import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Shared OkHttpClient instances so TCP/TLS connections and HTTP/2 streams are reused
 * across MainActivity, ShareReceiverActivity, and QuickDownloadService instead of
 * paying full DNS + TLS handshake latency on every share.
 */
object HttpClients {

    private val sharedPool = ConnectionPool(10, 5, TimeUnit.MINUTES)
    private val sharedDispatcher = Dispatcher().apply {
        maxRequests = 32
        maxRequestsPerHost = 10
    }

    /** Fast API / metadata client with tight timeouts for quick fallbacks. */
    val api: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(sharedPool)
        .dispatcher(sharedDispatcher)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    /** Redirect-less client for zero-body Location header resolution (e.g. /share/ links). */
    val noRedirect: OkHttpClient = api.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    /** Streaming client for video/audio downloads (shares connection pool, no read timeout). */
    val stream: OkHttpClient = api.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .build()
}
