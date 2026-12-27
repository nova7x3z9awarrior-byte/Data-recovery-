package com.example.data.preview

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.data.model.RecoveryCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Memory-bounded local preview loader strictly for UI rendering.
 * Never alters or replaces original files during restore.
 */
class LocalPreviewLoader(private val resolver: ContentResolver) {

    private val maxCacheKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 16L)
        .toInt()
        .coerceIn(4 * 1024, 24 * 1024)

    private val cache = object : LruCache<String, ImageBitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return ((value.width.toLong() * value.height.toLong() * 4L) / 1024L).toInt().coerceAtLeast(1)
        }
    }

    fun getCached(key: String): ImageBitmap? = cache.get(key)

    fun clearCache() {
        cache.evictAll()
    }

    suspend fun loadPreview(
        uriString: String,
        category: RecoveryCategory,
        targetSizePx: Int = 220,
        isLocalFile: Boolean = false
    ): ImageBitmap? {
        if (category != RecoveryCategory.PHOTOS && category != RecoveryCategory.VIDEOS) return null
        val cacheKey = "$uriString@$targetSizePx"
        cache.get(cacheKey)?.let { return it }

        val bitmap = withContext(Dispatchers.IO) {
            try {
                if (isLocalFile) {
                    val file = File(uriString)
                    if (!file.exists()) return@withContext null
                    if (category == RecoveryCategory.PHOTOS) {
                        decodeSampledFile(file, targetSizePx)
                    } else {
                        extractVideoFrameFromFile(file, targetSizePx)
                    }
                } else {
                    val uri = Uri.parse(uriString)
                    if (category == RecoveryCategory.PHOTOS) {
                        decodeSampledUri(uri, targetSizePx)
                    } else {
                        extractVideoFrameFromUri(uri, targetSizePx)
                    }
                }
            } catch (_: OutOfMemoryError) {
                cache.evictAll()
                null
            } catch (_: Exception) {
                null
            }
        } ?: return null

        val imageBitmap = bitmap.asImageBitmap()
        cache.put(cacheKey, imageBitmap)
        return imageBitmap
    }

    private fun decodeSampledUri(uri: Uri, targetPx: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && targetPx <= 320) {
            try {
                return resolver.loadThumbnail(uri, Size(targetPx, targetPx), null)
            } catch (_: Exception) {
                // Fall through to stream decode (needed for SAF / hidden files)
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, targetPx, targetPx)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return null
        val rotation = readRotationFromUri(uri)
        return applyRotation(bitmap, rotation)
    }

    private fun decodeSampledFile(file: File, targetPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, targetPx, targetPx)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
        val rotation = readRotationFromFile(file)
        return applyRotation(bitmap, rotation)
    }

    private fun readRotationFromUri(uri: Uri): Int {
        return try {
            resolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(64 * 1024)
                var total = 0
                while (total < buf.size) {
                    val n = stream.read(buf, total, buf.size - total)
                    if (n <= 0) break
                    total += n
                }
                com.example.data.scanner.FileSignatureDetector.readJpegOrientationDegrees(buf, total)
            } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    private fun readRotationFromFile(file: File): Int {
        return try {
            file.inputStream().use { stream ->
                val buf = ByteArray(64 * 1024)
                var total = 0
                while (total < buf.size) {
                    val n = stream.read(buf, total, buf.size - total)
                    if (n <= 0) break
                    total += n
                }
                com.example.data.scanner.FileSignatureDetector.readJpegOrientationDegrees(buf, total)
            }
        } catch (_: Exception) {
            0
        }
    }

    private fun applyRotation(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        return try {
            val matrix = android.graphics.Matrix().apply { postRotate(degrees.toFloat()) }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated != bitmap) bitmap.recycle()
            rotated
        } catch (_: OutOfMemoryError) {
            bitmap
        }
    }

    private fun extractVideoFrameFromUri(uri: Uri, targetPx: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && targetPx <= 320) {
            try {
                return resolver.loadThumbnail(uri, Size(targetPx, targetPx), null)
            } catch (_: Exception) {
            }
        }
        val retriever = MediaMetadataRetriever()
        return try {
            resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                retriever.setDataSource(pfd.fileDescriptor)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, targetPx, targetPx)
                } else {
                    retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            }
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun extractVideoFrameFromFile(file: File, targetPx: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, targetPx, targetPx)
            } else {
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun computeInSampleSize(rawW: Int, rawH: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (rawH > reqH || rawW > reqW) {
            val halfH = rawH / 2
            val halfW = rawW / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}
