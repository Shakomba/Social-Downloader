package com.socialdownloader.downloader

import android.app.DownloadManager
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import com.socialdownloader.extractors.VideoInfo
import com.socialdownloader.utils.UrlUtils
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class AppDownloadManager(private val context: Context) {

    private val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    private val streamClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .build()

    /**
     * Enqueue via Android DownloadManager (default Downloads folder).
     * Returns the system download ID for progress polling.
     */
    fun startDownload(videoInfo: VideoInfo): Long {
        val fileName = buildFilename(videoInfo)
        val request  = DownloadManager.Request(Uri.parse(videoInfo.videoUrl)).apply {
            setTitle(videoInfo.title)
            setDescription("Downloading from ${videoInfo.platform.displayName}")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "SocialDownloader/$fileName")
            addRequestHeader("User-Agent", UA)
            setAllowedOverMetered(true)
            setAllowedOverRoaming(true)
        }
        return dm.enqueue(request)
    }

    /**
     * Stream the video directly into [treeUri] (a SAF tree URI chosen by the user).
     * Reports download progress via [onProgress] (0–100).
     * Must be called from an IO coroutine.
     */
    suspend fun streamToSaf(
        videoInfo : VideoInfo,
        treeUri   : Uri,
        onProgress: (Int) -> Unit,
    ) {
        val fileName = buildFilename(videoInfo)

        // Create the destination file inside the chosen tree
        val docId    = DocumentsContract.getTreeDocumentId(treeUri)
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        val docUri   = DocumentsContract.createDocument(
            context.contentResolver, parentUri, "video/mp4", fileName
        ) ?: throw Exception("Cannot create file in selected folder")

        try {
            val response = streamClient.newCall(
                Request.Builder()
                    .url(videoInfo.videoUrl)
                    .addHeader("User-Agent", UA)
                    .build()
            ).execute()

            if (!response.isSuccessful) throw Exception("Server error ${response.code}")

            val body  = response.body ?: throw Exception("Empty response body")
            val total = body.contentLength()

            context.contentResolver.openOutputStream(docUri)?.use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(DEFAULT_BUFFER_SIZE)
                    var downloaded = 0L
                    var n: Int
                    while (input.read(buf).also { n = it } != -1) {
                        out.write(buf, 0, n)
                        downloaded += n
                        if (total > 0) onProgress(((downloaded * 100) / total).toInt())
                    }
                }
            } ?: throw Exception("Cannot write to selected folder")

            // Notify gallery/media store
            MediaScannerConnection.scanFile(
                context, arrayOf(docUri.toString()), arrayOf("video/mp4"), null
            )
        } catch (e: Exception) {
            // Clean up the empty file on failure
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, docUri) }
            throw e
        }
    }

    /** Poll the DownloadManager for progress on [downloadId]. */
    fun queryProgress(downloadId: Long): DownloadProgress {
        val cursor = dm.query(DownloadManager.Query().setFilterById(downloadId))
        if (!cursor.moveToFirst()) { cursor.close(); return DownloadProgress.Pending }

        val status     = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
        val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
        val total      = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
        cursor.close()

        val percent = if (total > 0) ((downloaded * 100) / total).toInt() else 0
        return when (status) {
            DownloadManager.STATUS_RUNNING,
            DownloadManager.STATUS_PAUSED    -> DownloadProgress.Running(percent)
            DownloadManager.STATUS_SUCCESSFUL -> DownloadProgress.Success
            DownloadManager.STATUS_FAILED    -> DownloadProgress.Failed
            else                             -> DownloadProgress.Pending
        }
    }

    private fun buildFilename(info: VideoInfo): String {
        val prefix    = info.platform.name.take(2).lowercase()
        val sanitized = UrlUtils.sanitizeFilename(info.title)
        return "${prefix}_${sanitized}_${System.currentTimeMillis()}.mp4"
    }

    companion object {
        private const val UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }
}

sealed class DownloadProgress {
    object Pending                       : DownloadProgress()
    data class Running(val percent: Int) : DownloadProgress()
    object Success                       : DownloadProgress()
    object Failed                        : DownloadProgress()
}
