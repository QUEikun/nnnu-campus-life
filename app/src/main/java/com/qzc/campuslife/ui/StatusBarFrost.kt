package com.qzc.campuslife.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Smooth proportional entry/exit, rather than a hard on/off at the first pixel of scroll. */
internal fun featherProgress(index: Int, offset: Int, threshold: Float): Float =
    if (index > 0) 1f else (offset / threshold.coerceAtLeast(1f)).coerceIn(0f, 1f)

/**
 * Status icons are drawn by Android. A single cached, full-width themed gradient
 * fades the home page beneath them; no sampled screenshot, blur layer or mask.
 */
@Composable
internal fun StatusBarFrost(
    topInset: Dp,
    progress: () -> Float,
    modifier: Modifier = Modifier,
    featherBelow: Dp = 42.dp
) {
    val strength by animateFloatAsState(
        targetValue = progress().coerceIn(0f, 1f),
        animationSpec = tween(MotionTiming.duration(120)),
        label = "statusBarFeather"
    )
    if (topInset <= 0.dp) return
    val colors = MaterialTheme.colorScheme
    val glass = LocalGlobalGlassEnabled.current
    val density = LocalDensity.current
    val rootHeight = LocalView.current.height.coerceAtLeast(1)
    val topPx = with(density) { topInset.toPx() }
    Box(modifier.fillMaxWidth().height(topInset + featherBelow).drawWithCache {
        val hold = (topPx / size.height.coerceAtLeast(1f)).coerceIn(0f, .88f)
        val feather = 1f - hold
        val fade = Brush.verticalGradient(
            0f to colors.campusBackgroundAt(0f, glass),
            hold to colors.campusBackgroundAt(topPx / rootHeight, glass).copy(alpha = .96f),
            (hold + feather * .25f) to colors.campusBackgroundAt((topPx + size.height * feather * .25f) / rootHeight, glass).copy(alpha = .85f),
            (hold + feather * .52f) to colors.campusBackgroundAt((topPx + size.height * feather * .52f) / rootHeight, glass).copy(alpha = .46f),
            (hold + feather * .82f) to colors.campusBackgroundAt((topPx + size.height * feather * .82f) / rootHeight, glass).copy(alpha = .08f),
            1f to colors.campusBackgroundAt(size.height / rootHeight, glass).copy(alpha = 0f)
        )
        onDrawBehind { if (strength > .002f) drawRect(fade, alpha = strength) }
    })
}

/**
 * The feature-page title is fixed above its scrolling body. Feather the actual
 * clipping edge, not the status bar several dp higher. This adds no layout
 * height or full-page offscreen buffer, and does not intercept touches.
 */
@Composable
internal fun FeatureHeaderFeather(progress: () -> Float, modifier: Modifier = Modifier) {
    val strength by animateFloatAsState(
        targetValue = progress().coerceIn(0f, 1f),
        animationSpec = tween(MotionTiming.duration(110)),
        label = "featureHeaderFeather"
    )
    val colors = MaterialTheme.colorScheme
    val glass = LocalGlobalGlassEnabled.current
    val rootHeight = LocalView.current.height.coerceAtLeast(1)
    var originY by remember { mutableFloatStateOf(0f) }
    Box(modifier.fillMaxWidth().height(32.dp)
        .onGloballyPositioned { originY = it.positionInRoot().y }
        .drawWithCache {
            fun shade(at: Float, alpha: Float): Color =
                colors.campusBackgroundAt((originY + size.height * at) / rootHeight, glass).copy(alpha = alpha)
            val fade = Brush.verticalGradient(
                0f to shade(0f, 1f),
                .23f to shade(.23f, .86f),
                .50f to shade(.50f, .48f),
                .78f to shade(.78f, .10f),
                1f to shade(1f, 0f)
            )
            onDrawBehind { if (strength > .002f) drawRect(fade, alpha = strength) }
        })
}
