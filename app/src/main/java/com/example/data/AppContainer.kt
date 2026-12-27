package com.example.data

import android.content.Context
import com.example.data.db.AppDatabase
import com.example.data.preferences.SettingsRepository
import com.example.data.preview.LocalPreviewLoader
import com.example.data.recovery.RecoveryExporter
import com.example.data.repository.RecoveryRepository
import com.example.data.scanner.RecoveryEngine
import com.example.data.vault.VaultRepository

/**
 * Lightweight manual dependency container (zero annotation-processing DI overhead).
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val database: AppDatabase by lazy { AppDatabase.getInstance(appContext) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }
    val recoveryEngine: RecoveryEngine by lazy { RecoveryEngine(appContext.contentResolver) }
    val recoveryExporter: RecoveryExporter by lazy { RecoveryExporter(appContext) }
    val recoveryRepository: RecoveryRepository by lazy { RecoveryRepository(appContext, database) }
    val vaultRepository: VaultRepository by lazy {
        VaultRepository(appContext, database.vaultDao(), recoveryExporter)
    }
    val previewLoader: LocalPreviewLoader by lazy { LocalPreviewLoader(appContext.contentResolver) }
}
