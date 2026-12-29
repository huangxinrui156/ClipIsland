package com.clipisland.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.clipisland.app.ClipIslandApp
import com.clipisland.app.core.DragHelper
import com.clipisland.app.core.HapticHelper
import com.clipisland.app.data.model.ImageItem
import com.clipisland.app.data.model.IslandSettings
import kotlinx.coroutines.launch

class PreviewActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val mediaId = intent.getLongExtra(EXTRA_MEDIA_ID, -1L)
        val uriStr = intent.getStringExtra(EXTRA_MEDIA_URI)
        val mediaUri = uriStr?.let { Uri.parse(it) }
        if (mediaId <= 0L || mediaUri == null) {
            finish()
            return
        }

        val container = (application as ClipIslandApp).container

        setContent {
            val scope = rememberCoroutineScope()
            val settings by container.settingsRepository.settingsFlow.collectAsState(
                initial = IslandSettings()
            )
            val isFavorite = mediaId in settings.favoriteIds

            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }
            val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                scale = newScale
                offset = if (newScale > 1f) offset + panChange else Offset.Zero
            }

            val pseudoItem = remember(mediaId, mediaUri) {
                container.mediaRepository.recentImages.value.firstOrNull { it.id == mediaId }
                    ?: ImageItem(
                        id = mediaId,
                        mediaStoreUri = mediaUri,
                        displayName = "image_$mediaId",
                        mimeType = contentResolver.getType(mediaUri) ?: "image/*",
                        relativePath = "",
                        bucketId = 0L,
                        bucketName = "",
                        dateAddedSec = 0L,
                        sizeBytes = 0L,
                        width = 0,
                        height = 0,
                        isScreenshot = false
                    )
            }

            MaterialTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xF0070709))
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(this@PreviewActivity)
                            .data(mediaUri)
                            .build(),
                        contentDescription = "图片大图预览",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            }
                            .pointerInput(mediaId) {
                                detectTapGestures(onDoubleTap = {
                                    scale = if (scale > 1f) 1f else 2.5f
                                    offset = Offset.Zero
                                })
                            }
                            .transformable(transformState)
                    )

                    // Top close bar
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = pseudoItem.displayName.ifBlank { "预览" },
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                        )
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable { finish() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "关闭",
                                tint = Color.White
                            )
                        }
                    }

                    // Bottom action pill
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 24.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1A1C24).copy(alpha = 0.92f))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PreviewActionButton(
                            icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            label = if (isFavorite) "已收藏" else "收藏",
                            tint = if (isFavorite) Color(0xFFFBBF24) else Color.White,
                            onClick = {
                                HapticHelper.tick(this@PreviewActivity, settings.enableHaptics)
                                scope.launch { container.settingsRepository.toggleFavorite(mediaId) }
                            }
                        )
                        PreviewActionButton(
                            icon = Icons.Rounded.ContentCopy,
                            label = "复制",
                            tint = Color.White,
                            onClick = {
                                DragHelper.copyImagesToClipboard(
                                    this@PreviewActivity,
                                    listOf(pseudoItem),
                                    settings.dragUriMode
                                )
                            }
                        )
                        PreviewActionButton(
                            icon = Icons.Rounded.Share,
                            label = "分享",
                            tint = Color.White,
                            onClick = {
                                DragHelper.shareImages(
                                    this@PreviewActivity,
                                    listOf(pseudoItem),
                                    settings.dragUriMode
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_MEDIA_ID = "extra_media_id"
        private const val EXTRA_MEDIA_URI = "extra_media_uri"

        fun createIntent(context: Context, mediaId: Long, uri: Uri): Intent =
            Intent(context, PreviewActivity::class.java)
                .putExtra(EXTRA_MEDIA_ID, mediaId)
                .putExtra(EXTRA_MEDIA_URI, uri.toString())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

@androidx.compose.runtime.Composable
private fun PreviewActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        Text(label, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
    }
}
