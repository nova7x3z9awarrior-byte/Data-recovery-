package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.FilterSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.recoveryDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "filerestore_prefs"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val EXCLUDE_THUMBNAILS = booleanPreferencesKey("exclude_thumbnails")
        val VERIFY_MAGIC_BYTES = booleanPreferencesKey("verify_magic_bytes")
        val SCAN_HIDDEN = booleanPreferencesKey("scan_hidden")
        val INCLUDE_TRASH = booleanPreferencesKey("include_trash")
        val INCLUDE_PENDING = booleanPreferencesKey("include_pending")
        val INCLUDE_LIBRARY = booleanPreferencesKey("include_library")
        val DEDUPLICATE = booleanPreferencesKey("deduplicate")
        val MIN_PHOTO_KB = intPreferencesKey("min_photo_kb")
        val MIN_VIDEO_KB = intPreferencesKey("min_video_kb")
        val MIN_AUDIO_KB = intPreferencesKey("min_audio_kb")
        val MIN_DOC_KB = intPreferencesKey("min_doc_kb")
        val MIN_IMAGE_DIM_PX = intPreferencesKey("min_image_dim_px")
        val EXPORT_TREE_URI = stringPreferencesKey("export_tree_uri")
        val EXPORT_TREE_LABEL = stringPreferencesKey("export_tree_label")
    }

    val settingsFlow: Flow<FilterSettings> = context.recoveryDataStore.data
        .catch { ex ->
            if (ex is IOException) emit(emptyPreferences()) else throw ex
        }
        .map { mapFromPreferences(it) }

    suspend fun update(transform: (FilterSettings) -> FilterSettings) {
        context.recoveryDataStore.edit { p ->
            val next = transform(mapFromPreferences(p))
            p[Keys.EXCLUDE_THUMBNAILS] = next.excludeThumbnailsAndCache
            p[Keys.VERIFY_MAGIC_BYTES] = next.verifyMagicBytes
            p[Keys.SCAN_HIDDEN] = next.scanHiddenFolders
            p[Keys.INCLUDE_TRASH] = next.includeMediaTrash
            p[Keys.INCLUDE_PENDING] = next.includeMediaPending
            p[Keys.INCLUDE_LIBRARY] = next.includeMediaLibrary
            p[Keys.DEDUPLICATE] = next.deduplicateFiles
            p[Keys.MIN_PHOTO_KB] = next.minPhotoSizeKb.coerceIn(0, 10240)
            p[Keys.MIN_VIDEO_KB] = next.minVideoSizeKb.coerceIn(0, 51200)
            p[Keys.MIN_AUDIO_KB] = next.minAudioSizeKb.coerceIn(0, 10240)
            p[Keys.MIN_DOC_KB] = next.minDocSizeKb.coerceIn(0, 10240)
            p[Keys.MIN_IMAGE_DIM_PX] = next.minImageDimensionPx.coerceIn(0, 2000)
            if (next.exportTreeUri.isNullOrBlank()) {
                p.remove(Keys.EXPORT_TREE_URI)
                p.remove(Keys.EXPORT_TREE_LABEL)
            } else {
                p[Keys.EXPORT_TREE_URI] = next.exportTreeUri
                p[Keys.EXPORT_TREE_LABEL] = next.exportTreeLabel ?: "Custom Folder"
            }
        }
    }

    private fun mapFromPreferences(p: Preferences): FilterSettings = FilterSettings(
        excludeThumbnailsAndCache = p[Keys.EXCLUDE_THUMBNAILS] ?: true,
        verifyMagicBytes = p[Keys.VERIFY_MAGIC_BYTES] ?: true,
        scanHiddenFolders = p[Keys.SCAN_HIDDEN] ?: true,
        includeMediaTrash = p[Keys.INCLUDE_TRASH] ?: true,
        includeMediaPending = p[Keys.INCLUDE_PENDING] ?: true,
        includeMediaLibrary = p[Keys.INCLUDE_LIBRARY] ?: false,
        deduplicateFiles = p[Keys.DEDUPLICATE] ?: true,
        minPhotoSizeKb = p[Keys.MIN_PHOTO_KB] ?: 10,
        minVideoSizeKb = p[Keys.MIN_VIDEO_KB] ?: 50,
        minAudioSizeKb = p[Keys.MIN_AUDIO_KB] ?: 10,
        minDocSizeKb = p[Keys.MIN_DOC_KB] ?: 1,
        minImageDimensionPx = p[Keys.MIN_IMAGE_DIM_PX] ?: 300,
        exportTreeUri = p[Keys.EXPORT_TREE_URI],
        exportTreeLabel = p[Keys.EXPORT_TREE_LABEL]
    )
}
