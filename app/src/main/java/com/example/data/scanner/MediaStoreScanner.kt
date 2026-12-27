package com.example.data.scanner

import android.content.ContentResolver
import android.content.ContentUris
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import com.example.data.model.FileSourceType
import com.example.data.model.FilterSettings
import com.example.data.model.RecoveryCategory
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class RawCandidate(
    val uri: Uri,
    val displayName: String,
    val relativePath: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val dateModifiedMs: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val sourceType: FileSourceType,
    val categoryHint: RecoveryCategory,
    val mediaStoreId: Long? = null
)

/**
 * Queries MediaStore for genuine full-resolution trashed, pending, and (optionally) accessible
 * media items across API 24–37+.
 */
class MediaStoreScanner(private val resolver: ContentResolver) {

    suspend fun scan(
        categories: Set<RecoveryCategory>,
        settings: FilterSettings,
        onCandidate: suspend (RawCandidate) -> Unit,
        onWarning: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (settings.includeMediaTrash) {
                scanMediaStoreMode(
                    categories = categories,
                    matchMode = MatchMode.TRASHED,
                    sourceType = FileSourceType.MEDIA_TRASH,
                    onCandidate = onCandidate,
                    onWarning = onWarning
                )
            }
            if (settings.includeMediaPending) {
                scanMediaStoreMode(
                    categories = categories,
                    matchMode = MatchMode.PENDING,
                    sourceType = FileSourceType.MEDIA_PENDING,
                    onCandidate = onCandidate,
                    onWarning = onWarning
                )
            }
        } else if (settings.includeMediaTrash || settings.includeMediaPending) {
            onWarning("Android 10 and older do not expose system trash via MediaStore. Add folders via Add Folder to deep scan hidden files.")
        }

