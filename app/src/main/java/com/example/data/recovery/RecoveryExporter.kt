package com.example.data.recovery

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.example.data.model.FileSourceType
import com.example.data.model.RecoveryCategory
import com.example.data.model.ScannedFile
import com.example.data.scanner.FileSignatureDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext

data class ExportResult(
    val success: Boolean,
    val restoredUri: String? = null,
    val destinationLabel: String = "",
    val bytesWritten: Long = 0L,
    val error: String? = null
)

/**
 * Restores files byte-for-byte without re-compression or thumbnail substitution.
 * Supports:
 * 1) Android 11+ MediaStore.createTrashRequest to untrash original files in-place.
 * 2) Verified buffered export to MediaStore (Pictures/Movies/Music/Download/Documents/FileRestore).
 * 3) Verified buffered export to a user-selected SAF tree URI.
 */
class RecoveryExporter(private val context: Context) {

    private val resolver: ContentResolver = context.contentResolver

    /**
     * Builds the system IntentSender for restoring trashed MediaStore items in place (API 30+).
     */
    fun createUntrashPendingIntent(files: List<ScannedFile>): PendingIntent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val uris = files
            .filter { it.sourceType == FileSourceType.MEDIA_TRASH }
            .map { Uri.parse(it.uriString) }
        if (uris.isEmpty()) return null
        return try {
            MediaStore.createTrashRequest(resolver, uris, false)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Exports exact untouched bytes to either the user's custom SAF folder or the appropriate
     * MediaStore public collection, verifying written byte count before marking complete.
     */
    suspend fun exportFile(
        sourceUri: Uri,
        displayName: String,
        mimeType: String,
        category: RecoveryCategory,
        expectedSizeBytes: Long,
        customTreeUri: String?,
        customTreeLabel: String?
    ): ExportResult = withContext(Dispatchers.IO) {
        val safeName = FileSignatureDetector.cleanRestorableDisplayName(displayName)
        if (!customTreeUri.isNullOrBlank()) {
            val hasWrite = resolver.persistedUriPermissions.any {
                it.uri.toString() == customTreeUri && it.isWritePermission
            }
            if (!hasWrite) {
                return@withContext ExportResult(
                    false,
                    error = "Write permission missing for ${customTreeLabel ?: "custom folder"} — re-select it in Settings"
                )
            }
            exportToSafTree(
                sourceUri = sourceUri,
                fileName = safeName,
                mimeType = mimeType,
                treeUri = Uri.parse(customTreeUri),
                treeLabel = customTreeLabel ?: "Custom Folder",
                expectedSizeBytes = expectedSizeBytes
            )
        } else {
            exportToSystemCollection(
                sourceUri = sourceUri,
                fileName = safeName,
                mimeType = mimeType,
                category = category,
                expectedSizeBytes = expectedSizeBytes
            )
        }
    }

    private suspend fun exportToSafTree(
        sourceUri: Uri,
        fileName: String,
        mimeType: String,
        treeUri: Uri,
        treeLabel: String,
        expectedSizeBytes: Long
    ): ExportResult {
        var createdDocUri: Uri? = null
        return try {
            val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            val safeMime = mimeType.ifBlank { "application/octet-stream" }
            createdDocUri = DocumentsContract.createDocument(resolver, parentDocUri, safeMime, fileName)
                ?: return ExportResult(false, error = "Could not create file in $treeLabel")

            val written = copyBytesVerified(sourceUri, createdDocUri, expectedSizeBytes)
            ExportResult(
                success = true,
                restoredUri = createdDocUri.toString(),
                destinationLabel = "$treeLabel/$fileName",
                bytesWritten = written
            )
        } catch (e: Exception) {
            createdDocUri?.let {
                try {
                    DocumentsContract.deleteDocument(resolver, it)
                } catch (_: Exception) {
                }
            }
            ExportResult(false, error = e.localizedMessage ?: "Export failed")
        }
    }

    private suspend fun exportToSystemCollection(
        sourceUri: Uri,
        fileName: String,
        mimeType: String,
        category: RecoveryCategory,
        expectedSizeBytes: Long
    ): ExportResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val safeMime = mimeType.ifBlank { "application/octet-stream" }
            // Android 10+ strictly enforces collection-to-MIME matching; route mismatched types to Downloads
            val (collectionUri, relDir) = when {
                category == RecoveryCategory.PHOTOS && safeMime.startsWith("image/") ->
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                        "${Environment.DIRECTORY_PICTURES}/FileRestore"
                category == RecoveryCategory.VIDEOS && safeMime.startsWith("video/") ->
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                        "${Environment.DIRECTORY_MOVIES}/FileRestore"
                category == RecoveryCategory.AUDIO && safeMime.startsWith("audio/") ->
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                        "${Environment.DIRECTORY_MUSIC}/FileRestore"
                else ->
                    MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                        "${Environment.DIRECTORY_DOWNLOADS}/FileRestore"
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, safeMime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            var targetUri: Uri? = null
            return try {
                targetUri = resolver.insert(collectionUri, values)
                    ?: return ExportResult(false, error = "Could not create destination in $relDir")
                val written = copyBytesVerified(sourceUri, targetUri, expectedSizeBytes)
                val finalizeValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(targetUri, finalizeValues, null, null)
                ExportResult(
                    success = true,
                    restoredUri = targetUri.toString(),
                    destinationLabel = "$relDir/$fileName",
                    bytesWritten = written
                )
            } catch (e: Exception) {
                targetUri?.let {
                    try {
                        resolver.delete(it, null, null)
                    } catch (_: Exception) {
                    }
                }
                ExportResult(false, error = e.localizedMessage ?: "Restore failed")
            }
        } else {
            // Legacy API 24-28 export
            val baseDir = when (category) {
                RecoveryCategory.PHOTOS -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                RecoveryCategory.VIDEOS -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                RecoveryCategory.AUDIO -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                else -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            }
            val outDir = File(baseDir, "FileRestore").apply { mkdirs() }
            val outFile = uniqueFile(outDir, fileName)
            return try {
                val written = copyToLegacyFile(sourceUri, outFile, expectedSizeBytes)
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(outFile.absolutePath),
                    arrayOf(mimeType),
                    null
                )
                ExportResult(
                    success = true,
                    restoredUri = Uri.fromFile(outFile).toString(),
                    destinationLabel = "${outDir.name}/${outFile.name}",
                    bytesWritten = written
                )
            } catch (e: Exception) {
                outFile.delete()
                ExportResult(false, error = e.localizedMessage ?: "Legacy restore failed")
            }
        }
    }

    private suspend fun copyBytesVerified(
        sourceUri: Uri,
        destUri: Uri,
        expectedSizeBytes: Long
    ): Long {
        val input = resolver.openInputStream(sourceUri)
            ?: throw IllegalStateException("Cannot open source file")
        var total = 0L
        input.use { src ->
            val output = resolver.openOutputStream(destUri, "w")
                ?: throw IllegalStateException("Cannot open destination stream")
            output.use { dst ->
                val buffer = ByteArray(COPY_BUFFER_BYTES)
                var read = src.read(buffer)
                while (read >= 0) {
                    coroutineContext.ensureActive()
                    if (read > 0) {
                        dst.write(buffer, 0, read)
                        total += read
                    }
                    read = src.read(buffer)
                }
                dst.flush()
            }
        }
        if (total == 0L) {
            throw IllegalStateException("Source file returned 0 bytes")
        }
        if (expectedSizeBytes > 0L && total != expectedSizeBytes) {
            throw IllegalStateException("Incomplete copy ($total / $expectedSizeBytes bytes)")
        }
        return total
    }

    private suspend fun copyToLegacyFile(
        sourceUri: Uri,
        destFile: File,
        expectedSizeBytes: Long
    ): Long {
        val input = resolver.openInputStream(sourceUri)
            ?: throw IllegalStateException("Cannot open source file")
        var total = 0L
        input.use { src ->
            FileOutputStream(destFile).use { dst ->
                val buffer = ByteArray(COPY_BUFFER_BYTES)
                var read = src.read(buffer)
                while (read >= 0) {
                    coroutineContext.ensureActive()
                    if (read > 0) {
                        dst.write(buffer, 0, read)
                        total += read
                    }
                    read = src.read(buffer)
                }
                dst.fd.sync()
            }
        }
        if (total == 0L) throw IllegalStateException("Source file returned 0 bytes")
        if (expectedSizeBytes > 0L && total != expectedSizeBytes) {
            throw IllegalStateException("Incomplete copy ($total / $expectedSizeBytes bytes)")
        }
        return total
    }

    private fun uniqueFile(dir: File, name: String): File {
        val candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val ext = FileSignatureDetector.extractExtension(name)
        val base = if (ext.isNotEmpty()) name.substringBeforeLast('.') else name
        var idx = 1
        while (idx < 10_000) {
            val nextName = if (ext.isNotEmpty()) "${base}_$idx.$ext" else "${base}_$idx"
            val next = File(dir, nextName)
            if (!next.exists()) return next
            idx++
        }
        return File(dir, "${System.currentTimeMillis()}_$name")
    }

    private companion object {
        const val COPY_BUFFER_BYTES = 64 * 1024
    }
}
