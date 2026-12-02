package com.socialdownloader.utils

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

object ShareUtils {

    private const val TEMP_DIR_NAME = "quick_share"
    private val cleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun tempDir(context: Context): File =
        File(context.cacheDir, TEMP_DIR_NAME).apply { mkdirs() }

    /** Build a chooser Intent to share [file] via FileProvider with the given [mimeType]. */
    fun buildShareIntent(
        context     : Context,
        file        : File,
        mimeType    : String = "video/mp4",
        chooserTitle: String = "Share video",
    ): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, chooserTitle)
    }

    /** Build a chooser Intent to share a video [file] via FileProvider. */
    fun buildShareVideoIntent(context: Context, file: File): Intent =
        buildShareIntent(context, file, mimeType = "video/mp4", chooserTitle = "Share video")

    /**
     * Delete [file] after a short grace period so the receiving app has time to read
     * the FileProvider URI after the share sheet hands off.
     */
    fun scheduleDelete(file: File, delayMs: Long = 15_000L) {
        cleanupScope.launch {
            if (delayMs > 0) delay(delayMs)
            runCatching { if (file.exists()) file.delete() }
        }
    }

    /** Clean up any stale temporary videos left over in cacheDir/quick_share. */
    fun cleanupTempDir(context: Context, except: File? = null) {
        cleanupScope.launch {
            runCatching {
                val dir = File(context.cacheDir, TEMP_DIR_NAME)
                if (!dir.exists()) return@runCatching
                dir.listFiles()?.forEach { f ->
                    if (except == null || f.absolutePath != except.absolutePath) {
                        f.delete()
                    }
                }
            }
        }
    }
}
