package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.ScanSessionEntity
import com.example.data.model.FilterSettings
import com.example.data.model.FolderSourceItem
import com.example.data.model.MediaPermissionState
import com.example.data.model.RecoveryCategory
import com.example.data.model.ScanProgress
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.ModernCard
import com.example.ui.components.ModernSectionTitle
import com.example.ui.components.StatusPill
import com.example.ui.theme.AppMonoFont
import com.example.ui.theme.LocalUtilityColors
import com.example.ui.util.Formatters

@Composable
fun ScanScreen(
    permissionState: MediaPermissionState,
    settings: FilterSettings,
    scanProgress: ScanProgress,
    savedFolders: List<FolderSourceItem>,
    recentSessions: List<ScanSessionEntity>,
    currentResultsCount: Int,
    onRequestPermissions: () -> Unit,
    onAddFolder: () -> Unit,
    onToggleFolder: (String, Boolean) -> Unit,
    onRemoveFolder: (String) -> Unit,
    onStartScan: (Set<RecoveryCategory>) -> Unit,
    onCancelScan: () -> Unit,
    onViewResults: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val utility = LocalUtilityColors.current
    val activeFolderCount = savedFolders.count { it.isEnabled && it.hasValidPermission }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Modern gradient hero scan card with radar pulse only while scanning
        item(key = "hero_card", contentType = "hero") {
            HeroScanCard(
                scanProgress = scanProgress,
                currentResultsCount = currentResultsCount,
                activeFolderCount = activeFolderCount,
                onStartFullScan = { onStartScan(RecoveryCategory.entries.toSet()) },
                onCancelScan = onCancelScan,
                onViewResults = onViewResults
            )
        }

        // 2. Active protection pills strip (tappable -> Settings)
        item(key = "protection_pills", contentType = "pills") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .clickable(onClick = onOpenSettings),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProtectionChip(
                    label = if (settings.excludeThumbnailsAndCache) "Anti-Thumbnail ON" else "Thumbnails Included",
                    active = settings.excludeThumbnailsAndCache
                )
                ProtectionChip(
                    label = if (settings.verifyMagicBytes) "Magic Bytes ON" else "Fast Ext Mode",
                    active = settings.verifyMagicBytes
                )
                ProtectionChip(
                    label = if (settings.deduplicateFiles) "SHA-256 Dedup" else "Dedup OFF",
                    active = settings.deduplicateFiles
                )
            }
        }

        // 3. Individual category grid (2x2 + Archives & Other)
        item(key = "categories_section", contentType = "categories") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ModernSectionTitle(
                    title = stringResource(R.string.scan_section_categories),
                    trailing = "Tap to scan"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CategoryGridCard(
                        category = RecoveryCategory.PHOTOS,
                        formats = "JPEG · PNG · HEIC · WEBP",
                        count = scanProgress.counts.photosFound,
                        enabled = !scanProgress.isScanning,
                        onClick = { onStartScan(setOf(RecoveryCategory.PHOTOS)) },
                        modifier = Modifier.weight(1f)
                    )
                    CategoryGridCard(
                        category = RecoveryCategory.VIDEOS,
                        formats = "MP4 · MOV · MKV · WEBM",
                        count = scanProgress.counts.videosFound,
                        enabled = !scanProgress.isScanning,
                        onClick = { onStartScan(setOf(RecoveryCategory.VIDEOS)) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CategoryGridCard(
                        category = RecoveryCategory.AUDIO,
                        formats = "MP3 · M4A · WAV · OPUS",
                        count = scanProgress.counts.audioFound,
                        enabled = !scanProgress.isScanning,
                        onClick = { onStartScan(setOf(RecoveryCategory.AUDIO)) },
                        modifier = Modifier.weight(1f)
                    )
                    CategoryGridCard(
                        category = RecoveryCategory.DOCUMENTS,
                        formats = "PDF · DOCX · XLSX · TXT",
                        count = scanProgress.counts.documentsFound,
                        enabled = !scanProgress.isScanning,
                        onClick = { onStartScan(setOf(RecoveryCategory.DOCUMENTS)) },
                        modifier = Modifier.weight(1f)
                    )
                }
                CategoryWideCard(
                    category = RecoveryCategory.OTHER,
                    formats = "ZIP, RAR, 7Z, GZIP, APK, SQLite databases",
                    count = scanProgress.counts.otherFound,
                    enabled = !scanProgress.isScanning,
                    onClick = { onStartScan(setOf(RecoveryCategory.OTHER)) }
                )
            }
        }

        // 4. Scan Sources card (MediaStore + SAF folders)
        item(key = "sources_section", contentType = "sources") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ModernSectionTitle(
                    title = stringResource(R.string.scan_section_sources),
                    trailing = "$activeFolderCount folder(s) active"
                )
                ModernCard {
                    val (statusText, statusBg, statusFg, icon) = when (permissionState) {
                        MediaPermissionState.GRANTED -> Quadruple(
                            stringResource(R.string.scan_media_granted),
                            utility.successContainer,
                            utility.success,
                            Icons.Outlined.CheckCircle
                        )
                        MediaPermissionState.PARTIAL -> Quadruple(
                            stringResource(R.string.scan_media_partial),
                            utility.warningContainer,
                            utility.warning,
                            Icons.Outlined.WarningAmber
                        )
                        MediaPermissionState.DENIED -> Quadruple(
                            stringResource(R.string.scan_media_missing),
                            utility.warningContainer,
                            utility.warning,
                            Icons.Outlined.WarningAmber
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(statusBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = statusFg,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "MediaStore Trash & Pending",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = statusFg
                            )
                        }
                        if (permissionState != MediaPermissionState.GRANTED) {
                            TextButton(
                                onClick = onRequestPermissions,
                                modifier = Modifier.testTag("grant_media_permission_button")
                            ) {
                                Text(stringResource(R.string.scan_grant_media))
                            }
                        }
                    }

                    savedFolders.forEach { folder ->
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = folder.isEnabled && folder.hasValidPermission,
                                enabled = folder.hasValidPermission,
                                onCheckedChange = { onToggleFolder(folder.uriString, it) }
                            )
                            Icon(
                                imageVector = Icons.Outlined.FolderOpen,
                                contentDescription = null,
                                tint = if (folder.hasValidPermission) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = folder.displayName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (folder.hasValidPermission) "Deep SAF scan (hidden & orphan)"
                                    else stringResource(R.string.scan_folder_revoked),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (folder.hasValidPermission) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.error
                                )
                            }
                            IconButton(
                                onClick = { onRemoveFolder(folder.uriString) },
                                modifier = Modifier.testTag("remove_folder_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_remove_folder),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    if (savedFolders.isEmpty()) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Text(
                            text = stringResource(R.string.scan_no_folders),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onAddFolder)
                            .padding(horizontal = 14.dp, vertical = 13.dp)
                            .testTag("add_scan_folder_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.scan_add_folder),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 5. Recent Scan History
        if (recentSessions.isNotEmpty()) {
            item(key = "history_header", contentType = "header") {
                ModernSectionTitle(title = stringResource(R.string.scan_section_last))
            }
            items(
                items = recentSessions.take(3),
                key = { "sess_${it.id}" },
                contentType = { "session" }
            ) { session ->
                ModernCard(cornerRadius = 14.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${session.realFound} real files · ${Formatters.bytes(session.totalBytesFound)}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${Formatters.dateTime(session.finishedAtMs)} · ${session.sourcesUsed}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                text = session.status,
                                containerColor = if (session.status == "COMPLETED") utility.successContainer
                                else utility.warningContainer,
                                contentColor = if (session.status == "COMPLETED") utility.success
                                else utility.warning
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MiniCountTag("Thumbs ${session.skippedThumbnails}", Modifier.weight(1f))
                            MiniCountTag("Small ${session.skippedSmallOrLowRes}", Modifier.weight(1f))
                            MiniCountTag("Dupes ${session.skippedDuplicates}", Modifier.weight(1f))
                            MiniCountTag("Corrupt ${session.skippedCorrupt}", Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // 6. Clean honest scope note
        item(key = "scope_note", contentType = "note") {
            ModernCard(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                borderColor = MaterialTheme.colorScheme.outlineVariant,
                cornerRadius = 14.dp
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.scan_limit_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun HeroScanCard(
    scanProgress: ScanProgress,
    currentResultsCount: Int,
    activeFolderCount: Int,
    onStartFullScan: () -> Unit,
    onCancelScan: () -> Unit,
    onViewResults: () -> Unit
) {
    val utility = LocalUtilityColors.current
    val shape = RoundedCornerShape(22.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(utility.heroStart, utility.heroEnd)
                )
            )
    ) {
        // Subtle geometric radar arcs — animated ONLY while actively scanning (0% idle GPU cost!)
        if (scanProgress.isScanning) {
            val infinite = rememberInfiniteTransition(label = "radar")
            val pulse by infinite.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1800, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "pulse"
            )
            Canvas(modifier = Modifier.matchParentSize()) {
                val center = Offset(size.width * 0.88f, size.height * 0.22f)
                drawCircle(
                    color = Color.White.copy(alpha = (1f - pulse) * 0.22f),
                    radius = size.maxDimension * (0.12f + pulse * 0.55f),
                    center = center,
                    style = Stroke(width = 3f)
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f),
                    radius = size.maxDimension * 0.34f,
                    center = center,
                    style = Stroke(width = 2f)
                )
            }
        } else {
            Canvas(modifier = Modifier.matchParentSize()) {
                val center = Offset(size.width * 0.90f, size.height * 0.18f)
                drawCircle(
                    color = Color.White.copy(alpha = 0.07f),
                    radius = size.maxDimension * 0.36f,
                    center = center
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.05f),
                    radius = size.maxDimension * 0.52f,
                    center = center,
                    style = Stroke(width = 2f)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Radar,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (scanProgress.isScanning) "Scanning Storage…" else "Deep File Recovery",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Text(
                        text = if (scanProgress.isScanning) scanProgress.currentStage
                        else "System trash, pending media & $activeFolderCount SAF folder(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            AnimatedContent(
                targetState = scanProgress.isScanning,
                label = "hero_mode"
            ) { isScanning ->
                if (isScanning) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp)),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.25f)
                        )
                        if (scanProgress.currentPath.isNotEmpty()) {
                            Text(
                                text = scanProgress.currentPath,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = AppMonoFont),
                                color = Color.White.copy(alpha = 0.82f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HeroStatTile("Found", "${scanProgress.counts.realFound}", Modifier.weight(1f))
                            HeroStatTile("Thumbs Skip", "${scanProgress.counts.skippedThumbnails}", Modifier.weight(1f))
                            HeroStatTile("Size", Formatters.bytes(scanProgress.counts.totalBytesFound), Modifier.weight(1f))
                        }
                        OutlinedButton(
                            onClick = onCancelScan,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("cancel_scan_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.scan_cancel))
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (scanProgress.lastCompletedAtMs > 0L || currentResultsCount > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HeroStatTile("Real Found", "${scanProgress.counts.realFound}", Modifier.weight(1f))
                                HeroStatTile("Filtered Out", "${scanProgress.counts.skippedThumbnails + scanProgress.counts.skippedSmallOrLowRes + scanProgress.counts.skippedCorrupt}", Modifier.weight(1f))
                                HeroStatTile("Volume", Formatters.bytes(scanProgress.counts.totalBytesFound), Modifier.weight(1f))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onStartFullScan,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = utility.heroStart
                                ),
                                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("start_full_scan_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Start Full Scan",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            if (currentResultsCount > 0) {
                                Button(
                                    onClick = onViewResults,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White.copy(alpha = 0.2f),
                                        contentColor = Color.White
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("view_results_button")
                                ) {
                                    Text("Files ($currentResultsCount)")
                                }
                            }
                        }
                    }
                }
            }

            if (scanProgress.warnings.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = scanProgress.warnings.first(),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFEF08A)
                )
            }
        }
    }
}

