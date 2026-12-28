package com.clipisland.app

import android.app.Application
import com.clipisland.app.data.diagnostics.DragDiagnosticsStore
import com.clipisland.app.data.media.DragThumbnailCache
import com.clipisland.app.data.media.MediaRepository
import com.clipisland.app.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class ClipIslandApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(val application: Application) {
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settingsRepository: SettingsRepository = SettingsRepository(application)
    val mediaRepository: MediaRepository = MediaRepository(application, appScope)
    val diagnosticsStore: DragDiagnosticsStore = DragDiagnosticsStore()
    val dragThumbnailCache: DragThumbnailCache = DragThumbnailCache(application)
}
