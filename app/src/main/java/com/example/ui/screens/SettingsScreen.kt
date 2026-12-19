package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.ScreenShare
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.BlockPlatform
import com.example.data.model.CaptureQuality
import com.example.data.model.GeminiModel
import com.example.data.model.KeyTestState
import com.example.ui.components.StatusPill
import com.example.ui.theme.BlockColors
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ThemeMode
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: AppSettings,
    keyTestState: KeyTestState,
    notificationsGranted: Boolean,
    onSaveApiKey: (String) -> Unit,
    onTestApiKey: (String?) -> Unit,
    onRemoveApiKey: () -> Unit,
    onSelectModel: (GeminiModel) -> Unit,
    onSelectPlatform: (BlockPlatform) -> Unit,
    onIntervalChange: (Int) -> Unit,
    onQualityChange: (CaptureQuality) -> Unit,
    onSkipUnchangedChange: (Boolean) -> Unit,
    onSaveHistoryChange: (Boolean) -> Unit,
    onClearHistory: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    var keyDraft by remember { mutableStateOf("") }
    // Default to visible plain text so Android shows Paste on long-press instead of Password Autofill.
    var showKeyText by remember { mutableStateOf(true) }
    var showRemoveConfirm by remember { mutableStateOf(false) }
    var showClearHistoryConfirm by remember { mutableStateOf(false) }

    fun pasteFromClipboard() {
        val pasted = readClipboardText(context)
        if (pasted.isNotEmpty()) {
            keyDraft = pasted
            onShowMessage("API key pasted from clipboard.")
        } else {
            onShowMessage("Clipboard is empty. Copy your Gemini API key first.")
        }
    }

    if (showRemoveConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveConfirm = false },
            title = { Text(stringResource(R.string.settings_remove_confirm_title)) },
            text = { Text(stringResource(R.string.settings_remove_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveApiKey()
                        keyDraft = ""
                        showRemoveConfirm = false
                    },
                ) {
                    Text(
                        text = stringResource(R.string.settings_confirm_remove),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveConfirm = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    if (showClearHistoryConfirm) {
        AlertDialog(
            onDismissRequest = { showClearHistoryConfirm = false },
            title = { Text(stringResource(R.string.settings_clear_history_confirm_title)) },
            text = { Text(stringResource(R.string.settings_clear_history_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearHistory()
                        showClearHistoryConfirm = false
                    },
                ) {
                    Text(
                        text = "Clear All",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryConfirm = false }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            // Gemini API Key Vault Card
            item {
                SettingsSectionCard(
                    icon = Icons.Outlined.Key,
                    title = stringResource(R.string.settings_section_api),
                    badge = {
                        StatusPill(
                            label = when {
                                settings.isUsingBuiltInKey -> "Built-in Secret"
                                settings.hasApiKey -> stringResource(R.string.settings_key_status_encrypted)
                                else -> stringResource(R.string.settings_key_status_empty)
                            },
                            dotColor = if (settings.hasApiKey) BlockColors.LiveGreen else BlockColors.WarningAmber,
                        )
                    },
                ) {
                    if (settings.hasApiKey && !settings.maskedApiKey.isNullOrBlank()) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = BlockColors.LiveGreen.copy(alpha = 0.09f),
                            border = BorderStroke(1.dp, BlockColors.LiveGreen.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = BlockColors.LiveGreen,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (settings.isUsingBuiltInKey) {
                                            "Active built-in key (AI Studio Secrets)"
                                        } else {
                                            "Active custom key (encrypted)"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = settings.maskedApiKey,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                if (!settings.isUsingBuiltInKey) {
                                    TextButton(
                                        onClick = { showRemoveConfirm = true },
                                        modifier = Modifier.testTag("remove_api_key_button"),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_remove_key),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = keyDraft,
                        onValueChange = { updated ->
                            keyDraft = updated.replace("\n", "").replace("\r", "")
                        },
                        label = {
                            Text(
                                if (settings.hasApiKey) "Replace Gemini API Key"
                                else stringResource(R.string.settings_api_key_label),
                            )
                        },
                        placeholder = { Text(stringResource(R.string.settings_api_key_placeholder)) },
                        singleLine = false,
                        maxLines = 3,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Done,
                        ),
                        visualTransformation = if (showKeyText) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                        ),
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (keyDraft.isNotEmpty()) {
                                    IconButton(
                                        onClick = { keyDraft = "" },
                                        modifier = Modifier.testTag("clear_api_key_input_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Clear API key input",
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { showKeyText = !showKeyText },
                                    modifier = Modifier.testTag("toggle_key_visibility_button"),
                                ) {
                                    Icon(
                                        imageVector = if (showKeyText) {
                                            Icons.Outlined.VisibilityOff
                                        } else {
                                            Icons.Outlined.Visibility
                                        },
                                        contentDescription = stringResource(R.string.cd_toggle_key_visibility),
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_key_input"),
                    )

                    FilledTonalButton(
                        onClick = { pasteFromClipboard() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("paste_api_key_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ContentPaste,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = "Paste API Key from Clipboard")
                    }

                    Text(
                        text = stringResource(R.string.settings_api_key_helper),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                val trimmed = keyDraft.trim()
                                onSaveApiKey(trimmed)
                                if (trimmed.isNotEmpty()) keyDraft = ""
                            },
                            enabled = keyDraft.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_api_key_button"),
                        ) {
                            Text(stringResource(R.string.settings_save_key))
                        }
                        OutlinedButton(
                            onClick = {
                                val candidate = keyDraft.trim().takeIf { it.isNotEmpty() }
                                onTestApiKey(candidate)
                            },
                            enabled = (settings.hasApiKey || keyDraft.isNotBlank()) &&
                                keyTestState !is KeyTestState.Testing,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("test_api_key_button"),
                        ) {
                            if (keyTestState is KeyTestState.Testing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Testing…")
                            } else {
                                Text(stringResource(R.string.settings_test_key))
                            }
                        }
                    }

                    // Live test result feedback
                    when (keyTestState) {
                        is KeyTestState.Success -> {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = BlockColors.LiveGreen.copy(alpha = 0.12f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("key_test_success"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.CheckCircle,
                                        contentDescription = null,
                                        tint = BlockColors.LiveGreen,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "Connected to ${keyTestState.modelName} (${keyTestState.latencyMs}ms)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }

                        is KeyTestState.Failure -> {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("key_test_failure"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = keyTestState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                            }
                        }

                        else -> Unit
                    }

                    TextButton(
                        onClick = {
                            val intent = Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://aistudio.google.com/apikey"),
                            )
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = Modifier.testTag("get_api_key_link"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_get_key))
                    }
                }
            }

            // Model & Environment Card
            item {
                SettingsSectionCard(
                    icon = Icons.Outlined.Psychology,
                    title = stringResource(R.string.settings_section_model),
                ) {
                    Text(
                        text = stringResource(R.string.settings_model_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        GeminiModel.entries.forEach { model ->
                            val selected = settings.selectedModel == model
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectModel(model) }
                                    .testTag("model_option_${model.modelId}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(
                                        selected = selected,
                                        onClick = { onSelectModel(model) },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = model.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = model.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = stringResource(R.string.settings_environment_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BlockPlatform.entries.forEach { platform ->
                            FilterChip(
                                selected = settings.blockPlatform == platform,
                                onClick = { onSelectPlatform(platform) },
                                label = { Text(platform.label) },
                                modifier = Modifier.testTag("platform_chip_${platform.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            // Screen Capture Settings Card
            item {
                SettingsSectionCard(
                    icon = Icons.Outlined.ScreenShare,
                    title = stringResource(R.string.settings_section_capture),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_interval_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = "${settings.captureIntervalSeconds}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Slider(
                        value = settings.captureIntervalSeconds.toFloat(),
                        onValueChange = { onIntervalChange(it.roundToInt()) },
                        valueRange = 2f..15f,
                        steps = 12,
                        modifier = Modifier.testTag("capture_interval_slider"),
                    )

                    Text(
                        text = stringResource(R.string.settings_quality_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CaptureQuality.entries.forEach { quality ->
                            FilterChip(
                                selected = settings.captureQuality == quality,
                                onClick = { onQualityChange(quality) },
                                label = { Text(quality.label) },
                                modifier = Modifier.testTag("quality_chip_${quality.name.lowercase()}"),
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingsToggleRow(
                        title = stringResource(R.string.settings_skip_unchanged),
                        subtitle = stringResource(R.string.settings_skip_unchanged_desc),
                        checked = settings.skipUnchangedFrames,
                        onCheckedChange = onSkipUnchangedChange,
                        testTag = "skip_unchanged_switch",
                    )

                    SettingsToggleRow(
                        title = stringResource(R.string.settings_save_history),
                        subtitle = stringResource(R.string.settings_save_history_desc),
                        checked = settings.saveHistory,
                        onCheckedChange = onSaveHistoryChange,
                        testTag = "save_history_switch",
                    )

                    OutlinedButton(
                        onClick = { showClearHistoryConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("clear_history_button"),
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.settings_clear_history))
                    }
                }
            }

            // Live Notification Controls Card
            item {
                SettingsSectionCard(
                    icon = Icons.Outlined.NotificationsActive,
                    title = stringResource(R.string.settings_section_notifications),
                ) {
                    Text(
                        text = stringResource(R.string.settings_notifications_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
                        OutlinedButton(
                            onClick = onRequestNotificationPermission,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("grant_notifications_button"),
                        ) {
                            Text(stringResource(R.string.settings_enable_notifications))
                        }
                    } else {
                        StatusPill(
                            label = stringResource(R.string.settings_notifications_enabled),
                            dotColor = BlockColors.LiveGreen,
                        )
                    }
                }
            }

            // Appearance Card
            item {
                SettingsSectionCard(
                    icon = Icons.Outlined.Palette,
                    title = stringResource(R.string.settings_section_appearance),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}"),
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    badge: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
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
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                badge?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

private fun readClipboardText(context: Context): String {
    return runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return ""
        val clip = clipboard.primaryClip ?: return ""
        if (clip.itemCount == 0) return ""
        val rawText = buildString {
            for (index in 0 until clip.itemCount) {
                val coerced = clip.getItemAt(index)?.coerceToText(context)?.toString().orEmpty()
                if (coerced.isNotBlank()) {
                    append(coerced)
                    break
                }
            }
        }
        rawText
            .trim()
            .removePrefix("GEMINI_API_KEY=")
            .trim()
            .trim('"', '\'')
            .replace("\r", "")
            .replace("\n", "")
            .trim()
    }.getOrDefault("")
}

