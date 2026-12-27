package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.data.db.AppDatabase
import com.example.data.db.RestoredFileEntity
import com.example.data.db.SavedFolderEntity
import com.example.data.db.ScanSessionEntity
import com.example.data.model.FolderSourceItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RecoveryRepository(
    private val context: Context,
    private val database: AppDatabase
) {
    private val sessionDao = database.scanSessionDao()
    private val restoredDao = database.restoredFileDao()
    private val folderDao = database.savedFolderDao()

    val recentSessionsFlow: Flow<List<ScanSessionEntity>> = sessionDao.observeRecent()
    val restoredFilesFlow: Flow<List<RestoredFileEntity>> = restoredDao.observeAll()

    val savedFoldersFlow: Flow<List<FolderSourceItem>> = folderDao.observeAll().map { entities ->
        val validPersisted = context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri.toString() }
            .toSet()
        entities.map { entity ->
            FolderSourceItem(
                uriString = entity.uriString,
                displayName = entity.displayName,
                addedAt = entity.addedAtMs,
                isEnabled = entity.isEnabled,
                hasValidPermission = entity.uriString in validPersisted
            )
        }
    }

    suspend fun saveSession(session: ScanSessionEntity) = sessionDao.insert(session)
    suspend fun clearScanHistory() = sessionDao.clearAll()

    suspend fun recordRestoredFile(entity: RestoredFileEntity) = restoredDao.insert(entity)
    suspend fun deleteRestoredLog(id: Long) = restoredDao.deleteById(id)
    suspend fun clearRestoredLog() = restoredDao.clearAll()

    suspend fun addFolder(treeUri: Uri): FolderSourceItem {
        val label = extractReadableTreeName(treeUri)
        val now = System.currentTimeMillis()
        folderDao.upsert(
            SavedFolderEntity(
                uriString = treeUri.toString(),
                displayName = label,
                addedAtMs = now,
                isEnabled = true
            )
        )
        return FolderSourceItem(
            uriString = treeUri.toString(),
            displayName = label,
            addedAt = now,
            isEnabled = true,
            hasValidPermission = true
        )
    }

    suspend fun setFolderEnabled(uriString: String, enabled: Boolean) =
        folderDao.setEnabled(uriString, enabled)

    suspend fun removeFolder(uriString: String) = folderDao.delete(uriString)

    fun extractReadableTreeName(treeUri: Uri): String {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val cleaned = docId.substringAfter(':', docId).trim('/')
            when {
                cleaned.isEmpty() && docId.startsWith("primary") -> "Internal Storage"
                cleaned.isEmpty() -> docId
                else -> cleaned
            }
        } catch (_: Exception) {
            treeUri.lastPathSegment?.substringAfterLast(':') ?: "Folder"
        }
    }
}
