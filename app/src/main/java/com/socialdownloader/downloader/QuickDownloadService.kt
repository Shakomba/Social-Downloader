package com.socialdownloader.downloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.socialdownloader.R
import com.socialdownloader.extractors.ExtractorFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

/**
 * Headless foreground service that downloads a shared video permanently in the background
 * without opening the app UI.
 */
class QuickDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler  = Handler(Looper.getMainLooper())
    private val activeTasks  = AtomicInteger(0)

    private lateinit var extractorFactory: ExtractorFactory
    private lateinit var downloadManager : AppDownloadManager

    override fun onCreate() {
        super.onCreate()
        extractorFactory = ExtractorFactory(application)
        downloadManager  = AppDownloadManager(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val url = intent?.getStringExtra(EXTRA_URL)
        if (url.isNullOrBlank()) {
            if (activeTasks.get() == 0) stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification("Fetching video…", progress = -1)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        activeTasks.incrementAndGet()
        serviceScope.launch {
            try {
                handleDownload(url)
            } finally {
                if (activeTasks.decrementAndGet() <= 0) {
                    withContext(Dispatchers.Main) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    private suspend fun handleDownload(url: String) {
        val extractor = extractorFactory.getExtractor(url)
        if (extractor == null) {
            showToast("Unsupported link")
            return
        }

        val result = extractor.extract(url)
        val videoInfo = result.getOrElse { err ->
            val msg = if (err.message == "INSTAGRAM_LOGIN_REQUIRED") {
                "Log in to Instagram in Social Downloader first"
            } else {
                err.message ?: "Failed to detect video"
            }
            showToast(msg)
            return
        }

        val destUri = downloadManager.resolveDestinationUri(videoInfo.platform)
        if (videoInfo.hasSeparateAudio && videoInfo.audioUrl != null) {
            try {
                var lastPct = -1
                downloadManager.downloadMuxedVideo(videoInfo, destUri) { pct ->
                    if (pct != lastPct && (pct % 5 == 0 || pct == 100)) {
                        lastPct = pct
                        updateNotification("Downloading ${videoInfo.title}", pct)
                    }
                }
                showToast("Video saved!")
            } catch (e: Exception) {
                showToast(e.message ?: "Download failed")
            }
        } else if (destUri != null) {
            try {
                var lastPct = -1
                downloadManager.streamToSaf(videoInfo, destUri) { pct ->
                    if (pct != lastPct && (pct % 5 == 0 || pct == 100)) {
                        lastPct = pct
                        updateNotification("Downloading ${videoInfo.title}", pct)
                    }
                }
                showToast("Video saved!")
            } catch (e: Exception) {
                showToast(e.message ?: "Download failed")
            }
        } else {
            // Android DownloadManager handles the background download + system notification
            downloadManager.startDownload(videoInfo)
            showToast("Saving video to Downloads…")
        }
    }

    private fun showToast(message: String) {
        mainHandler.post {
            Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Background Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows progress when saving videos shared to Social Downloader"
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String, progress: Int): Notification {
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Social Downloader")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)

        if (progress in 0..100) {
            builder.setProgress(100, progress, false)
        } else {
            builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    private fun updateNotification(text: String, progress: Int) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(text, progress))
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_URL = "extra_url"
        private const val CHANNEL_ID = "quick_downloads"
        private const val NOTIFICATION_ID = 2001

        fun start(context: Context, url: String) {
            val intent = Intent(context, QuickDownloadService::class.java).apply {
                putExtra(EXTRA_URL, url)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
