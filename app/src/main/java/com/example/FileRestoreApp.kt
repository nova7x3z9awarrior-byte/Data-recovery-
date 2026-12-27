package com.example

import android.app.Application
import com.example.data.AppContainer

class FileRestoreApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            container.previewLoader.clearCache()
        }
    }
}
