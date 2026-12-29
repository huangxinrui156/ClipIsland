package com.clipisland.app

import android.app.Application
import android.content.ComponentCallbacks2
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.allowRgb565
import coil3.size.Precision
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

class ClipIslandApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        CrashGuard.install(this)
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.12)
                    .build()
            }
            .diskCache(null)
            .precision(Precision.INEXACT)
            .allowRgb565(true)
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN && ::container.isInitialized) {
            container.dragThumbnailCache.clear()
            SingletonImageLoader.get(this).memoryCache?.clear()
        }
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
