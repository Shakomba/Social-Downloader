package com.socialdownloader.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import com.socialdownloader.extractors.Platform
import com.socialdownloader.ui.theme.AppColors
import com.socialdownloader.ui.theme.LocalAppColors
import com.socialdownloader.utils.SettingsPrefs

@Composable
fun SettingsScreen(vm: SettingsViewModel, onBack: () -> Unit) {
    BackHandler { onBack() }

    val state  by vm.state.collectAsState()
    val c      = LocalAppColors.current
    val haptic = LocalHapticFeedback.current

    val globalPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { vm.setGlobalPath(it) }
    }
    val igPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { vm.setPlatformPath(Platform.INSTAGRAM, it) }
    }
    val fbPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { vm.setPlatformPath(Platform.FACEBOOK, it) }
    }
    val ttPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { vm.setPlatformPath(Platform.TIKTOK, it) }
    }
    val xPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { vm.setPlatformPath(Platform.X, it) }
    }
    val redditPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { vm.setPlatformPath(Platform.REDDIT, it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .systemBarsPadding()
    ) {
        // ── Top bar ──────────────────────────────────────────────────────────
        Row(
            modifier          = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onBack()
            }) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint               = c.textPrimary
                )
            }
            Text(
                "Settings",
                style    = MaterialTheme.typography.titleLarge,
                color    = c.textPrimary,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        // ── Scrollable content ────────────────────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            // ── Appearance ───────────────────────────────────────────────────
            SectionLabel("APPEARANCE", c)

            SettingsCard(c) {
                Row(
                    modifier              = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Theme", style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
                    ThemeSegmented(state.theme, c, haptic) { vm.setTheme(it) }
                }
            }

            Spacer(Modifier.height(8.dp))

            // ── Mode ─────────────────────────────────────────────────────────
            SectionLabel("MODE", c)

            SettingsCard(c) {
                Row(
                    modifier              = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                        Text(
                            "Quick share mode",
                            style = MaterialTheme.typography.bodyLarge,
                            color = c.textPrimary
                        )
                        Text(
                            "Share videos & MP3s without saving; deletes temp file after sharing",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary
                        )
                    }
                    Switch(
                        checked         = state.quickShareMode,
                        onCheckedChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            vm.setQuickShareMode(it)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor   = c.onAccent,
                            checkedTrackColor   = c.accent,
                            uncheckedThumbColor = c.textSecondary,
                            uncheckedTrackColor = c.surface,
                        )
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // ── Buttons ──────────────────────────────────────────────────────
            SectionLabel("BUTTONS", c)

            SettingsCard(c) {
                Column {
                    Row(
                        modifier              = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment     = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                            Text(
                                "Audio (MP3) button",
                                style = MaterialTheme.typography.bodyLarge,
                                color = c.textPrimary
                            )
                            Text(
                                "Show button to download audio only",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary
                            )
                        }
                        Switch(
                            checked         = state.showAudioButton,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.setShowAudioButton(it)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor   = c.onAccent,
                                checkedTrackColor   = c.accent,
                                uncheckedThumbColor = c.textSecondary,
                                uncheckedTrackColor = c.surface,
                            )
                        )
                    }

                    HorizontalDivider(color = c.glassBorder)

                    Row(
                        modifier              = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment     = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                            Text(
                                "Copy caption button",
                                style = MaterialTheme.typography.bodyLarge,
                                color = c.textPrimary
                            )
                            Text(
                                "Show button to copy the video caption",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary
                            )
                        }
                        Switch(
                            checked         = state.showCopyCaptionButton,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.setShowCopyCaptionButton(it)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor   = c.onAccent,
                                checkedTrackColor   = c.accent,
                                uncheckedThumbColor = c.textSecondary,
                                uncheckedTrackColor = c.surface,
                            )
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // ── Downloads ────────────────────────────────────────────────────
            SectionLabel("DOWNLOADS", c)

            SettingsCard(c) {
                Column {
                    // Global toggle row
                    Row(
                        modifier              = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment     = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                            Text(
                                "Same folder for all",
                                style = MaterialTheme.typography.bodyLarge,
                                color = c.textPrimary
                            )
                            Text(
                                "Use one destination for every platform",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary
                            )
                        }
                        Switch(
                            checked         = state.useGlobalPath,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.setUseGlobalPath(it)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor   = c.onAccent,
                                checkedTrackColor   = c.accent,
                                uncheckedThumbColor = c.textSecondary,
                                uncheckedTrackColor = c.surface,
                            )
                        )
                    }

                    HorizontalDivider(color = c.glassBorder)

                    // Path rows — clip=false so fadeIn drives text appearance, not the clip edge
                    AnimatedContent(
                        targetState  = state.useGlobalPath,
                        transitionSpec = {
                            (expandVertically(tween(220), clip = false) + fadeIn(tween(200))) togetherWith
                            (shrinkVertically(tween(180), clip = false) + fadeOut(tween(140)))
                        },
                        label = "pathRows"
                    ) { global ->
                        if (global) {
                            FolderRow(
                                label   = "All platforms",
                                uriStr  = state.globalPath,
                                c       = c,
                                haptic  = haptic,
                                onClick = { globalPicker.launch(state.globalPath?.let { Uri.parse(it) }) }
                            )
                        } else {
                            Column {
                                FolderRow(
                                    label   = "Instagram",
                                    uriStr  = state.instagramPath,
                                    c       = c,
                                    haptic  = haptic,
                                    onClick = { igPicker.launch(state.instagramPath?.let { Uri.parse(it) }) }
                                )
                                HorizontalDivider(color = c.glassBorder)
                                FolderRow(
                                    label   = "Facebook",
                                    uriStr  = state.facebookPath,
                                    c       = c,
                                    haptic  = haptic,
                                    onClick = { fbPicker.launch(state.facebookPath?.let { Uri.parse(it) }) }
                                )
                                HorizontalDivider(color = c.glassBorder)
                                FolderRow(
                                    label   = "TikTok",
                                    uriStr  = state.tiktokPath,
                                    c       = c,
                                    haptic  = haptic,
                                    onClick = { ttPicker.launch(state.tiktokPath?.let { Uri.parse(it) }) }
                                )
                                HorizontalDivider(color = c.glassBorder)
                                FolderRow(
                                    label   = "X",
                                    uriStr  = state.xPath,
                                    c       = c,
                                    haptic  = haptic,
                                    onClick = { xPicker.launch(state.xPath?.let { Uri.parse(it) }) }
                                )
                                HorizontalDivider(color = c.glassBorder)
                                FolderRow(
                                    label   = "Reddit",
                                    uriStr  = state.redditPath,
                                    c       = c,
                                    haptic  = haptic,
                                    onClick = { redditPicker.launch(state.redditPath?.let { Uri.parse(it) }) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── Helpers ───────────────────────────────────────────────────────────────────

@Composable
private fun SectionLabel(text: String, c: AppColors) {
    Text(
        text,
        style    = MaterialTheme.typography.labelSmall,
        color    = c.textMuted,
        modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
    )
}

@Composable
private fun SettingsCard(c: AppColors, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.glassFill, RoundedCornerShape(14.dp))
            .border(1.dp, c.glassBorder, RoundedCornerShape(14.dp)),
        content = content
    )
}

@Composable
private fun ThemeSegmented(
    selected : String,
    c        : AppColors,
    haptic   : HapticFeedback,
    onSelect : (String) -> Unit,
) {
    val options = listOf(
        SettingsPrefs.THEME_SYSTEM to "Auto",
        SettingsPrefs.THEME_LIGHT  to "Light",
        SettingsPrefs.THEME_DARK   to "Dark",
    )
    Row(
        modifier              = Modifier
            .background(c.surface, RoundedCornerShape(10.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        options.forEach { (key, label) ->
            val active = selected == key
            val bg by animateColorAsState(
                targetValue   = if (active) c.accent else Color.Transparent,
                animationSpec = tween(200),
                label         = "seg_bg_$key"
            )
            val textColor by animateColorAsState(
                targetValue   = if (active) c.onAccent else c.textSecondary,
                animationSpec = tween(200),
                label         = "seg_txt_$key"
            )
            Text(
                text     = label,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(bg)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication        = ripple(color = c.textPrimary)
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(key)
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                style    = MaterialTheme.typography.labelMedium,
                color    = textColor
            )
        }
    }
}

@Composable
private fun FolderRow(
    label  : String,
    uriStr : String?,
    c      : AppColors,
    haptic : HapticFeedback,
    onClick: () -> Unit,
) {
    val displayName = uriStr?.let { safFolderName(it) } ?: "Default (Downloads)"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication        = ripple(color = c.textPrimary)
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = c.textPrimary)
            Text(
                displayName,
                style    = MaterialTheme.typography.bodySmall,
                color    = c.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint               = c.textMuted
        )
    }
}

/** Extract a readable folder name from a SAF tree URI string. */
private fun safFolderName(uriString: String): String = try {
    val decoded = Uri.decode(uriString)
    // SAF URIs: "...tree/primary:Download/MyFolder" → "MyFolder"
    val afterColon = decoded.substringAfterLast(':')
    val parts = afterColon.split('/').filter { it.isNotEmpty() }
    parts.lastOrNull() ?: "Selected folder"
} catch (_: Exception) {
    "Selected folder"
}
