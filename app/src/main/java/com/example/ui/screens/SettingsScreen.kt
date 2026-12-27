package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FilterSettings
import com.example.ui.components.ModernCard
import com.example.ui.components.ModernSectionTitle
import com.example.ui.components.ModernSwitchRow
import com.example.ui.theme.LocalUtilityColors

@Composable
fun SettingsScreen(
    settings: FilterSettings,
    onUpdateSettings: ((FilterSettings) -> FilterSettings) -> Unit,
    onPickExportFolder: () -> Unit,
    onResetExportFolder: () -> Unit,
    onClearScanHistory: () -> Unit,
    onClearPreviewCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    val utility = LocalUtilityColors.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "section_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ModernSectionTitle(title = stringResource(R.string.settings_section_filters))
                ModernCard {
                    ModernSwitchRow(
                        icon = Icons.Outlined.VisibilityOff,
                        iconTint = utility.success,
                        iconBg = utility.successContainer,
                        title = stringResource(R.string.settings_exclude_thumbnails),
                        subtitle = stringResource(R.string.settings_exclude_thumbnails_desc),
                        checked = settings.excludeThumbnailsAndCache,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(excludeThumbnailsAndCache = v) } },
                        testTag = "setting_exclude_thumbnails"
                    )
                    ModernSwitchRow(
                        icon = Icons.Outlined.Shield,
                        iconTint = MaterialTheme.colorScheme.primary,
                        iconBg = MaterialTheme.colorScheme.primaryContainer,
                        title = stringResource(R.string.settings_verify_signatures),
                        subtitle = stringResource(R.string.settings_verify_signatures_desc),
                        checked = settings.verifyMagicBytes,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(verifyMagicBytes = v) } },
                        testTag = "setting_verify_signatures"
                    )
                    ModernSwitchRow(
                        icon = Icons.Outlined.FolderOpen,
                        iconTint = utility.otherFg,
                        iconBg = utility.otherBg,
                        title = stringResource(R.string.settings_scan_hidden),
                        subtitle = stringResource(R.string.settings_scan_hidden_desc),
                        checked = settings.scanHiddenFolders,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(scanHiddenFolders = v) } },
                        testTag = "setting_scan_hidden"
                    )
                    ModernSwitchRow(
                        icon = Icons.Outlined.RestoreFromTrash,
                        iconTint = utility.warning,
                        iconBg = utility.warningContainer,
                        title = stringResource(R.string.settings_include_trashed),
                        subtitle = stringResource(R.string.settings_include_trashed_desc),
                        checked = settings.includeMediaTrash,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(includeMediaTrash = v) } },
                        testTag = "setting_include_trash"
                    )
                    ModernSwitchRow(
                        icon = Icons.Outlined.HourglassTop,
                        iconTint = utility.videosFg,
                        iconBg = utility.videosBg,
                        title = stringResource(R.string.settings_include_pending),
                        subtitle = stringResource(R.string.settings_include_pending_desc),
                        checked = settings.includeMediaPending,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(includeMediaPending = v) } },
                        testTag = "setting_include_pending"
                    )
                    ModernSwitchRow(
                        icon = Icons.Outlined.FilterAlt,
                        iconTint = utility.audioFg,
                        iconBg = utility.audioBg,
                        title = stringResource(R.string.settings_deduplicate),
                        subtitle = stringResource(R.string.settings_deduplicate_desc),
                        checked = settings.deduplicateFiles,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(deduplicateFiles = v) } },
                        testTag = "setting_deduplicate"
                    )
                    ModernSwitchRow(
                        icon = Icons.Outlined.PhotoLibrary,
                        iconTint = utility.docsFg,
                        iconBg = utility.docsBg,
                        title = stringResource(R.string.settings_include_library),
                        subtitle = stringResource(R.string.settings_include_library_desc),
                        checked = settings.includeMediaLibrary,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(includeMediaLibrary = v) } },
                        testTag = "setting_include_library",
                        showDivider = false
                    )
                }
            }
        }

        item(key = "section_thresholds") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ModernSectionTitle(title = "Size & Resolution Thresholds")
                ModernCard {
                    ModernStepperRow(
                        title = "Min Photo Size",
                        valueLabel = "${settings.minPhotoSizeKb} KB",
                        onDecrement = {
                            onUpdateSettings { it.copy(minPhotoSizeKb = (it.minPhotoSizeKb - 5).coerceAtLeast(0)) }
                        },
                        onIncrement = {
                            onUpdateSettings { it.copy(minPhotoSizeKb = (it.minPhotoSizeKb + 5).coerceAtMost(5120)) }
                        }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    ModernStepperRow(
                        title = "Min Video Size",
                        valueLabel = "${settings.minVideoSizeKb} KB",
                        onDecrement = {
                            onUpdateSettings { it.copy(minVideoSizeKb = (it.minVideoSizeKb - 25).coerceAtLeast(0)) }
                        },
                        onIncrement = {
                            onUpdateSettings { it.copy(minVideoSizeKb = (it.minVideoSizeKb + 25).coerceAtMost(10240)) }
                        }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    ModernStepperRow(
                        title = stringResource(R.string.settings_min_resolution),
                        valueLabel = "${settings.minImageDimensionPx} px",
                        onDecrement = {
                            onUpdateSettings {
                                it.copy(minImageDimensionPx = (it.minImageDimensionPx - 50).coerceAtLeast(0))
                            }
                        },
                        onIncrement = {
                            onUpdateSettings {
                                it.copy(minImageDimensionPx = (it.minImageDimensionPx + 50).coerceAtMost(1600))
                            }
                        }
                    )
                }
            }
        }

        item(key = "section_export") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ModernSectionTitle(title = stringResource(R.string.settings_section_export))
                ModernCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FolderCopy,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = settings.exportTreeLabel ?: "Default System Folders",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (settings.exportTreeLabel != null) "Custom writable SAF folder"
                                    else "Pictures / Movies / Music / Download › FileRestore",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = onPickExportFolder,
                                modifier = Modifier.testTag("settings_pick_export_button")
                            ) {
                                Text(stringResource(R.string.settings_export_pick))
                            }
                            if (!settings.exportTreeUri.isNullOrBlank()) {
                                TextButton(
                                    onClick = onResetExportFolder,
                                    modifier = Modifier.testTag("settings_reset_export_button")
                                ) {
                                    Text(stringResource(R.string.settings_export_reset))
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "section_maintenance") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ModernSectionTitle(title = stringResource(R.string.settings_section_data))
                ModernCard {
                    ModernActionRow(
                        icon = Icons.Outlined.History,
                        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        iconBg = MaterialTheme.colorScheme.surfaceVariant,
                        title = stringResource(R.string.settings_clear_scan_history),
                        subtitle = "Removes previous scan session summaries",
                        onClick = onClearScanHistory,
                        testTag = "settings_clear_history_button"
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 64.dp, end = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    ModernActionRow(
                        icon = Icons.Outlined.CleaningServices,
                        iconTint = utility.warning,
                        iconBg = utility.warningContainer,
                        title = stringResource(R.string.settings_clear_thumb_cache),
                        subtitle = "Frees decoded preview bitmaps from RAM",
                        onClick = onClearPreviewCache,
                        testTag = "settings_clear_cache_button"
                    )
                }
            }
        }

        item(key = "section_guide") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ModernSectionTitle(title = stringResource(R.string.settings_section_limits))
                ModernCard(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Honest Recovery Capabilities",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = stringResource(R.string.settings_limits_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.settings_version_info),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun ModernStepperRow(
    title: String,
    valueLabel: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onDecrement) {
                Icon(
                    imageVector = Icons.Outlined.Remove,
                    contentDescription = "Decrease $title",
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(60.dp),
                textAlign = TextAlign.Center
            )
            IconButton(onClick = onIncrement) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = "Increase $title",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ModernActionRow(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
