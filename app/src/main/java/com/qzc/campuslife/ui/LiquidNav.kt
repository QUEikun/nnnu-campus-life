package com.qzc.campuslife.ui

import kotlin.math.roundToInt

/** Normalized lens center and nearest tab, independent of display density. */
internal fun liquidTabPosition(xPx: Float, cellPx: Float, tabCount: Int): Float {
    if (cellPx <= 0f || tabCount < 2) return 0f
    return (xPx / cellPx - .5f).coerceIn(0f, (tabCount - 1).toFloat())
}

internal fun liquidTabIndex(position: Float, tabCount: Int): Int =
    position.roundToInt().coerceIn(0, (tabCount - 1).coerceAtLeast(0))

/** The selected capsule contracts to a 24dp miniature icon. On release it grows
 * as a circle first, then relaxes horizontally into the full-sized pill. */
internal data class LiquidOrbDimensions(val width: Float, val height: Float)

internal fun liquidOrbDimensions(cell: Float, height: Float, compactness: Float): LiquidOrbDimensions {
    val w = cell.coerceAtLeast(0f)
    val h = height.coerceAtLeast(0f)
    val large = minOf(w, h)
    val small = minOf(24f, large)
    val p = 1f - compactness.coerceIn(0f, 1f)
    fun ease(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }
    if (p <= .63f) {
        val diameter = small + (large - small) * ease(p / .63f)
        return LiquidOrbDimensions(diameter, diameter)
    }
    val unfold = ease((p - .63f) / .37f)
    return LiquidOrbDimensions(large + (w - large) * unfold, large + (h - large) * unfold)
}

internal data class LiquidOrbWobble(val x: Float, val y: Float, val scale: Float, val glint: Float)

/** Random seed is picked once at interaction start; the resulting movement is
 * smoothly position-driven, bounded, and completely disappears at rest. */
internal fun liquidOrbWobble(position: Float, seed: Float, strength: Float, compactness: Float): LiquidOrbWobble {
    val p = compactness.coerceIn(0f, 1f)
    if (p == 0f) return LiquidOrbWobble(0f, 0f, 1f, 0f)
    val amount = strength.coerceIn(0f, 1f) * p
    val phase = seed + position * 4.1f
    return LiquidOrbWobble(
        x = kotlin.math.sin(phase) * amount * 1.7f,
        y = kotlin.math.cos(phase * 1.12f) * amount * 1.25f,
        scale = 1f + kotlin.math.sin(phase * .82f) * amount * .05f,
        glint = kotlin.math.cos(phase * .74f) * amount * .18f
    )
}
