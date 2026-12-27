package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.db.RestoredFileEntity
import com.example.data.db.ScanSessionEntity
import com.example.data.db.VaultItemEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun appNameMatchesFileRestore() {
        assertEquals("FileRestore", context.getString(R.string.app_name))
    }

    @Test
    fun roomPersistsScanSessionsRestoredFilesAndVaultItems() = runTest {
        db.scanSessionDao().insert(
            ScanSessionEntity(
                startedAtMs = 100L,
                finishedAtMs = 200L,
                categoriesCsv = "PHOTOS,VIDEOS",
                status = "COMPLETED",
                totalInspected = 50,
                realFound = 12,
                skippedThumbnails = 30,
                skippedSmallOrLowRes = 4,
                skippedDuplicates = 3,
                skippedCorrupt = 1,
                totalBytesFound = 102400L,
                sourcesUsed = "MediaStore + SAF (1)"
            )
        )
        val sessions = db.scanSessionDao().observeRecent().first()
        assertEquals(1, sessions.size)
        assertEquals(12, sessions.first().realFound)
        assertEquals(30, sessions.first().skippedThumbnails)

        db.restoredFileDao().insert(
            RestoredFileEntity(
                displayName = "IMG_001.jpg",
                categoryKey = "PHOTOS",
                sourceTypeLabel = "TRASH",
                mimeType = "image/jpeg",
                sizeBytes = 409600L,
                width = 4032,
                height = 3024,
                durationMs = 0L,
                restoredUri = "content://media/external/images/media/1",
                destinationLabel = "Pictures/FileRestore/IMG_001.jpg",
                sha256Short = "abcdef1234",
                restoredAtMs = 300L
            )
        )
        val restored = db.restoredFileDao().observeAll().first()
        assertEquals(1, restored.size)
        assertEquals("IMG_001.jpg", restored.first().displayName)

        val vaultId = db.vaultDao().insert(
            VaultItemEntity(
                displayName = "backup.pdf",
                categoryKey = "DOCUMENTS",
                mimeType = "application/pdf",
                sizeBytes = 81920L,
                width = 0,
                height = 0,
                durationMs = 0L,
                internalPath = "/tmp/vault/backup.pdf",
                sha256Short = "1234567890",
                addedAtMs = 400L
            )
        )
        assertEquals("backup.pdf", db.vaultDao().getById(vaultId)?.displayName)
        db.vaultDao().deleteById(vaultId)
        assertEquals(0, db.vaultDao().observeAll().first().size)
    }
}
