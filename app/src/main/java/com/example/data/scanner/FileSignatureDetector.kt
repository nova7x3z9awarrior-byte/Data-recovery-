package com.example.data.scanner

import android.graphics.BitmapFactory
import android.net.Uri
import android.content.ContentResolver
import com.example.data.model.RecoveryCategory
import com.example.data.model.SignatureResult
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

/**
 * Inspects file headers (magic bytes), detects wiped all-zero files, reads image dimensions
 * without allocating pixel memory, and computes fast SHA-256 deduplication fingerprints.
 */
object FileSignatureDetector {

    private const val HEADER_READ_SIZE = 512
    private const val HASH_SAMPLE_BYTES = 64 * 1024 // 64 KB
    private const val FULL_HASH_THRESHOLD = 1024 * 1024L // 1 MB

    /**
     * Pure byte-header analyzer (easily unit-testable on JVM).
     */
    fun detectFromHeader(
        header: ByteArray,
        bytesRead: Int,
        fileName: String,
        reportedMime: String? = null
    ): SignatureResult {
        val ext = extractExtension(fileName)
        if (bytesRead <= 0) {
            return SignatureResult(
                category = categoryFromHint(ext, reportedMime),
                mimeType = reportedMime ?: "application/octet-stream",
                extension = ext,
                label = "Empty",
                isVerified = false,
                isCorruptOrZeroed = true
            )
        }

        // Check if entire header sample is zeroed (common for sparse/trimmed/wiped files).
        var allZero = true
        val checkLen = bytesRead.coerceAtMost(128)
        for (i in 0 until checkLen) {
            if (header[i].toInt() != 0) {
                allZero = false
                break
            }
        }
        if (allZero) {
            return SignatureResult(
                category = categoryFromHint(ext, reportedMime),
                mimeType = reportedMime ?: "application/octet-stream",
                extension = ext,
                label = "Zeroed/Corrupt",
                isVerified = false,
                isCorruptOrZeroed = true
            )
        }

        // --- PHOTOS ---
        if (matches(header, bytesRead, 0, byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()))) {
            return SignatureResult(RecoveryCategory.PHOTOS, "image/jpeg", "jpg", "JPEG", true, false)
        }
        if (matches(header, bytesRead, 0, byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))) {
            return SignatureResult(RecoveryCategory.PHOTOS, "image/png", "png", "PNG", true, false)
        }
        if (matchesAscii(header, bytesRead, 0, "GIF87a") || matchesAscii(header, bytesRead, 0, "GIF89a")) {
            return SignatureResult(RecoveryCategory.PHOTOS, "image/gif", "gif", "GIF", true, false)
        }
        if (matchesAscii(header, bytesRead, 0, "RIFF") && matchesAscii(header, bytesRead, 8, "WEBP")) {
            return SignatureResult(RecoveryCategory.PHOTOS, "image/webp", "webp", "WEBP", true, false)
        }
        if (matches(header, bytesRead, 0, byteArrayOf(0x42, 0x4D))) {
            // Confirm BM header isn't just random text starting with "BM"
            val isLikelyBmp = bytesRead >= 14 && (ext == "bmp" || (header[6].toInt() == 0 && header[7].toInt() == 0))
            if (isLikelyBmp) {
                return SignatureResult(RecoveryCategory.PHOTOS, "image/bmp", "bmp", "BMP", true, false)
            }
        }
        if (matches(header, bytesRead, 0, byteArrayOf(0x49, 0x49, 0x2A, 0x00)) ||
            matches(header, bytesRead, 0, byteArrayOf(0x4D, 0x4D, 0x00, 0x2A))
        ) {
            return SignatureResult(RecoveryCategory.PHOTOS, "image/tiff", "tiff", "TIFF", true, false)
        }

        // --- ISO BMFF (HEIC / AVIF / MP4 / MOV / 3GP / M4A) ---
        if (matchesAscii(header, bytesRead, 4, "ftyp") && bytesRead >= 12) {
            val brand = readAscii(header, 8, 4).lowercase(Locale.ROOT)
            val compatRange = if (bytesRead >= 24) readAscii(header, 16, (bytesRead - 16).coerceAtMost(24)).lowercase(Locale.ROOT) else ""
            return when {
                brand in setOf("heic", "heix", "hevc", "hevx") || compatRange.contains("heic") ->
                    SignatureResult(RecoveryCategory.PHOTOS, "image/heic", "heic", "HEIC", true, false)
                brand in setOf("mif1", "msf1") && (ext in setOf("heic", "heif") || compatRange.contains("heic") || compatRange.contains("heif")) ->
                    SignatureResult(RecoveryCategory.PHOTOS, "image/heif", "heif", "HEIF", true, false)
                brand in setOf("avif", "avis") ->
                    SignatureResult(RecoveryCategory.PHOTOS, "image/avif", "avif", "AVIF", true, false)
                brand in setOf("m4a ", "m4b ", "m4p ") ->
                    SignatureResult(RecoveryCategory.AUDIO, "audio/mp4", "m4a", "M4A", true, false)
                brand == "qt  " ->
                    SignatureResult(RecoveryCategory.VIDEOS, "video/quicktime", "mov", "MOV", true, false)
                brand.startsWith("3gp") || brand.startsWith("3g2") ->
                    SignatureResult(RecoveryCategory.VIDEOS, "video/3gpp", "3gp", "3GP", true, false)
                brand in setOf("isom", "iso2", "iso4", "iso5", "iso6", "mp41", "mp42", "m4v ", "avc1", "dash", "f4v ") ->
                    SignatureResult(RecoveryCategory.VIDEOS, "video/mp4", "mp4", "MP4", true, false)
                else ->
                    SignatureResult(RecoveryCategory.VIDEOS, "video/mp4", if (ext.isNotEmpty()) ext else "mp4", "MP4", true, false)
            }
        }

        // --- VIDEOS ---
        if (matches(header, bytesRead, 0, byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()))) {
            val isWebm = readAscii(header, 0, bytesRead.coerceAtMost(64)).lowercase(Locale.ROOT).contains("webm") || ext == "webm"
            return if (isWebm) {
                SignatureResult(RecoveryCategory.VIDEOS, "video/webm", "webm", "WebM", true, false)
            } else {
                SignatureResult(RecoveryCategory.VIDEOS, "video/x-matroska", "mkv", "MKV", true, false)
            }
        }
        if (matchesAscii(header, bytesRead, 0, "RIFF") && matchesAscii(header, bytesRead, 8, "AVI ")) {
            return SignatureResult(RecoveryCategory.VIDEOS, "video/x-msvideo", "avi", "AVI", true, false)
        }
        if (matches(header, bytesRead, 0, byteArrayOf(0x46, 0x4C, 0x56, 0x01))) {
            return SignatureResult(RecoveryCategory.VIDEOS, "video/x-flv", "flv", "FLV", true, false)
        }

        // --- AUDIO ---
        if (matchesAscii(header, bytesRead, 0, "ID3")) {
            return SignatureResult(RecoveryCategory.AUDIO, "audio/mpeg", "mp3", "MP3", true, false)
        }
        if (bytesRead >= 2 && (header[0].toInt() and 0xFF) == 0xFF) {
            val b1 = header[1].toInt() and 0xFF
            if (b1 == 0xFB || b1 == 0xF3 || b1 == 0xF2 || b1 == 0xFA) {
                return SignatureResult(RecoveryCategory.AUDIO, "audio/mpeg", "mp3", "MP3", true, false)
            }
            if (b1 == 0xF1 || b1 == 0xF9) {
                return SignatureResult(RecoveryCategory.AUDIO, "audio/aac", "aac", "AAC", true, false)
            }
        }
        if (matchesAscii(header, bytesRead, 0, "RIFF") && matchesAscii(header, bytesRead, 8, "WAVE")) {
            return SignatureResult(RecoveryCategory.AUDIO, "audio/wav", "wav", "WAV", true, false)
        }
        if (matchesAscii(header, bytesRead, 0, "OggS")) {
            return SignatureResult(RecoveryCategory.AUDIO, "audio/ogg", if (ext == "opus") "opus" else "ogg", if (ext == "opus") "OPUS" else "OGG", true, false)
        }
        if (matchesAscii(header, bytesRead, 0, "fLaC")) {
            return SignatureResult(RecoveryCategory.AUDIO, "audio/flac", "flac", "FLAC", true, false)
        }
        if (matchesAscii(header, bytesRead, 0, "#!AMR")) {
            return SignatureResult(RecoveryCategory.AUDIO, "audio/amr", "amr", "AMR", true, false)
        }

        // --- DOCUMENTS ---
        if (matchesAscii(header, bytesRead, 0, "%PDF-")) {
            return SignatureResult(RecoveryCategory.DOCUMENTS, "application/pdf", "pdf", "PDF", true, false)
        }
        if (matches(header, bytesRead, 0, byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte()))) {
            val (mime, resolvedExt, label) = when (ext) {
                "xls" -> Triple("application/vnd.ms-excel", "xls", "XLS")
                "ppt" -> Triple("application/vnd.ms-powerpoint", "ppt", "PPT")
                else -> Triple("application/msword", "doc", "DOC")
            }
            return SignatureResult(RecoveryCategory.DOCUMENTS, mime, resolvedExt, label, true, false)
        }
        if (matchesAscii(header, bytesRead, 0, "{\\rtf")) {
            return SignatureResult(RecoveryCategory.DOCUMENTS, "application/rtf", "rtf", "RTF", true, false)
        }
        if (matchesAscii(header, bytesRead, 0, "BEGIN:VCARD")) {
            return SignatureResult(RecoveryCategory.DOCUMENTS, "text/vcard", "vcf", "VCARD", true, false)
        }

        // --- ZIP / OOXML / APK ---
        if (matches(header, bytesRead, 0, byteArrayOf(0x50, 0x4B, 0x03, 0x04)) ||
            matches(header, bytesRead, 0, byteArrayOf(0x50, 0x4B, 0x05, 0x06))
        ) {
            val asciiPreview = readAscii(header, 0, bytesRead.coerceAtMost(256))
            return when {
                ext == "docx" || asciiPreview.contains("word/") ->
                    SignatureResult(RecoveryCategory.DOCUMENTS, "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx", "DOCX", true, false)
                ext == "xlsx" || asciiPreview.contains("xl/") ->
                    SignatureResult(RecoveryCategory.DOCUMENTS, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx", "XLSX", true, false)
                ext == "pptx" || asciiPreview.contains("ppt/") ->
                    SignatureResult(RecoveryCategory.DOCUMENTS, "application/vnd.openxmlformats-officedocument.presentationml.presentation", "pptx", "PPTX", true, false)
                ext == "apk" ->
                    SignatureResult(RecoveryCategory.OTHER, "application/vnd.android.package-archive", "apk", "APK", true, false)
                ext == "epub" ->
                    SignatureResult(RecoveryCategory.DOCUMENTS, "application/epub+zip", "epub", "EPUB", true, false)
                else ->
                    SignatureResult(RecoveryCategory.OTHER, "application/zip", "zip", "ZIP", true, false)
            }
        }

        // --- ARCHIVES & DATABASES ---
        if (matches(header, bytesRead, 0, byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07))) {
            return SignatureResult(RecoveryCategory.OTHER, "application/x-rar-compressed", "rar", "RAR", true, false)
        }
        if (matches(header, bytesRead, 0, byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C))) {
            return SignatureResult(RecoveryCategory.OTHER, "application/x-7z-compressed", "7z", "7Z", true, false)
        }
        if (matches(header, bytesRead, 0, byteArrayOf(0x1F, 0x8B.toByte()))) {
            return SignatureResult(RecoveryCategory.OTHER, "application/gzip", "gz", "GZIP", true, false)
        }
        if (matchesAscii(header, bytesRead, 0, "SQLite format 3")) {
            return SignatureResult(RecoveryCategory.OTHER, "application/x-sqlite3", "db", "SQLITE", true, false)
        }

        // --- TEXT DOCUMENTS (safe heuristic: no null bytes and mostly printable UTF-8) ---
        if (ext in TEXT_DOC_EXTENSIONS && isLikelyText(header, bytesRead)) {
            val mime = when (ext) {
                "json" -> "application/json"
                "xml" -> "text/xml"
                "csv" -> "text/csv"
                "html", "htm" -> "text/html"
                "md" -> "text/markdown"
                else -> "text/plain"
            }
            return SignatureResult(RecoveryCategory.DOCUMENTS, mime, ext, ext.uppercase(Locale.ROOT), true, false)
        }

        // Fallback to extension/MIME hint (unverified signature)
        val fallbackCat = categoryFromHint(ext, reportedMime)
        val label = if (ext.isNotEmpty()) ext.uppercase(Locale.ROOT) else "BIN"
        return SignatureResult(
            category = fallbackCat,
            mimeType = reportedMime?.takeIf { it.isNotBlank() } ?: guessMimeFromExtension(ext),
            extension = ext,
            label = label,
            isVerified = false,
            isCorruptOrZeroed = false
        )
    }

    /**
     * Reads up to 512 bytes from a content URI safely and detects its real signature.
     */
    fun inspectUri(
        resolver: ContentResolver,
        uri: Uri,
        fileName: String,
        reportedMime: String?
    ): SignatureResult? {
        return try {
            resolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(HEADER_READ_SIZE)
                val read = readFullyUpTo(stream, buf)
                detectFromHeader(buf, read, fileName, reportedMime)
            }
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Reads image width & height without decoding pixels into RAM.
     */
    fun readImageBounds(resolver: ContentResolver, uri: Uri): Pair<Int, Int> {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
            val w = opts.outWidth.coerceAtLeast(0)
            val h = opts.outHeight.coerceAtLeast(0)
            w to h
        } catch (_: Exception) {
            0 to 0
        }
    }

    /**
     * Computes a fast SHA-256 fingerprint for deduplication.
     * - Files <= 1 MB: hashes full file.
     * - Files > 1 MB: hashes size + first 64 KB + middle 64 KB + last 64 KB (via buffered skip)
     *   for fast low-I/O deduplication on mobile storage.
     */
    fun computeFingerprint(resolver: ContentResolver, uri: Uri, sizeBytes: Long): String? {
        return try {
            resolver.openInputStream(uri)?.use { stream ->
                computeFingerprintFromStream(stream, sizeBytes)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun computeFingerprintFromStream(stream: InputStream, sizeBytes: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        if (sizeBytes in 0..FULL_HASH_THRESHOLD) {
            val buffer = ByteArray(16 * 1024)
            var read = stream.read(buffer)
            while (read > 0) {
                digest.update(buffer, 0, read)
                read = stream.read(buffer)
            }
        } else {
            // Mix in exact byte length so differently-sized files never collide
            digest.update(sizeBytes.toString().toByteArray(Charsets.UTF_8))
            val head = ByteArray(HASH_SAMPLE_BYTES)
            val headRead = readFullyUpTo(stream, head)
            if (headRead > 0) digest.update(head, 0, headRead)

            val remaining = (sizeBytes - headRead).coerceAtLeast(0L)
            if (remaining > HASH_SAMPLE_BYTES * 2L) {
                val midSkip = (remaining / 2L) - (HASH_SAMPLE_BYTES / 2L)
                skipFully(stream, midSkip)
                val mid = ByteArray(HASH_SAMPLE_BYTES)
                val midRead = readFullyUpTo(stream, mid)
                if (midRead > 0) digest.update(mid, 0, midRead)

                val afterMid = (remaining - midSkip - midRead).coerceAtLeast(0L)
                if (afterMid > HASH_SAMPLE_BYTES) {
                    skipFully(stream, afterMid - HASH_SAMPLE_BYTES)
                }
                val tail = ByteArray(HASH_SAMPLE_BYTES)
                val tailRead = readFullyUpTo(stream, tail)
                if (tailRead > 0) digest.update(tail, 0, tailRead)
            } else {
                val tail = ByteArray(HASH_SAMPLE_BYTES)
                var read = stream.read(tail)
                while (read > 0) {
                    digest.update(tail, 0, read)
                    read = stream.read(tail)
                }
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun extractExtension(fileName: String): String {
        val dot = fileName.lastIndexOf('.')
        if (dot <= 0 || dot == fileName.length - 1) return ""
        val ext = fileName.substring(dot + 1).lowercase(Locale.ROOT)
        return if (ext.length in 1..10 && ext.all { it.isLetterOrDigit() }) ext else ""
    }

    fun categoryFromHint(ext: String, mime: String?): RecoveryCategory {
        val m = mime?.lowercase(Locale.ROOT).orEmpty()
        return when {
            m.startsWith("image/") || ext in PHOTO_EXTENSIONS -> RecoveryCategory.PHOTOS
            m.startsWith("video/") || ext in VIDEO_EXTENSIONS -> RecoveryCategory.VIDEOS
            m.startsWith("audio/") || ext in AUDIO_EXTENSIONS -> RecoveryCategory.AUDIO
            m.startsWith("text/") || m == "application/pdf" || m.contains("document") ||
                m.contains("spreadsheet") || m.contains("presentation") || m.contains("msword") ||
                m.contains("ms-excel") || m.contains("ms-powerpoint") || m == "application/rtf" ||
                ext in DOC_EXTENSIONS -> RecoveryCategory.DOCUMENTS
            else -> RecoveryCategory.OTHER
        }
    }

    fun ensureExtension(displayName: String, detectedExt: String?): String {
        if (detectedExt.isNullOrBlank()) return displayName
        val currentExt = extractExtension(displayName)
        return if (currentExt.equals(detectedExt, ignoreCase = true)) {
            displayName
        } else if (currentExt.isEmpty() || currentExt in BROKEN_EXTENSIONS) {
            "$displayName.$detectedExt"
        } else {
            displayName
        }
    }

    fun hasBrokenOrMissingExtension(fileName: String): Boolean {
        val ext = extractExtension(fileName)
        return ext.isEmpty() || ext in BROKEN_EXTENSIONS
    }

    /**
     * Strips Android trash/pending prefixes (e.g. ".trashed-17123456-IMG.jpg") and leading dots
     * so restored files are immediately visible in Gallery and system file managers.
     */
    fun cleanRestorableDisplayName(rawName: String, detectedExt: String? = null): String {
        var name = rawName.trim()
        val trashedRegex = Regex("^\\.(trashed|pending)-\\d+-", RegexOption.IGNORE_CASE)
        name = name.replace(trashedRegex, "")
        while (name.startsWith('.') && name.length > 1) {
            name = name.substring(1)
        }
        val cleaned = name
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim()
            .take(180)
        val safe = cleaned.ifEmpty { "recovered_${System.currentTimeMillis()}" }
        return ensureExtension(safe, detectedExt)
    }

    /**
     * Reads JPEG EXIF orientation tag (0x0112) directly from header bytes (0 allocations for pixels).
     */
    fun readJpegOrientationDegrees(jpegBytes: ByteArray, length: Int = jpegBytes.size): Int {
        if (length < 12 ||
            (jpegBytes[0].toInt() and 0xFF) != 0xFF ||
            (jpegBytes[1].toInt() and 0xFF) != 0xD8
        ) {
            return 0
        }
        var offset = 2
        while (offset + 4 < length) {
            val marker = ((jpegBytes[offset].toInt() and 0xFF) shl 8) or (jpegBytes[offset + 1].toInt() and 0xFF)
            if (marker == 0xFFDA || marker == 0xFFD9) break // SOS or EOI
            val segLen = ((jpegBytes[offset + 2].toInt() and 0xFF) shl 8) or (jpegBytes[offset + 3].toInt() and 0xFF)
            if (segLen < 2 || offset + 2 + segLen > length) break
            if (marker == 0xFFE1 && segLen >= 16) {
                val exifStart = offset + 4
                if (matchesAscii(jpegBytes, length, exifStart, "Exif\u0000\u0000")) {
                    val tiff = exifStart + 6
                    val littleEndian = jpegBytes[tiff] == 'I'.code.toByte() && jpegBytes[tiff + 1] == 'I'.code.toByte()
                    val ifdOffset = readInt32(jpegBytes, tiff + 4, littleEndian)
                    val ifdStart = tiff + ifdOffset
                    if (ifdStart + 2 <= length) {
                        val entries = readUint16(jpegBytes, ifdStart, littleEndian)
                        var entryPtr = ifdStart + 2
                        for (i in 0 until entries) {
                            if (entryPtr + 12 > length) break
                            val tag = readUint16(jpegBytes, entryPtr, littleEndian)
                            if (tag == 0x0112) {
                                return when (readUint16(jpegBytes, entryPtr + 8, littleEndian)) {
                                    3 -> 180
                                    6 -> 90
                                    8 -> 270
                                    else -> 0
                                }
                            }
                            entryPtr += 12
                        }
                    }
                    return 0
                }
            }
            offset += 2 + segLen
        }
        return 0
    }

    private fun readUint16(buf: ByteArray, offset: Int, littleEndian: Boolean): Int {
        val b0 = buf[offset].toInt() and 0xFF
        val b1 = buf[offset + 1].toInt() and 0xFF
        return if (littleEndian) b0 or (b1 shl 8) else (b0 shl 8) or b1
    }

    private fun readInt32(buf: ByteArray, offset: Int, littleEndian: Boolean): Int {
        val b0 = buf[offset].toInt() and 0xFF
        val b1 = buf[offset + 1].toInt() and 0xFF
        val b2 = buf[offset + 2].toInt() and 0xFF
        val b3 = buf[offset + 3].toInt() and 0xFF
        return if (littleEndian) b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
        else (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
    }

    private fun readFullyUpTo(stream: InputStream, target: ByteArray): Int {
        var total = 0
        while (total < target.size) {
            val n = stream.read(target, total, target.size - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    private fun skipFully(stream: InputStream, bytes: Long) {
        var left = bytes
        while (left > 0) {
            val skipped = stream.skip(left)
            if (skipped > 0) {
                left -= skipped
            } else {
                if (stream.read() == -1) break
                left--
            }
        }
    }

    private fun matches(data: ByteArray, length: Int, offset: Int, pattern: ByteArray): Boolean {
        if (offset + pattern.size > length) return false
        for (i in pattern.indices) {
            if (data[offset + i] != pattern[i]) return false
        }
        return true
    }

    private fun matchesAscii(data: ByteArray, length: Int, offset: Int, ascii: String): Boolean {
        if (offset + ascii.length > length) return false
        for (i in ascii.indices) {
            if (data[offset + i] != ascii[i].code.toByte()) return false
        }
        return true
    }

    private fun readAscii(data: ByteArray, offset: Int, count: Int): String {
        val end = (offset + count).coerceAtMost(data.size)
        if (offset >= end) return ""
        return String(data, offset, end - offset, Charsets.ISO_8859_1)
    }

    private fun isLikelyText(data: ByteArray, length: Int): Boolean {
        val start = if (length >= 3 &&
            (data[0].toInt() and 0xFF) == 0xEF &&
            (data[1].toInt() and 0xFF) == 0xBB &&
            (data[2].toInt() and 0xFF) == 0xBF
        ) 3 else 0
        val inspect = length.coerceAtMost(256)
        if (inspect <= start) return false
        var nonPrintable = 0
        for (i in start until inspect) {
            val b = data[i].toInt() and 0xFF
            if (b == 0) return false
            if (b < 0x09 || (b in 0x0E..0x1F)) nonPrintable++
        }
        return nonPrintable * 10 <= (inspect - start)
    }

    private fun guessMimeFromExtension(ext: String): String = when (ext) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "heic", "heif" -> "image/heic"
        "bmp" -> "image/bmp"
        "mp4", "m4v" -> "video/mp4"
        "mov" -> "video/quicktime"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "avi" -> "video/x-msvideo"
        "3gp" -> "video/3gpp"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "wav" -> "audio/wav"
        "ogg", "opus" -> "audio/ogg"
        "flac" -> "audio/flac"
        "aac" -> "audio/aac"
        "amr" -> "audio/amr"
        "pdf" -> "application/pdf"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "txt" -> "text/plain"
        "csv" -> "text/csv"
        "json" -> "application/json"
        "xml" -> "text/xml"
        "vcf" -> "text/vcard"
        "zip" -> "application/zip"
        "rar" -> "application/x-rar-compressed"
        "7z" -> "application/x-7z-compressed"
        "apk" -> "application/vnd.android.package-archive"
        else -> "application/octet-stream"
    }

    private val PHOTO_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "avif", "tiff", "tif", "dng")
    private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "3g2", "m4v", "flv", "wmv", "ts")
    private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "wav", "ogg", "opus", "flac", "aac", "amr", "wma", "mid")
    private val DOC_EXTENSIONS = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "rtf", "csv", "json", "xml", "md", "html", "htm", "epub", "vcf")
    private val TEXT_DOC_EXTENSIONS = setOf("txt", "csv", "json", "xml", "md", "html", "htm", "log")
    private val BROKEN_EXTENSIONS = setOf("tmp", "temp", "chk", "bak", "part", "download", "pending", "trashed", "exo", "dat", "bin", "nomedia")
}
