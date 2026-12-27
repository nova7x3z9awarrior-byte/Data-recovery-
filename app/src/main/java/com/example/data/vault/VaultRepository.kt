package com.example.data.vault

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.db.VaultDao
import com.example.data.db.VaultItemEntity
import com.example.data.model.RecoveryCategory
import com.example.data.recovery.ExportResult
import com.example.data.recovery.RecoveryExporter
import com.example.data.scanner.FileSignatureDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Manages app-private full-resolution local backups immune to accidental gallery deletion.
 */
class VaultRepository(
    private val context: Context,
    private val vaultDao: VaultDao,
    private val exporter: RecoveryExporter
) {
    private val resolver = context.contentResolver
    private val vaultDir: File
        get() = File(context.filesDir, "vault").apply { if (!exists()) mkdirs() }

    val itemsFlow: Flow<List<VaultItemEntity>> = vaultDao.observeAll()

    suspend fun importUris(uris: List<Uri>): Pair<Int, List<String>> = withContext(Dispatchers.IO) {
        var successCount = 0
        val errors = mutableListOf<String>()
        for (uri in uris) {
            val result = importSingleUri(uri)
            if (result.isSuccess) {
                successCount++
            } else {
                errors.add(result.exceptionOrNull()?.localizedMessage ?: "Import failed")
            }
        }
        successCount to errors
    }

    private suspend fun importSingleUri(uri: Uri): Result<Long> {
        var targetFile: File? = null
        return try {
            val (displayName, reportedSize) = queryDisplayMeta(uri)
            val reportedMime = resolver.getType(uri)
            val sig = FileSignatureDetector.inspectUri(resolver, uri, displayName, reportedMime)
            val ext = sig?.extension?.takeIf { it.isNotEmpty() }
                ?: FileSignatureDetector.extractExtension(displayName).takeIf { it.isNotEmpty() }
            val safeName = FileSignatureDetector.ensureExtension(displayName, ext)
            val storedName = "${UUID.randomUUID()}${if (!ext.isNullOrEmpty()) ".$ext" else ""}"
            targetFile = File(vaultDir, storedName)

            val input = resolver.openInputStream(uri)
                ?: return Result.failure(IllegalStateException("Cannot read $displayName"))
            var written = 0L
            input.use { src ->
                FileOutputStream(targetFile).use { dst ->
                    val buffer = ByteArray(64 * 1024)
                    var read = src.read(buffer)
                    while (read >= 0) {
                        if (read > 0) {
                            dst.write(buffer, 0, read)
                            written += read
                        }
                        read = src.read(buffer)
                    }
                    dst.fd.sync()
                }
            }

            if (written <= 0L) {
                targetFile.delete()
                return Result.failure(IllegalStateException("$displayName is empty"))
            }

            val finalSize = if (written > 0L) written else reportedSize
            val category = sig?.category ?: FileSignatureDetector.categoryFromHint(ext.orEmpty(), reportedMime)
            val (w, h) = if (category == RecoveryCategory.PHOTOS) {
                FileSignatureDetector.readImageBounds(resolver, Uri.fromFile(targetFile))
            } else 0 to 0
            val fp = FileSignatureDetector.computeFingerprint(
                resolver,
                Uri.fromFile(targetFile),
                finalSize
            )?.take(10).orEmpty()

            val entity = VaultItemEntity(
                displayName = safeName,
                categoryKey = category.key,
                mimeType = sig?.mimeType ?: reportedMime ?: "application/octet-stream",
                sizeBytes = finalSize,
                width = w,
                height = h,
                durationMs = 0L,
                internalPath = targetFile.absolutePath,
                sha256Short = fp,
                addedAtMs = System.currentTimeMillis()
            )
            val rowId = vaultDao.insert(entity)
            Result.success(rowId)
        } catch (e: Exception) {
            targetFile?.delete()
            Result.failure(e)
        }
    }

    suspend fun restoreItem(
        item: VaultItemEntity,
        customTreeUri: String?,
        customTreeLabel: String?
    ): ExportResult = withContext(Dispatchers.IO) {
        val file = File(item.internalPath)
        if (!file.exists()) {
            return@withContext ExportResult(false, error = "Vault file missing on disk")
        }
        exporter.exportFile(
            sourceUri = Uri.fromFile(file),
            displayName = item.displayName,
            mimeType = item.mimeType,
            category = RecoveryCategory.fromKey(item.categoryKey),
            expectedSizeBytes = item.sizeBytes,
            customTreeUri = customTreeUri,
            customTreeLabel = customTreeLabel
        )
    }

    suspend fun deleteItem(id: Long) = withContext(Dispatchers.IO) {
        val item = vaultDao.getById(id) ?: return@withContext
        val file = File(item.internalPath)
        if (file.exists()) file.delete()
        vaultDao.deleteById(id)
    }

    private fun queryDisplayMeta(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file_${System.currentTimeMillis()}"
        var size = 0L
        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) {
                        val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !c.isNull(nameIdx)) name = c.getString(nameIdx)
                        if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx)
                    }
                }
        } catch (_: Exception) {
        }
        return name to size
    }
}
