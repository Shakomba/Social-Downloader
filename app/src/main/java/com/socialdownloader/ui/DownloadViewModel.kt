package com.socialdownloader.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.socialdownloader.downloader.AppDownloadManager
import com.socialdownloader.downloader.DownloadProgress
import com.socialdownloader.extractors.ExtractorFactory
import com.socialdownloader.extractors.Platform
import com.socialdownloader.extractors.VideoInfo
import com.socialdownloader.utils.ClipboardUtils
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

data class DownloadUiState(
    val urlInput        : String          = "",
    val detectedPlatform: Platform?       = null,
    val videoInfo       : VideoInfo?      = null,
    val downloadState   : DownloadState   = DownloadState.Idle,
    val recentDownloads : List<DownloadRecord> = emptyList()
)

// ─── ViewModel ───────────────────────────────────────────────────────────────

class DownloadViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(DownloadUiState())
    val uiState: StateFlow<DownloadUiState> = _uiState.asStateFlow()

    private val extractorFactory = ExtractorFactory(application)
    private val downloadManager  = AppDownloadManager(application)

    private var extractionJob : Job? = null
    private var progressJob   : Job? = null

    // ── Called on every keystroke / clipboard auto-paste ─────────────────────
    fun onUrlChanged(url: String) {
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

        // Debounce 700 ms then auto-extract
        extractionJob = viewModelScope.launch {
            delay(700)
            if (isActive) extractVideo(url)
        }
    }

    /**
     * Read the clipboard and paste its URL into the field.
     * Always called on resume — onUrlChanged handles the "same URL already extracted" case.
     */
    fun checkClipboard() {
        val url = ClipboardUtils.getSocialMediaUrl(getApplication()) ?: return
        // Skip only if we're mid-download to avoid interrupting progress
        if (_uiState.value.downloadState is DownloadState.Downloading) return
        onUrlChanged(url)
    }

    fun onDownloadClick() {
        val info = (_uiState.value.downloadState as? DownloadState.Ready)?.videoInfo ?: return
        startDownload(info)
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
        _uiState.update { it.copy(downloadState = DownloadState.Extracting) }

        viewModelScope.launch {
            val extractor = extractorFactory.getExtractor(url)
            if (extractor == null) {
                _uiState.update {
                    it.copy(downloadState = DownloadState.Error("Unsupported URL — paste an Instagram, TikTok or Facebook video link"))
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

    private fun startDownload(videoInfo: VideoInfo) {
        progressJob?.cancel()
        _uiState.update { it.copy(downloadState = DownloadState.Downloading(0)) }

        val downloadId = downloadManager.startDownload(videoInfo)

        progressJob = viewModelScope.launch {
            while (isActive) {
                delay(500)
                when (val p = withContext(Dispatchers.IO) { downloadManager.queryProgress(downloadId) }) {
                    is DownloadProgress.Running -> {
                        _uiState.update { it.copy(downloadState = DownloadState.Downloading(p.percent)) }
                    }
                    is DownloadProgress.Success -> {
                        val record = DownloadRecord(
                            title        = videoInfo.title,
                            platform     = videoInfo.platform,
                            thumbnailUrl = videoInfo.thumbnailUrl
                        )
                        _uiState.update { state ->
                            state.copy(
                                downloadState   = DownloadState.Success,
                                recentDownloads = (listOf(record) + state.recentDownloads).take(10)
                            )
                        }
                        delay(2000)
                        // Auto-reset so the user can paste another link
                        _uiState.update { DownloadUiState(recentDownloads = it.recentDownloads) }
                        break
                    }
                    is DownloadProgress.Failed -> {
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
