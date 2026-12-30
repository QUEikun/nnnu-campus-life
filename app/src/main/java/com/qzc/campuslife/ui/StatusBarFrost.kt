package com.qzc.campuslife.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A status-bar-height clear/frosted overscroll strip, feathered into the page.
 *
 * This is an overlay sibling of the recorded page, not something recorded
 * into its own sample. The operating system owns and draws the status icons.
 * The overlay has no gestures or accessibility actions.
 *
 * [scrolling] means that the page is no longer at its top (canScrollBackward).
 * No tint/blur is rendered when the page is at rest at its initial position.
 */
@Composable
internal fun StatusBarFrost(
    backdrop: GlassBackdrop,
    topInset: Dp,
    scrolling: Boolean,
    modifier: Modifier = Modifier,
    featherBelow: Dp = 26.dp,
    sampleEnabled: Boolean = true
) {
    val strength by animateFloatAsState(
        targetValue = if (scrolling) 1f else 0f,
        animationSpec = tween(MotionTiming.duration(135)),
        label = "statusBarFrost"
    )
    if (topInset <= 0.dp || (!scrolling && strength < .002f)) return

    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < .35f
    val globalGlass = LocalGlobalGlassEnabled.current
    // The upper edge matches the same lightfield as CampusBackground.
    val base = if (globalGlass) lerp(colors.background, colors.primary, if (dark) .115f else .18f)
        else colors.background
    val useSample = sampleEnabled && globalGlass && backdrop.enabled && LocalView.current.isHardwareAccelerated
    val density = LocalDensity.current
    val topPx = with(density) { topInset.toPx() }
    val overlayHeight = topInset + featherBelow.coerceAtLeast(1.dp)

    // Smooth mode and ordinary feature-page headers use a single composited gradient.
    // No saved display list, masked offscreen layer or RenderEffect is needed.
    if (!useSample) {
        Box(
            modifier.fillMaxWidth().height(overlayHeight).drawWithCache {
                val hold = (topPx / size.height.coerceAtLeast(1f)).coerceIn(0f, .92f)
                val feather = 1f - hold
                val fade = Brush.verticalGradient(
                    0f to base.copy(alpha = .97f),
                    hold to base.copy(alpha = .97f),
                    (hold + feather * .35f) to base.copy(alpha = .68f),
                    (hold + feather * .68f) to base.copy(alpha = .24f),
                    1f to base.copy(alpha = 0f)
                )
                onDrawBehind { drawRect(fade, alpha = strength.coerceIn(0f, 1f)) }
            }
        )
        return
    }

    val blurRadius = with(density) { 10.dp.toPx() }
    val effect = remember(blurRadius) { BlurEffect(blurRadius, blurRadius, TileMode.Clamp) }
    val blurred = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier
            .fillMaxWidth()
            .height(overlayHeight)
            .onGloballyPositioned { origin = it.positionInRoot() }
            .clipToBounds()
            .graphicsLayer {
                alpha = strength
                // DstIn must mask only this small overlay, not the page or OS icons.
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithCache {
                val hold = (topPx / size.height.coerceAtLeast(1f)).coerceIn(.0f, .92f)
                val feather = 1f - hold
                val mask = Brush.verticalGradient(
                    0f to Color.White,
                    hold to Color.White,
                    (hold + feather * .28f) to Color.White.copy(alpha = .83f),
                    (hold + feather * .56f) to Color.White.copy(alpha = .40f),
                    (hold + feather * .82f) to Color.White.copy(alpha = .10f),
                    1f to Color.Transparent
                )
                val tint = base.copy(alpha = if (dark) .62f else .55f)
                val fallbackTint = base.copy(alpha = .97f)
                onDrawBehind {
                    if (useSample && backdrop.layer.size.width > 0 && backdrop.layer.size.height > 0) {
                        // Reuse the existing page display list. Only this local strip is blurred.
                        // The translation aligns it exactly with the page beneath.
                        val shift = origin - backdrop.origin
                        blurred.renderEffect = effect
                        blurred.record {
                            drawRect(base)
                            translate(-shift.x, -shift.y) {
                                drawLayer(backdrop.layer)
                            }
                        }
                        drawLayer(blurred)
                        // Prevent scroll text from competing with status bar glyphs.
                        drawRect(tint)
                    } else {
                        // Unsupported/low-resource phones retain icon contrast and a soft edge.
                        drawRect(fallbackTint)
                    }
                    drawRect(mask, blendMode = BlendMode.DstIn)
                }
            }
    )
}
