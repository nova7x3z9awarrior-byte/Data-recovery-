package com.example.ui

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.Manifest
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.FileRestoreApp
import com.example.data.AppContainer
import com.example.data.db.RestoredFileEntity
import com.example.data.db.ScanSessionEntity
import com.example.data.db.VaultItemEntity
import com.example.data.model.FileSourceType
import com.example.data.model.FilterSettings
import com.example.data.model.FolderSourceItem
import com.example.data.model.MediaPermissionState
import com.example.data.model.RecoveryCategory
import com.example.data.model.RestoreProgress
import com.example.data.model.RestoreStatus
import com.example.data.model.ScanProgress
import com.example.data.model.ScannedFile
import com.example.data.model.SortOption
import com.example.data.preview.LocalPreviewLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppTab { SCAN, FILES, VAULT, SETTINGS }

enum class VaultSubTab { RECOVERED, SAFE_VAULT }

sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
    data class LaunchUntrash(val intentSender: PendingIntent, val targetFileIds: List<String>) : UiEvent
    data class OpenUri(val uri: Uri, val mimeType: String) : UiEvent
    data object NavigateToFiles : UiEvent
}

class RecoveryViewModel(
    app: Application,
    private val container: AppContainer
) : AndroidViewModel(app) {

    val previewLoader: LocalPreviewLoader get() = container.previewLoader

    private val _selectedTab = MutableStateFlow(AppTab.SCAN)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _vaultSubTab = MutableStateFlow(VaultSubTab.RECOVERED)
    val vaultSubTab: StateFlow<VaultSubTab> = _vaultSubTab.asStateFlow()

    private val _permissionRevision = MutableStateFlow(0)
    private val _permissionState = MutableStateFlow(checkMediaPermissionState())
    val permissionState: StateFlow<MediaPermissionState> = _permissionState.asStateFlow()

    val settings: StateFlow<FilterSettings> = container.settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FilterSettings())

    val savedFolders: StateFlow<List<FolderSourceItem>> = combine(
        container.recoveryRepository.savedFoldersFlow,
        _permissionRevision
    ) { folders, _ ->
        val validPersisted = getApplication<Application>().contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri.toString() }
            .toSet()
        folders.map { it.copy(hasValidPermission = it.uriString in validPersisted) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentSessions: StateFlow<List<ScanSessionEntity>> = container.recoveryRepository.recentSessionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val restoredFiles: StateFlow<List<RestoredFileEntity>> = container.recoveryRepository.restoredFilesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val vaultItems: StateFlow<List<VaultItemEntity>> = container.vaultRepository.itemsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isImportingVault = MutableStateFlow(false)
    val isImportingVault: StateFlow<Boolean> = _isImportingVault.asStateFlow()

    private val _scanProgress = MutableStateFlow(ScanProgress())
    val scanProgress: StateFlow<ScanProgress> = _scanProgress.asStateFlow()

    private val _restoreProgress = MutableStateFlow(RestoreProgress())
    val restoreProgress: StateFlow<RestoreProgress> = _restoreProgress.asStateFlow()

    private val _scannedFiles = MutableStateFlow<List<ScannedFile>>(emptyList())
    val scannedFiles: StateFlow<List<ScannedFile>> = _scannedFiles.asStateFlow()

    private val _selectedFileIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedFileIds: StateFlow<Set<String>> = _selectedFileIds.asStateFlow()

    private val _activeCategoryFilter = MutableStateFlow<RecoveryCategory?>(null)
    val activeCategoryFilter: StateFlow<RecoveryCategory?> = _activeCategoryFilter.asStateFlow()

    private val _activeSourceFilter = MutableStateFlow<FileSourceType?>(null)
    val activeSourceFilter: StateFlow<FileSourceType?> = _activeSourceFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOption = MutableStateFlow(SortOption.NEWEST)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _isGridView = MutableStateFlow(false)
    val isGridView: StateFlow<Boolean> = _isGridView.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var scanJob: Job? = null
    private var restoreJob: Job? = null
    private var pendingUntrashIds: List<String> = emptyList()

    val filteredFiles: StateFlow<List<ScannedFile>> = combine(
        _scannedFiles,
        _activeCategoryFilter,
        _activeSourceFilter,
        _searchQuery,
        _sortOption
    ) { files, category, source, query, sort ->
        val q = query.trim().lowercase()
        val filtered = files.filter { file ->
            (category == null || file.category == category) &&
                (source == null || file.sourceType == source) &&
                (q.isEmpty() ||
                    file.displayName.lowercase().contains(q) ||
                    file.originalPath.lowercase().contains(q) ||
                    file.signatureLabel.lowercase().contains(q))
        }
        when (sort) {
            SortOption.NEWEST -> filtered.sortedByDescending { it.dateModifiedMs }
            SortOption.LARGEST -> filtered.sortedByDescending { it.sizeBytes }
            SortOption.NAME -> filtered.sortedBy { it.displayName.lowercase() }
            SortOption.SOURCE -> filtered.sortedWith(
                compareBy<ScannedFile> { it.sourceType.ordinal }.thenByDescending { it.dateModifiedMs }
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun selectVaultSubTab(tab: VaultSubTab) {
        _vaultSubTab.value = tab
    }

    fun refreshPermissions() {
        _permissionState.value = checkMediaPermissionState()
        _permissionRevision.update { it + 1 }
    }

    fun requiredMediaPermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
        }
    }

    private fun checkMediaPermissionState(): MediaPermissionState {
        val ctx = getApplication<Application>()
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                val img = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
                val vid = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
                val partial = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
                when {
                    img && vid -> MediaPermissionState.GRANTED
                    partial || img || vid -> MediaPermissionState.PARTIAL
                    else -> MediaPermissionState.DENIED
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                val img = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
                val vid = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
                when {
                    img && vid -> MediaPermissionState.GRANTED
                    img || vid -> MediaPermissionState.PARTIAL
                    else -> MediaPermissionState.DENIED
                }
            }
            else -> {
                val read = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                if (read) MediaPermissionState.GRANTED else MediaPermissionState.DENIED
            }
        }
    }

    fun startScan(categories: Set<RecoveryCategory>, navigateWhenDone: Boolean = true) {
        if (_scanProgress.value.isScanning) {
            _events.tryEmit(UiEvent.Message("A scan is already running"))
            return
        }
        val activeCats = if (categories.isEmpty()) RecoveryCategory.entries.toSet() else categories
        val currentSettings = settings.value
        val currentFolders = savedFolders.value
        val startedAt = System.currentTimeMillis()

        val hasAnySource = currentSettings.includeMediaTrash ||
            currentSettings.includeMediaPending ||
            currentSettings.includeMediaLibrary ||
            currentFolders.any { it.isEnabled && it.hasValidPermission }

        if (!hasAnySource) {
            _events.tryEmit(UiEvent.Message("Enable a MediaStore source or add a folder to scan"))
            return
        }

        _selectedFileIds.value = emptySet()
        _activeCategoryFilter.value = if (activeCats.size == 1) activeCats.first() else null
        _activeSourceFilter.value = null
        _scannedFiles.value = emptyList()
        _scanProgress.value = ScanProgress(
            isScanning = true,
            activeCategories = activeCats,
            currentStage = "Preparing scan engine…"
        )

        scanJob = viewModelScope.launch {
            val outcome = container.recoveryEngine.runScan(
                categories = activeCats,
                folders = currentFolders,
                settings = currentSettings
            ) { stage, currentPath, counts, partialFiles ->
                _scanProgress.update { prev ->
                    prev.copy(
                        currentStage = stage,
                        currentPath = currentPath,
                        counts = counts
                    )
                }
                if (partialFiles != null) {
                    _scannedFiles.value = partialFiles
                }
            }

            val finishedAt = System.currentTimeMillis()
            _scannedFiles.value = outcome.files
            _scanProgress.value = ScanProgress(
                isScanning = false,
                activeCategories = activeCats,
                currentStage = if (outcome.wasCancelled) "Scan cancelled" else "Scan complete",
                currentPath = "",
                counts = outcome.counts,
                lastCompletedAtMs = finishedAt,
                lastWasCancelled = outcome.wasCancelled,
                warnings = outcome.warnings
            )

            container.recoveryRepository.saveSession(
                ScanSessionEntity(
                    startedAtMs = startedAt,
                    finishedAtMs = finishedAt,
                    categoriesCsv = activeCats.joinToString(",") { it.key },
                    status = if (outcome.wasCancelled) "CANCELLED" else "COMPLETED",
                    totalInspected = outcome.counts.totalInspected,
                    realFound = outcome.counts.realFound,
                    skippedThumbnails = outcome.counts.skippedThumbnails,
                    skippedSmallOrLowRes = outcome.counts.skippedSmallOrLowRes,
                    skippedDuplicates = outcome.counts.skippedDuplicates,
                    skippedCorrupt = outcome.counts.skippedCorrupt,
                    totalBytesFound = outcome.counts.totalBytesFound,
                    sourcesUsed = outcome.sourcesUsed
                )
            )

            val summaryMsg = if (outcome.wasCancelled) {
                "Cancelled — ${outcome.counts.realFound} files kept"
            } else {
                "Found ${outcome.counts.realFound} real files (skipped ${outcome.counts.skippedThumbnails} thumbnails)"
            }
            _events.tryEmit(UiEvent.Message(summaryMsg))
            if (navigateWhenDone && !outcome.wasCancelled && outcome.counts.realFound > 0) {
                _events.tryEmit(UiEvent.NavigateToFiles)
            }
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
        scanJob = null
    }

    fun addFolderTree(treeUri: Uri) {
        viewModelScope.launch {
            try {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                getApplication<Application>().contentResolver.takePersistableUriPermission(treeUri, flags)
            } catch (_: SecurityException) {
                try {
                    getApplication<Application>().contentResolver.takePersistableUriPermission(
                        treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {
                }
            }
            val added = container.recoveryRepository.addFolder(treeUri)
            _events.tryEmit(UiEvent.Message("Added folder: ${added.displayName}"))
        }
    }

    fun setExportTree(treeUri: Uri) {
        viewModelScope.launch {
            val resolver = getApplication<Application>().contentResolver
            try {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                resolver.takePersistableUriPermission(treeUri, flags)
            } catch (_: Exception) {
                _events.tryEmit(UiEvent.Message("Could not acquire write permission for that folder"))
                return@launch
            }
            val hasWrite = resolver.persistedUriPermissions.any {
                it.uri == treeUri && it.isWritePermission
            }
            if (!hasWrite) {
                _events.tryEmit(UiEvent.Message("Selected folder is read-only — pick another destination"))
                return@launch
            }
            val label = container.recoveryRepository.extractReadableTreeName(treeUri)
            container.settingsRepository.update {
                it.copy(exportTreeUri = treeUri.toString(), exportTreeLabel = label)
            }
            _events.tryEmit(UiEvent.Message("Restore destination set to $label"))
        }
    }

    fun resetExportTree() {
        viewModelScope.launch {
            container.settingsRepository.update {
                it.copy(exportTreeUri = null, exportTreeLabel = null)
            }
            _events.tryEmit(UiEvent.Message("Restore destination reset to system folders"))
        }
    }

    fun toggleFolderEnabled(uriString: String, enabled: Boolean) {
        viewModelScope.launch {
            container.recoveryRepository.setFolderEnabled(uriString, enabled)
        }
    }

    fun removeFolder(uriString: String) {
        viewModelScope.launch {
            try {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                getApplication<Application>().contentResolver.releasePersistableUriPermission(
                    Uri.parse(uriString),
                    flags
                )
            } catch (_: Exception) {
            }
            container.recoveryRepository.removeFolder(uriString)
            _events.tryEmit(UiEvent.Message("Folder removed"))
        }
    }

    fun setCategoryFilter(category: RecoveryCategory?) {
        _activeCategoryFilter.value = category
    }

    fun setSourceFilter(source: FileSourceType?) {
        _activeSourceFilter.value = source
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSortOption(option: SortOption) {
        _sortOption.value = option
    }

    fun toggleGridView() {
        _isGridView.value = !_isGridView.value
    }

    fun toggleFileSelection(id: String) {
        _selectedFileIds.update { set ->
            if (id in set) set - id else set + id
        }
    }

    fun selectAllFiltered() {
        val ids = filteredFiles.value
            .filter { it.restoreStatus != RestoreStatus.RESTORED }
            .map { it.id }
            .toSet()
        _selectedFileIds.value = ids
    }

    fun clearSelection() {
        _selectedFileIds.value = emptySet()
    }

    /**
     * Requests native Android 11+ untrash for MediaStore trashed items.
     */
    fun untrashOriginalFiles(files: List<ScannedFile>) {
        val trashed = files.filter {
            it.sourceType == FileSourceType.MEDIA_TRASH && it.restoreStatus != RestoreStatus.RESTORED
        }
        if (trashed.isEmpty()) {
            _events.tryEmit(UiEvent.Message("No un-restored MediaStore Trash files selected"))
            return
        }
        if (trashed.size > MAX_UNTRASH_BATCH) {
            _events.tryEmit(UiEvent.Message("Untrash supports up to $MAX_UNTRASH_BATCH files per prompt — select fewer or use Export Copy"))
            return
        }
        val pi = container.recoveryExporter.createUntrashPendingIntent(trashed)
        if (pi == null) {
            // Fallback to byte-for-byte copy export
            restoreFilesByCopy(trashed)
            return
        }
        pendingUntrashIds = trashed.map { it.id }
        _events.tryEmit(UiEvent.LaunchUntrash(pi, pendingUntrashIds))
    }

    fun onUntrashResult(granted: Boolean) {
        val ids = pendingUntrashIds.toSet()
        pendingUntrashIds = emptyList()
        if (ids.isEmpty()) return

        if (granted) {
            val now = System.currentTimeMillis()
            val affected = _scannedFiles.value.filter { it.id in ids }
            _scannedFiles.update { list ->
                list.map { item ->
                    if (item.id in ids) item.copy(restoreStatus = RestoreStatus.RESTORED, restoreError = null)
                    else item
                }
            }
            _selectedFileIds.update { it - ids }
            viewModelScope.launch {
                affected.forEach { file ->
                    container.recoveryRepository.recordRestoredFile(
                        RestoredFileEntity(
                            displayName = file.displayName,
                            categoryKey = file.category.key,
                            sourceTypeLabel = file.sourceType.shortLabel,
                            mimeType = file.mimeType,
                            sizeBytes = file.sizeBytes,
                            width = file.width,
                            height = file.height,
                            durationMs = file.durationMs,
                            restoredUri = file.uriString,
                            destinationLabel = "Original Gallery location",
                            sha256Short = file.sha256Short,
                            restoredAtMs = now
                        )
                    )
                }
            }
            _events.tryEmit(UiEvent.Message("Untrashed ${affected.size} original file(s)"))
        } else {
            _events.tryEmit(UiEvent.Message("Untrash cancelled by user"))
        }
    }

    /**
     * Copies exact untouched bytes to MediaStore or user-selected SAF folder.
     */
    fun restoreFilesByCopy(files: List<ScannedFile>) {
        if (files.isEmpty()) return
        if (_restoreProgress.value.isRestoring) {
            _events.tryEmit(UiEvent.Message("Restore already in progress"))
            return
        }
        val currentSettings = settings.value
        restoreJob = viewModelScope.launch {
            var ok = 0
            var failed = 0
            _restoreProgress.value = RestoreProgress(true, 0, files.size, "")

            try {
                files.forEachIndexed { idx, file ->
                    _restoreProgress.value = RestoreProgress(true, idx + 1, files.size, file.displayName)
                    updateFileStatus(file.id, RestoreStatus.RESTORING, null)

                    val result = container.recoveryExporter.exportFile(
                        sourceUri = Uri.parse(file.uriString),
                        displayName = file.displayName,
                        mimeType = file.mimeType,
                        category = file.category,
                        expectedSizeBytes = file.sizeBytes,
                        customTreeUri = currentSettings.exportTreeUri,
                        customTreeLabel = currentSettings.exportTreeLabel
                    )

                    if (result.success && result.restoredUri != null) {
                        ok++
                        updateFileStatus(file.id, RestoreStatus.RESTORED, null)
                        container.recoveryRepository.recordRestoredFile(
                            RestoredFileEntity(
                                displayName = file.displayName,
                                categoryKey = file.category.key,
                                sourceTypeLabel = file.sourceType.shortLabel,
                                mimeType = file.mimeType,
                                sizeBytes = result.bytesWritten.takeIf { it > 0 } ?: file.sizeBytes,
                                width = file.width,
                                height = file.height,
                                durationMs = file.durationMs,
                                restoredUri = result.restoredUri,
                                destinationLabel = result.destinationLabel,
                                sha256Short = file.sha256Short,
                                restoredAtMs = System.currentTimeMillis()
                            )
                        )
                    } else {
                        failed++
                        updateFileStatus(file.id, RestoreStatus.FAILED, result.error ?: "Failed")
                    }
                }
            } catch (_: CancellationException) {
                _events.tryEmit(UiEvent.Message("Restore stopped ($ok restored)"))
            } finally {
                _restoreProgress.value = RestoreProgress(false, 0, 0, "")
                _selectedFileIds.update { it - files.map { f -> f.id }.toSet() }
            }

            if (ok > 0 || failed > 0) {
                val msg = if (failed == 0) {
                    "Restored $ok file(s) with verified byte count"
                } else {
                    "Restored $ok file(s), $failed failed"
                }
                _events.tryEmit(UiEvent.Message(msg))
            }
        }
    }

    fun restoreSelectedSmart() {
        val selected = _scannedFiles.value.filter {
            it.id in _selectedFileIds.value &&
                it.restoreStatus != RestoreStatus.RESTORED &&
                it.restoreStatus != RestoreStatus.RESTORING
        }
        if (selected.isEmpty()) {
            _selectedFileIds.value = emptySet()
            _events.tryEmit(UiEvent.Message("Selected files are already restored"))
            return
        }
        val onlyTrashed = selected.all { it.sourceType == FileSourceType.MEDIA_TRASH }
        if (onlyTrashed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && selected.size <= MAX_UNTRASH_BATCH) {
            untrashOriginalFiles(selected)
        } else {
            restoreFilesByCopy(selected)
        }
    }

    private fun updateFileStatus(id: String, status: RestoreStatus, error: String?) {
        _scannedFiles.update { list ->
            list.map { item ->
                if (item.id == id) item.copy(restoreStatus = status, restoreError = error) else item
            }
        }
    }

    fun importToVault(uris: List<Uri>) {
        if (uris.isEmpty() || _isImportingVault.value) return
        viewModelScope.launch {
            _isImportingVault.value = true
            try {
                val (ok, errors) = container.vaultRepository.importUris(uris)
                val msg = if (errors.isEmpty()) {
                    "Protected $ok file(s) in Safe Vault"
                } else {
                    "Protected $ok file(s), ${errors.size} failed"
                }
                _events.tryEmit(UiEvent.Message(msg))
            } finally {
                _isImportingVault.value = false
            }
        }
    }

    fun restoreVaultItem(item: VaultItemEntity) {
        viewModelScope.launch {
            val s = settings.value
            val result = container.vaultRepository.restoreItem(item, s.exportTreeUri, s.exportTreeLabel)
            if (result.success && result.restoredUri != null) {
                container.recoveryRepository.recordRestoredFile(
                    RestoredFileEntity(
                        displayName = item.displayName,
                        categoryKey = item.categoryKey,
                        sourceTypeLabel = FileSourceType.VAULT.shortLabel,
                        mimeType = item.mimeType,
                        sizeBytes = result.bytesWritten.takeIf { it > 0 } ?: item.sizeBytes,
                        width = item.width,
                        height = item.height,
                        durationMs = item.durationMs,
                        restoredUri = result.restoredUri,
                        destinationLabel = result.destinationLabel,
                        sha256Short = item.sha256Short,
                        restoredAtMs = System.currentTimeMillis()
                    )
                )
                _events.tryEmit(UiEvent.Message("Restored ${item.displayName}"))
            } else {
                _events.tryEmit(UiEvent.Message(result.error ?: "Restore failed"))
            }
        }
    }

    fun deleteVaultItem(id: Long) {
        viewModelScope.launch {
            container.vaultRepository.deleteItem(id)
            _events.tryEmit(UiEvent.Message("Removed from Safe Vault"))
        }
    }

    fun deleteRestoredLog(id: Long) {
        viewModelScope.launch {
            container.recoveryRepository.deleteRestoredLog(id)
        }
    }

    fun clearRestoredLog() {
        viewModelScope.launch {
            container.recoveryRepository.clearRestoredLog()
            _events.tryEmit(UiEvent.Message("Recovery log cleared"))
        }
    }

    fun clearScanHistory() {
        viewModelScope.launch {
            container.recoveryRepository.clearScanHistory()
            _events.tryEmit(UiEvent.Message("Scan history cleared"))
        }
    }

    fun clearPreviewCache() {
        container.previewLoader.clearCache()
        _events.tryEmit(UiEvent.Message("Preview memory cache cleared"))
    }

    fun updateSettings(transform: (FilterSettings) -> FilterSettings) {
        viewModelScope.launch {
            container.settingsRepository.update(transform)
        }
    }

    fun openExternal(uriString: String, mimeType: String) {
        _events.tryEmit(UiEvent.OpenUri(Uri.parse(uriString), mimeType.ifBlank { "*/*" }))
    }

    fun showMessage(text: String) {
        _events.tryEmit(UiEvent.Message(text))
    }

    override fun onCleared() {
        scanJob?.cancel()
        restoreJob?.cancel()
        container.previewLoader.clearCache()
        super.onCleared()
    }

    class Factory(private val app: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val container = (app as FileRestoreApp).container
            return RecoveryViewModel(app, container) as T
        }
    }

    private companion object {
        const val MAX_UNTRASH_BATCH = 100
    }
}
