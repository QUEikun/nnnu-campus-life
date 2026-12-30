package com.qzc.campuslife.ui

import kotlin.math.roundToInt

/** Normalized lens center and nearest tab, independent of display density. */
internal fun liquidTabPosition(xPx: Float, cellPx: Float, tabCount: Int): Float {
    if (cellPx <= 0f || tabCount < 2) return 0f
    return (xPx / cellPx - .5f).coerceIn(0f, (tabCount - 1).toFloat())
}

internal fun liquidTabIndex(position: Float, tabCount: Int): Int =
    position.roundToInt().coerceIn(0, (tabCount - 1).coerceAtLeast(0))
