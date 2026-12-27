package com.example.data.scanner

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import com.example.data.model.FileSourceType
import com.example.data.model.FilterSettings
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.ArrayDeque

/**
 * High-speed recursive Storage Access Framework (SAF) scanner using direct DocumentsContract
 * cursor queries (avoids slow per-file DocumentFile IPC overhead) with cycle protection and
 * hidden/trash folder discovery.
 */
class SafFolderScanner(private val resolver: ContentResolver) {

    private val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED
    )

    suspend fun scanTree(
        treeUri: Uri,
        rootLabel: String,
        settings: FilterSettings,
        onDirectoryEntered: (String) -> Unit,
        onCandidate: suspend (RawCandidate) -> Unit,
        onThumbnailSkipped: () -> Unit,
        onWarning: (String) -> Unit
    ) {
        val rootDocId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (e: Exception) {
            onWarning("Invalid folder URI: $rootLabel")
            return
        }

        data class DirNode(val docId: String, val displayPath: String, val depth: Int)

        val queue = ArrayDeque<DirNode>()
        val visited = HashSet<String>(128)
        queue.add(DirNode(rootDocId, rootLabel, 0))
        visited.add(rootDocId)

        var dirsVisited = 0
        while (queue.isNotEmpty() && dirsVisited < MAX_DIRS_PER_TREE) {
            currentCoroutineContext().ensureActive()
            val node = queue.removeFirst()
            dirsVisited++
            onDirectoryEntered(node.displayPath)

            val childrenUri = try {
                DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, node.docId)
            } catch (_: Exception) {
                continue
            }

            try {
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    val dateCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                    if (idCol < 0) return@use

                    while (cursor.moveToNext()) {
                        currentCoroutineContext().ensureActive()
                        val childId = cursor.getString(idCol) ?: continue
                        val name = if (nameCol >= 0 && !cursor.isNull(nameCol)) cursor.getString(nameCol) else childId
                        val mime = if (mimeCol >= 0 && !cursor.isNull(mimeCol)) cursor.getString(mimeCol) else null
                        val sizeRaw = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else -1L
                        val modified = if (dateCol >= 0 && !cursor.isNull(dateCol)) cursor.getLong(dateCol) else 0L
                        val fullPath = "${node.displayPath}/$name"

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (node.depth >= MAX_DEPTH || childId in visited) continue
                            if (settings.excludeThumbnailsAndCache && ThumbnailFilter.isThumbnailOrCachePath(fullPath, name)) {
                                onThumbnailSkipped()
                                continue
                            }
                            if (!settings.scanHiddenFolders && ThumbnailFilter.isHiddenDirectoryName(name)) {
                                continue
                            }
                            visited.add(childId)
                            queue.add(DirNode(childId, fullPath, node.depth + 1))
                        } else {
                            val fileUri = try {
                                DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                            } catch (_: Exception) {
                                continue
                            }
                            val isHiddenOrTrash = ThumbnailFilter.isHiddenOrTrashPath(node.displayPath, name)
                            val isOrphan = FileSignatureDetector.hasBrokenOrMissingExtension(name)
                            val sourceType = when {
                                isHiddenOrTrash -> FileSourceType.SAF_HIDDEN
                                isOrphan -> FileSourceType.SAF_ORPHAN
                                else -> FileSourceType.SAF_FOLDER
                            }
                            val ext = FileSignatureDetector.extractExtension(name)
                            val hint = FileSignatureDetector.categoryFromHint(ext, mime)
                            val resolvedSize = if (sizeRaw > 0L) sizeRaw else resolveFileSize(fileUri)

                            onCandidate(
                                RawCandidate(
                                    uri = fileUri,
                                    displayName = name,
                                    relativePath = node.displayPath,
                                    mimeType = mime,
                                    sizeBytes = resolvedSize,
                                    dateModifiedMs = modified,
                                    width = 0,
                                    height = 0,
                                    durationMs = 0L,
                                    sourceType = sourceType,
                                    categoryHint = hint,
                                    mediaStoreId = null
                                )
                            )
                        }
                    }
                }
            } catch (_: SecurityException) {
                onWarning("Permission lost while scanning ${node.displayPath}")
                break
            } catch (e: Exception) {
                onWarning("Skipped ${node.displayPath}: ${e.localizedMessage ?: "read error"}")
            }
        }
        if (queue.isNotEmpty() && dirsVisited >= MAX_DIRS_PER_TREE) {
            onWarning("Reached $MAX_DIRS_PER_TREE subfolder limit in $rootLabel — add specific subfolders for deeper scan.")
        }
    }

    private fun resolveFileSize(uri: Uri): Long {
        return try {
            resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                pfd.statSize.coerceAtLeast(0L)
            } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private companion object {
        const val MAX_DEPTH = 10
        const val MAX_DIRS_PER_TREE = 1500
    }
}
