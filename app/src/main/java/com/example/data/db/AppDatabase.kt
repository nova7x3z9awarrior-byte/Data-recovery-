package com.example.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "scan_sessions")
data class ScanSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val startedAtMs: Long,
    val finishedAtMs: Long,
    val categoriesCsv: String,
    val status: String,
    val totalInspected: Int,
    val realFound: Int,
    val skippedThumbnails: Int,
    val skippedSmallOrLowRes: Int,
    val skippedDuplicates: Int,
    val skippedCorrupt: Int,
    val totalBytesFound: Long,
    val sourcesUsed: String
)

@Entity(tableName = "restored_files")
data class RestoredFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val displayName: String,
    val categoryKey: String,
    val sourceTypeLabel: String,
    val mimeType: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val restoredUri: String,
    val destinationLabel: String,
    val sha256Short: String,
    val restoredAtMs: Long
)

@Entity(tableName = "vault_items")
data class VaultItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val displayName: String,
    val categoryKey: String,
    val mimeType: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val internalPath: String,
    val sha256Short: String,
    val addedAtMs: Long
)

@Entity(tableName = "saved_folders")
data class SavedFolderEntity(
    @PrimaryKey val uriString: String,
    val displayName: String,
    val addedAtMs: Long,
    val isEnabled: Boolean = true
)

@Dao
interface ScanSessionDao {
    @Query("SELECT * FROM scan_sessions ORDER BY finishedAtMs DESC LIMIT 25")
    fun observeRecent(): Flow<List<ScanSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: ScanSessionEntity)

    @Query("DELETE FROM scan_sessions")
    suspend fun clearAll()
}

@Dao
interface RestoredFileDao {
    @Query("SELECT * FROM restored_files ORDER BY restoredAtMs DESC")
    fun observeAll(): Flow<List<RestoredFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: RestoredFileEntity)

    @Query("DELETE FROM restored_files WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM restored_files")
    suspend fun clearAll()
}

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_items ORDER BY addedAtMs DESC")
    fun observeAll(): Flow<List<VaultItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: VaultItemEntity): Long

    @Query("SELECT * FROM vault_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): VaultItemEntity?

    @Query("DELETE FROM vault_items WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface SavedFolderDao {
    @Query("SELECT * FROM saved_folders ORDER BY addedAtMs DESC")
    fun observeAll(): Flow<List<SavedFolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(folder: SavedFolderEntity)

    @Query("UPDATE saved_folders SET isEnabled = :enabled WHERE uriString = :uriString")
    suspend fun setEnabled(uriString: String, enabled: Boolean)

    @Query("DELETE FROM saved_folders WHERE uriString = :uriString")
    suspend fun delete(uriString: String)
}

@Database(
    entities = [
        ScanSessionEntity::class,
        RestoredFileEntity::class,
        VaultItemEntity::class,
        SavedFolderEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scanSessionDao(): ScanSessionDao
    abstract fun restoredFileDao(): RestoredFileDao
    abstract fun vaultDao(): VaultDao
    abstract fun savedFolderDao(): SavedFolderDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "filerestore.db"
                ).build().also { instance = it }
            }
        }
    }
}
