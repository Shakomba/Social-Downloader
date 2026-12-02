package com.socialdownloader.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.socialdownloader.downloader.AppDownloadManager
import com.socialdownloader.downloader.DownloadProgress
import com.socialdownloader.extractors.ExtractorFactory
import com.socialdownloader.extractors.Platform
import com.socialdownloader.extractors.VideoInfo
import com.socialdownloader.utils.ClipboardUtils
import com.socialdownloader.utils.SettingsPrefs
import com.socialdownloader.utils.ShareUtils
import com.socialdownloader.utils.UrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// ─── Models ──────────────────────────────────────────────────────────────────

data class DownloadRecord(
    val title        : String,
    val platform     : Platform,
    val thumbnailUrl : String?,
    val timestamp    : Long = System.currentTimeMillis()
)

sealed class DownloadState {
    object Idle                                  : DownloadState()
    object Extracting                            : DownloadState()
    data class Ready(val videoInfo: VideoInfo)   : DownloadState()
    data class Downloading(val progress: Int)    : DownloadState()
    object Success                               : DownloadState()
    data class Error(val message: String)        : DownloadState()
}

data class PendingShare(
    val file    : File,
    val mimeType: String,
)

data class DownloadUiState(
    val urlInput          : String          = "",
    val detectedPlatform  : Platform?       = null,
    val videoInfo         : VideoInfo?      = null,
    val downloadState     : DownloadState   = DownloadState.Idle,
    val recentDownloads   : List<DownloadRecord> = emptyList(),
    val showSuccessBanner : Boolean         = false,
    val successBannerText : String          = "Video saved!",
    val pendingShare      : PendingShare?   = null,
)

// ─── ViewModel ───────────────────────────────────────────────────────────────

class DownloadViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(DownloadUiState())
    val uiState: StateFlow<DownloadUiState> = _uiState.asStateFlow()

    private val extractorFactory = ExtractorFactory(application)
    private val downloadManager  = AppDownloadManager(application)

    private var extractionJob   : Job?  = null
    private var progressJob     : Job?  = null
    private var activeShareFile : File? = null

    // ── Called on every keystroke / clipboard auto-paste ─────────────────────
    fun onUrlChanged(url: String, immediate: Boolean = false) {
        val current = _uiState.value
        // If the URL hasn't changed and we already have extracted video info, don't re-extract
        if (url == current.urlInput && current.videoInfo != null) return

        extractionJob?.cancel()
        _uiState.update {
            it.copy(
                urlInput         = url,
                detectedPlatform = UrlUtils.detectPlatform(url),
                downloadState    = DownloadState.Idle,
                videoInfo        = null
            )
        }
        if (url.isBlank()) return

        if (immediate) {
            extractVideo(url)
        } else {
            // Debounce 500 ms when typing manually
            extractionJob = viewModelScope.launch {
                delay(500)
                if (isActive) extractVideo(url)
            }
        }
    }

    /**
     * Read the clipboard and paste its URL into the field.
     * Always called on resume — onUrlChanged handles the "same URL already extracted" case.
     */
    fun checkClipboard(manual: Boolean = false) {
        val url = ClipboardUtils.getSocialMediaUrl(getApplication()) ?: return
        // Skip if we're mid-download or waiting on a share sheet to avoid interrupting
        val state = _uiState.value
        if (state.downloadState is DownloadState.Downloading || state.pendingShare != null) return
        onUrlChanged(url, immediate = true)
    }

    fun onDownloadClick() {
        val info = (_uiState.value.downloadState as? DownloadState.Ready)?.videoInfo ?: return
        if (SettingsPrefs.isQuickShareMode(getApplication())) {
            startQuickShareDownload(info)
        } else {
            startDownload(info)
        }
    }

    fun onDownloadAudioClick() {
        val info = (_uiState.value.downloadState as? DownloadState.Ready)?.videoInfo ?: return
        progressJob?.cancel()
        _uiState.update { it.copy(downloadState = DownloadState.Downloading(0)) }

        val quickShare = SettingsPrefs.isQuickShareMode(getApplication())
        progressJob = viewModelScope.launch {
            try {
                if (quickShare) {
                    val tempAudio = withContext(Dispatchers.IO) {
                        downloadManager.downloadAudioToTempFile(info) { pct ->
                            _uiState.update { it.copy(downloadState = DownloadState.Downloading(pct)) }
                        }
                    }
                    _uiState.update {
                        it.copy(
                            downloadState = DownloadState.Ready(info),
                            videoInfo     = info,
                            pendingShare  = PendingShare(tempAudio, "audio/mpeg")
                        )
                    }
                } else {
                    withContext(Dispatchers.IO) {
                        downloadManager.downloadAudioMp3(info) { pct ->
                            _uiState.update { it.copy(downloadState = DownloadState.Downloading(pct)) }
                        }
                    }
                    finishDownload(info, bannerText = "Audio saved!")
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(downloadState = DownloadState.Error(e.message ?: "Audio download failed"))
                }
            }
        }
    }

    fun onCopyCaptionClick() {
        val info = _uiState.value.videoInfo ?: return
        val caption = info.caption?.takeIf { it.isNotBlank() } ?: info.title
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Video caption", caption))
        viewModelScope.launch {
            _uiState.update {
                it.copy(showSuccessBanner = true, successBannerText = "Caption copied!")
            }
            delay(2500)
            _uiState.update { it.copy(showSuccessBanner = false) }
        }
    }

    fun onShareSheetLaunched(file: File) {
        activeShareFile = file
        _uiState.update { it.copy(pendingShare = null) }
    }

    fun onShareCompleted() {
        activeShareFile?.let { file ->
            ShareUtils.scheduleDelete(file)
            activeShareFile = null
        }
    }

    fun onClearUrl() {
        extractionJob?.cancel()
        progressJob?.cancel()
        _uiState.update { DownloadUiState(recentDownloads = it.recentDownloads) }
    }

    fun dismissError() {
        _uiState.update { it.copy(downloadState = DownloadState.Idle) }
    }

    /** Re-run extraction after Instagram login completes. */
    fun retryExtraction() {
        val url = _uiState.value.urlInput
        if (url.isBlank()) return
        extractionJob?.cancel()
        extractVideo(url)
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    private fun extractVideo(url: String) {
        extractionJob?.cancel()
        _uiState.update { it.copy(downloadState = DownloadState.Extracting) }

        extractionJob = viewModelScope.launch {
            val extractor = extractorFactory.getExtractor(url)
            if (extractor == null) {
                _uiState.update {
                    it.copy(downloadState = DownloadState.Error("Unsupported URL — paste an Instagram, TikTok, Facebook, X or Reddit link"))
                }
                return@launch
            }

            val result = withContext(Dispatchers.IO) { extractor.extract(url) }

            result.fold(
                onSuccess = { info ->
                    _uiState.update {
                        it.copy(downloadState = DownloadState.Ready(info), videoInfo = info)
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(downloadState = DownloadState.Error(err.message ?: "Failed to detect video"))
                    }
                }
            )
        }
    }

    private fun startQuickShareDownload(videoInfo: VideoInfo) {
        progressJob?.cancel()
        _uiState.update { it.copy(downloadState = DownloadState.Downloading(0)) }

        progressJob = viewModelScope.launch {
            try {
                val tempFile = withContext(Dispatchers.IO) {
                    downloadManager.downloadToTempFile(videoInfo) { pct ->
                        _uiState.update { it.copy(downloadState = DownloadState.Downloading(pct)) }
                    }
                }
                _uiState.update {
                    it.copy(
                        downloadState = DownloadState.Ready(videoInfo),
                        videoInfo     = videoInfo,
                        pendingShare  = PendingShare(tempFile, "video/mp4")
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(downloadState = DownloadState.Error(e.message ?: "Download failed"))
                }
            }
        }
    }

    private fun startDownload(videoInfo: VideoInfo) {
        progressJob?.cancel()
        _uiState.update { it.copy(downloadState = DownloadState.Downloading(0)) }

        // Resolve the destination: per-platform or global, or null → system Downloads folder
        val destUri = downloadManager.resolveDestinationUri(videoInfo.platform)

        if (videoInfo.hasSeparateAudio && videoInfo.audioUrl != null) {
            // Mux separate video + audio streams (e.g. Reddit DASH) before saving
            progressJob = viewModelScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        downloadManager.downloadMuxedVideo(videoInfo, destUri) { pct ->
                            _uiState.update { it.copy(downloadState = DownloadState.Downloading(pct)) }
                        }
                    }
                    finishDownload(videoInfo)
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(downloadState = DownloadState.Error(e.message ?: "Download failed"))
                    }
                }
            }
        } else if (destUri != null) {
            // Stream directly to the SAF folder chosen by the user
            progressJob = viewModelScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        downloadManager.streamToSaf(videoInfo, destUri) { pct ->
                            _uiState.update { it.copy(downloadState = DownloadState.Downloading(pct)) }
                        }
                    }
                    finishDownload(videoInfo)
                } catch (e: Exception) {
                    _uiState.update {
                        it.copy(downloadState = DownloadState.Error(e.message ?: "Download failed"))
                    }
                }
            }
        } else {
            // Use Android DownloadManager → default Downloads/SocialDownloader folder
            val downloadId = downloadManager.startDownload(videoInfo)
            progressJob = viewModelScope.launch {
                while (isActive) {
                    delay(500)
                    when (val p = withContext(Dispatchers.IO) { downloadManager.queryProgress(downloadId) }) {
                        is DownloadProgress.Running  ->
                            _uiState.update { it.copy(downloadState = DownloadState.Downloading(p.percent)) }
                        is DownloadProgress.Success  -> { finishDownload(videoInfo); break }
                        is DownloadProgress.Failed   -> {
                            _uiState.update {
                                it.copy(downloadState = DownloadState.Error("Download failed — check your connection and try again"))
                            }
                            break
                        }
                        else -> { /* pending — keep polling */ }
                    }
                }
            }
        }
    }

    private suspend fun finishDownload(
        videoInfo : VideoInfo,
        bannerText: String = "Video saved!"
    ) {
        val record = DownloadRecord(
            title        = videoInfo.title,
            platform     = videoInfo.platform,
            thumbnailUrl = videoInfo.thumbnailUrl
        )
        // Keep URL + video info; reset to Ready so the button is available again
        _uiState.update { state ->
            state.copy(
                downloadState     = DownloadState.Ready(videoInfo),
                showSuccessBanner = true,
                successBannerText = bannerText,
                recentDownloads   = (listOf(record) + state.recentDownloads).take(10)
            )
        }
        delay(3000)
        _uiState.update { it.copy(showSuccessBanner = false) }
    }
}
