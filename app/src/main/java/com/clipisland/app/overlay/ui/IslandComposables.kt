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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
fun resolveIsDark(themeMode: AppThemeMode): Boolean = when (themeMode) {
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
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
    loadAlbumImages: suspend (Long) -> List<ImageItem>,
    preloadThumbnail: suspend (ImageItem) -> Bitmap?,
    getCachedThumbnail: (Long) -> Bitmap?,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onHideTemporarily: () -> Unit,
    onStartDrag: (View, List<ImageItem>, Bitmap?) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onAddFavorites: (Collection<Long>) -> Unit,
    onOpenPreview: (ImageItem) -> Unit,
    onCopyImages: (List<ImageItem>) -> Unit,
    onShareImages: (List<ImageItem>) -> Unit,
    onOpenMainApp: () -> Unit,
    onDismissBanner: () -> Unit
) {
    val isDark = resolveIsDark(settings.themeMode)
    val useSpring = settings.enableAnimations

    val content: @Composable () -> Unit = {
        when (mode) {
            IslandMode.HIDDEN -> Unit
            IslandMode.DRAGGING -> {
                DraggingIndicatorCapsule(
                    widthDp = settings.capsuleWidthDp.coerceAtMost(96f),
                    heightDp = settings.capsuleHeightDp.coerceAtMost(28f),
                    alpha = 0.55f
                )
            }
            IslandMode.COLLAPSED,
            IslandMode.PEEK_NEW_SCREENSHOT -> {
                IslandCollapsedCapsule(
                    mode = mode,
                    settings = settings,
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
                    },
                    onSwipeUp = onHideTemporarily
                )
            }
            IslandMode.EXPANDED -> {
                ExpandedIslandPanel(
                    settings = settings,
                    isDark = isDark,
                    recentImages = recentImages,
                    screenshotImages = screenshotImages,
                    albums = albums,
                    hasMediaPermission = hasMediaPermission,
                    loadAlbumImages = loadAlbumImages,
                    preloadThumbnail = preloadThumbnail,
                    getCachedThumbnail = getCachedThumbnail,
                    onCollapse = onCollapse,
                    onHideTemporarily = onHideTemporarily,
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
    alpha: Float
) {
    Box(
        modifier = Modifier
            .width(widthDp.dp)
            .height(heightDp.dp)
            .clip(CircleShape)
            .background(Color(0xFF0A0A0D).copy(alpha = alpha))
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(3.dp)
                .clip(CircleShape)
                .background(Color(0xFF60A5FA).copy(alpha = 0.85f))
        )
    }
}

@Composable
private fun IslandCollapsedCapsule(
    mode: IslandMode,
    settings: IslandSettings,
    peekScreenshot: ImageItem?,
    feedbackBanner: DragFeedbackBanner?,
    useSpring: Boolean,
    onClick: () -> Unit,
    onSwipeUp: () -> Unit
) {
    val isPeeking = mode == IslandMode.PEEK_NEW_SCREENSHOT && peekScreenshot != null
    val hasBanner = feedbackBanner != null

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

    val capsuleBg = Color(0xFF070709).copy(alpha = settings.islandAlpha.coerceIn(0.75f, 1.0f))
    val borderBrush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.24f),
            Color.White.copy(alpha = 0.06f)
        )
    )

    Box(
        modifier = Modifier
            .shadow(
                elevation = if (isPeeking || hasBanner) 14.dp else 6.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.6f),
                spotColor = Color.Black.copy(alpha = 0.6f)
            )
            .width(width)
            .height(height)
            .clip(CircleShape)
            .background(capsuleBg)
            .border(BorderStroke(0.75.dp, borderBrush), CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .pointerInput(Unit) {
                var dragged = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragged = 0f },
                    onVerticalDrag = { _, delta -> dragged += delta },
                    onDragEnd = {
                        if (dragged < -28f) onSwipeUp()
                    }
                )
            }
            .padding(horizontal = 10.dp),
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
                        tint = if (feedbackBanner.isError) Color(0xFFFBBF24) else Color(0xFF34D399),
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = feedbackBanner.text,
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            isPeeking && peekScreenshot != null -> {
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
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(peekScreenshot.mediaStoreUri)
                                .crossfade(true)
                                .build(),
                            contentDescription = "新截图",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .border(0.75.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(7.dp))
                        )
                        Text(
                            text = "新截图 · 点开拖放",
                            color = Color.White.copy(alpha = 0.94f),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF4F8CFF))
                    )
                }
            }
            else -> {
                // Sleek minimal Dynamic Island idle indicators positioned around front camera zone
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF4F8CFF).copy(alpha = 0.9f))
                    )
                    Box(
                        modifier = Modifier
                            .width(20.dp)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f))
                    )
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF34D399).copy(alpha = 0.8f))
                    )
                }
            }
        }
    }
}

