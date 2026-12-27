package com.example.data.model

import androidx.compose.runtime.Immutable

enum class RecoveryCategory(val label: String, val key: String) {
    PHOTOS("Photos", "PHOTOS"),
    VIDEOS("Videos", "VIDEOS"),
    AUDIO("Audio", "AUDIO"),
    DOCUMENTS("Documents", "DOCUMENTS"),
    OTHER("Other", "OTHER");

    companion object {
        fun fromKey(key: String): RecoveryCategory =
            entries.firstOrNull { it.key == key } ?: OTHER
    }
}

enum class FileSourceType(val label: String, val shortLabel: String) {
    MEDIA_TRASH("MediaStore Trash", "TRASH"),
    MEDIA_PENDING("MediaStore Pending", "PENDING"),
    MEDIA_LIBRARY("Media Library", "LIBRARY"),
    SAF_HIDDEN("Hidden / Trash Folder", "HIDDEN"),
    SAF_ORPHAN("Orphan / Broken Ext", "ORPHAN"),
    SAF_FOLDER("Folder Scan", "FOLDER"),
    VAULT("Safe Vault", "VAULT")
}

enum class RestoreStatus {
    RECOVERABLE,
    RESTORING,
    RESTORED,
    FAILED
}

enum class SortOption(val label: String) {
    NEWEST("Newest"),
    LARGEST("Largest"),
    NAME("Name A–Z"),
    SOURCE("Source")
}

enum class MediaPermissionState {
    GRANTED,
    PARTIAL,
    DENIED
}

@Immutable
data class ScannedFile(
    val id: String,
    val uriString: String,
    val displayName: String,
    val originalPath: String,
    val category: RecoveryCategory,
    val sourceType: FileSourceType,
    val mimeType: String,
    val detectedExtension: String?,
    val signatureLabel: String,
    val signatureVerified: Boolean,
    val sizeBytes: Long,
    val dateModifiedMs: Long,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val sha256Short: String = "",
    val mediaStoreId: Long? = null,
    val restoreStatus: RestoreStatus = RestoreStatus.RECOVERABLE,
    val restoreError: String? = null
)

@Immutable
data class FilterSettings(
    val excludeThumbnailsAndCache: Boolean = true,
    val verifyMagicBytes: Boolean = true,
    val scanHiddenFolders: Boolean = true,
    val includeMediaTrash: Boolean = true,
    val includeMediaPending: Boolean = true,
    val includeMediaLibrary: Boolean = false,
    val deduplicateFiles: Boolean = true,
    val minPhotoSizeKb: Int = 10,
    val minVideoSizeKb: Int = 50,
    val minAudioSizeKb: Int = 10,
    val minDocSizeKb: Int = 1,
    val minImageDimensionPx: Int = 300,
    val exportTreeUri: String? = null,
    val exportTreeLabel: String? = null
) {
    fun minSizeBytesFor(category: RecoveryCategory): Long = when (category) {
        RecoveryCategory.PHOTOS -> minPhotoSizeKb.coerceAtLeast(0) * 1024L
        RecoveryCategory.VIDEOS -> minVideoSizeKb.coerceAtLeast(0) * 1024L
        RecoveryCategory.AUDIO -> minAudioSizeKb.coerceAtLeast(0) * 1024L
        RecoveryCategory.DOCUMENTS -> minDocSizeKb.coerceAtLeast(0) * 1024L
        RecoveryCategory.OTHER -> 1024L
    }
}

@Immutable
data class ScanCounts(
    val totalInspected: Int = 0,
    val realFound: Int = 0,
    val photosFound: Int = 0,
    val videosFound: Int = 0,
    val audioFound: Int = 0,
    val documentsFound: Int = 0,
    val otherFound: Int = 0,
    val skippedThumbnails: Int = 0,
    val skippedSmallOrLowRes: Int = 0,
    val skippedDuplicates: Int = 0,
    val skippedCorrupt: Int = 0,
    val totalBytesFound: Long = 0L
) {
    fun countFor(category: RecoveryCategory): Int = when (category) {
        RecoveryCategory.PHOTOS -> photosFound
        RecoveryCategory.VIDEOS -> videosFound
        RecoveryCategory.AUDIO -> audioFound
        RecoveryCategory.DOCUMENTS -> documentsFound
        RecoveryCategory.OTHER -> otherFound
    }
}

@Immutable
data class ScanProgress(
    val isScanning: Boolean = false,
    val activeCategories: Set<RecoveryCategory> = emptySet(),
    val currentStage: String = "",
    val currentPath: String = "",
    val counts: ScanCounts = ScanCounts(),
    val lastCompletedAtMs: Long = 0L,
    val lastWasCancelled: Boolean = false,
    val warnings: List<String> = emptyList()
)

@Immutable
data class RestoreProgress(
    val isRestoring: Boolean = false,
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentName: String = ""
)

@Immutable
data class FolderSourceItem(
    val uriString: String,
    val displayName: String,
    val addedAt: Long,
    val isEnabled: Boolean,
    val hasValidPermission: Boolean = true
)

@Immutable
data class SignatureResult(
    val category: RecoveryCategory,
    val mimeType: String,
    val extension: String,
    val label: String,
    val isVerified: Boolean,
    val isCorruptOrZeroed: Boolean
)
