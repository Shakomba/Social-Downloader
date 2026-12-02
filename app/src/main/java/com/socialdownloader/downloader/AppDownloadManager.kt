package com.socialdownloader.downloader

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.socialdownloader.extractors.Platform
import com.socialdownloader.extractors.VideoInfo
import com.socialdownloader.utils.HttpClients
import com.socialdownloader.utils.MediaUtils
import com.socialdownloader.utils.SettingsPrefs
import com.socialdownloader.utils.ShareUtils
import com.socialdownloader.utils.UrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File

class AppDownloadManager(private val context: Context) {

    private val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    private val streamClient = HttpClients.stream

    /**
     * Enqueue via Android DownloadManager (default Downloads folder).
     * Returns the system download ID for progress polling.
     */
    fun startDownload(videoInfo: VideoInfo): Long {
        val fileName = buildFilename(videoInfo, "mp4")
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
     * Download a video that has separate video & audio streams (e.g. Reddit DASH),
     * mux them together into a single MP4, and save to either [destUri] (SAF) or
     * Downloads/SocialDownloader/. Must be called from an IO coroutine.
     */
    suspend fun downloadMuxedVideo(
        videoInfo : VideoInfo,
        destUri   : Uri?,
        onProgress: (Int) -> Unit,
    ) {
        val fileName = buildFilename(videoInfo, "mp4")
        val workDir = File(context.cacheDir, "mux_work").apply { mkdirs() }
        val tmpVideo = File(workDir, "v_${System.currentTimeMillis()}.mp4")
        val tmpAudio = File(workDir, "a_${System.currentTimeMillis()}.mp4")
        val tmpOut   = File(workDir, "out_${System.currentTimeMillis()}.mp4")

        try {
            val audioUrl = videoInfo.audioUrl
            val finalFile = if (audioUrl != null) {
                coroutineScope {
                    val vJob = async(Dispatchers.IO) {
                        downloadUrlToFile(videoInfo.videoUrl, tmpVideo) { pct ->
                            onProgress((pct * 0.85).toInt())
                        }
                    }
                    val aJob = async(Dispatchers.IO) {
                        downloadUrlToFile(audioUrl, tmpAudio) {}
                    }
                    awaitAll(vJob, aJob)
                }
                MediaUtils.muxVideoAndAudio(tmpVideo, tmpAudio, tmpOut)
                onProgress(95)
                tmpOut
            } else {
                downloadUrlToFile(videoInfo.videoUrl, tmpVideo) { pct -> onProgress((pct * 0.90).toInt()) }
                tmpVideo
            }

            if (destUri != null) {
                copyFileToSaf(finalFile, destUri, fileName, "video/mp4")
            } else {
                copyFileToPublicDownloads(finalFile, fileName, "video/mp4")
            }
            onProgress(100)
        } finally {
            runCatching { tmpVideo.delete() }
            runCatching { tmpAudio.delete() }
            runCatching { tmpOut.delete() }
        }
    }

    /**
     * Download only the audio of [videoInfo] as an MP3 file into either the user's
     * configured SAF folder or Downloads/SocialDownloader/. Must be called from an IO coroutine.
     */
    suspend fun downloadAudioMp3(
        videoInfo : VideoInfo,
        onProgress: (Int) -> Unit,
    ) {
        val fileName = buildFilename(videoInfo, "mp3")
        val destUri  = resolveDestinationUri(videoInfo.platform)
        val workDir  = File(context.cacheDir, "audio_work").apply { mkdirs() }
        val tmpSrc   = File(workDir, "src_${System.currentTimeMillis()}.tmp")
        val tmpAudio = File(workDir, "aud_${System.currentTimeMillis()}.mp3")

        try {
            // TikTok provides a direct MP3 music URL; other platforms need audio track extraction
            val directMp3Url = videoInfo.audioUrl?.takeIf { !videoInfo.hasSeparateAudio }
            val resultFile = if (directMp3Url != null) {
                downloadUrlToFile(directMp3Url, tmpAudio) { pct -> onProgress((pct * 0.95).toInt()) }
                tmpAudio
            } else {
                val sourceUrl = videoInfo.audioUrl ?: videoInfo.videoUrl
                downloadUrlToFile(sourceUrl, tmpSrc) { pct -> onProgress((pct * 0.80).toInt()) }
                MediaUtils.extractAudioTrack(tmpSrc, tmpAudio)
                onProgress(95)
                tmpAudio
            }

            if (destUri != null) {
                copyFileToSaf(resultFile, destUri, fileName, "audio/mpeg")
            } else {
                copyFileToPublicDownloads(resultFile, fileName, "audio/mpeg")
            }
            onProgress(100)
        } finally {
            runCatching { tmpSrc.delete() }
            runCatching { tmpAudio.delete() }
        }
    }

    /**
     * Download/extract only the audio of [videoInfo] into a temporary MP3 file inside
     * cacheDir/quick_share for Quick Share Mode. Must be called from an IO coroutine.
     */
    suspend fun downloadAudioToTempFile(
        videoInfo : VideoInfo,
        onProgress: (Int) -> Unit,
    ): File {
        val outFile = File(ShareUtils.tempDir(context), buildFilename(videoInfo, "mp3"))
        val workDir = File(context.cacheDir, "audio_work").apply { mkdirs() }
        val tmpSrc  = File(workDir, "src_${System.currentTimeMillis()}.tmp")

        try {
            val directMp3Url = videoInfo.audioUrl?.takeIf { !videoInfo.hasSeparateAudio }
            if (directMp3Url != null) {
                downloadUrlToFile(directMp3Url, outFile, onProgress)
            } else {
                val sourceUrl = videoInfo.audioUrl ?: videoInfo.videoUrl
                downloadUrlToFile(sourceUrl, tmpSrc) { pct -> onProgress((pct * 0.85).toInt()) }
                MediaUtils.extractAudioTrack(tmpSrc, outFile)
                onProgress(100)
            }
            return outFile
        } catch (e: Exception) {
            runCatching { if (outFile.exists()) outFile.delete() }
            throw e
        } finally {
            runCatching { tmpSrc.delete() }
        }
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
        if (videoInfo.hasSeparateAudio && videoInfo.audioUrl != null) {
            downloadMuxedVideo(videoInfo, treeUri, onProgress)
            return
        }

        val fileName = buildFilename(videoInfo, "mp4")

        // Create the destination file inside the chosen tree
        val docId     = DocumentsContract.getTreeDocumentId(treeUri)
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        val docUri    = DocumentsContract.createDocument(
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

    /**
     * Resolve the user's configured SAF destination URI (global or per-platform),
     * or null if the default Downloads/SocialDownloader folder should be used.
     */
    fun resolveDestinationUri(platform: Platform): Uri? {
        val uriStr = if (SettingsPrefs.useGlobalPath(context)) {
            SettingsPrefs.getGlobalPath(context)
        } else {
            when (platform) {
                Platform.INSTAGRAM -> SettingsPrefs.getInstagramPath(context)
                Platform.FACEBOOK  -> SettingsPrefs.getFacebookPath(context)
                Platform.TIKTOK    -> SettingsPrefs.getTikTokPath(context)
                Platform.X         -> SettingsPrefs.getXPath(context)
                Platform.REDDIT    -> SettingsPrefs.getRedditPath(context)
            }
        }
        return uriStr?.let { Uri.parse(it) }
    }

    /**
     * Download the video to a temporary file inside cacheDir/quick_share for Quick Share Mode.
     * Automatically muxes video+audio for platforms with separate streams (e.g. Reddit).
     * Reports download progress via [onProgress] (0–100). Must be called from an IO coroutine.
     */
    suspend fun downloadToTempFile(
        videoInfo : VideoInfo,
        onProgress: (Int) -> Unit,
    ): File {
        val outFile = File(ShareUtils.tempDir(context), buildFilename(videoInfo, "mp4"))
        if (videoInfo.hasSeparateAudio && videoInfo.audioUrl != null) {
            val workDir  = File(context.cacheDir, "mux_work").apply { mkdirs() }
            val tmpVideo = File(workDir, "v_${System.currentTimeMillis()}.mp4")
            val tmpAudio = File(workDir, "a_${System.currentTimeMillis()}.mp4")
            try {
                coroutineScope {
                    val vJob = async(Dispatchers.IO) {
                        downloadUrlToFile(videoInfo.videoUrl, tmpVideo) { pct ->
                            onProgress((pct * 0.90).toInt())
                        }
                    }
                    val aJob = async(Dispatchers.IO) {
                        downloadUrlToFile(videoInfo.audioUrl, tmpAudio) {}
                    }
                    awaitAll(vJob, aJob)
                }
                MediaUtils.muxVideoAndAudio(tmpVideo, tmpAudio, outFile)
                onProgress(100)
                return outFile
            } catch (e: Exception) {
                runCatching { if (outFile.exists()) outFile.delete() }
                throw e
            } finally {
                runCatching { tmpVideo.delete() }
                runCatching { tmpAudio.delete() }
            }
        }

        try {
            downloadUrlToFile(videoInfo.videoUrl, outFile, onProgress)
            return outFile
        } catch (e: Exception) {
            runCatching { if (outFile.exists()) outFile.delete() }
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

    private fun downloadUrlToFile(
        url       : String,
        target    : File,
        onProgress: (Int) -> Unit,
    ) {
        val response = streamClient.newCall(
            Request.Builder()
                .url(url)
                .addHeader("User-Agent", UA)
                .build()
        ).execute()

        if (!response.isSuccessful) throw Exception("Server error ${response.code}")

        val body  = response.body ?: throw Exception("Empty response body")
        val total = body.contentLength()

        BufferedOutputStream(target.outputStream(), STREAM_BUFFER_SIZE).use { out ->
            body.byteStream().use { input ->
                val buf = ByteArray(STREAM_BUFFER_SIZE)
                var downloaded = 0L
                var lastPct = -1
                var n: Int
                while (input.read(buf).also { n = it } != -1) {
                    out.write(buf, 0, n)
                    downloaded += n
                    if (total > 0) {
                        val pct = ((downloaded * 100) / total).toInt()
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress(pct)
                        }
                    }
                }
            }
        }
    }

    private fun copyFileToSaf(source: File, treeUri: Uri, fileName: String, mimeType: String) {
        val docId     = DocumentsContract.getTreeDocumentId(treeUri)
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        val docUri    = DocumentsContract.createDocument(
            context.contentResolver, parentUri, mimeType, fileName
        ) ?: throw Exception("Cannot create file in selected folder")

        try {
            context.contentResolver.openOutputStream(docUri)?.use { out ->
                source.inputStream().use { input -> input.copyTo(out) }
            } ?: throw Exception("Cannot write to selected folder")

            MediaScannerConnection.scanFile(
                context, arrayOf(docUri.toString()), arrayOf(mimeType), null
            )
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, docUri) }
            throw e
        }
    }

    private fun copyFileToPublicDownloads(source: File, fileName: String, mimeType: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/SocialDownloader")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw Exception("Cannot create file in Downloads")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    source.inputStream().use { input -> input.copyTo(out) }
                } ?: throw Exception("Cannot write to Downloads")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "SocialDownloader"
            ).apply { mkdirs() }
            val dest = File(dir, fileName)
            source.inputStream().use { input ->
                dest.outputStream().use { out -> input.copyTo(out) }
            }
            MediaScannerConnection.scanFile(
                context, arrayOf(dest.absolutePath), arrayOf(mimeType), null
            )
        }
    }

    private fun buildFilename(info: VideoInfo, ext: String): String {
        val prefix    = info.platform.name.take(2).lowercase()
        val sanitized = UrlUtils.sanitizeFilename(info.title)
        return "${prefix}_${sanitized}_${System.currentTimeMillis()}.$ext"
    }

    companion object {
        private const val STREAM_BUFFER_SIZE = 65_536 // 64 KB
        private const val UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    }
}

sealed class DownloadProgress {
    object Pending                       : DownloadProgress()
    data class Running(val percent: Int) : DownloadProgress()
    object Success                       : DownloadProgress()
    object Failed                        : DownloadProgress()
}
