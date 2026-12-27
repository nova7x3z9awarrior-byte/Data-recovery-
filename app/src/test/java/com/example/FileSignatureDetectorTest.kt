package com.example

import com.example.data.model.RecoveryCategory
import com.example.data.scanner.FileSignatureDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class FileSignatureDetectorTest {

    @Test
    fun detectsJpegEvenWithBrokenExtension() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10)
        val result = FileSignatureDetector.detectFromHeader(bytes, bytes.size, "IMG_123.tmp")
        assertEquals(RecoveryCategory.PHOTOS, result.category)
        assertEquals("jpg", result.extension)
        assertEquals("image/jpeg", result.mimeType)
        assertTrue(result.isVerified)
        assertFalse(result.isCorruptOrZeroed)
        assertEquals("IMG_123.tmp.jpg", FileSignatureDetector.ensureExtension("IMG_123.tmp", result.extension))
    }

    @Test
    fun detectsPngAndPdfAndMp4AndMp3() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00)
        assertEquals("png", FileSignatureDetector.detectFromHeader(png, png.size, "pic").extension)

        val pdf = "%PDF-1.7\n".toByteArray(Charsets.ISO_8859_1)
        val pdfRes = FileSignatureDetector.detectFromHeader(pdf, pdf.size, "report.bin")
        assertEquals(RecoveryCategory.DOCUMENTS, pdfRes.category)
        assertEquals("pdf", pdfRes.extension)

        val mp4 = byteArrayOf(0x00, 0x00, 0x00, 0x18) + "ftypisom".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0x00, 0x00, 0x02, 0x00)
        val mp4Res = FileSignatureDetector.detectFromHeader(mp4, mp4.size, "clip")
        assertEquals(RecoveryCategory.VIDEOS, mp4Res.category)
        assertEquals("mp4", mp4Res.extension)

        val mp3 = "ID3\u0003\u0000\u0000\u0000".toByteArray(Charsets.ISO_8859_1)
        val mp3Res = FileSignatureDetector.detectFromHeader(mp3, mp3.size, "song.dat")
        assertEquals(RecoveryCategory.AUDIO, mp3Res.category)
        assertEquals("mp3", mp3Res.extension)
    }

    @Test
    fun rejectsAllZeroAndEmptyCorruptFiles() {
        val zeroed = ByteArray(128)
        val zeroRes = FileSignatureDetector.detectFromHeader(zeroed, zeroed.size, "deleted.jpg")
        assertTrue(zeroRes.isCorruptOrZeroed)
        assertFalse(zeroRes.isVerified)

        val emptyRes = FileSignatureDetector.detectFromHeader(ByteArray(0), 0, "empty.mp4")
        assertTrue(emptyRes.isCorruptOrZeroed)
        assertFalse(emptyRes.isVerified)
    }

    @Test
    fun detectsZipAndDocxAndSqliteAndHeic() {
        val heic = byteArrayOf(0x00, 0x00, 0x00, 0x18) + "ftypheic".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0x00, 0x00, 0x00, 0x00)
        val heicRes = FileSignatureDetector.detectFromHeader(heic, heic.size, "photo")
        assertEquals(RecoveryCategory.PHOTOS, heicRes.category)
        assertEquals("heic", heicRes.extension)

        val sqlite = "SQLite format 3\u0000".toByteArray(Charsets.ISO_8859_1)
        assertEquals("db", FileSignatureDetector.detectFromHeader(sqlite, sqlite.size, "msgstore").extension)

        val zipHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04) + "word/document.xml".toByteArray(Charsets.ISO_8859_1)
        val docxRes = FileSignatureDetector.detectFromHeader(zipHeader, zipHeader.size, "doc.zip")
        assertEquals(RecoveryCategory.DOCUMENTS, docxRes.category)
        assertEquals("docx", docxRes.extension)
    }

    @Test
    fun fingerprintMatchesIdenticalAndDiffersOnDifferentContent() {
        val a = "hello world recovery bytes".repeat(100).toByteArray()
        val b = "hello world recovery bytes".repeat(100).toByteArray()
        val c = "different recovery payload".repeat(100).toByteArray()

        val fpA = FileSignatureDetector.computeFingerprintFromStream(ByteArrayInputStream(a), a.size.toLong())
        val fpB = FileSignatureDetector.computeFingerprintFromStream(ByteArrayInputStream(b), b.size.toLong())
        val fpC = FileSignatureDetector.computeFingerprintFromStream(ByteArrayInputStream(c), c.size.toLong())

        assertEquals(fpA, fpB)
        assertNotEquals(fpA, fpC)
    }

    @Test
    fun cleansTrashedPendingAndHiddenPrefixesForGalleryVisibility() {
        assertEquals(
            "IMG_20261227.jpg",
            FileSignatureDetector.cleanRestorableDisplayName(".trashed-1765432100-IMG_20261227.jpg")
        )
        assertEquals(
            "VID_001.mp4",
            FileSignatureDetector.cleanRestorableDisplayName(".pending-999111-VID_001.mp4")
        )
        assertEquals(
            "secret.png",
            FileSignatureDetector.cleanRestorableDisplayName("..secret.png")
        )
    }

    @Test
    fun detectsUtf8BomTextDocument() {
        val bomText = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "hello,world\n1,2\n".toByteArray()
        val result = FileSignatureDetector.detectFromHeader(bomText, bomText.size, "notes.csv")
        assertEquals(RecoveryCategory.DOCUMENTS, result.category)
        assertEquals("csv", result.extension)
        assertTrue(result.isVerified)
    }

    @Test
    fun readsJpegExifOrientation90Degrees() {
        // Minimal valid JPEG SOI + APP1 Exif (little endian) with Orientation tag 0x0112 = 6 (90 deg)
        val tiffHeader = byteArrayOf(
            'I'.code.toByte(), 'I'.code.toByte(), 0x2A, 0x00,
            0x08, 0x00, 0x00, 0x00, // IFD0 offset = 8
            0x01, 0x00,             // 1 entry
            0x12, 0x01,             // tag 0x0112 (Orientation)
            0x03, 0x00,             // type SHORT
            0x01, 0x00, 0x00, 0x00, // count 1
            0x06, 0x00, 0x00, 0x00, // value 6 (rotate 90 CW)
            0x00, 0x00, 0x00, 0x00  // next IFD = 0
        )
        val exifPayload = "Exif\u0000\u0000".toByteArray(Charsets.ISO_8859_1) + tiffHeader
        val segLen = exifPayload.size + 2
        val jpeg = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(),
            0xFF.toByte(), 0xE1.toByte(),
            ((segLen shr 8) and 0xFF).toByte(),
            (segLen and 0xFF).toByte()
        ) + exifPayload
        assertEquals(90, FileSignatureDetector.readJpegOrientationDegrees(jpeg, jpeg.size))
    }
}
