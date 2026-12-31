package com.clipisland.app.overlay.ui

import android.graphics.Bitmap
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.clipisland.app.data.model.AlbumSummary
import com.clipisland.app.data.model.AppThemeMode
import com.clipisland.app.data.model.ImageCategory
import com.clipisland.app.data.model.ImageItem
import com.clipisland.app.data.model.IslandSettings
import com.clipisland.app.overlay.DragFeedbackBanner
import com.clipisland.app.overlay.IslandMode
import kotlinx.coroutines.launch

@Composable
fun resolveIsDark(themeMode: AppThemeMode, systemDark: Boolean? = null): Boolean = when (themeMode) {
    AppThemeMode.SYSTEM -> systemDark ?: isSystemInDarkTheme()
    AppThemeMode.DARK -> true
    AppThemeMode.LIGHT -> false
}

@Composable
fun IslandOverlayRoot(
    mode: IslandMode,
    settings: IslandSettings,
    recentImages: List<ImageItem>,
    screenshotImages: List<ImageItem>,
    albums: List<AlbumSummary>,
    peekScreenshot: ImageItem?,
    feedbackBanner: DragFeedbackBanner?,
    hasMediaPermission: Boolean,
    keyboardVisible: Boolean,
    loadAlbumImages: suspend (Long) -> List<ImageItem>,
    preloadThumbnail: suspend (ImageItem) -> Bitmap?,
    getCachedThumbnail: (Long) -> Bitmap?,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onHideTemporarily: () -> Unit,
    onCyclePanelMode: () -> Unit,
    onStartDrag: (View, List<ImageItem>, Bitmap?) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onAddFavorites: (Collection<Long>) -> Unit,
    onOpenPreview: (ImageItem) -> Unit,
    onCopyImages: (List<ImageItem>) -> Unit,
    onShareImages: (List<ImageItem>) -> Unit,
    onOpenMainApp: () -> Unit,
    onDismissBanner: () -> Unit,
    systemDark: Boolean? = null
) {
    val isDark = resolveIsDark(settings.themeMode, systemDark)
    val capsuleIsDark = resolveCapsuleIsDark(settings.capsuleStyle, settings.capsuleTone, isDark)
    val useSpring = settings.enableAnimations
    val panelWallpaperTint = rememberWallpaperTintColors(isDark)
    val capsuleWallpaperTint = if (capsuleIsDark == isDark) {
        panelWallpaperTint
    } else {
        rememberWallpaperTintColors(capsuleIsDark)
    }

    val content: @Composable () -> Unit = {
        when (mode) {
            IslandMode.HIDDEN -> Unit
            IslandMode.DRAGGING -> {
                val dragPalette = buildCapsuleVisualPalette(
                    settings = settings,
                    themeIsDark = isDark,
                    isEmphasized = false,
                    wallpaperTint = capsuleWallpaperTint
                )
                DraggingIndicatorCapsule(
                    widthDp = settings.capsuleWidthDp.coerceAtMost(96f),
                    heightDp = settings.capsuleHeightDp.coerceAtMost(28f),
                    palette = dragPalette
                )
            }
            IslandMode.COLLAPSED,
            IslandMode.PEEK_NEW_SCREENSHOT -> {
                val isPeeking = mode == IslandMode.PEEK_NEW_SCREENSHOT && peekScreenshot != null
                val capsulePalette = buildCapsuleVisualPalette(
                    settings = settings,
                    themeIsDark = isDark,
                    isEmphasized = isPeeking || feedbackBanner != null,
                    wallpaperTint = capsuleWallpaperTint
                )
                IslandCollapsedCapsule(
                    mode = mode,
                    settings = settings,
                    palette = capsulePalette,
                    peekScreenshot = peekScreenshot,
                    feedbackBanner = feedbackBanner,
                    useSpring = useSpring,
                    onClick = {
                        if (feedbackBanner != null && feedbackBanner.fallbackItems.isNotEmpty()) {
                            onCopyImages(feedbackBanner.fallbackItems)
                            onDismissBanner()
                        } else {
                            onExpand()
                        }
                    }
                )
            }
            IslandMode.EXPANDED -> {
                ExpandedIslandPanel(
                    settings = settings,
                    isDark = isDark,
                    wallpaperTint = panelWallpaperTint,
                    recentImages = recentImages,
                    screenshotImages = screenshotImages,
                    albums = albums,
                    hasMediaPermission = hasMediaPermission,
                    keyboardVisible = keyboardVisible,
                    loadAlbumImages = loadAlbumImages,
                    preloadThumbnail = preloadThumbnail,
                    getCachedThumbnail = getCachedThumbnail,
                    onCollapse = onCollapse,
                    onHideTemporarily = onHideTemporarily,
                    onCyclePanelMode = onCyclePanelMode,
                    onStartDrag = onStartDrag,
                    onToggleFavorite = onToggleFavorite,
                    onAddFavorites = onAddFavorites,
                    onOpenPreview = onOpenPreview,
                    onCopyImages = onCopyImages,
                    onShareImages = onShareImages,
                    onOpenMainApp = onOpenMainApp
                )
            }
        }
    }

    MaterialTheme {
        content()
    }
}

