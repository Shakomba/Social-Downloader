package com.socialdownloader.ui

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.socialdownloader.extractors.Platform
import com.socialdownloader.ui.theme.LocalAppColors

@Composable
fun MainScreen(vm: DownloadViewModel = viewModel()) {
    val state        by vm.uiState.collectAsState()
    val focusManager = LocalFocusManager.current
    val context      = LocalContext.current
    val c            = LocalAppColors.current

    // Instagram login launcher — auto-retries extraction on success
    val igLoginLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) vm.retryExtraction()
    }

    // ── Clipboard: use window-focus change, not ON_RESUME ────────────────────
    // Android 10+: clipboard.primaryClip returns null unless the window is focused.
    // ON_RESUME fires before window focus is granted, so we must wait for focus.
    val view = LocalView.current
    DisposableEffect(view) {
        val listener = android.view.ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus) vm.checkClipboard()
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        if (view.hasWindowFocus()) vm.checkClipboard()
        onDispose { view.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .systemBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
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
                animationSpec = tween(250),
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
                        IconButton(onClick = vm::checkClipboard) {
                            Icon(
                                Icons.Rounded.ContentPaste,
                                contentDescription = "Paste",
                                tint               = c.textSecondary
                            )
                        }
                    } else {
                        IconButton(onClick = vm::onClearUrl) {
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
                val needsIgLogin = errorMsg == "INSTAGRAM_LOGIN_REQUIRED" ||
                    state.detectedPlatform == Platform.INSTAGRAM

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
                        onClick  = {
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

            // ── Video preview (appears once detection succeeds) ───────────────
            AnimatedVisibility(
                visible = state.videoInfo != null,
                enter   = fadeIn() + expandVertically(),
                exit    = fadeOut() + shrinkVertically()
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
            val isSuccess     = state.downloadState is DownloadState.Success
            val isBusy        = state.downloadState is DownloadState.Extracting || isDownloading

            val btnColor = when {
                isSuccess -> c.success
                isReady   -> c.accent
                else      -> c.surface
            }

            val label = when (state.downloadState) {
                is DownloadState.Extracting  -> "Detecting…"
                is DownloadState.Downloading -> {
                    val p = (state.downloadState as DownloadState.Downloading).progress
                    if (p > 0) "$p%" else "Downloading…"
                }
                is DownloadState.Success     -> "Saved!"
                is DownloadState.Error       -> "Try again"
                else                         -> "Download"
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(btnColor)
                    .then(
                        if (isReady || isError)
                            Modifier.clickable {
                                if (isError) vm.dismissError()
                                else { focusManager.clearFocus(); vm.onDownloadClick() }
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
                        color = when {
                            isSuccess -> Color.White
                            isReady   -> c.onAccent
                            else      -> c.textMuted
                        }
                    )
                }
            }
        }
    }
}