@Composable
private fun HeroStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.78f),
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 1
        )
    }
}

@Composable
private fun ProtectionChip(label: String, active: Boolean) {
    val utility = LocalUtilityColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(if (active) utility.successContainer else MaterialTheme.colorScheme.surfaceVariant)
            .border(
                width = 1.dp,
                color = if (active) utility.success.copy(alpha = 0.25f) else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(99.dp)
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Shield,
            contentDescription = null,
            tint = if (active) utility.success else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) utility.success else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CategoryGridCard(
    category: RecoveryCategory,
    formats: String,
    count: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val utility = LocalUtilityColors.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(14.dp)
            .testTag("scan_category_${category.key.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIconBadge(category = category, size = 40.dp, iconSize = 21.dp)
            if (count > 0) {
                StatusPill(
                    text = "$count",
                    containerColor = utility.categoryBg(category),
                    contentColor = utility.categoryFg(category)
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column {
            Text(
                text = category.label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = formats,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CategoryWideCard(
    category: RecoveryCategory,
    formats: String,
    count: Int,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val utility = LocalUtilityColors.current
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(14.dp)
            .testTag("scan_category_${category.key.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryIconBadge(category = category, size = 42.dp, iconSize = 22.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = category.label,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = formats,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (count > 0) {
            StatusPill(
                text = "$count",
                containerColor = utility.categoryBg(category),
                contentColor = utility.categoryFg(category)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun MiniCountTag(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
