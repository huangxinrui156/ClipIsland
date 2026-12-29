package com.clipisland.app.overlay

import com.clipisland.app.data.model.IslandSettings

internal fun shouldRunService(settings: IslandSettings): Boolean =
    settings.islandEnabled || settings.autoCopyScreenshot

internal fun shouldShowOverlay(settings: IslandSettings): Boolean =
    settings.islandEnabled

internal fun shouldObserveScreenshots(settings: IslandSettings, hiddenByApp: Boolean): Boolean =
    (settings.autoCopyScreenshot || (settings.islandEnabled && !settings.temporarilyHidden)) &&
        !hiddenByApp

internal fun shouldAutoCopyScreenshot(settings: IslandSettings, hiddenByApp: Boolean): Boolean =
    settings.autoCopyScreenshot && shouldRunService(settings) && !hiddenByApp

internal fun shouldMonitorExcludedApps(settings: IslandSettings): Boolean =
    settings.excludedPackages.isNotEmpty() &&
        (settings.autoCopyScreenshot || (settings.islandEnabled && !settings.temporarilyHidden))
