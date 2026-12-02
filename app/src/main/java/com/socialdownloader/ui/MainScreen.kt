package com.socialdownloader.ui

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.socialdownloader.ui.theme.LocalAppColors
import com.socialdownloader.utils.ShareUtils

@Composable
fun MainScreen(
    vm            : DownloadViewModel = viewModel(),
    settings      : SettingsState = SettingsState(),
    onOpenSettings: () -> Unit = {},
) {
    val state        by vm.uiState.collectAsState()
    val focusManager = LocalFocusManager.current
    val context      = LocalContext.current
    val c            = LocalAppColors.current
    val haptic       = LocalHapticFeedback.current
    val view         = LocalView.current

    // Instagram login launcher
    val igLoginLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) vm.retryExtraction()
    }

    // Quick Share sheet launcher
    val shareLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        vm.onShareCompleted()
    }

    LaunchedEffect(state.pendingShare) {
        val pending = state.pendingShare ?: return@LaunchedEffect
        vm.onShareSheetLaunched(pending.file)
        val title = if (pending.mimeType.startsWith("audio")) "Share audio" else "Share video"
        shareLauncher.launch(ShareUtils.buildShareIntent(context, pending.file, pending.mimeType, title))
    }

    // Clipboard + focus: window-focus approach required for Android 10+ (ON_RESUME is too early).
    // Also clears keyboard/focus on every app open so the text field never auto-selects.
    DisposableEffect(view) {
        val listener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus) {
                focusManager.clearFocus()
                vm.checkClipboard()
            }
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        if (view.hasWindowFocus()) {
            focusManager.clearFocus()
            vm.checkClipboard()
        }
        onDispose { view.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
    }

    // Haptic: success banner appearing
    LaunchedEffect(state.showSuccessBanner) {
        if (state.showSuccessBanner) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            else
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    // Haptic: error
    LaunchedEffect(state.downloadState) {
        if (state.downloadState is DownloadState.Error) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                view.performHapticFeedback(HapticFeedbackConstants.REJECT)
            else
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .systemBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        // Settings gear — top-right corner
        IconButton(
            onClick  = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onOpenSettings()
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = c.textMuted)
        }

        // ── Success banner ────────────────────────────────────────────────────
        AnimatedVisibility(
            visible  = state.showSuccessBanner,
            enter    = slideInVertically(tween(300)) { -it } + fadeIn(tween(300)),
            exit     = slideOutVertically(tween(250)) { -it } + fadeOut(tween(250)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 24.dp)
                .padding(top = 56.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.success, RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint               = Color.White,
                    modifier           = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    state.successBannerText,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

            // ── URL field ────────────────────────────────────────────────────
            val isError = state.downloadState is DownloadState.Error
            val borderColor by animateColorAsState(
                targetValue   = if (isError) c.error.copy(alpha = 0.6f) else c.glassBorder,
                animationSpec = tween(200),
                label         = "border"
            )

            OutlinedTextField(
                value         = state.urlInput,
                onValueChange = vm::onUrlChanged,
                modifier      = Modifier
                    .fillMaxWidth()
                    .background(c.glassFill, RoundedCornerShape(14.dp))
                    .border(1.dp, borderColor, RoundedCornerShape(14.dp)),
                placeholder   = {
                    Text(
                        "Paste link…",
                        color = c.textMuted,
                        style = MaterialTheme.typography.bodyLarge
                    )
                },
                trailingIcon  = {
                    if (state.urlInput.isEmpty()) {
                        IconButton(onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            vm.checkClipboard(manual = true)
                        }) {
                            Icon(
                                Icons.Rounded.ContentPaste,
                                contentDescription = "Paste",
                                tint               = c.textSecondary
                            )
                        }
                    } else {
                        IconButton(onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            vm.onClearUrl()
                        }) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Clear",
                                tint               = c.textSecondary
                            )
                        }
                    }
                },
                singleLine      = true,
                enabled         = state.downloadState !is DownloadState.Downloading,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                colors          = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor   = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    disabledBorderColor  = Color.Transparent,
                    focusedTextColor     = c.textPrimary,
                    unfocusedTextColor   = c.textPrimary,
                    disabledTextColor    = c.textSecondary,
                    cursorColor          = c.accent
                ),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.textPrimary),
                shape     = RoundedCornerShape(14.dp)
            )

            // Error message + optional Instagram login button
            if (isError) {
                val errorMsg     = (state.downloadState as DownloadState.Error).message
                val needsIgLogin = errorMsg == "INSTAGRAM_LOGIN_REQUIRED"

                Text(
                    text     = if (errorMsg == "INSTAGRAM_LOGIN_REQUIRED")
                        "Instagram requires you to log in once to download videos"
                    else errorMsg,
                    style    = MaterialTheme.typography.labelMedium,
                    color    = c.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )

                if (needsIgLogin) {
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            igLoginLauncher.launch(
                                Intent(context, InstagramLoginActivity::class.java)
                            )
                        },
                        modifier = Modifier.align(Alignment.Start)
                    ) {
                        Text(
                            "Log in to Instagram →",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.accent
                        )
                    }
                }
            }

            // ── Video preview (slides in when video is detected) ──────────────
            AnimatedVisibility(
                visible = state.videoInfo != null,
                enter   = fadeIn(tween(200)) + expandVertically(tween(200)),
                exit    = fadeOut(tween(150)) + shrinkVertically(tween(150))
            ) {
                state.videoInfo?.let { info ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.glassFill, RoundedCornerShape(14.dp))
                            .border(1.dp, c.glassBorder, RoundedCornerShape(14.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment     = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surface)
                        ) {
                            if (info.thumbnailUrl != null) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(info.thumbnailUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = null,
                                    contentScale       = ContentScale.Crop,
                                    modifier           = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Column(
                            modifier            = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text     = info.title,
                                style    = MaterialTheme.typography.bodyMedium,
                                color    = c.textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text  = info.platform.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = c.textSecondary
                            )
                        }
                    }
                }
            }

            // ── Download button ───────────────────────────────────────────────
            val isReady       = state.downloadState is DownloadState.Ready
            val isDownloading = state.downloadState is DownloadState.Downloading
            val isBusy        = state.downloadState is DownloadState.Extracting || isDownloading

            val btnColor by animateColorAsState(
                targetValue   = if (isReady) c.accent else c.surface,
                animationSpec = tween(durationMillis = 250),
                label         = "btnColor"
            )

            val isQuickShare = settings.quickShareMode
            val label = when (state.downloadState) {
                is DownloadState.Extracting  -> "Detecting…"
                is DownloadState.Downloading -> {
                    val p = (state.downloadState as DownloadState.Downloading).progress
                    if (p > 0) "$p%" else "Downloading…"
                }
                is DownloadState.Error -> "Try again"
                else                   -> if (isQuickShare) "Share" else "Download"
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(btnColor)
                    .then(
                        if (isReady || isError)
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication        = ripple(color = if (isReady) c.onAccent else c.textPrimary),
                                onClickLabel      = if (isReady) "Download video" else "Dismiss",
                            ) {
                                if (isError) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    vm.dismissError()
                                } else {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    focusManager.clearFocus()
                                    vm.onDownloadClick()
                                }
                            }
                        else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier    = Modifier.size(22.dp),
                        color       = c.textSecondary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text  = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isReady) c.onAccent else c.textMuted
                    )
                }
            }

            // ── Secondary action buttons (Audio MP3 + Copy Caption) ──────────
            if (settings.showAudioButton || settings.showCopyCaptionButton) {
                Row(
                    modifier              = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (settings.showAudioButton) {
                        val audioEnabled = isReady
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.glassFill)
                                .border(1.dp, c.glassBorder, RoundedCornerShape(14.dp))
                                .then(
                                    if (audioEnabled)
                                        Modifier.clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication        = ripple(color = c.textPrimary),
                                            onClickLabel      = "Download audio as MP3",
                                        ) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            focusManager.clearFocus()
                                            vm.onDownloadAudioClick()
                                        }
                                    else Modifier
                                ),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment     = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint               = if (audioEnabled) c.textPrimary else c.textMuted,
                                modifier           = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text     = if (isQuickShare) "Share MP3" else "Audio MP3",
                                style    = MaterialTheme.typography.labelMedium,
                                color    = if (audioEnabled) c.textPrimary else c.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (settings.showCopyCaptionButton) {
                        val captionEnabled = state.videoInfo != null && !isBusy
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.glassFill)
                                .border(1.dp, c.glassBorder, RoundedCornerShape(14.dp))
                                .then(
                                    if (captionEnabled)
                                        Modifier.clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication        = ripple(color = c.textPrimary),
                                            onClickLabel      = "Copy video caption",
                                        ) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            vm.onCopyCaptionClick()
                                        }
                                    else Modifier
                                ),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment     = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                tint               = if (captionEnabled) c.textPrimary else c.textMuted,
                                modifier           = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text     = "Copy caption",
                                style    = MaterialTheme.typography.labelMedium,
                                color    = if (captionEnabled) c.textPrimary else c.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
