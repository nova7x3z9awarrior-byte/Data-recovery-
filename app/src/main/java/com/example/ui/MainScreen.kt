package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.RestorePage
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.StatusPill
import com.example.ui.screens.FilesScreen
import com.example.ui.screens.ScanScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.LocalUtilityColors

private data class NavDestination(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val Destinations = listOf(
    NavDestination(AppTab.SCAN, R.string.nav_scan, Icons.Filled.Radar, Icons.Outlined.Radar, "nav_scan"),
    NavDestination(AppTab.FILES, R.string.nav_files, Icons.Filled.Folder, Icons.Outlined.Folder, "nav_files"),
    NavDestination(AppTab.VAULT, R.string.nav_vault, Icons.Filled.Lock, Icons.Outlined.Lock, "nav_vault"),
    NavDestination(AppTab.SETTINGS, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
)

@Composable
fun MainScreen(
    viewModel: RecoveryViewModel,
    snackbarHostState: SnackbarHostState,
    onRequestMediaPermissions: () -> Unit,
    onPickScanFolder: () -> Unit,
    onPickExportFolder: () -> Unit,
    onImportVaultFiles: () -> Unit
) {
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val vaultSubTab by viewModel.vaultSubTab.collectAsStateWithLifecycle()
    val permissionState by viewModel.permissionState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val savedFolders by viewModel.savedFolders.collectAsStateWithLifecycle()
    val recentSessions by viewModel.recentSessions.collectAsStateWithLifecycle()
    val restoredFiles by viewModel.restoredFiles.collectAsStateWithLifecycle()
    val vaultItems by viewModel.vaultItems.collectAsStateWithLifecycle()
    val isImportingVault by viewModel.isImportingVault.collectAsStateWithLifecycle()
    val scanProgress by viewModel.scanProgress.collectAsStateWithLifecycle()
    val restoreProgress by viewModel.restoreProgress.collectAsStateWithLifecycle()
    val allFiles by viewModel.scannedFiles.collectAsStateWithLifecycle()
    val filteredFiles by viewModel.filteredFiles.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedFileIds.collectAsStateWithLifecycle()
    val activeCategory by viewModel.activeCategoryFilter.collectAsStateWithLifecycle()
    val activeSource by viewModel.activeSourceFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
    val isGridView by viewModel.isGridView.collectAsStateWithLifecycle()

    BackHandler(enabled = selectedTab != AppTab.SCAN) {
        viewModel.selectTab(AppTab.SCAN)
    }

    val utility = LocalUtilityColors.current
    val topTitle = when (selectedTab) {
        AppTab.SCAN -> stringResource(R.string.app_name)
        AppTab.FILES -> stringResource(R.string.nav_files)
        AppTab.VAULT -> stringResource(R.string.nav_vault)
        AppTab.SETTINGS -> stringResource(R.string.nav_settings)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 600.dp

        val screenContent: @Composable (Modifier) -> Unit = { contentModifier ->
            Column(modifier = contentModifier.fillMaxSize()) {
                // Modern clean top bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .height(58.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (selectedTab == AppTab.SCAN) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestorePage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Text(
                        text = topTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    if (scanProgress.isScanning) {
                        StatusPill(
                            text = "SCANNING",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary,
                            leadingDot = true
                        )
                    } else if (selectedTab == AppTab.SCAN) {
                        StatusPill(
                            text = "OFFLINE",
                            containerColor = utility.successContainer,
                            contentColor = utility.success,
                            leadingDot = true
                        )
                    } else if (selectedTab == AppTab.FILES && filteredFiles.isNotEmpty()) {
                        StatusPill(
                            text = "${filteredFiles.size} items",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val constrainedModifier = if (useRail) {
                        Modifier.widthIn(max = 920.dp).fillMaxSize()
                    } else {
                        Modifier.fillMaxSize()
                    }

                    Crossfade(
                        targetState = selectedTab,
                        animationSpec = tween(180),
                        label = "tab_fade",
                        modifier = constrainedModifier
                    ) { tab ->
                        when (tab) {
                            AppTab.SCAN -> ScanScreen(
                                permissionState = permissionState,
                                settings = settings,
                                scanProgress = scanProgress,
                                savedFolders = savedFolders,
                                recentSessions = recentSessions,
                                currentResultsCount = allFiles.size,
                                onRequestPermissions = onRequestMediaPermissions,
                                onAddFolder = onPickScanFolder,
                                onToggleFolder = viewModel::toggleFolderEnabled,
                                onRemoveFolder = viewModel::removeFolder,
                                onStartScan = viewModel::startScan,
                                onCancelScan = viewModel::cancelScan,
                                onViewResults = { viewModel.selectTab(AppTab.FILES) },
                                onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) }
                            )
                            AppTab.FILES -> FilesScreen(
                                allFiles = allFiles,
                                filteredFiles = filteredFiles,
                                selectedIds = selectedIds,
                                activeCategory = activeCategory,
                                activeSource = activeSource,
                                searchQuery = searchQuery,
                                sortOption = sortOption,
                                isGridView = isGridView,
                                restoreProgress = restoreProgress,
                                previewLoader = viewModel.previewLoader,
                                onCategoryChange = viewModel::setCategoryFilter,
                                onSourceChange = viewModel::setSourceFilter,
                                onSearchChange = viewModel::setSearchQuery,
                                onSortChange = viewModel::setSortOption,
                                onToggleGridView = viewModel::toggleGridView,
                                onToggleSelect = viewModel::toggleFileSelection,
                                onSelectAll = viewModel::selectAllFiltered,
                                onClearSelection = viewModel::clearSelection,
                                onRestoreSelected = viewModel::restoreSelectedSmart,
                                onUntrashSingle = { viewModel.untrashOriginalFiles(listOf(it)) },
                                onExportSingle = { viewModel.restoreFilesByCopy(listOf(it)) },
                                onOpenExternal = { viewModel.openExternal(it.uriString, it.mimeType) },
                                onGoToScan = { viewModel.selectTab(AppTab.SCAN) }
                            )
                            AppTab.VAULT -> VaultScreen(
                                subTab = vaultSubTab,
                                restoredFiles = restoredFiles,
                                vaultItems = vaultItems,
                                isImportingVault = isImportingVault,
                                previewLoader = viewModel.previewLoader,
                                onSelectSubTab = viewModel::selectVaultSubTab,
                                onOpenRestored = { viewModel.openExternal(it.restoredUri, it.mimeType) },
                                onDeleteRestoredLog = viewModel::deleteRestoredLog,
                                onClearRestoredLog = viewModel::clearRestoredLog,
                                onImportToVault = onImportVaultFiles,
                                onRestoreVaultItem = viewModel::restoreVaultItem,
                                onDeleteVaultItem = viewModel::deleteVaultItem
                            )
                            AppTab.SETTINGS -> SettingsScreen(
                                settings = settings,
                                onUpdateSettings = viewModel::updateSettings,
                                onPickExportFolder = onPickExportFolder,
                                onResetExportFolder = viewModel::resetExportTree,
                                onClearScanHistory = viewModel::clearScanHistory,
                                onClearPreviewCache = viewModel::clearPreviewCache
                            )
                        }
                    }
                }
            }
        }

        if (useRail) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0)
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        Destinations.forEach { dest ->
                            val selected = selectedTab == dest.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                    VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    screenContent(Modifier.weight(1f))
                }
            }
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    Column {
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            Destinations.forEach { dest ->
                                val selected = selectedTab == dest.tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(dest.tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    colors = NavigationBarItemDefaults.colors(
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                screenContent(Modifier.padding(innerPadding))
            }
        }
    }
}
