package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FileSourceType
import com.example.data.model.RecoveryCategory
import com.example.data.model.RestoreProgress
import com.example.data.model.RestoreStatus
import com.example.data.model.ScannedFile
import com.example.data.model.SortOption
import com.example.data.preview.LocalPreviewLoader
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FilePreviewDialog
import com.example.ui.components.LocalThumbnailBox
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalUtilityColors
import com.example.ui.util.Formatters

@Composable
fun FilesScreen(
    allFiles: List<ScannedFile>,
    filteredFiles: List<ScannedFile>,
    selectedIds: Set<String>,
    activeCategory: RecoveryCategory?,
    activeSource: FileSourceType?,
    searchQuery: String,
    sortOption: SortOption,
    isGridView: Boolean,
    restoreProgress: RestoreProgress,
    previewLoader: LocalPreviewLoader,
    onCategoryChange: (RecoveryCategory?) -> Unit,
    onSourceChange: (FileSourceType?) -> Unit,
    onSearchChange: (String) -> Unit,
    onSortChange: (SortOption) -> Unit,
    onToggleGridView: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onRestoreSelected: () -> Unit,
    onUntrashSingle: (ScannedFile) -> Unit,
    onExportSingle: (ScannedFile) -> Unit,
    onOpenExternal: (ScannedFile) -> Unit,
    onGoToScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    var previewFile by remember { mutableStateOf<ScannedFile?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedIds.isNotEmpty() || previewFile != null) {
        if (previewFile != null) {
            previewFile = null
        } else {
            onClearSelection()
        }
    }

    val categoryCounts = remember(allFiles) {
        val map = mutableMapOf<RecoveryCategory, Int>()
        for (f in allFiles) {
            map[f.category] = (map[f.category] ?: 0) + 1
        }
        map
    }

    val activeSourcesPresent = remember(allFiles) {
        allFiles.map { it.sourceType }.distinct().sortedBy { it.ordinal }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Modern rounded pill search bar + sort/view actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = stringResource(R.string.cd_search),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.files_search_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("files_search_input")
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.cd_clear_search),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                ) {
                    IconButton(
                        onClick = { showSortMenu = true },
                        modifier = Modifier.testTag("files_sort_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Sort,
                            contentDescription = "Sort",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        SortOption.entries.forEach { opt ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (opt == sortOption) "✓  ${opt.label}" else opt.label,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                },
                                onClick = {
                                    onSortChange(opt)
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                ) {
                    IconButton(
                        onClick = onToggleGridView,
                        modifier = Modifier.testTag("files_toggle_view_button")
                    ) {
                        Icon(
                            imageVector = if (isGridView) Icons.AutoMirrored.Outlined.FormatListBulleted else Icons.Outlined.GridView,
                            contentDescription = stringResource(R.string.cd_toggle_view),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Modern rounded category filter pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterPill(
                    label = "All · ${allFiles.size}",
                    selected = activeCategory == null,
                    onClick = { onCategoryChange(null) },
                    testTag = "filter_cat_all"
                )
                RecoveryCategory.entries.forEach { cat ->
                    val count = categoryCounts[cat] ?: 0
                    FilterPill(
                        label = "${cat.label} · $count",
                        selected = activeCategory == cat,
                        onClick = { onCategoryChange(cat) },
                        testTag = "filter_cat_${cat.key.lowercase()}"
                    )
                }
            }

            if (activeSourcesPresent.size > 1) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SourceChip(
                        label = stringResource(R.string.files_source_all),
                        selected = activeSource == null,
                        onClick = { onSourceChange(null) }
                    )
                    activeSourcesPresent.forEach { src ->
                        SourceChip(
                            label = src.shortLabel,
                            selected = activeSource == src,
                            onClick = { onSourceChange(if (activeSource == src) null else src) }
                        )
                    }
                }
            }

            if (restoreProgress.isRestoring) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.files_restoring,
                            restoreProgress.currentIndex,
                            restoreProgress.totalCount
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val pct = if (restoreProgress.totalCount > 0) {
                        restoreProgress.currentIndex.toFloat() / restoreProgress.totalCount.toFloat()
                    } else 0f
                    LinearProgressIndicator(
                        progress = { pct },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (filteredFiles.isEmpty()) {
                EmptyStatePanel(
                    icon = Icons.Outlined.FolderOpen,
                    title = stringResource(R.string.files_empty_title),
                    subtitle = stringResource(R.string.files_empty_subtitle),
                    actionLabel = if (allFiles.isEmpty()) "Go to Scan" else null,
                    onAction = if (allFiles.isEmpty()) onGoToScan else null
                )
            } else if (isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 152.dp),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = if (selectedIds.isNotEmpty()) 96.dp else 20.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = filteredFiles,
                        key = { it.id },
                        contentType = { "grid_file" }
                    ) { file ->
                        ModernFileGridCard(
                            file = file,
                            selected = file.id in selectedIds,
                            previewLoader = previewLoader,
                            onOpen = { previewFile = file },
                            onToggleSelect = { onToggleSelect(file.id) }
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 4.dp,
                        bottom = if (selectedIds.isNotEmpty()) 96.dp else 20.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = filteredFiles,
                        key = { it.id },
                        contentType = { "list_file" }
                    ) { file ->
                        ModernFileRowCard(
                            file = file,
                            selected = file.id in selectedIds,
                            previewLoader = previewLoader,
                            onOpen = { previewFile = file },
                            onToggleSelect = { onToggleSelect(file.id) }
                        )
                    }
                }
            }
        }

        // Animated floating batch-restore dock
        AnimatedVisibility(
            visible = selectedIds.isNotEmpty(),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.onBackground,
                tonalElevation = 0.dp,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onSelectAll,
                        modifier = Modifier.testTag("files_select_all_button")
                    ) {
                        Text(stringResource(R.string.files_select_all), color = MaterialTheme.colorScheme.background)
                    }
                    TextButton(
                        onClick = onClearSelection,
                        modifier = Modifier.testTag("files_clear_selection_button")
                    ) {
                        Text(
                            stringResource(R.string.files_clear_selection),
                            color = MaterialTheme.colorScheme.background.copy(alpha = 0.78f)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Button(
                        onClick = onRestoreSelected,
                        enabled = !restoreProgress.isRestoring,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("files_restore_selected_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Restore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.files_restore_selected, selectedIds.size))
                    }
                }
            }
        }
    }

    val open = previewFile?.let { latest ->
        allFiles.firstOrNull { it.id == latest.id } ?: latest
    }
    if (open != null) {
        FilePreviewDialog(
            file = open,
            previewLoader = previewLoader,
            onDismiss = { previewFile = null },
            onUntrash = { onUntrashSingle(open) },
            onExportCopy = { onExportSingle(open) },
            onOpenExternal = { onOpenExternal(open) }
        )
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(99.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surface
            )
            .border(
                width = 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(99.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun SourceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ModernFileRowCard(
    file: ScannedFile,
    selected: Boolean,
    previewLoader: LocalPreviewLoader,
    onOpen: () -> Unit,
    onToggleSelect: () -> Unit
) {
    val utility = LocalUtilityColors.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.surface
            )
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
                shape = shape
            )
            .clickable(onClick = onOpen)
            .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = selected,
            enabled = file.restoreStatus != RestoreStatus.RESTORING && file.restoreStatus != RestoreStatus.RESTORED,
            onCheckedChange = { onToggleSelect() }
        )
        LocalThumbnailBox(
            uriString = file.uriString,
            category = file.category,
            previewLoader = previewLoader,
            size = 52.dp,
            cornerRadius = 12.dp,
            decodePx = 156
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.displayName,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            val metaParts = buildList {
                add(Formatters.bytes(file.sizeBytes))
                val res = Formatters.resolution(file.width, file.height)
                if (res.isNotEmpty()) add(res)
                val dur = Formatters.duration(file.durationMs)
                if (dur.isNotEmpty()) add(dur)
                add(Formatters.shortDate(file.dateModifiedMs))
            }.joinToString(" · ")
            Text(
                text = metaParts,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(5.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = file.sourceType.shortLabel,
                    containerColor = if (file.sourceType == FileSourceType.MEDIA_TRASH)
                        utility.warningContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (file.sourceType == FileSourceType.MEDIA_TRASH)
                        utility.warning else MaterialTheme.colorScheme.onSurfaceVariant
                )
                StatusPill(
                    text = file.signatureLabel,
                    containerColor = if (file.signatureVerified)
                        utility.successContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (file.signatureVerified)
                        utility.success else MaterialTheme.colorScheme.onSurfaceVariant,
                    icon = if (file.signatureVerified) Icons.Rounded.Verified else null
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        when (file.restoreStatus) {
            RestoreStatus.RESTORING -> CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp)
            )
            RestoreStatus.RESTORED -> Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = stringResource(R.string.files_restored_badge),
                tint = utility.success,
                modifier = Modifier.size(22.dp)
            )
            RestoreStatus.FAILED -> Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = "Failed",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(22.dp)
            )
            RestoreStatus.RECOVERABLE -> Unit
        }
    }
}

