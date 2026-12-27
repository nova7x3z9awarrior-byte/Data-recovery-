package com.example.data.scanner

import android.content.ContentResolver
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import com.example.data.model.FileSourceType
import com.example.data.model.FolderSourceItem
import com.example.data.model.FilterSettings
import com.example.data.model.RecoveryCategory
import com.example.data.model.ScanCounts
import com.example.data.model.ScannedFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class ScanOutcome(
    val files: List<ScannedFile>,
    val counts: ScanCounts,
    val warnings: List<String>,
    val sourcesUsed: String,
    val wasCancelled: Boolean
)

/**
 * Orchestrates MediaStore + SAF deep scanning, magic-byte signature verification,
 * anti-thumbnail/resolution filtering, smart size+SHA-256 deduplication, and throttled progress.
 */
class RecoveryEngine(private val resolver: ContentResolver) {

    private val mediaStoreScanner = MediaStoreScanner(resolver)
    private val safFolderScanner = SafFolderScanner(resolver)

    suspend fun runScan(
        categories: Set<RecoveryCategory>,
        folders: List<FolderSourceItem>,
        settings: FilterSettings,
        onProgress: (stage: String, currentPath: String, counts: ScanCounts, partialFiles: List<ScannedFile>?) -> Unit
    ): ScanOutcome = withContext(Dispatchers.IO) {
        val results = ArrayList<ScannedFile>(256)
        val warnings = mutableListOf<String>()
        val sourcesUsed = linkedSetOf<String>()
        val seenUris = HashSet<String>(512)
        // Smart dedup: map fileSize -> (first Uri, index in results) to avoid extra allocations
        val firstBySize = HashMap<Long, Pair<Uri, Int>>(256)
        val fingerprintsBySize = HashMap<Long, MutableList<String>>(64)

        var totalInspected = 0
        var photosFound = 0
        var videosFound = 0
        var audioFound = 0
        var docsFound = 0
        var otherFound = 0
        var skippedThumbs = 0
        var skippedSmall = 0
        var skippedDupes = 0
        var skippedCorrupt = 0
        var totalBytes = 0L

        var currentStage = "Scanning system trash & pending media…"
        var currentPath = ""
        var lastEmitMs = 0L
        var lastListEmitMs = 0L
        var lastEmittedSize = 0
        var dirtyPartial = false

        fun buildCounts() = ScanCounts(
            totalInspected = totalInspected,
            realFound = results.size,
            photosFound = photosFound,
            videosFound = videosFound,
            audioFound = audioFound,
            documentsFound = docsFound,
            otherFound = otherFound,
            skippedThumbnails = skippedThumbs,
            skippedSmallOrLowRes = skippedSmall,
            skippedDuplicates = skippedDupes,
            skippedCorrupt = skippedCorrupt,
            totalBytesFound = totalBytes
        )

        fun maybeEmit(force: Boolean = false) {
            val now = SystemClock.elapsedRealtime()
            if (force || now - lastEmitMs >= EMIT_INTERVAL_MS) {
                lastEmitMs = now
                val shouldSnapshot = force || (dirtyPartial &&
                    (now - lastListEmitMs >= LIST_SNAPSHOT_INTERVAL_MS || (results.size - lastEmittedSize) >= 25))
                val snapshot = if (shouldSnapshot && dirtyPartial) {
                    lastListEmitMs = now
                    lastEmittedSize = results.size
                    dirtyPartial = false
                    results.toList()
                } else null
                onProgress(currentStage, currentPath, buildCounts(), snapshot)
            }
        }

        suspend fun processCandidate(candidate: RawCandidate) {
            currentCoroutineContext().ensureActive()
            val uriKey = candidate.uri.toString()
            if (!seenUris.add(uriKey)) return

            totalInspected++
            currentPath = candidate.displayName

            // 1. Strict thumbnail/cache rejection before any expensive header read
            if (settings.excludeThumbnailsAndCache &&
                ThumbnailFilter.isThumbnailOrCachePath(candidate.relativePath, candidate.displayName)
            ) {
                skippedThumbs++
                maybeEmit()
                return
            }

            // 2. Reject empty/zero-byte entries early
            if (candidate.sizeBytes <= 0L) {
                skippedCorrupt++
                maybeEmit()
                return
            }

            // 3. Magic-byte header verification (reads max 512 bytes)
            val sig = if (settings.verifyMagicBytes) {
                FileSignatureDetector.inspectUri(
                    resolver = resolver,
                    uri = candidate.uri,
                    fileName = candidate.displayName,
                    reportedMime = candidate.mimeType
                )
            } else null

            if (sig != null && sig.isCorruptOrZeroed) {
                skippedCorrupt++
                maybeEmit()
                return
            }

            val resolvedCategory = sig?.category ?: candidate.categoryHint
            if (resolvedCategory !in categories) {
                maybeEmit()
                return
            }

            // 4. Minimum byte-size threshold per category
            if (!ThumbnailFilter.passesSizeCheck(candidate.sizeBytes, resolvedCategory, settings)) {
                skippedSmall++
                maybeEmit()
                return
            }

            // 5. Real image bounds inspection (zero pixel allocation)
            var width = candidate.width
            var height = candidate.height
            if (resolvedCategory == RecoveryCategory.PHOTOS && (width <= 0 || height <= 0)) {
                val (w, h) = FileSignatureDetector.readImageBounds(resolver, candidate.uri)
                width = w
                height = h
            }
            if (!ThumbnailFilter.passesImageDimensionCheck(width, height, resolvedCategory, settings)) {
                skippedSmall++
                maybeEmit()
                return
            }

            // 6. Deduplication using lazy size-collision SHA-256 fingerprinting
            var shaShort = ""
            var firstCollisionSize = -1L
            if (settings.deduplicateFiles) {
                val size = candidate.sizeBytes
                val existingFirst = firstBySize[size]
                if (existingFirst == null) {
                    firstCollisionSize = size
                } else {
                    val bucket = fingerprintsBySize.getOrPut(size) {
                        val list = mutableListOf<String>()
                        FileSignatureDetector.computeFingerprint(
                            resolver,
                            existingFirst.first,
                            size
                        )?.let { firstFp ->
                            list.add(firstFp)
                            val idx = existingFirst.second
                            if (idx in results.indices && results[idx].sha256Short.isEmpty()) {
                                results[idx] = results[idx].copy(sha256Short = firstFp.take(10))
                            }
                        }
                        list
                    }
                    val fp = FileSignatureDetector.computeFingerprint(resolver, candidate.uri, size)
                    if (fp != null) {
                        shaShort = fp.take(10)
                        if (fp in bucket) {
                            skippedDupes++
                            maybeEmit()
                            return
                        }
                        bucket.add(fp)
                    }
                }
            }

            // 7. Optional lightweight video/audio duration read only when MediaStore didn't provide it
            var durationMs = candidate.durationMs
            if (durationMs <= 0L &&
                (resolvedCategory == RecoveryCategory.VIDEOS || resolvedCategory == RecoveryCategory.AUDIO) &&
                candidate.sourceType != FileSourceType.MEDIA_LIBRARY &&
                results.size < MAX_DURATION_PROBES
            ) {
                durationMs = readMediaDurationMs(candidate.uri)
            }

            val ext = sig?.extension?.takeIf { it.isNotEmpty() }
                ?: FileSignatureDetector.extractExtension(candidate.displayName).takeIf { it.isNotEmpty() }
            val safeName = FileSignatureDetector.ensureExtension(candidate.displayName, ext)

            val scanned = ScannedFile(
                id = uriKey,
                uriString = uriKey,
                displayName = safeName,
                originalPath = candidate.relativePath,
                category = resolvedCategory,
                sourceType = candidate.sourceType,
                mimeType = sig?.mimeType ?: candidate.mimeType ?: "application/octet-stream",
                detectedExtension = ext,
                signatureLabel = sig?.label ?: ext?.uppercase() ?: "FILE",
                signatureVerified = sig?.isVerified ?: false,
                sizeBytes = candidate.sizeBytes,
                dateModifiedMs = candidate.dateModifiedMs,
                width = width,
                height = height,
                durationMs = durationMs,
                sha256Short = shaShort,
                mediaStoreId = candidate.mediaStoreId
            )

            if (firstCollisionSize > 0L) {
                firstBySize[firstCollisionSize] = candidate.uri to results.size
            }
            results.add(scanned)
            totalBytes += scanned.sizeBytes
            when (resolvedCategory) {
                RecoveryCategory.PHOTOS -> photosFound++
                RecoveryCategory.VIDEOS -> videosFound++
                RecoveryCategory.AUDIO -> audioFound++
                RecoveryCategory.DOCUMENTS -> docsFound++
                RecoveryCategory.OTHER -> otherFound++
            }
            dirtyPartial = true
            maybeEmit()
        }

        try {
            if (settings.includeMediaTrash || settings.includeMediaPending || settings.includeMediaLibrary) {
                sourcesUsed.add("MediaStore")
                currentStage = "Scanning MediaStore trash & pending files…"
                maybeEmit(force = true)
                mediaStoreScanner.scan(
                    categories = categories,
                    settings = settings,
                    onCandidate = { processCandidate(it) },
                    onWarning = { if (warnings.size < MAX_WARNINGS) warnings.add(it) }
                )
            }

            val enabledFolders = folders.filter { it.isEnabled && it.hasValidPermission }
            if (enabledFolders.isNotEmpty()) {
                sourcesUsed.add("SAF (${enabledFolders.size})")
                for (folder in enabledFolders) {
                    currentCoroutineContext().ensureActive()
                    currentStage = "Deep scanning ${folder.displayName}…"
                    maybeEmit(force = true)
                    safFolderScanner.scanTree(
                        treeUri = Uri.parse(folder.uriString),
                        rootLabel = folder.displayName,
                        settings = settings,
                        onDirectoryEntered = { dir ->
                            currentPath = dir
                            maybeEmit()
                        },
                        onCandidate = { processCandidate(it) },
                        onThumbnailSkipped = {
                            skippedThumbs++
                            maybeEmit()
                        },
                        onWarning = { if (warnings.size < MAX_WARNINGS) warnings.add(it) }
                    )
                }
            }

            maybeEmit(force = true)
            ScanOutcome(
                files = results.sortedByDescending { it.dateModifiedMs },
                counts = buildCounts(),
                warnings = warnings,
                sourcesUsed = sourcesUsed.joinToString(" + ").ifEmpty { "None" },
                wasCancelled = false
            )
        } catch (_: CancellationException) {
            maybeEmit(force = true)
            ScanOutcome(
                files = results.sortedByDescending { it.dateModifiedMs },
                counts = buildCounts(),
                warnings = warnings,
                sourcesUsed = sourcesUsed.joinToString(" + ").ifEmpty { "None" },
                wasCancelled = true
            )
        }
    }

    private fun readMediaDurationMs(uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                retriever.setDataSource(pfd.fileDescriptor)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private companion object {
        const val EMIT_INTERVAL_MS = 110L
        const val LIST_SNAPSHOT_INTERVAL_MS = 350L
        const val MAX_WARNINGS = 12
        const val MAX_DURATION_PROBES = 120
    }
}
