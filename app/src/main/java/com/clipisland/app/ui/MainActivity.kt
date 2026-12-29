package com.clipisland.app.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.clipisland.app.ClipIslandApp
import com.clipisland.app.core.CrashGuard
import com.clipisland.app.core.PermissionHelper
import com.clipisland.app.core.RecentsHelper
import com.clipisland.app.data.model.IslandSettings
import com.clipisland.app.overlay.ClipIslandService
import com.clipisland.app.overlay.shouldRunService
import com.clipisland.app.ui.theme.ClipIslandTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as ClipIslandApp).container

        setContent {
            val settings by container.settingsRepository.settingsFlow.collectAsState(
                initial = IslandSettings()
            )
            var resumeTick by remember { mutableIntStateOf(0) }
            val latestHideFromRecents by rememberUpdatedState(settings.hideFromRecents)
            val lifecycleOwner = LocalLifecycleOwner.current
            val scope = rememberCoroutineScope()

            LaunchedEffect(settings.hideFromRecents) {
                RecentsHelper.applyExcludeFromRecents(this@MainActivity, settings.hideFromRecents)
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> {
                            resumeTick++
                            RecentsHelper.applyExcludeFromRecents(
                                this@MainActivity,
                                latestHideFromRecents
                            )
                            if (ClipIslandService.isRunning) {
                                ClipIslandService.start(
                                    this@MainActivity,
                                    ClipIslandService.ACTION_REFRESH
                                )
                            } else {
                                container.mediaRepository.refresh()
                                if (!CrashGuard.shouldBlockAutoStart(this@MainActivity)) {
                                    scope.launch {
                                        val latest = container.settingsRepository.settingsFlow.first()
                                        val canRevive = shouldRunService(latest) &&
                                            (!latest.islandEnabled || PermissionHelper.canDrawOverlays(this@MainActivity))
                                        if (canRevive) {
                                            runCatching { ClipIslandService.start(this@MainActivity) }
                                        }
                                    }
                                }
                            }
                        }
                        Lifecycle.Event.ON_STOP -> {
                            RecentsHelper.applyExcludeFromRecents(
                                this@MainActivity,
                                latestHideFromRecents
                            )
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val permissions = remember(resumeTick) {
                PermissionHelper.snapshot(this@MainActivity)
            }

            val mediaPermLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                resumeTick++
                container.mediaRepository.refresh()
            }

            val notificationPermLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) {
                resumeTick++
            }

            ClipIslandTheme(themeMode = settings.themeMode) {
                MainScreen(
                    container = container,
                    settings = settings,
                    permissions = permissions,
                    isServiceRunning = ClipIslandService.runningState.collectAsState().value,
                    onRequestMediaPermission = {
                        val perms = when {
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                                Manifest.permission.READ_MEDIA_IMAGES,
                                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                            )
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                                Manifest.permission.READ_MEDIA_IMAGES
                            )
                            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                        }
                        mediaPermLauncher.launch(perms)
                    },
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onRefreshStatus = { resumeTick++ }
                )
            }
        }
    }
}