@Composable
private fun ModernFileGridCard(
    file: ScannedFile,
    selected: Boolean,
    previewLoader: LocalPreviewLoader,
    onOpen: () -> Unit,
    onToggleSelect: () -> Unit
) {
    val utility = LocalUtilityColors.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = shape
            )
            .clickable(onClick = onOpen)
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
            LocalThumbnailBox(
                uriString = file.uriString,
                category = file.category,
                previewLoader = previewLoader,
                size = 200.dp,
                cornerRadius = 0.dp,
                decodePx = 300,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f))
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(48.dp)
                    .clickable(
                        enabled = file.restoreStatus != RestoreStatus.RESTORED,
                        onClick = onToggleSelect
                    ),
                contentAlignment = Alignment.TopStart
            ) {
                Box(
                    modifier = Modifier
                        .padding(8.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else Color.Black.copy(alpha = 0.35f)
                        )
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = stringResource(R.string.cd_select_file),
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            if (file.restoreStatus == RestoreStatus.RESTORED) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(utility.successContainer)
                        .padding(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = stringResource(R.string.files_restored_badge),
                        tint = utility.success,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = file.signatureLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
                Text(
                    text = Formatters.bytes(file.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.9f)
                )
            }
        }
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = file.displayName,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = file.sourceType.shortLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
