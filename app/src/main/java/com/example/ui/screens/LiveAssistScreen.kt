package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.capture.CaptureStatus
import com.example.capture.CaptureUiSnapshot
import com.example.capture.FrameSource
import com.example.data.model.AnalysisUiState
import com.example.data.model.AppSettings
import com.example.ui.components.AnalysisErrorCard
import com.example.ui.components.AnalysisLoadingCard
import com.example.ui.components.AnalysisResultView
import com.example.ui.components.StatusPill
import com.example.ui.theme.BlockColors

@Composable
fun LiveAssistScreen(
    settings: AppSettings,
    captureState: CaptureUiSnapshot,
    analysisState: AnalysisUiState,
    promptText: String,
    onPromptChange: (String) -> Unit,
    onStartScreenShare: () -> Unit,
    onTogglePause: () -> Unit,
    onStopScreenShare: () -> Unit,
    onPickScreenshot: () -> Unit,
    onAnalyzeNow: (String?) -> Unit,
    onClearPreview: () -> Unit,
    onDismissCaptureError: () -> Unit,
    onToggleAutoAnalyze: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onCopyCode: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isSharing = captureState.status == CaptureStatus.SHARING
    val isPaused = captureState.status == CaptureStatus.PAUSED
    val isAnalyzing = analysisState is AnalysisUiState.Loading
    val hasFrame = captureState.latestFrame != null

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header bar with brand mark and live status pills
            item {
                LiveTopBar(
                    captureStatus = captureState.status,
                    isAnalyzing = isAnalyzing,
                    hasApiKey = settings.hasApiKey,
                    onOpenSettings = onOpenSettings,
                )
            }

            // Missing API Key banner
            item {
                AnimatedVisibility(visible = !settings.hasApiKey) {
                    MissingApiKeyBanner(onOpenSettings = onOpenSettings)
                }
            }

            // Capture error banner
            item {
                val captureError = captureState.lastError
                AnimatedVisibility(visible = !captureError.isNullOrBlank()) {
                    if (!captureError.isNullOrBlank()) {
                        AnalysisErrorCard(
                            message = captureError,
                            isAuthError = false,
                            onOpenSettings = onOpenSettings,
                            onDismiss = onDismissCaptureError,
                        )
                    }
                }
            }

            // Hero or Active Screen Preview Card
            item {
                if (captureState.status == CaptureStatus.IDLE && captureState.latestFrame == null) {
                    HeroOnboardingCard(
                        onStartScreenShare = onStartScreenShare,
                        onPickScreenshot = onPickScreenshot,
                    )
                } else {
                    CapturedFrameCard(
                        captureState = captureState,
                        autoAnalyzeEnabled = settings.autoAnalyzeEnabled,
                        intervalSeconds = settings.captureIntervalSeconds,
                        isAnalyzing = isAnalyzing,
                        onStartScreenShare = onStartScreenShare,
                        onTogglePause = onTogglePause,
                        onStopScreenShare = onStopScreenShare,
                        onPickScreenshot = onPickScreenshot,
                        onAnalyzeNow = { onAnalyzeNow(null) },
                        onClearPreview = onClearPreview,
                        onToggleAutoAnalyze = onToggleAutoAnalyze,
                    )
                }
            }

            // Prompt input + quick block scripting actions
            item {
                PromptComposerCard(
                    promptText = promptText,
                    hasFrame = hasFrame,
                    isAnalyzing = isAnalyzing,
                    platformLabel = settings.blockPlatform.label,
                    onPromptChange = onPromptChange,
                    onQuickPrompt = { quick ->
                        onPromptChange(quick)
                        if (hasFrame && settings.hasApiKey) {
                            onAnalyzeNow(quick)
                        }
                    },
                    onSend = { onAnalyzeNow(null) },
                )
            }

            // Real-time Gemini Block Assistance Output
            item {
                when (analysisState) {
                    is AnalysisUiState.Idle -> {
                        if (hasFrame) {
                            ReadyToAnalyzeCard(
                                hasApiKey = settings.hasApiKey,
                                isSharing = isSharing || isPaused,
                                onAnalyzeNow = { onAnalyzeNow(null) },
                                onOpenSettings = onOpenSettings,
                            )
                        } else {
                            QuickTipsCard()
                        }
                    }

                    is AnalysisUiState.Loading -> {
                        AnalysisLoadingCard(prompt = analysisState.prompt)
                    }

                    is AnalysisUiState.Error -> {
                        AnalysisErrorCard(
                            message = analysisState.message,
                            isAuthError = analysisState.isAuthError,
                            onOpenSettings = onOpenSettings,
                        )
                    }

                    is AnalysisUiState.Success -> {
                        AnalysisResultView(
                            result = analysisState.result,
                            latencyMs = analysisState.latencyMs,
                            modelId = analysisState.modelId,
                            onCopyCode = onCopyCode,
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun LiveTopBar(
    captureStatus: CaptureStatus,
    isAnalyzing: Boolean,
    hasApiKey: Boolean,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_blockpilot_fg),
                contentDescription = stringResource(R.string.cd_app_logo),
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp)),
                contentScale = ContentScale.Crop,
            )
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.app_tagline),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val (statusLabel, statusColor, pulsing) = when {
                isAnalyzing -> Triple(
                    stringResource(R.string.status_analyzing),
                    MaterialTheme.colorScheme.primary,
                    true,
                )
                captureStatus == CaptureStatus.SHARING -> Triple(
                    stringResource(R.string.status_sharing),
                    BlockColors.LiveGreen,
                    true,
                )
                captureStatus == CaptureStatus.PAUSED -> Triple(
                    stringResource(R.string.status_paused),
                    BlockColors.WarningAmber,
                    false,
                )
                else -> Triple(
                    stringResource(R.string.status_idle),
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    false,
                )
            }
            StatusPill(
                label = statusLabel,
                dotColor = statusColor,
                isPulsing = pulsing,
            )
            StatusPill(
                label = if (hasApiKey) {
                    stringResource(R.string.status_key_ready)
                } else {
                    stringResource(R.string.status_key_missing)
                },
                dotColor = if (hasApiKey) BlockColors.LiveGreen else BlockColors.WarningAmber,
                onClick = onOpenSettings,
                modifier = Modifier.testTag("top_key_status_pill"),
            )
        }
    }
}

