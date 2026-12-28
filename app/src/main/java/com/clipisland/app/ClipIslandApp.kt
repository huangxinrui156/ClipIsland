package com.clipisland.app

import android.app.Application
import com.clipisland.app.core.CrashGuard
import com.clipisland.app.data.diagnostics.DragDiagnosticsStore
import com.clipisland.app.data.media.DragThumbnailCache
import com.clipisland.app.data.media.MediaRepository
import com.clipisland.app.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class ClipIslandApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        CrashGuard.install(this)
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
    val overlayStatusMessage: MutableStateFlow<String?> = MutableStateFlow(null)

    init {
        appScope.launch {
            settingsRepository.migrateGeometryIfNeeded()
        }
    }
}
