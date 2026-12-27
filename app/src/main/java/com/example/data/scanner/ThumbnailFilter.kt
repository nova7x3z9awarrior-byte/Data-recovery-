package com.example.data.scanner

import com.example.data.model.FilterSettings
import com.example.data.model.RecoveryCategory
import java.util.Locale

/**
 * Enforces anti-thumbnail and quality rules so the scanner never presents fake cache previews
 * as recovered photos or videos.
 */
object ThumbnailFilter {

    private val THUMBNAIL_DIR_SEGMENTS = setOf(
        ".thumbnails",
        "thumbnails",
        "thumbnail",
        ".thumbdata",
        "thumb",
        ".cache",
        "cache",
        "image_manager_disk_cache",
        "coil_cache",
        "glide_cache",
        "fresco_cache",
        "volley",
        ".stickers",
        "stickers",
        "emojis"
    )

    private val TRASH_OR_HIDDEN_SEGMENTS = setOf(
        ".trash",
        ".trashed",
        "trash",
        ".recycle",
        "recycle",
        "recyclebin",
        ".recyclebin",
        "recently deleted",
        ".lost",
        "lost+found",
        ".shared",
        ".statuses",
        ".sent"
    )

    fun isThumbnailOrCachePath(path: String, fileName: String): Boolean {
        val lowerName = fileName.lowercase(Locale.ROOT)
        if (lowerName == ".nomedia" || lowerName.startsWith(".thumbdata") || lowerName.endsWith(".thumb")) {
            return true
        }
        val normalized = path.replace('\\', '/').lowercase(Locale.ROOT)
        val segments = normalized.split('/')
        for (seg in segments) {
            if (seg in THUMBNAIL_DIR_SEGMENTS) return true
            if (seg.startsWith(".thumbdata")) return true
        }
        return false
    }

    fun isHiddenOrTrashPath(path: String, fileName: String): Boolean {
        if (fileName.startsWith(".trashed-") || fileName.startsWith(".pending-")) return true
        val normalized = path.replace('\\', '/').lowercase(Locale.ROOT)
        val segments = normalized.split('/')
        for (seg in segments) {
            if (seg in TRASH_OR_HIDDEN_SEGMENTS) return true
            if (seg.startsWith(".") && seg.length > 1 && seg !in THUMBNAIL_DIR_SEGMENTS) return true
        }
        return false
    }

    fun isHiddenDirectoryName(name: String): Boolean {
        return name.startsWith(".") && name != "." && name != ".."
    }

    fun passesSizeCheck(
        sizeBytes: Long,
        category: RecoveryCategory,
        settings: FilterSettings
    ): Boolean {
        if (sizeBytes <= 0L) return false
        return sizeBytes >= settings.minSizeBytesFor(category)
    }

    fun passesImageDimensionCheck(
        width: Int,
        height: Int,
        category: RecoveryCategory,
        settings: FilterSettings
    ): Boolean {
        if (category != RecoveryCategory.PHOTOS) return true
        // Only reject when real dimensions were decoded successfully
        if (width <= 0 || height <= 0) return true
        val minDim = settings.minImageDimensionPx.coerceAtLeast(0)
        if (minDim == 0) return true
        return width >= minDim || height >= minDim
    }
}
