package com.clipisland.app.overlay

import com.clipisland.app.data.model.PanelMode
import kotlin.math.roundToInt

internal data class PanelPosition(val y: Int, val height: Int)

internal const val PANEL_TOP_MARGIN_DP = 6
internal const val PANEL_BOTTOM_MARGIN_DP = 8
internal const val KEYBOARD_INPUT_CLEARANCE_DP = 116
internal const val PANEL_GAP_DP = 4
internal const val KEYBOARD_PANEL_HEIGHT_DP = 308
internal const val BOTTOM_PANEL_HEIGHT_DP = 416
internal const val DEFAULT_PANEL_HEIGHT_DP = 470

internal fun nextPanelMode(mode: PanelMode): PanelMode = when (mode) {
    PanelMode.BOTTOM -> PanelMode.FOLLOW
    PanelMode.FOLLOW -> PanelMode.TOP
    PanelMode.TOP -> PanelMode.BOTTOM
}

internal fun panelBottomMarginDp(keyboardVisible: Boolean): Int =
    if (keyboardVisible) KEYBOARD_INPUT_CLEARANCE_DP else PANEL_BOTTOM_MARGIN_DP

internal fun preferredPanelHeightDp(
    mode: PanelMode,
    heightAdjustment: Int,
    keyboardVisible: Boolean
): Int = if (keyboardVisible) {
    KEYBOARD_PANEL_HEIGHT_DP
} else {
    heightAdjustment + if (mode == PanelMode.BOTTOM) BOTTOM_PANEL_HEIGHT_DP else DEFAULT_PANEL_HEIGHT_DP
}

internal fun placePanel(
    top: Int,
    bottom: Int,
    anchorY: Int,
    anchorHeight: Int,
    preferredHeight: Int,
    gap: Int,
    mode: PanelMode
): PanelPosition {
    val available = (bottom - top).coerceAtLeast(1)
    val height = minOf(preferredHeight.coerceAtLeast(1), available)
    val last = (bottom - height).coerceAtLeast(top)
    val below = anchorY + anchorHeight + gap
    val above = anchorY - gap - height
    val y = when (mode) {
        PanelMode.BOTTOM -> last
        PanelMode.TOP -> top
        PanelMode.FOLLOW -> when {
            below <= last -> below
            above >= top -> above
            else -> anchorY + (anchorHeight - height) / 2
        }
    }
    return PanelPosition(y.coerceIn(top, last), height)
}

internal fun placeExpandedPanelForScreen(
    screenHeight: Int,
    statusBarHeight: Int,
    bottomInset: Int,
    anchorY: Int,
    density: Float,
    mode: PanelMode,
    heightAdjustment: Int,
    keyboardVisible: Boolean
): PanelPosition {
    val top = statusBarHeight + (PANEL_TOP_MARGIN_DP * density).roundToInt()
    val bottom = screenHeight - bottomInset - (panelBottomMarginDp(keyboardVisible) * density).roundToInt()
    val hitHeight = (48 * density).roundToInt()
    val preferredHeight = (preferredPanelHeightDp(mode, heightAdjustment, keyboardVisible) * density).roundToInt()
    val gap = (PANEL_GAP_DP * density).roundToInt()
    return placePanel(top, bottom, anchorY, hitHeight, preferredHeight, gap, mode)
}
