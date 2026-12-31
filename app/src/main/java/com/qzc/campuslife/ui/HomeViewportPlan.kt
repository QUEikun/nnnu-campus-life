package com.qzc.campuslife.ui

/** Layout calculation uses actual measured pixels, independent of screen density or font scale. */
internal data class HomeViewportPlan(val heroHeight: Int, val servicesFirst: Boolean)

internal fun homeViewportPlan(viewport: Int, header: Int, heading: Int, tiles: Int,
    gap: Int, heroLimit: Int, minimumHero: Int, safety: Int): HomeViewportPlan {
    val remaining = viewport - header - heading - tiles - 3 * gap - safety
    return if (remaining >= minimumHero) HomeViewportPlan(remaining.coerceAtMost(heroLimit), false)
    // A truly short window (landscape, keyboard or large accessibility text) must prioritize four services.
    // Keep a bounded agenda below it instead of overlapping the Dock or hiding shortcut buttons.
    else HomeViewportPlan(heroLimit.coerceAtLeast(minimumHero), true)
}