@Composable
fun ExpandedIslandPanel(
    settings: IslandSettings,
    isDark: Boolean,
    recentImages: List<ImageItem>,
    screenshotImages: List<ImageItem>,
    albums: List<AlbumSummary>,
    hasMediaPermission: Boolean,
    loadAlbumImages: suspend (Long) -> List<ImageItem>,
    preloadThumbnail: suspend (ImageItem) -> Bitmap?,
    getCachedThumbnail: (Long) -> Bitmap?,
    onCollapse: () -> Unit,
    onHideTemporarily: () -> Unit,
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

    var activeCategory by remember(settings.defaultCategory) {
        mutableStateOf(settings.defaultCategory)
    }
    var selectedAlbum by remember { mutableStateOf<AlbumSummary?>(null) }
    var albumImages by remember { mutableStateOf<List<ImageItem>>(emptyList()) }
    var multiSelectMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<Long>() }

    LaunchedEffect(selectedAlbum?.bucketId) {
        val album = selectedAlbum
        albumImages = if (album != null) loadAlbumImages(album.bucketId) else emptyList()
    }

    val surfaceColor = if (isDark) {
        Color(0xFF111216).copy(alpha = settings.islandAlpha.coerceIn(0.84f, 0.99f))
    } else {
        Color(0xFFF6F7FB).copy(alpha = settings.islandAlpha.coerceIn(0.86f, 0.99f))
    }
    val textPrimary = if (isDark) Color(0xFFF5F6F8) else Color(0xFF12141A)
    val textSecondary = if (isDark) Color(0xFF9EA4B0) else Color(0xFF636B7A)
    val chipContainer = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
    val borderBrush = Brush.verticalGradient(
        if (isDark) {
            listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.06f))
        } else {
            listOf(Color.White.copy(alpha = 0.9f), Color.Black.copy(alpha = 0.08f))
        }
    )

    val allKnownById = remember(recentImages, albumImages) {
        (recentImages + albumImages).associateBy { it.id }
    }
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

    val selectedItems = selectedIds.mapNotNull { allKnownById[it] }

    Surface(
        modifier = modifier
            .fillMaxWidth()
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
                .padding(top = 10.dp, bottom = 10.dp, start = 12.dp, end = 12.dp)
        ) {
            // Header: drag/collapse pill + category tabs + quick icons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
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
                            contentDescription = "收起",
                            tint = textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (selectedAlbum != null && activeCategory == ImageCategory.ALBUMS) {
                        Text(
                            text = selectedAlbum?.name.orEmpty(),
                            color = textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    } else {
                        Text(
                            text = "剪贴岛",
                            color = textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (multiSelectMode) Color(0xFF3B82F6) else chipContainer
                            )
                            .clickable {
                                multiSelectMode = !multiSelectMode
                                if (!multiSelectMode) selectedIds.clear()
                                if (settings.enableHaptics) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SelectAll,
                                contentDescription = "多选",
                                tint = if (multiSelectMode) Color.White else textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (multiSelectMode) "完成" else "多选",
                                color = if (multiSelectMode) Color.White else textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(chipContainer)
                            .clickable(onClick = onHideTemporarily),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = "临时隐藏",
                            tint = textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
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

            Spacer(modifier = Modifier.height(10.dp))

            // Segmented Category Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(chipContainer)
                    .padding(3.dp),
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
                            .padding(vertical = 6.dp),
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

            Spacer(modifier = Modifier.height(10.dp))

            // Body Content
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(286.dp)
            ) {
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
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(bottom = 4.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(albums, key = { it.bucketId }) { album ->
                                        AlbumCard(
                                            album = album,
                                            isDark = isDark,
                                            textPrimary = textPrimary,
                                            textSecondary = textSecondary,
                                            onClick = { selectedAlbum = album }
                                        )
                                    }
                                }
                            }
                        } else if (displayedImages.isEmpty()) {
                            val hint = when (category) {
                                ImageCategory.SCREENSHOTS -> "暂无截图，截一张屏试试看"
                                ImageCategory.FAVORITES -> "点击图片右上角星标即可固定到收藏"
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
                                columns = GridCells.Fixed(4),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(bottom = 4.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(displayedImages, key = { it.id }) { item ->
                                    val isFav = item.id in settings.favoriteIds
                                    val selIndex = selectedIds.indexOf(item.id)
                                    IslandImageTile(
                                        item = item,
                                        isFavorite = isFav,
                                        multiSelectMode = multiSelectMode,
                                        selectionIndex = if (selIndex >= 0) selIndex + 1 else null,
                                        onToggleFavorite = { onToggleFavorite(item.id) },
                                        onTap = {
                                            if (multiSelectMode) {
                                                if (item.id in selectedIds) {
                                                    selectedIds.remove(item.id)
                                                } else {
                                                    selectedIds.add(item.id)
                                                }
                                            } else {
                                                onOpenPreview(item)
                                            }
                                        },
                                        onPreload = {
                                            scope.launch { preloadThumbnail(item) }
                                        },
                                        onStartDrag = {
                                            val dragList = if (multiSelectMode && item.id in selectedIds && selectedItems.isNotEmpty()) {
                                                selectedItems
                                            } else {
                                                listOf(item)
                                            }
                                            val thumb = getCachedThumbnail(dragList.first().id)
                                            if (thumb != null) {
                                                onStartDrag(view, dragList, thumb)
                                            } else {
                                                scope.launch {
                                                    val loaded = preloadThumbnail(dragList.first())
                                                    onStartDrag(view, dragList, loaded)
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Footer: subtle hint OR multi-select drag action bar
            if (multiSelectMode && selectedItems.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isDark) Color(0xFF1D2230) else Color(0xFFE9EFFA))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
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
                                        val cached = getCachedThumbnail(first.id)
                                        if (cached != null) {
                                            onStartDrag(view, selectedItems, cached)
                                        } else {
                                            scope.launch {
                                                val loaded = preloadThumbnail(first)
                                                onStartDrag(view, selectedItems, loaded)
                                            }
                                        }
                                    },
                                    onDrag = { _, _ -> }
                                )
                            }
                            .clickable {
                                // Single tap gives quick copy fallback if user doesn't drag
                                onCopyImages(selectedItems)
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenWith,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "按住拖放 ${selectedItems.size} 张",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    SmallActionIcon(
                        icon = Icons.Rounded.ContentCopy,
                        tint = textPrimary,
                        bg = chipContainer,
                        onClick = { onCopyImages(selectedItems) }
                    )
                    SmallActionIcon(
                        icon = Icons.Rounded.Share,
                        tint = textPrimary,
                        bg = chipContainer,
                        onClick = { onShareImages(selectedItems) }
                    )
                    SmallActionIcon(
                        icon = Icons.Rounded.FavoriteBorder,
                        tint = Color(0xFFF59E0B),
                        bg = chipContainer,
                        onClick = {
                            onAddFavorites(selectedItems.map { it.id })
                            selectedIds.clear()
                            multiSelectMode = false
                        }
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (multiSelectMode) "点击选择多张，再按住底部拖出" else "按住图片拖入目标输入框 · 轻点预览",
                        color = textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "设置",
                        color = Color(0xFF4F8CFF),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenMainApp)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    bg: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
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
    onStartDrag: () -> Unit
) {
    val context = LocalContext.current
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "tile_scale"
    )
    val selected = selectionIndex != null

    Box(
        modifier = Modifier
            .aspectRatio(1f)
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
            .pointerInput(item.id, multiSelectMode, selectionIndex) {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        pressed = true
                        onPreload()
                        onStartDrag()
                    },
                    onDragCancel = { pressed = false },
                    onDragEnd = { pressed = false },
                    onDrag = { _, _ -> }
                )
            }
            .clickable {
                onPreload()
                onTap()
            }
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(item.mediaStoreUri)
                .crossfade(true)
                .build(),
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
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val bg = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(album.coverUri)
                .crossfade(true)
                .build(),
            contentDescription = album.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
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