@Composable
private fun MissingApiKeyBanner(onOpenSettings: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("missing_api_key_banner"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.no_key_banner_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.no_key_banner_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("banner_add_key_button"),
            ) {
                Text(text = stringResource(R.string.nav_settings))
            }
        }
    }
}

@Composable
private fun HeroOnboardingCard(
    onStartScreenShare: () -> Unit,
    onPickScreenshot: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hero_onboarding_card"),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_blockpilot_hero),
                    contentDescription = stringResource(R.string.cd_hero_art),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.25f),
                                    MaterialTheme.colorScheme.surfaceContainer,
                                ),
                            ),
                        ),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.hero_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.hero_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onStartScreenShare,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("start_screen_share_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ScreenShare,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_start_share),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onPickScreenshot,
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("pick_screenshot_button"),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Image,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Image")
                    }
                }
            }
        }
    }
}

@Composable
private fun CapturedFrameCard(
    captureState: CaptureUiSnapshot,
    autoAnalyzeEnabled: Boolean,
    intervalSeconds: Int,
    isAnalyzing: Boolean,
    onStartScreenShare: () -> Unit,
    onTogglePause: () -> Unit,
    onStopScreenShare: () -> Unit,
    onPickScreenshot: () -> Unit,
    onAnalyzeNow: () -> Unit,
    onClearPreview: () -> Unit,
    onToggleAutoAnalyze: (Boolean) -> Unit,
) {
    val isLive = captureState.status != CaptureStatus.IDLE
    val isPaused = captureState.status == CaptureStatus.PAUSED
    val bitmap: Bitmap? = captureState.latestFrame
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("captured_frame_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = BorderStroke(
            1.dp,
            if (captureState.status == CaptureStatus.SHARING) {
                BlockColors.LiveGreen.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (captureState.frameSource == FrameSource.PICKED_IMAGE) {
                            "Picked Screenshot"
                        } else {
                            stringResource(R.string.section_live_preview)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (captureState.frameWidth > 0 && captureState.frameHeight > 0) {
                        Text(
                            text = "${captureState.frameWidth}×${captureState.frameHeight} • Frame #${captureState.frameCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (!isLive && bitmap != null) {
                    IconButton(
                        onClick = onClearPreview,
                        modifier = Modifier.testTag("clear_preview_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.clear_preview),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            if (imageBitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .padding(horizontal = 12.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = stringResource(R.string.cd_captured_frame),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .padding(horizontal = 12.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Waiting for first screen frame…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Action Controls Row
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = onAnalyzeNow,
                        enabled = bitmap != null && !isAnalyzing,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("analyze_frame_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isAnalyzing) "Analyzing…" else stringResource(R.string.action_analyze_now),
                            maxLines = 1,
                        )
                    }

                    if (isLive) {
                        FilledTonalIconButton(
                            onClick = onTogglePause,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pause_resume_capture_button"),
                        ) {
                            Icon(
                                imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = if (isPaused) {
                                    stringResource(R.string.action_resume_share)
                                } else {
                                    stringResource(R.string.action_pause_share)
                                },
                            )
                        }
                        FilledTonalButton(
                            onClick = onStopScreenShare,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("stop_screen_share_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = stringResource(R.string.action_stop_share))
                        }
                    } else {
                        OutlinedButton(
                            onClick = onStartScreenShare,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("start_screen_share_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ScreenShare,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "Share")
                        }
                        FilledTonalIconButton(
                            onClick = onPickScreenshot,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pick_screenshot_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Image,
                                contentDescription = stringResource(R.string.action_pick_screenshot),
                            )
                        }
                    }
                }

                if (isLive) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${stringResource(R.string.auto_analyze_label)} (${intervalSeconds}s)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (autoAnalyzeEnabled) {
                                        "Sends changed frames automatically • ${captureState.autoAnalyzedCount} sent"
                                    } else {
                                        "Manual mode • tap Analyze or use notification button"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = autoAnalyzeEnabled,
                                onCheckedChange = onToggleAutoAnalyze,
                                modifier = Modifier.testTag("auto_analyze_switch"),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PromptComposerCard(
    promptText: String,
    hasFrame: Boolean,
    isAnalyzing: Boolean,
    platformLabel: String,
    onPromptChange: (String) -> Unit,
    onQuickPrompt: (String) -> Unit,
    onSend: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AssistChip(
                    onClick = {
                        onQuickPrompt("Explain every visible block stack step-by-step in simple terms.")
                    },
                    label = { Text(stringResource(R.string.quick_explain)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Lightbulb, null, modifier = Modifier.size(16.dp))
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    modifier = Modifier.testTag("quick_prompt_explain"),
                )
                AssistChip(
                    onClick = {
                        onQuickPrompt("Find bugs, infinite loops, missing event triggers, or wrong variable assignments in these blocks.")
                    },
                    label = { Text(stringResource(R.string.quick_bugs)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.BugReport, null, modifier = Modifier.size(16.dp))
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    modifier = Modifier.testTag("quick_prompt_bugs"),
                )
                AssistChip(
                    onClick = {
                        onQuickPrompt("How can I simplify and optimize these blocks using fewer loops, conditionals, or custom functions?")
                    },
                    label = { Text(stringResource(R.string.quick_optimize)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Speed, null, modifier = Modifier.size(16.dp))
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    modifier = Modifier.testTag("quick_prompt_optimize"),
                )
                AssistChip(
                    onClick = {
                        onQuickPrompt("Translate these blocks into clean, commented equivalent code.")
                    },
                    label = { Text(stringResource(R.string.quick_code)) },
                    leadingIcon = {
                        Icon(Icons.Outlined.Code, null, modifier = Modifier.size(16.dp))
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                    modifier = Modifier.testTag("quick_prompt_code"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = promptText,
                    onValueChange = onPromptChange,
                    placeholder = {
                        Text(
                            text = if (hasFrame) {
                                stringResource(R.string.follow_up_hint)
                            } else {
                                stringResource(R.string.prompt_hint)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    singleLine = true,
                    trailingIcon = {
                        if (promptText.isNotEmpty()) {
                            IconButton(onClick = { onPromptChange("") }) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = stringResource(R.string.cd_clear_prompt),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (hasFrame && !isAnalyzing) onSend()
                        },
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("prompt_input"),
                )

                FilledTonalIconButton(
                    onClick = onSend,
                    enabled = hasFrame && !isAnalyzing,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("send_prompt_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.cd_send_prompt),
                    )
                }
            }

            Text(
                text = "Target mode: $platformLabel • Frame is sent when you tap Analyze or Send.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ReadyToAnalyzeCard(
    hasApiKey: Boolean,
    isSharing: Boolean,
    onAnalyzeNow: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.waiting_for_analysis),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (isSharing) {
                    "Switch to your block scripting app. Use the persistent BlockPilot notification to trigger Analyze at any moment, or tap Analyze Frame above."
                } else {
                    stringResource(R.string.waiting_for_analysis_body)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hasApiKey) {
                FilledTonalButton(onClick = onAnalyzeNow) {
                    Icon(Icons.Filled.AutoAwesome, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_analyze_now))
                }
            } else {
                FilledTonalButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.Key, null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_open_settings))
                }
            }
        }
    }
}

@Composable
private fun QuickTipsCard() {
    val chips = listOf(
        "Events" to BlockColors.Event,
        "Control" to BlockColors.Control,
        "Motion" to BlockColors.Motion,
        "Logic" to BlockColors.Logic,
        "Variables" to BlockColors.Variable,
        "Functions" to BlockColors.Function,
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Real-time block breakdown legend",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                chips.forEach { (label, color) ->
                    StatusPill(label = label, dotColor = color)
                }
            }
            Text(
                text = "Supported visual editors include Scratch, Blockly, MIT App Inventor, MakeCode, and Unreal Blueprints. Every analysis also includes bug checks and optional equivalent code.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