@Composable
private fun DraggingIndicatorCapsule(
    widthDp: Float,
    heightDp: Float,
    palette: CapsuleVisualPalette
) {
    Box(
        modifier = Modifier
            .width(widthDp.dp)
            .height(heightDp.dp)
            .clip(CircleShape)
            .background(palette.backgroundBrush)
            .border(0.75.dp, palette.borderBrush, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(3.dp)
                .clip(CircleShape)
                .background(palette.accentColor.copy(alpha = 0.85f))
        )
    }
}

@Composable
fun IslandCollapsedCapsule(
    mode: IslandMode,
    settings: IslandSettings,
    palette: CapsuleVisualPalette,
    peekScreenshot: ImageItem?,
    feedbackBanner: DragFeedbackBanner?,
    useSpring: Boolean,
    onClick: () -> Unit
) {
    val isPeeking = mode == IslandMode.PEEK_NEW_SCREENSHOT && peekScreenshot != null
    val hasBanner = feedbackBanner != null
    val density = LocalDensity.current
    val baseTextStyle = LocalTextStyle.current
    val capsuleTextStyle = remember(
        baseTextStyle,
        settings.islandAlpha,
        palette.contentColor,
        density
    ) {
        val alpha = settings.islandAlpha.coerceIn(0f, 1f)
        if (alpha >= 0.82f) {
            baseTextStyle
        } else {
            val lowAlphaFactor = ((0.82f - alpha) / 0.47f).coerceIn(0f, 1f)
            val isLightText = palette.contentColor.luminance() >= 0.5f
            val textShadow = with(density) {
                if (isLightText) {
                    Shadow(
                        color = Color.Black.copy(alpha = 0.62f * lowAlphaFactor),
                        offset = Offset(0f, (0.25f + 0.50f * lowAlphaFactor).dp.toPx()),
                        blurRadius = (1.0f + 1.5f * lowAlphaFactor).dp.toPx()
                    )
                } else {
                    Shadow(
                        color = Color.White.copy(alpha = 0.65f * lowAlphaFactor),
                        offset = Offset.Zero,
                        blurRadius = (1.2f + 1.6f * lowAlphaFactor).dp.toPx()
                    )
                }
            }
            baseTextStyle.copy(shadow = textShadow)
        }
    }

    val targetWidth = when {
        hasBanner -> 212.dp
        isPeeking -> maxOf(settings.capsuleWidthDp.dp, 198.dp)
        else -> settings.capsuleWidthDp.dp
    }
    val targetHeight = when {
        hasBanner -> maxOf(settings.capsuleHeightDp.dp, 38.dp)
        isPeeking -> maxOf(settings.capsuleHeightDp.dp, 40.dp)
        else -> settings.capsuleHeightDp.dp
    }

    val width by animateDpAsState(
        targetValue = targetWidth,
        animationSpec = if (useSpring) {
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
        } else {
            tween(120)
        },
        label = "capsule_width"
    )
    val height by animateDpAsState(
        targetValue = targetHeight,
        animationSpec = if (useSpring) {
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
        } else {
            tween(120)
        },
        label = "capsule_height"
    )

    Box(
        modifier = Modifier.heightIn(min = 48.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .shadow(
                    elevation = palette.shadowElevationDp.dp,
                    shape = CircleShape,
                    ambientColor = palette.shadowColor,
                    spotColor = palette.shadowColor
                )
                .width(width)
                .height(height)
                .clip(CircleShape)
                .background(palette.backgroundBrush)
                .border(BorderStroke(0.75.dp, palette.borderBrush), CircleShape)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                hasBanner -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (feedbackBanner.isError) {
                                Icons.Rounded.ContentCopy
                            } else {
                                Icons.Rounded.CheckCircle
                            },
                            contentDescription = null,
                            tint = if (feedbackBanner.isError) palette.warningTint else palette.successTint,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = feedbackBanner.text,
                            color = palette.contentColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            style = capsuleTextStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                isPeeking -> {
                    val context = LocalContext.current
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            if (!settings.privatePreview) {
                                val peekRequest = remember(peekScreenshot.id) {
                                    ImageRequest.Builder(context)
                                        .data(peekScreenshot.mediaStoreUri)
                                        .size(128)
                                        .build()
                                }
                                AsyncImage(
                                    model = peekRequest,
                                    contentDescription = "新截图",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .border(
                                            0.75.dp,
                                            if (palette.isDarkSurface) Color.White.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.14f),
                                            RoundedCornerShape(7.dp)
                                        )
                                )
                            }
                            Text(
                                text = "新截图 · 轻点查看",
                                color = palette.contentColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                style = capsuleTextStyle,
                                maxLines = 1
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(palette.accentColor)
                        )
                    }
                }
                else -> {
                    // 极简精致的待机胶囊：图标 + 轻巧字样，自适应磨砂/壁纸色调
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = "展开剪贴岛",
                            tint = palette.contentColor,
                            modifier = Modifier.size(12.5.dp)
                        )
                        if (settings.capsuleWidthDp >= 60f) {
                            Text(
                                text = "剪贴",
                                color = palette.contentColor,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                                style = capsuleTextStyle,
                                maxLines = 1
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(palette.accentColor)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExpandedIslandPanel(
    settings: IslandSettings,
    isDark: Boolean,
    wallpaperTint: WallpaperTintColors? = null,
    recentImages: List<ImageItem>,
    screenshotImages: List<ImageItem>,
    albums: List<AlbumSummary>,
    hasMediaPermission: Boolean,
    keyboardVisible: Boolean,
    loadAlbumImages: suspend (Long) -> List<ImageItem>,
    preloadThumbnail: suspend (ImageItem) -> Bitmap?,
    getCachedThumbnail: (Long) -> Bitmap?,
    onCollapse: () -> Unit,
    onHideTemporarily: () -> Unit,
    onCyclePanelMode: () -> Unit,
    onStartDrag: (View, List<ImageItem>, Bitmap?) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onAddFavorites: (Collection<Long>) -> Unit,
    onOpenPreview: (ImageItem) -> Unit,
    onCopyImages: (List<ImageItem>) -> Unit,
    onShareImages: (List<ImageItem>) -> Unit,
    onOpenMainApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var activeCategory by remember(settings.defaultCategory) {
        mutableStateOf(settings.defaultCategory)
    }
    var selectedAlbum by remember { mutableStateOf<AlbumSummary?>(null) }
    var albumImages by remember { mutableStateOf<List<ImageItem>>(emptyList()) }
    var multiSelectMode by remember { mutableStateOf(true) }
    val selection = remember { mutableStateListOf<ImageItem>() }
    val selectionIndexMap by remember {
        derivedStateOf {
            buildMap(selection.size) {
                selection.forEachIndexed { idx, img -> put(img.id, idx + 1) }
            }
        }
    }

    LaunchedEffect(selectedAlbum?.bucketId) {
        val album = selectedAlbum
        albumImages = if (album != null) loadAlbumImages(album.bucketId) else emptyList()
    }

    val panelPalette = buildExpandedPanelPalette(settings, isDark, wallpaperTint)
    val surfaceColor = panelPalette.surfaceColor
    val textPrimary = panelPalette.textPrimary
    val textSecondary = panelPalette.textSecondary
    val chipContainer = panelPalette.chipContainer
    val borderBrush = panelPalette.borderBrush

    val favoriteImages = remember(recentImages, settings.favoriteIds) {
        recentImages.filter { it.id in settings.favoriteIds }
    }

    val displayedImages = when {
        activeCategory == ImageCategory.RECENT -> recentImages
        activeCategory == ImageCategory.SCREENSHOTS -> screenshotImages
        activeCategory == ImageCategory.FAVORITES -> favoriteImages
        activeCategory == ImageCategory.ALBUMS && selectedAlbum != null -> albumImages
        else -> emptyList()
    }

    val selectedItems = selection.toList()

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (keyboardVisible) Modifier.fillMaxHeight() else Modifier)
            .padding(horizontal = 10.dp)
            .shadow(
                elevation = 24.dp,
                shape = RoundedCornerShape(30.dp),
                ambientColor = Color.Black.copy(alpha = 0.55f),
                spotColor = Color.Black.copy(alpha = 0.55f)
            )
            .border(BorderStroke(0.9.dp, borderBrush), RoundedCornerShape(30.dp)),
        shape = RoundedCornerShape(30.dp),
        color = surfaceColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = if (keyboardVisible) 8.dp else 10.dp,
                    bottom = if (keyboardVisible) 8.dp else 10.dp,
                    start = 12.dp,
                    end = 12.dp
                )
        ) {
            // Header: drag/collapse pill + panel position switch + quick icons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(chipContainer)
                            .clickable {
                                if (selectedAlbum != null && activeCategory == ImageCategory.ALBUMS) {
                                    selectedAlbum = null
                                } else {
                                    onCollapse()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (selectedAlbum != null && activeCategory == ImageCategory.ALBUMS) {
                                Icons.AutoMirrored.Rounded.ArrowBack
                            } else {
                                Icons.Rounded.KeyboardArrowUp
                            },
                            contentDescription = if (selectedAlbum != null) "返回相册" else "收起",
                            tint = textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = if (selectedAlbum != null && activeCategory == ImageCategory.ALBUMS) {
                            selectedAlbum?.name.orEmpty()
                        } else {
                            "剪贴岛"
                        },
                        color = textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 2.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(chipContainer)
                        .border(
                            width = 0.75.dp,
                            color = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f),
                            shape = CircleShape
                        )
                        .semantics {
                            contentDescription = "切换面板位置，当前${settings.panelMode.label}"
                        }
                        .clickable(
                            onClickLabel = "切换面板位置",
                            role = Role.Button
                        ) {
                            onCyclePanelMode()
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapVert,
                            contentDescription = null,
                            tint = Color(0xFF4F8CFF),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = settings.panelMode.label,
                            color = textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Row(
                    modifier = Modifier.padding(start = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (multiSelectMode) Color(0xFF3B82F6) else chipContainer
                            )
                            .clickable {
                                multiSelectMode = !multiSelectMode
                                if (!multiSelectMode) selection.clear()
                                if (settings.enableHaptics) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SelectAll,
                                contentDescription = null,
                                tint = if (multiSelectMode) Color.White else textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (multiSelectMode) "预览模式" else "多选模式",
                                color = if (multiSelectMode) Color.White else textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(chipContainer)
                            .clickable(onClick = onCollapse),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭面板",
                            tint = textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (keyboardVisible) 6.dp else 10.dp))

            // Segmented Category Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(chipContainer)
                    .padding(if (keyboardVisible) 2.dp else 3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                ImageCategory.entries.forEach { category ->
                    val selected = activeCategory == category
                    val pillColor by animateColorAsState(
                        targetValue = when {
                            selected && isDark -> Color(0xFF282B34)
                            selected && !isDark -> Color.White
                            else -> Color.Transparent
                        },
                        animationSpec = tween(160),
                        label = "tab_color"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(11.dp))
                            .background(pillColor)
                            .clickable {
                                activeCategory = category
                                if (category != ImageCategory.ALBUMS) {
                                    selectedAlbum = null
                                }
                            }
                            .padding(vertical = if (keyboardVisible) 4.dp else 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = category.label,
                            color = if (selected) textPrimary else textSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (keyboardVisible) 6.dp else 10.dp))

            // Body Content
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val imageGridSpacing = 6.dp
                val albumGridSpacing = if (keyboardVisible) 6.dp else 8.dp
                val twoRowImageHeight = if (keyboardVisible && constraints.hasBoundedHeight) {
                    with(density) {
                        val availablePx = (constraints.maxHeight - imageGridSpacing.roundToPx()).coerceAtLeast(0)
                        (availablePx / 2).coerceAtLeast(44.dp.roundToPx()).toDp()
                    }
                } else {
                    null
                }
                val twoRowAlbumHeight = if (keyboardVisible && constraints.hasBoundedHeight) {
                    with(density) {
                        val availablePx = (constraints.maxHeight - albumGridSpacing.roundToPx()).coerceAtLeast(0)
                        (availablePx / 2).coerceAtLeast(44.dp.roundToPx()).toDp()
                    }
                } else {
                    null
                }
                val gridContentPadding = if (keyboardVisible) PaddingValues(0.dp) else PaddingValues(bottom = 4.dp)

                if (!hasMediaPermission) {
                    EmptyPanelState(
                        title = "需要相册权限",
                        subtitle = "授权读取照片后，截图会自动出现在剪贴岛",
                        actionLabel = "前往授权",
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        onAction = onOpenMainApp
                    )
                } else {
                    AnimatedContent(
                        targetState = Pair(activeCategory, selectedAlbum?.bucketId),
                        transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
                        modifier = Modifier.fillMaxSize(),
                        label = "category_content"
                    ) { (category, albumId) ->
                        if (category == ImageCategory.ALBUMS && albumId == null) {
                            if (albums.isEmpty()) {
                                EmptyPanelState(
                                    title = "暂无相册",
                                    subtitle = "请确认已授予完整照片访问权限",
                                    textPrimary = textPrimary,
                                    textSecondary = textSecondary
                                )
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(2),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(albumGridSpacing),
                                    contentPadding = gridContentPadding,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(albums, key = { it.bucketId }) { album ->
                                        AlbumCard(
                                            album = album,
                                            isDark = isDark,
                                            textPrimary = textPrimary,
                                            textSecondary = textSecondary,
                                            onClick = { selectedAlbum = album },
                                            cardHeight = twoRowAlbumHeight
                                        )
                                    }
                                }
                            }
                        } else if (displayedImages.isEmpty()) {
                            val hint = when (category) {
                                ImageCategory.SCREENSHOTS -> "暂无截图，截一张屏试试看"
                                ImageCategory.FAVORITES -> "选择图片后点爱心，临时收藏最近 300 张内的图片"
                                else -> "暂无可显示的图片"
                            }
                            EmptyPanelState(
                                title = "这里还是空的",
                                subtitle = hint,
                                textPrimary = textPrimary,
                                textSecondary = textSecondary
                            )
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(settings.columns),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(imageGridSpacing),
                                contentPadding = gridContentPadding,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(displayedImages, key = { it.id }) { item ->
                                    val isFav = item.id in settings.favoriteIds
                                    val selNumber = selectionIndexMap[item.id]
                                    IslandImageTile(
                                        item = item,
                                        isFavorite = isFav,
                                        multiSelectMode = multiSelectMode,
                                        selectionIndex = selNumber,
                                        onToggleFavorite = { onToggleFavorite(item.id) },
                                        onTap = {
                                            if (multiSelectMode) {
                                                if (item.id in selectionIndexMap) {
                                                    selection.removeAll { it.id == item.id }
                                                } else {
                                                    selection.add(item)
                                                }
                                            } else {
                                                onOpenPreview(item)
                                            }
                                        },
                                        onPreload = {
                                            scope.launch { preloadThumbnail(item) }
                                        },
                                        onStartDrag = {
                                            val dragList = if (multiSelectMode && item.id in selectionIndexMap && selectedItems.isNotEmpty()) {
                                                selectedItems
                                            } else {
                                                listOf(item)
                                            }
                                            // 同步发起 startDragAndDrop，避免协程延迟错过系统触控窗口
                                            onStartDrag(view, dragList, getCachedThumbnail(dragList.first().id))
                                        },
                                        tileHeight = twoRowImageHeight
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(if (keyboardVisible) 4.dp else 6.dp))

            // 选中图片按发送顺序展示，跨相册也可逐一移除。
            if (multiSelectMode && selectedItems.isNotEmpty()) {
                val selectedThumbSize = if (keyboardVisible) 24.dp else 34.dp
                val selectedThumbCorner = if (keyboardVisible) 6.dp else 8.dp
                val actionIconSize = if (keyboardVisible) 34.dp else 40.dp
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        items(selectedItems, key = { it.id }) { image ->
                            val ctx = LocalContext.current
                            val stripRequest = remember(image.id) {
                                ImageRequest.Builder(ctx)
                                    .data(image.mediaStoreUri)
                                    .size(128)
                                    .build()
                            }
                            AsyncImage(
                                model = stripRequest,
                                contentDescription = "移除 " + image.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(selectedThumbSize)
                                    .clip(RoundedCornerShape(selectedThumbCorner))
                                    .clickable { selection.remove(image) }
                            )
                        }
                    }
                    Text(
                        text = "清空",
                        fontSize = if (keyboardVisible) 11.5.sp else 12.sp,
                        color = textSecondary,
                        modifier = Modifier
                            .clickable { selection.clear() }
                            .padding(
                                horizontal = if (keyboardVisible) 6.dp else 8.dp,
                                vertical = if (keyboardVisible) 2.dp else 8.dp
                            )
                    )
                }
                Spacer(Modifier.height(if (keyboardVisible) 3.dp else 5.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(if (keyboardVisible) 14.dp else 16.dp))
                        .background(panelPalette.actionBarBg)
                        .padding(
                            horizontal = if (keyboardVisible) 6.dp else 8.dp,
                            vertical = if (keyboardVisible) 4.dp else 6.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Tactile drag pill (press-hold and drag out to target app)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF3B82F6))
                            .pointerInput(selectedItems) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        val first = selectedItems.firstOrNull() ?: return@detectDragGesturesAfterLongPress
                                        // 同步发起 startDragAndDrop，确保长按手势立即进入系统拖放通道
                                        onStartDrag(view, selectedItems, getCachedThumbnail(first.id))
                                    },
                                    onDrag = { _, _ -> }
                                )
                            }
                            .clickable {
                                // 轻点复制，长按继续支持跨应用拖放
                                onCopyImages(selectedItems)
                            }
                            .padding(
                                horizontal = 10.dp,
                                vertical = if (keyboardVisible) 8.dp else 11.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "复制 ${selectedItems.size} 张",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    SmallActionIcon(
                        icon = Icons.Rounded.Share,
                        label = "分享已选图片",
                        tint = textPrimary,
                        bg = chipContainer,
                        onClick = { onShareImages(selectedItems) },
                        buttonSize = actionIconSize
                    )
                    SmallActionIcon(
                        icon = Icons.Rounded.FavoriteBorder,
                        label = "收藏已选图片",
                        tint = Color(0xFFF59E0B),
                        bg = chipContainer,
                        onClick = {
                            onAddFavorites(selectedItems.map { it.id })
                            selection.clear()
                            multiSelectMode = true
                        },
                        buttonSize = actionIconSize
                    )
                }
            } else {
                val footerActionHeight = if (keyboardVisible) 32.dp else 38.dp
                val footerActionVerticalPadding = if (keyboardVisible) 5.dp else 8.dp
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .widthIn(min = 64.dp)
                            .heightIn(min = footerActionHeight)
                            .clip(RoundedCornerShape(10.dp))
                            .semantics {
                                contentDescription = "临时隐藏灵动岛"
                            }
                            .clickable(
                                onClickLabel = "临时隐藏灵动岛",
                                role = Role.Button,
                                onClick = onHideTemporarily
                            )
                            .padding(horizontal = 10.dp, vertical = footerActionVerticalPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = null,
                            tint = textSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "隐藏",
                            color = textSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = if (multiSelectMode) "轻点多选 · 长按拖放" else "按住图片拖放 · 轻点预览",
                        color = textSecondary.copy(alpha = 0.82f),
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .widthIn(min = 64.dp)
                            .heightIn(min = footerActionHeight)
                            .clip(RoundedCornerShape(10.dp))
                            .semantics {
                                contentDescription = "打开设置"
                            }
                            .clickable(
                                onClickLabel = "打开设置",
                                role = Role.Button,
                                onClick = onOpenMainApp
                            )
                            .padding(horizontal = 10.dp, vertical = footerActionVerticalPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "设置",
                            color = panelPalette.accentColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallActionIcon(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    bg: Color,
    onClick: () -> Unit,
    buttonSize: Dp = 40.dp
) {
    Box(
        modifier = Modifier
            .size(buttonSize)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun IslandImageTile(
    item: ImageItem,
    isFavorite: Boolean,
    multiSelectMode: Boolean,
    selectionIndex: Int?,
    onToggleFavorite: () -> Unit,
    onTap: () -> Unit,
    onPreload: () -> Unit,
    onStartDrag: () -> Unit,
    tileHeight: Dp? = null
) {
    val context = LocalContext.current
    val startDrag by rememberUpdatedState(onStartDrag)
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "tile_scale"
    )
    val selected = selectionIndex != null

    Box(
        modifier = Modifier
            .then(
                if (tileHeight != null) {
                    Modifier.fillMaxWidth().height(tileHeight)
                } else {
                    Modifier.aspectRatio(1f)
                }
            )
            .scale(scale)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1E2028))
            .then(
                if (selected) {
                    Modifier.border(2.dp, Color(0xFF3B82F6), RoundedCornerShape(12.dp))
                } else {
                    Modifier
                }
            )
            .pointerInput(item.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onPreload()
                }
            }
            .pointerInput(item.id, multiSelectMode, selectionIndex) {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        pressed = true
                        startDrag()
                    },
                    onDragCancel = { pressed = false },
                    onDragEnd = { pressed = false },
                    onDrag = { _, _ -> }
                )
            }
            .clickable {
                onTap()
            }
    ) {
        val tileRequest = remember(item.id) {
            ImageRequest.Builder(context)
                .data(item.mediaStoreUri)
                .size(256)
                .crossfade(120)
                .build()
        }
        AsyncImage(
            model = tileRequest,
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (multiSelectMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) Color(0xFF3B82F6) else Color.Black.copy(alpha = 0.45f)
                    )
                    .border(1.2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (selectionIndex != null) {
                    Text(
                        text = selectionIndex.toString(),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(onClick = onToggleFavorite),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "收藏",
                    tint = if (isFavorite) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        if (item.isScreenshot && !multiSelectMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(
                    text = "截图",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 8.5.sp
                )
            }
        }
    }
}

@Composable
private fun AlbumCard(
    album: AlbumSummary,
    isDark: Boolean,
    textPrimary: Color,
    textSecondary: Color,
    onClick: () -> Unit,
    cardHeight: Dp? = null
) {
    val context = LocalContext.current
    val bg = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
    val coverSize = if (cardHeight != null) {
        (cardHeight - 12.dp).coerceIn(32.dp, 64.dp)
    } else {
        48.dp
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (cardHeight != null) Modifier.height(cardHeight) else Modifier)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val coverRequest = remember(album.bucketId, album.coverUri) {
            ImageRequest.Builder(context)
                .data(album.coverUri)
                .size(192)
                .crossfade(120)
                .build()
        }
        AsyncImage(
            model = coverRequest,
            contentDescription = album.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(coverSize)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1F2330))
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = album.name,
                color = textPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${album.count} 张",
                color = textSecondary,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun EmptyPanelState(
    title: String,
    subtitle: String,
    textPrimary: Color,
    textSecondary: Color,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Rounded.PhotoLibrary,
            contentDescription = null,
            tint = textSecondary.copy(alpha = 0.7f),
            modifier = Modifier.size(34.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            color = textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            color = textSecondary,
            fontSize = 12.sp
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF3B82F6))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Text(
                    text = actionLabel,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
