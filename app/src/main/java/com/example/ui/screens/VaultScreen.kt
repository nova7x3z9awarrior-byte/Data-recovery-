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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.RestoredFileEntity
import com.example.data.db.VaultItemEntity
import com.example.data.model.RecoveryCategory
import com.example.data.preview.LocalPreviewLoader
import com.example.ui.VaultSubTab
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.LocalThumbnailBox
import com.example.ui.components.ModernCard
import com.example.ui.components.ModernConfirmDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalUtilityColors
import com.example.ui.util.Formatters

@Composable
fun VaultScreen(
    subTab: VaultSubTab,
    restoredFiles: List<RestoredFileEntity>,
    vaultItems: List<VaultItemEntity>,
    isImportingVault: Boolean,
    previewLoader: LocalPreviewLoader,
    onSelectSubTab: (VaultSubTab) -> Unit,
    onOpenRestored: (RestoredFileEntity) -> Unit,
    onDeleteRestoredLog: (Long) -> Unit,
    onClearRestoredLog: () -> Unit,
    onImportToVault: () -> Unit,
    onRestoreVaultItem: (VaultItemEntity) -> Unit,
    onDeleteVaultItem: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val utility = LocalUtilityColors.current
    var pendingDeleteVaultId by remember { mutableStateOf<Long?>(null) }
    var showClearLogDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Modern segmented pill switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SegmentedTabPill(
                label = "${stringResource(R.string.vault_tab_recovered)} (${restoredFiles.size})",
                selected = subTab == VaultSubTab.RECOVERED,
                onClick = { onSelectSubTab(VaultSubTab.RECOVERED) },
                testTag = "vault_tab_recovered",
                modifier = Modifier.weight(1f)
            )
            SegmentedTabPill(
                label = "${stringResource(R.string.vault_tab_safe)} (${vaultItems.size})",
                selected = subTab == VaultSubTab.SAFE_VAULT,
                onClick = { onSelectSubTab(VaultSubTab.SAFE_VAULT) },
                testTag = "vault_tab_safe",
                modifier = Modifier.weight(1f)
            )
        }

        when (subTab) {
            VaultSubTab.RECOVERED -> {
                if (restoredFiles.isEmpty()) {
                    EmptyStatePanel(
                        icon = Icons.Outlined.History,
                        title = "No restored files yet",
                        subtitle = stringResource(R.string.vault_empty_recovered)
                    )
                } else {
                    val totalBytes = remember(restoredFiles) { restoredFiles.sumOf { it.sizeBytes } }
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item(key = "recovered_summary") {
                            ModernCard(
                                containerColor = utility.successContainer,
                                borderColor = utility.success.copy(alpha = 0.25f)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(
                                            text = "${restoredFiles.size} file(s) recovered",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = utility.success
                                        )
                                        Text(
                                            text = "${Formatters.bytes(totalBytes)} total verified bytes",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(
                                        onClick = { showClearLogDialog = true },
                                        modifier = Modifier.testTag("vault_clear_log_button")
                                    ) {
                                        Text(stringResource(R.string.vault_clear_log))
                                    }
                                }
                            }
                        }

                        items(
                            items = restoredFiles,
                            key = { "restored_${it.id}" },
                            contentType = { "restored_card" }
                        ) { item ->
                            val category = RecoveryCategory.fromKey(item.categoryKey)
                            ModernCard(cornerRadius = 16.dp) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenRestored(item) }
                                        .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LocalThumbnailBox(
                                        uriString = item.restoredUri,
                                        category = category,
                                        previewLoader = previewLoader,
                                        size = 48.dp,
                                        cornerRadius = 12.dp,
                                        decodePx = 144
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.displayName,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${Formatters.bytes(item.sizeBytes)} · ${Formatters.shortDate(item.restoredAtMs)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            StatusPill(
                                                text = item.sourceTypeLabel,
                                                containerColor = utility.successContainer,
                                                contentColor = utility.success
                                            )
                                            Text(
                                                text = item.destinationLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    IconButton(onClick = { onOpenRestored(item) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.OpenInNew,
                                            contentDescription = stringResource(R.string.cd_open_file),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(onClick = { onDeleteRestoredLog(item.id) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = stringResource(R.string.action_remove),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            VaultSubTab.SAFE_VAULT -> {
                val totalBytes = remember(vaultItems) { vaultItems.sumOf { it.sizeBytes } }
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(key = "vault_banner") {
                        ModernCard(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "App-Private Safe Vault",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = "${vaultItems.size} protected · ${Formatters.bytes(totalBytes)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Button(
                                        onClick = onImportToVault,
                                        enabled = !isImportingVault,
                                        shape = RoundedCornerShape(12.dp),
                                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                        modifier = Modifier
                                            .height(44.dp)
                                            .testTag("vault_import_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (isImportingVault) "Saving…" else stringResource(R.string.vault_import_button))
                                    }
                                }
                                if (isImportingVault) {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(99.dp))
                                    )
                                }
                            }
                        }
                    }

                    if (vaultItems.isEmpty()) {
                        item(key = "vault_empty") {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Lock,
                                title = "Safe Vault is empty",
                                subtitle = stringResource(R.string.vault_empty_safe),
                                actionLabel = stringResource(R.string.vault_import_button),
                                onAction = onImportToVault
                            )
                        }
                    } else {
                        items(
                            items = vaultItems,
                            key = { "vault_${it.id}" },
                            contentType = { "vault_card" }
                        ) { item ->
                            val category = RecoveryCategory.fromKey(item.categoryKey)
                            ModernCard(cornerRadius = 16.dp) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LocalThumbnailBox(
                                        uriString = item.internalPath,
                                        category = category,
                                        previewLoader = previewLoader,
                                        size = 48.dp,
                                        cornerRadius = 12.dp,
                                        decodePx = 144,
                                        isLocalFile = true
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.displayName,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = buildList {
                                            add(Formatters.bytes(item.sizeBytes))
                                            val res = Formatters.resolution(item.width, item.height)
                                            if (res.isNotEmpty()) add(res)
                                            add(Formatters.shortDate(item.addedAtMs))
                                        }.joinToString(" · ")
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRestoreVaultItem(item) },
                                        modifier = Modifier.testTag("vault_restore_item_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Restore,
                                            contentDescription = stringResource(R.string.cd_restore_file),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { pendingDeleteVaultId = item.id },
                                        modifier = Modifier.testTag("vault_delete_item_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = stringResource(R.string.action_delete),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteVaultId?.let { id ->
        ModernConfirmDialog(
            title = stringResource(R.string.vault_delete_confirm_title),
            body = stringResource(R.string.vault_delete_confirm_body),
            confirmLabel = stringResource(R.string.action_delete),
            isDestructive = true,
            onConfirm = {
                onDeleteVaultItem(id)
                pendingDeleteVaultId = null
            },
            onDismiss = { pendingDeleteVaultId = null }
        )
    }

    if (showClearLogDialog) {
        ModernConfirmDialog(
            title = stringResource(R.string.vault_clear_log_title),
            body = stringResource(R.string.vault_clear_log_body),
            confirmLabel = stringResource(R.string.action_clear),
            isDestructive = true,
            onConfirm = {
                onClearRestoredLog()
                showClearLogDialog = false
            },
            onDismiss = { showClearLogDialog = false }
        )
    }
}

@Composable
private fun SegmentedTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.surface
                else MaterialTheme.colorScheme.surfaceVariant
            )
            .then(
                if (selected) Modifier.border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(10.dp)
                ) else Modifier
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
