package com.clipisland.app.overlay

import com.clipisland.app.data.model.ImageItem

enum class IslandMode {
    COLLAPSED,
    PEEK_NEW_SCREENSHOT,
    EXPANDED,
    DRAGGING,
    HIDDEN
}

data class DragFeedbackBanner(
    val text: String,
    val fallbackItems: List<ImageItem> = emptyList(),
    val isError: Boolean = false
)
