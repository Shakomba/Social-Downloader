package com.socialdownloader.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.socialdownloader.downloader.AppDownloadManager
import com.socialdownloader.downloader.QuickDownloadService
import com.socialdownloader.extractors.ExtractorFactory
import com.socialdownloader.utils.SettingsPrefs
import com.socialdownloader.utils.ShareUtils
import com.socialdownloader.utils.UrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Transparent, headless entry point for Android's Share menu (ACTION_SEND text/plain).
 * - When Quick Share Mode is OFF: hands off to [QuickDownloadService] to save permanently
 *   and finishes immediately without opening the app.
 * - When Quick Share Mode is ON: downloads to a temporary cache file in the background,
 *   opens the system share sheet on top of the current app, and deletes the file once shared.
 */
class ShareReceiverActivity : ComponentActivity() {

    private var currentUrl: String? = null
    private var pendingTempFile: File? = null

    private val shareLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        pendingTempFile?.let { ShareUtils.scheduleDelete(it) }
        pendingTempFile = null
        finish()
    }

    private val igLoginLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val url = currentUrl
        if (result.resultCode == Activity.RESULT_OK && url != null) {
            runQuickShare(url)
        } else {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sharedText = intent?.takeIf { it.action == Intent.ACTION_SEND }
            ?.getStringExtra(Intent.EXTRA_TEXT)

        val url = sharedText?.let { UrlUtils.extractSupportedUrl(it) }
        if (url == null) {
            Toast.makeText(this, "Unsupported link", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        currentUrl = url

        if (SettingsPrefs.isQuickShareMode(this)) {
            ShareUtils.cleanupTempDir(this)
            runQuickShare(url)
        } else {
            // Permanent save mode: hand off to foreground service and close immediately
            Toast.makeText(this, "Downloading video…", Toast.LENGTH_SHORT).show()
            QuickDownloadService.start(this, url)
            finish()
        }
    }

    private fun runQuickShare(url: String) {
        Toast.makeText(this, "Preparing video to share…", Toast.LENGTH_SHORT).show()

        lifecycleScope.launch {
            val extractorFactory = ExtractorFactory(application)
            val downloadManager  = AppDownloadManager(this@ShareReceiverActivity)

            val extractor = extractorFactory.getExtractor(url)
            if (extractor == null) {
                Toast.makeText(this@ShareReceiverActivity, "Unsupported link", Toast.LENGTH_SHORT).show()
                finish()
                return@launch
            }

            val result = withContext(Dispatchers.IO) { extractor.extract(url) }
            val videoInfo = result.getOrElse { err ->
                if (err.message == "INSTAGRAM_LOGIN_REQUIRED") {
                    Toast.makeText(
                        this@ShareReceiverActivity,
                        "Log in to Instagram to continue",
                        Toast.LENGTH_SHORT
                    ).show()
                    igLoginLauncher.launch(Intent(this@ShareReceiverActivity, InstagramLoginActivity::class.java))
                } else {
                    Toast.makeText(
                        this@ShareReceiverActivity,
                        err.message ?: "Failed to detect video",
                        Toast.LENGTH_SHORT
                    ).show()
                    finish()
                }
                return@launch
            }

            val tempFile = try {
                withContext(Dispatchers.IO) {
                    downloadManager.downloadToTempFile(videoInfo) { /* headless */ }
                }
            } catch (e: Exception) {
                Toast.makeText(
                    this@ShareReceiverActivity,
                    e.message ?: "Download failed",
                    Toast.LENGTH_SHORT
                ).show()
                finish()
                return@launch
            }

            pendingTempFile = tempFile
            shareLauncher.launch(ShareUtils.buildShareVideoIntent(this@ShareReceiverActivity, tempFile))
        }
    }
}
