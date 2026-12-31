package com.clipisland.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.clipisland.app.data.model.AppThemeMode
import com.clipisland.app.data.model.DragUriMode
import com.clipisland.app.data.model.ImageCategory
import com.clipisland.app.data.model.IslandAnchorMode
import com.clipisland.app.data.model.IslandCapsuleStyle
import com.clipisland.app.data.model.IslandCapsuleTone
import com.clipisland.app.data.model.IslandSettings
import com.clipisland.app.data.model.OverlayDragMode
import com.clipisland.app.data.model.PanelMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.clipIslandDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "clipisland_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ISLAND_ENABLED = booleanPreferencesKey("island_enabled")
        val TEMPORARILY_HIDDEN = booleanPreferencesKey("temporarily_hidden")
        val OFFSET_X_DP = floatPreferencesKey("offset_x_dp")
        val OFFSET_Y_DP = floatPreferencesKey("offset_y_dp")
        val CAPSULE_WIDTH_DP = floatPreferencesKey("capsule_width_dp")
        val CAPSULE_HEIGHT_DP = floatPreferencesKey("capsule_height_dp")
        val ISLAND_ALPHA = floatPreferencesKey("island_alpha")
        val CAPSULE_STYLE = stringPreferencesKey("capsule_style")
        val CAPSULE_TONE = stringPreferencesKey("capsule_tone")
        val ANCHOR_MODE = stringPreferencesKey("anchor_mode")
        val GEOMETRY_SCHEMA_VERSION = intPreferencesKey("geometry_schema_version")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ENABLE_ANIMATIONS = booleanPreferencesKey("enable_animations")
        val ENABLE_HAPTICS = booleanPreferencesKey("enable_haptics")
        val AUTO_COPY = booleanPreferencesKey("auto_copy")
        val PRIVATE_PREVIEW = booleanPreferencesKey("private_preview")
        val ENABLE_SCREENSHOT_PEEK = booleanPreferencesKey("enable_screenshot_peek")
        val COLUMNS = intPreferencesKey("columns")
        val HEIGHT_ADJUSTMENT = intPreferencesKey("height_adjustment")
        val PEEK_DURATION = intPreferencesKey("peek_ms")
        val DEFAULT_CATEGORY = stringPreferencesKey("default_category")
        val AUTO_HIDE_LANDSCAPE = booleanPreferencesKey("auto_hide_landscape")
        val AUTO_START_ON_BOOT = booleanPreferencesKey("auto_start_on_boot")
        val HIDE_FROM_RECENTS = booleanPreferencesKey("hide_from_recents")
        val EXCLUDED_PACKAGES = stringSetPreferencesKey("excluded_packages")
        val FAVORITE_IDS = stringSetPreferencesKey("favorite_ids")
        val DRAG_URI_MODE = stringPreferencesKey("drag_uri_mode")
        val OVERLAY_DRAG_MODE = stringPreferencesKey("overlay_drag_mode")
        val PANEL_MODE = stringPreferencesKey("panel_mode")
    }

    val settingsFlow: Flow<IslandSettings> = context.clipIslandDataStore.data.map { prefs ->
        IslandSettings(
            islandEnabled = prefs[Keys.ISLAND_ENABLED] ?: false,
            temporarilyHidden = prefs[Keys.TEMPORARILY_HIDDEN] ?: false,
            offsetXdp = prefs[Keys.OFFSET_X_DP] ?: 0f,
            offsetYdp = prefs[Keys.OFFSET_Y_DP] ?: 0f,
            capsuleWidthDp = prefs[Keys.CAPSULE_WIDTH_DP] ?: 86f,
            capsuleHeightDp = prefs[Keys.CAPSULE_HEIGHT_DP] ?: 36f,
            islandAlpha = (prefs[Keys.ISLAND_ALPHA] ?: 0.82f).coerceIn(0.35f, 1.0f),
            capsuleStyle = parseEnum(prefs[Keys.CAPSULE_STYLE], IslandCapsuleStyle.FROSTED_GLASS),
            capsuleTone = parseEnum(prefs[Keys.CAPSULE_TONE], IslandCapsuleTone.FOLLOW_THEME),
            anchorMode = parseEnum(prefs[Keys.ANCHOR_MODE], IslandAnchorMode.BELOW_STATUS_BAR),
            themeMode = parseEnum(prefs[Keys.THEME_MODE], AppThemeMode.SYSTEM),
            enableAnimations = prefs[Keys.ENABLE_ANIMATIONS] ?: true,
            enableHaptics = prefs[Keys.ENABLE_HAPTICS] ?: true,
            autoCopyScreenshot = prefs[Keys.AUTO_COPY] ?: true,
            privatePreview = prefs[Keys.PRIVATE_PREVIEW] ?: false,
            enableScreenshotPeek = prefs[Keys.ENABLE_SCREENSHOT_PEEK] ?: true,
            columns = (prefs[Keys.COLUMNS] ?: 4).coerceIn(3, 5),
            heightAdjustment = (prefs[Keys.HEIGHT_ADJUSTMENT] ?: 0).coerceIn(-48, 48),
            peekDurationMs = (prefs[Keys.PEEK_DURATION] ?: 2800).coerceIn(1500, 5000),
            defaultCategory = parseEnum(prefs[Keys.DEFAULT_CATEGORY], ImageCategory.SCREENSHOTS),
            autoHideInLandscape = prefs[Keys.AUTO_HIDE_LANDSCAPE] ?: true,
            autoStartOnBoot = prefs[Keys.AUTO_START_ON_BOOT] ?: false,
            hideFromRecents = prefs[Keys.HIDE_FROM_RECENTS] ?: false,
            excludedPackages = prefs[Keys.EXCLUDED_PACKAGES] ?: emptySet(),
            favoriteIds = (prefs[Keys.FAVORITE_IDS] ?: emptySet())
                .mapNotNull { it.toLongOrNull() }
                .toSet(),
            dragUriMode = parseEnum(prefs[Keys.DRAG_URI_MODE], DragUriMode.PROXY_PROVIDER),
            overlayDragMode = parseEnum(
                prefs[Keys.OVERLAY_DRAG_MODE],
                OverlayDragMode.NON_FOCUSABLE_OVERLAY
            ),
            panelMode = parseEnum(prefs[Keys.PANEL_MODE], PanelMode.BOTTOM)
        )
    }

    suspend fun setIslandEnabled(enabled: Boolean) {
        context.clipIslandDataStore.edit {
            it[Keys.ISLAND_ENABLED] = enabled
            if (enabled) it[Keys.TEMPORARILY_HIDDEN] = false
        }
    }

    suspend fun setTemporarilyHidden(hidden: Boolean) {
        context.clipIslandDataStore.edit { it[Keys.TEMPORARILY_HIDDEN] = hidden }
    }

    suspend fun updateGeometry(
        offsetXdp: Float? = null,
        offsetYdp: Float? = null,
        widthDp: Float? = null,
        heightDp: Float? = null,
        alpha: Float? = null
    ) {
        context.clipIslandDataStore.edit { prefs ->
            offsetXdp?.let { prefs[Keys.OFFSET_X_DP] = it.coerceIn(-1000f, 1000f) }
            offsetYdp?.let { prefs[Keys.OFFSET_Y_DP] = it.coerceIn(-64f, 2000f) }
            widthDp?.let { prefs[Keys.CAPSULE_WIDTH_DP] = it.coerceIn(44f, 180f) }
            heightDp?.let { prefs[Keys.CAPSULE_HEIGHT_DP] = it.coerceIn(20f, 44f) }
            alpha?.let { prefs[Keys.ISLAND_ALPHA] = it.coerceIn(0.35f, 1.0f) }
        }
    }

    suspend fun setCapsuleStyle(style: IslandCapsuleStyle) {
        context.clipIslandDataStore.edit { it[Keys.CAPSULE_STYLE] = style.name }
    }

    suspend fun setCapsuleTone(tone: IslandCapsuleTone) {
        context.clipIslandDataStore.edit { it[Keys.CAPSULE_TONE] = tone.name }
    }

    suspend fun setAnchorMode(mode: IslandAnchorMode) {
        context.clipIslandDataStore.edit {
            it[Keys.ANCHOR_MODE] = mode.name
            it[Keys.GEOMETRY_SCHEMA_VERSION] = CURRENT_GEOMETRY_SCHEMA
        }
    }

    /**
     * 一次性迁移旧版 (v0.1.0/v0.1.1) 偏大且叠在状态栏内的默认几何参数，
     * 保留用户的开关、收藏与排除应用列表。
     */
    suspend fun migrateGeometryIfNeeded() {
        context.clipIslandDataStore.edit { prefs ->
            val current = prefs[Keys.GEOMETRY_SCHEMA_VERSION] ?: 1
            if (current < CURRENT_GEOMETRY_SCHEMA) {
                prefs[Keys.OFFSET_X_DP] = 0f
                prefs[Keys.OFFSET_Y_DP] = 0f
                prefs[Keys.CAPSULE_WIDTH_DP] = 86f
                prefs[Keys.CAPSULE_HEIGHT_DP] = 36f
                prefs[Keys.ISLAND_ALPHA] = 0.92f
                prefs[Keys.ANCHOR_MODE] = IslandAnchorMode.BELOW_STATUS_BAR.name
                prefs[Keys.GEOMETRY_SCHEMA_VERSION] = CURRENT_GEOMETRY_SCHEMA
            }
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.clipIslandDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setEnableAnimations(enabled: Boolean) {
        context.clipIslandDataStore.edit { it[Keys.ENABLE_ANIMATIONS] = enabled }
    }

    suspend fun setEnableHaptics(enabled: Boolean) {
        context.clipIslandDataStore.edit { it[Keys.ENABLE_HAPTICS] = enabled }
    }

    suspend fun setAutoCopy(enabled: Boolean) {
        context.clipIslandDataStore.edit { it[Keys.AUTO_COPY] = enabled }
    }

    suspend fun setPrivatePreview(enabled: Boolean) {
        context.clipIslandDataStore.edit { it[Keys.PRIVATE_PREVIEW] = enabled }
    }

    suspend fun setEnableScreenshotPeek(enabled: Boolean) {
        context.clipIslandDataStore.edit { it[Keys.ENABLE_SCREENSHOT_PEEK] = enabled }
    }

    suspend fun setPanelOptions(columns: Int? = null, height: Int? = null, peekMs: Int? = null) {
        context.clipIslandDataStore.edit { prefs ->
            columns?.let { prefs[Keys.COLUMNS] = it }
            height?.let { prefs[Keys.HEIGHT_ADJUSTMENT] = it }
            peekMs?.let { prefs[Keys.PEEK_DURATION] = it }
        }
    }

    suspend fun setDefaultCategory(category: ImageCategory) {
        context.clipIslandDataStore.edit { it[Keys.DEFAULT_CATEGORY] = category.name }
    }

    suspend fun setAutoHideInLandscape(enabled: Boolean) {
        context.clipIslandDataStore.edit { it[Keys.AUTO_HIDE_LANDSCAPE] = enabled }
    }

    suspend fun setAutoStartOnBoot(enabled: Boolean) {
        context.clipIslandDataStore.edit { it[Keys.AUTO_START_ON_BOOT] = enabled }
    }

    suspend fun setHideFromRecents(enabled: Boolean) {
        context.clipIslandDataStore.edit { it[Keys.HIDE_FROM_RECENTS] = enabled }
    }

    suspend fun setExcludedPackages(packages: Set<String>) {
        context.clipIslandDataStore.edit { it[Keys.EXCLUDED_PACKAGES] = packages }
    }

    suspend fun toggleFavorite(mediaId: Long) {
        context.clipIslandDataStore.edit { prefs ->
            val current = (prefs[Keys.FAVORITE_IDS] ?: emptySet()).toMutableSet()
            val key = mediaId.toString()
            if (!current.add(key)) {
                current.remove(key)
            }
            prefs[Keys.FAVORITE_IDS] = current
        }
    }

    suspend fun addFavorites(mediaIds: Collection<Long>) {
        context.clipIslandDataStore.edit { prefs ->
            val current = (prefs[Keys.FAVORITE_IDS] ?: emptySet()).toMutableSet()
            mediaIds.forEach { current.add(it.toString()) }
            prefs[Keys.FAVORITE_IDS] = current
        }
    }

    suspend fun setDragUriMode(mode: DragUriMode) {
        context.clipIslandDataStore.edit { it[Keys.DRAG_URI_MODE] = mode.name }
    }

    suspend fun setOverlayDragMode(mode: OverlayDragMode) {
        context.clipIslandDataStore.edit { it[Keys.OVERLAY_DRAG_MODE] = mode.name }
    }

    suspend fun setPanelMode(mode: PanelMode) {
        context.clipIslandDataStore.edit { it[Keys.PANEL_MODE] = mode.name }
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, default: T): T {
        if (raw == null) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }

    companion object {
        const val CURRENT_GEOMETRY_SCHEMA = 2
    }
}
