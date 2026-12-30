package com.qzc.campuslife.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** Keep the canvas neutral; only interactive surfaces get a glass treatment. */
@Composable
internal fun CampusBackground(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
}

/** Surfaces distinguish content from the page, not one feature from another. */
@Composable
internal fun Modifier.campusSurface(primary: Boolean = false): Modifier {
    val colors = MaterialTheme.colorScheme
    val shape = if (primary) MaterialTheme.shapes.large else MaterialTheme.shapes.medium
    return this.clip(shape)
        .background(colors.surface)
        .border(1.dp, colors.outlineVariant.copy(alpha = if (primary) 0.95f else 0.70f), shape)
}

/** Display-list reuse; no screenshots, bitmap allocations or continuous blur on older phones. */
internal class GlassBackdrop(val layer: GraphicsLayer, val enabled: Boolean) {
    var origin by mutableStateOf(Offset.Zero)
}

@Composable
internal fun rememberGlassBackdrop(): GlassBackdrop {
    val layer = rememberGraphicsLayer()
    val enabled = Build.VERSION.SDK_INT >= 31 && MotionTiming.animationsEnabled()
    return remember(layer, enabled) { GlassBackdrop(layer, enabled) }
}

@Composable
internal fun Modifier.recordGlassBackdrop(backdrop: GlassBackdrop, active: Boolean): Modifier {
    if (!backdrop.enabled || !active) return this
    val background = MaterialTheme.colorScheme.background
    return this.onGloballyPositioned { backdrop.origin = it.positionInRoot() }
        .drawWithContent {
            backdrop.layer.record {
                drawRect(background)
                this@drawWithContent.drawContent()
            }
            drawLayer(backdrop.layer)
        }
}

/** A real sampled backdrop on Android 12+, plus tint/specular edge and a safe opaque fallback. */
@Composable
internal fun Modifier.floatingGlass(backdrop: GlassBackdrop, sample: Boolean): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(34.dp)
    val blur = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    val useSample = sample && backdrop.enabled
    val radius = with(LocalDensity.current) { 16.dp.toPx() }
    val effect = remember(radius) { BlurEffect(radius, radius, TileMode.Clamp) }
    val surface = colors.surface.copy(alpha = if (useSample) .68f else .90f)
    val highlight = if (dark) Color.White.copy(alpha = .20f) else Color.White.copy(alpha = .95f)
    val edge = if (dark) Color.White.copy(alpha = .10f) else colors.outline.copy(alpha = .23f)
    return this.onGloballyPositioned { origin = it.positionInRoot() }
        .shadow(8.dp, shape, clip = false)
        .clip(shape)
        .drawWithContent {
            if (useSample && backdrop.layer.size.width > 0 && backdrop.layer.size.height > 0) {
                val shift = origin - backdrop.origin
                blur.renderEffect = effect
                blur.record {
                    drawRect(colors.background)
                    translate(-shift.x, -shift.y) { drawLayer(backdrop.layer) }
                }
                drawLayer(blur)
            }
            drawRect(surface)
            drawRect(Brush.verticalGradient(listOf(
                Color.White.copy(alpha = if (dark) .10f else .42f),
                Color.Transparent,
                colors.primary.copy(alpha = if (dark) .07f else .035f)
            )))
            drawContent()
        }
        .border(1.dp, Brush.verticalGradient(listOf(highlight, edge, edge)), shape)
}

/** The official v0.63 hero treatment stays local to the top card, not the whole page. */
@Composable
internal fun Modifier.officialHeroSurface(): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(34.dp)
    val top = lerp(colors.surface, colors.primary, if (dark) .14f else .17f)
    val end = lerp(colors.surface, colors.primary, if (dark) .035f else .045f)
    val highlight = if (dark) Color.White.copy(alpha = .18f) else Color.White.copy(alpha = .92f)
    return this.clip(shape)
        .background(Brush.linearGradient(listOf(top, colors.surface, end)))
        .border(1.dp, Brush.verticalGradient(listOf(highlight, colors.outlineVariant.copy(alpha = .54f))), shape)
}

/** Moving lens: separate translucent material, specular edges and directional glint. */
@Composable
internal fun Modifier.liquidLens(dragging: Boolean, movement: Float): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(32.dp)
    val tint = colors.primaryContainer.copy(alpha = if (dragging) .72f else .78f)
    val glint = Color.White.copy(alpha = if (dark) .22f else .78f)
    val edge = colors.primary.copy(alpha = if (dragging) .28f else .15f)
    return this.clip(shape)
        .drawWithContent {
            drawRect(tint)
            val x = size.width * (.5f + movement.coerceIn(-1f, 1f) * .27f)
            drawRect(Brush.radialGradient(
                listOf(glint.copy(alpha = if (dark) .12f else .38f), Color.Transparent),
                center = Offset(x, 0f),
                radius = size.width.coerceAtLeast(1f) * .75f
            ))
            drawRect(Brush.verticalGradient(listOf(glint.copy(alpha = if (dark) .07f else .27f),
                Color.Transparent, colors.primary.copy(alpha = .08f))))
            drawContent()
        }
        .border(1.dp, Brush.verticalGradient(listOf(glint, edge, edge)), shape)
}
