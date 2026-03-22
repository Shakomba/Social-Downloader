package com.socialdownloader.downloader

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import com.socialdownloader.extractors.VideoInfo
import com.socialdownloader.utils.UrlUtils

class AppDownloadManager(private val context: Context) {

    private val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    /** Enqueue the download and return the system download ID. */
    fun startDownload(videoInfo: VideoInfo): Long {
        val fileName = buildFilename(videoInfo)

        val request = DownloadManager.Request(Uri.parse(videoInfo.videoUrl)).apply {
            setTitle(videoInfo.title)
            setDescription("Downloading from ${videoInfo.platform.displayName}")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "SocialDownloader/$fileName")
            addRequestHeader(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
            )
            setAllowedOverMetered(true)
            setAllowedOverRoaming(true)
        }

        return dm.enqueue(request)
    }

    /** Poll the DownloadManager for progress on [downloadId]. */
    fun queryProgress(downloadId: Long): DownloadProgress {
        val cursor = dm.query(DownloadManager.Query().setFilterById(downloadId))
        if (!cursor.moveToFirst()) {
            cursor.close()
            return DownloadProgress.Pending
        }

        val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
        val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
        val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
        cursor.close()

        val percent = if (total > 0) ((downloaded * 100) / total).toInt() else 0

        return when (status) {
            DownloadManager.STATUS_RUNNING,
            DownloadManager.STATUS_PAUSED  -> DownloadProgress.Running(percent)
            DownloadManager.STATUS_SUCCESSFUL -> DownloadProgress.Success
            DownloadManager.STATUS_FAILED  -> DownloadProgress.Failed
            else                           -> DownloadProgress.Pending
        }
    }

    private fun buildFilename(info: VideoInfo): String {
        val prefix    = info.platform.name.take(2).lowercase()
        val sanitized = UrlUtils.sanitizeFilename(info.title)
        val ts        = System.currentTimeMillis()
        return "${prefix}_${sanitized}_${ts}.mp4"
    }
}

sealed class DownloadProgress {
    object Pending               : DownloadProgress()
    data class Running(val percent: Int) : DownloadProgress()
    object Success               : DownloadProgress()
    object Failed                : DownloadProgress()
}
