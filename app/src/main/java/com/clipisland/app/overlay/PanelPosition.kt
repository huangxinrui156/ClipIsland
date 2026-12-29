package com.clipisland.app.overlay

internal data class PanelPosition(val y: Int, val height: Int)

internal fun placePanel(
    top: Int, bottom: Int, anchorY: Int, anchorHeight: Int, preferredHeight: Int,
    gap: Int, bottomAligned: Boolean
): PanelPosition {
    val height = minOf(preferredHeight, (bottom - top).coerceAtLeast(1))
    val last = (bottom - height).coerceAtLeast(top)
    val below = anchorY + anchorHeight + gap
    val above = anchorY - gap - height
    val y = when {
        bottomAligned -> last
        below <= last -> below
        above >= top -> above
        else -> anchorY + (anchorHeight - height) / 2
    }
    return PanelPosition(y.coerceIn(top, last), height)
}