        if (settings.includeMediaLibrary) {
            scanMediaStoreMode(
                categories = categories,
                matchMode = MatchMode.DEFAULT,
                sourceType = FileSourceType.MEDIA_LIBRARY,
                onCandidate = onCandidate,
                onWarning = onWarning
            )
        }
    }

    private enum class MatchMode { TRASHED, PENDING, DEFAULT }

    private suspend fun scanMediaStoreMode(
        categories: Set<RecoveryCategory>,
        matchMode: MatchMode,
        sourceType: FileSourceType,
        onCandidate: suspend (RawCandidate) -> Unit,
        onWarning: (String) -> Unit
    ) {
        val collections = buildCollections(categories)
        val seenIds = HashSet<Long>(256)
        for ((collectionUri, defaultCat) in collections) {
            currentCoroutineContext().ensureActive()
            val projection = buildProjection(defaultCat)
            try {
                val cursor = queryCollection(collectionUri, projection, matchMode)
                cursor?.use { c ->
                    readCursor(c, collectionUri, defaultCat, sourceType, seenIds, onCandidate)
                }
            } catch (_: SecurityException) {
                onWarning("Media access denied for ${defaultCat.label} (${sourceType.shortLabel})")
            } catch (e: Exception) {
                onWarning("Could not query ${defaultCat.label}: ${e.localizedMessage ?: "error"}")
            }
        }
    }

    private fun buildCollections(categories: Set<RecoveryCategory>): List<Pair<Uri, RecoveryCategory>> {
        val list = mutableListOf<Pair<Uri, RecoveryCategory>>()
        val volume = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.VOLUME_EXTERNAL
        } else {
            "external"
        }
        if (RecoveryCategory.PHOTOS in categories) {
            list += MediaStore.Images.Media.getContentUri(volume) to RecoveryCategory.PHOTOS
        }
        if (RecoveryCategory.VIDEOS in categories) {
            list += MediaStore.Video.Media.getContentUri(volume) to RecoveryCategory.VIDEOS
        }
        if (RecoveryCategory.AUDIO in categories) {
            list += MediaStore.Audio.Media.getContentUri(volume) to RecoveryCategory.AUDIO
        }
        if (RecoveryCategory.DOCUMENTS in categories || RecoveryCategory.OTHER in categories) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                list += MediaStore.Downloads.getContentUri(volume) to RecoveryCategory.DOCUMENTS
            }
            list += MediaStore.Files.getContentUri(volume) to RecoveryCategory.OTHER
        }
        return list
    }

    private fun buildProjection(category: RecoveryCategory): Array<String> {
        val cols = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cols += MediaStore.MediaColumns.RELATIVE_PATH
            cols += MediaStore.MediaColumns.WIDTH
            cols += MediaStore.MediaColumns.HEIGHT
        } else {
            @Suppress("DEPRECATION")
            cols += MediaStore.MediaColumns.DATA
            if (category == RecoveryCategory.PHOTOS || category == RecoveryCategory.VIDEOS) {
                cols += MediaStore.MediaColumns.WIDTH
                cols += MediaStore.MediaColumns.HEIGHT
            }
        }
        if (category == RecoveryCategory.VIDEOS || category == RecoveryCategory.AUDIO) {
            cols += MediaStore.MediaColumns.DURATION
        }
        return cols.toTypedArray()
    }

    private fun queryCollection(
        collectionUri: Uri,
        projection: Array<String>,
        matchMode: MatchMode
    ): Cursor? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val args = Bundle().apply {
                when (matchMode) {
                    MatchMode.TRASHED -> putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
                    MatchMode.PENDING -> putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_ONLY)
                    MatchMode.DEFAULT -> {
                        putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
                        putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_EXCLUDE)
                    }
                }
                putStringArray(
                    ContentResolver.QUERY_ARG_SORT_COLUMNS,
                    arrayOf(MediaStore.MediaColumns.DATE_MODIFIED)
                )
                putInt(
                    ContentResolver.QUERY_ARG_SORT_DIRECTION,
                    ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
                )
            }
            resolver.query(collectionUri, projection, args, null)
        } else {
            resolver.query(
                collectionUri,
                projection,
                null,
                null,
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )
        }
    }

    private suspend fun readCursor(
        cursor: Cursor,
        collectionUri: Uri,
        defaultCategory: RecoveryCategory,
        sourceType: FileSourceType,
        seenIds: HashSet<Long>,
        onCandidate: suspend (RawCandidate) -> Unit
    ) {
        val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
        if (idCol < 0) return
        val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
        val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
        val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
        val dateCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
        val widthCol = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
        val heightCol = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
        val durationCol = cursor.getColumnIndex(MediaStore.MediaColumns.DURATION)
        val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
        } else -1
        @Suppress("DEPRECATION")
        val dataCol = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
        } else -1

        while (cursor.moveToNext()) {
            currentCoroutineContext().ensureActive()
            val id = cursor.getLong(idCol)
            // Prevent cross-collection duplicates (e.g., same _ID appearing in both Downloads and Files)
            if (!seenIds.add(id)) continue

            val name = if (nameCol >= 0 && !cursor.isNull(nameCol)) cursor.getString(nameCol) else "file_$id"
            val mime = if (mimeCol >= 0 && !cursor.isNull(mimeCol)) cursor.getString(mimeCol) else null
            val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
            val dateSec = if (dateCol >= 0 && !cursor.isNull(dateCol)) cursor.getLong(dateCol) else 0L
            val width = if (widthCol >= 0 && !cursor.isNull(widthCol)) cursor.getInt(widthCol) else 0
            val height = if (heightCol >= 0 && !cursor.isNull(heightCol)) cursor.getInt(heightCol) else 0
            val duration = if (durationCol >= 0 && !cursor.isNull(durationCol)) cursor.getLong(durationCol) else 0L
            val path = when {
                relPathCol >= 0 && !cursor.isNull(relPathCol) -> cursor.getString(relPathCol)
                dataCol >= 0 && !cursor.isNull(dataCol) -> cursor.getString(dataCol)
                else -> defaultCategory.label
            }
            val itemUri = ContentUris.withAppendedId(collectionUri, id)
            val ext = FileSignatureDetector.extractExtension(name)
            val resolvedCategory = FileSignatureDetector.categoryFromHint(ext, mime)

            // When querying MediaStore.Files for docs/other, avoid re-emitting photos/videos/audio
            if (defaultCategory == RecoveryCategory.OTHER &&
                resolvedCategory in setOf(RecoveryCategory.PHOTOS, RecoveryCategory.VIDEOS, RecoveryCategory.AUDIO)
            ) {
                continue
            }

            onCandidate(
                RawCandidate(
                    uri = itemUri,
                    displayName = name,
                    relativePath = path,
                    mimeType = mime,
                    sizeBytes = size,
                    dateModifiedMs = if (dateSec > 10_000_000_000L) dateSec else dateSec * 1000L,
                    width = width,
                    height = height,
                    durationMs = duration,
                    sourceType = sourceType,
                    categoryHint = resolvedCategory,
                    mediaStoreId = id
                )
            )
        }
    }
}
