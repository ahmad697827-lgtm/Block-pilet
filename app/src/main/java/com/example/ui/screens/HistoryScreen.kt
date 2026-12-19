package com.example.ui.screens

import android.graphics.Bitmap
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AnalysisHistoryEntity
import com.example.data.model.BlockAnalysisResult
import com.example.ui.components.AnalysisResultView
import com.example.ui.theme.BlockColors
import com.example.ui.viewmodel.HistoryFilter

@Composable
fun HistoryScreen(
    entries: List<AnalysisHistoryEntity>,
    searchQuery: String,
    activeFilter: HistoryFilter,
    selectedEntryId: Long?,
    onSearchChange: (String) -> Unit,
    onFilterChange: (HistoryFilter) -> Unit,
    onSelectEntry: (Long?) -> Unit,
    parseResult: (String) -> BlockAnalysisResult,
    loadThumbnail: suspend (String?) -> Bitmap?,
    onInspectInLive: (AnalysisHistoryEntity) -> Unit,
    onDeleteEntry: (AnalysisHistoryEntity) -> Unit,
    onCopyCode: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val filteredEntries by remember(entries, searchQuery, activeFilter) {
        derivedStateOf {
            val q = searchQuery.trim().lowercase()
            entries.filter { entry ->
                val filterMatch = when (activeFilter) {
                    HistoryFilter.ALL -> true
                    HistoryFilter.BUGS -> entry.issueCount > 0
                    HistoryFilter.CLEAN -> entry.issueCount == 0
                }
                val searchMatch = q.isEmpty() ||
                    entry.headline.lowercase().contains(q) ||
                    entry.platform.lowercase().contains(q) ||
                    entry.summary.lowercase().contains(q) ||
                    entry.prompt.lowercase().contains(q)
                filterMatch && searchMatch
            }
        }
    }

    val selectedEntry = remember(entries, selectedEntryId) {
        entries.firstOrNull { it.id == selectedEntryId }
    }

    var pendingDelete by remember { mutableStateOf<AnalysisHistoryEntity?>(null) }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.history_delete_confirm_title)) },
            text = { Text(stringResource(R.string.history_delete_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteEntry(target)
                        pendingDelete = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.history_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.settings_cancel))
                }
            },
        )
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isTwoPane = maxWidth >= 720.dp

        if (isTwoPane) {
            Row(modifier = Modifier.fillMaxSize()) {
                HistoryListPane(
                    entries = filteredEntries,
                    allCount = entries.size,
                    searchQuery = searchQuery,
                    activeFilter = activeFilter,
                    selectedId = selectedEntry?.id,
                    onSearchChange = onSearchChange,
                    onFilterChange = onFilterChange,
                    onSelectEntry = { onSelectEntry(it.id) },
                    onDeleteRequest = { pendingDelete = it },
                    loadThumbnail = loadThumbnail,
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight(),
                )
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(
                    modifier = Modifier
                        .weight(0.58f)
                        .fillMaxHeight(),
                ) {
                    val detailEntry = selectedEntry ?: filteredEntries.firstOrNull()
                    if (detailEntry != null) {
                        HistoryDetailPane(
                            entry = detailEntry,
                            showBackButton = false,
                            onBack = { onSelectEntry(null) },
                            parseResult = parseResult,
                            loadThumbnail = loadThumbnail,
                            onInspectInLive = { onInspectInLive(detailEntry) },
                            onDeleteRequest = { pendingDelete = detailEntry },
                            onCopyCode = onCopyCode,
                        )
                    } else {
                        HistoryEmptyState()
                    }
                }
            }
        } else {
            if (selectedEntry != null) {
                BackHandler { onSelectEntry(null) }
                HistoryDetailPane(
                    entry = selectedEntry,
                    showBackButton = true,
                    onBack = { onSelectEntry(null) },
                    parseResult = parseResult,
                    loadThumbnail = loadThumbnail,
                    onInspectInLive = { onInspectInLive(selectedEntry) },
                    onDeleteRequest = { pendingDelete = selectedEntry },
                    onCopyCode = onCopyCode,
                )
            } else {
                HistoryListPane(
                    entries = filteredEntries,
                    allCount = entries.size,
                    searchQuery = searchQuery,
                    activeFilter = activeFilter,
                    selectedId = null,
                    onSearchChange = onSearchChange,
                    onFilterChange = onFilterChange,
                    onSelectEntry = { onSelectEntry(it.id) },
                    onDeleteRequest = { pendingDelete = it },
                    loadThumbnail = loadThumbnail,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun HistoryListPane(
    entries: List<AnalysisHistoryEntity>,
    allCount: Int,
    searchQuery: String,
    activeFilter: HistoryFilter,
    selectedId: Long?,
    onSearchChange: (String) -> Unit,
    onFilterChange: (HistoryFilter) -> Unit,
    onSelectEntry: (AnalysisHistoryEntity) -> Unit,
    onDeleteRequest: (AnalysisHistoryEntity) -> Unit,
    loadThumbnail: suspend (String?) -> Bitmap?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.history_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    text = "$allCount saved",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        if (allCount > 0) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text(stringResource(R.string.history_search_hint)) },
                leadingIcon = {
                    Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_search_input"),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HistoryFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { onFilterChange(filter) },
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("history_filter_${filter.name.lowercase()}"),
                    )
                }
            }
        }

        if (entries.isEmpty()) {
            HistoryEmptyState(
                isFiltered = allCount > 0,
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                items(items = entries, key = { it.id }) { entry ->
                    HistoryEntryCard(
                        entry = entry,
                        isSelected = entry.id == selectedId,
                        loadThumbnail = loadThumbnail,
                        onClick = { onSelectEntry(entry) },
                        onDelete = { onDeleteRequest(entry) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryEntryCard(
    entry: AnalysisHistoryEntity,
    isSelected: Boolean,
    loadThumbnail: suspend (String?) -> Bitmap?,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    var thumbnail by remember(entry.thumbnailPath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(entry.thumbnailPath) {
        thumbnail = loadThumbnail(entry.thumbnailPath)
    }

    val relativeTime = remember(entry.timestampMs) {
        DateUtils.getRelativeTimeSpanString(
            entry.timestampMs,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
        ).toString()
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("history_item_${entry.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
        ),
        border = BorderStroke(
            1.dp,
            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = thumbnail
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = entry.headline,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Text(
                        text = entry.platform.take(2).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = entry.platform,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (entry.issueCount > 0) {
                        val badgeColor = if (entry.hasHighSeverityIssue) BlockColors.CriticalRose else BlockColors.WarningAmber
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = badgeColor.copy(alpha = 0.16f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.BugReport,
                                    contentDescription = null,
                                    tint = badgeColor,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = "${entry.issueCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor,
                                )
                            }
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = BlockColors.LiveGreen,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Text(
                    text = entry.headline,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = relativeTime,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("history_delete_${entry.id}"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_entry),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun HistoryDetailPane(
    entry: AnalysisHistoryEntity,
    showBackButton: Boolean,
    onBack: () -> Unit,
    parseResult: (String) -> BlockAnalysisResult,
    loadThumbnail: suspend (String?) -> Bitmap?,
    onInspectInLive: () -> Unit,
    onDeleteRequest: () -> Unit,
    onCopyCode: (String) -> Unit,
) {
    val parsed = remember(entry.rawJson) { parseResult(entry.rawJson) }
    var thumbnail by remember(entry.thumbnailPath) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(entry.thumbnailPath) {
        thumbnail = loadThumbnail(entry.thumbnailPath)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                if (showBackButton) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("history_detail_back")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                }
                Text(
                    text = entry.headline,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDeleteRequest) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_entry),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }

        val bmp = thumbnail
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = entry.headline,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(MaterialTheme.colorScheme.background),
                contentScale = ContentScale.Fit,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onInspectInLive,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("history_inspect_live_button"),
            ) {
                Icon(Icons.Outlined.OpenInNew, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.history_load_live))
            }
            OutlinedButton(
                onClick = onDeleteRequest,
                modifier = Modifier.height(48.dp),
            ) {
                Text(stringResource(R.string.history_delete))
            }
        }

        if (entry.prompt.isNotBlank()) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Prompt: ${entry.prompt}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        AnalysisResultView(
            result = parsed,
            latencyMs = 0L,
            modelId = entry.modelId,
            onCopyCode = onCopyCode,
        )
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun HistoryEmptyState(
    isFiltered: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_history_empty),
            contentDescription = stringResource(R.string.cd_history_empty),
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .aspectRatio(4f / 3f)
                .clip(MaterialTheme.shapes.large),
            contentScale = ContentScale.Crop,
        )
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = if (isFiltered) "No matching analyses" else stringResource(R.string.history_empty_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isFiltered) {
                "Try clearing your search or switching the filter chip."
            } else {
                stringResource(R.string.history_empty_body)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
