package com.qzc.campuslife.ui

import kotlin.math.roundToInt

/** Normalized lens center and nearest tab, independent of display density. */
internal fun liquidTabPosition(xPx: Float, cellPx: Float, tabCount: Int): Float {
    if (cellPx <= 0f || tabCount < 2) return 0f
    return (xPx / cellPx - .5f).coerceIn(0f, (tabCount - 1).toFloat())
}

internal fun liquidTabIndex(position: Float, tabCount: Int): Int =
    position.roundToInt().coerceIn(0, (tabCount - 1).coerceAtLeast(0))

/** Shape first, enlargement second; release can overshoot briefly but never deform unboundedly. */
internal data class LiquidDropFactors(val width: Float, val height: Float)
internal fun liquidDropFactors(morph: Float, expansion: Float): LiquidDropFactors {
    val shape = kotlin.math.abs(morph).coerceIn(0f, 1f)
    val grow = expansion.coerceIn(0f, 1.08f)
    return LiquidDropFactors(1f + shape * .13f + grow * .25f,
        1f - shape * .035f + grow * .10f)
}