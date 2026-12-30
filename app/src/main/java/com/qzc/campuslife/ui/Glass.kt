package com.qzc.campuslife.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.GenericShape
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
    val colors = MaterialTheme.colorScheme
    val global = LocalGlobalGlassEnabled.current
    val foundation = if (global) Brush.verticalGradient(listOf(
        lerp(colors.background, colors.primary, .045f), colors.background,
        lerp(colors.background, colors.primary, .025f)
    )) else Brush.verticalGradient(listOf(colors.background, colors.background))
    Box(Modifier.fillMaxSize().background(foundation)) { content() }
}

/** Surfaces distinguish content from the page, not one feature from another. */
@Composable
internal fun Modifier.campusSurface(primary: Boolean = false): Modifier {
    val colors = MaterialTheme.colorScheme
    val shape = if (primary) MaterialTheme.shapes.large else MaterialTheme.shapes.medium
    if (LocalGlobalGlassEnabled.current) return this.globalGlassMaterial(shape, emphasis = primary)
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
    val colors = MaterialTheme.colorScheme
    val background = if (LocalGlobalGlassEnabled.current) Brush.verticalGradient(listOf(
        lerp(colors.background, colors.primary, .045f), colors.background,
        lerp(colors.background, colors.primary, .025f)
    )) else Brush.verticalGradient(listOf(colors.background, colors.background))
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
    // Only the capsule receives a local frosted layer; content continues beneath it.
    val surface = colors.surface.copy(alpha = if (useSample) (if (dark) .62f else .54f) else .84f)
    val highlight = if (dark) Color.White.copy(alpha = .20f) else Color.White.copy(alpha = .95f)
    val edge = if (dark) Color.White.copy(alpha = .10f) else colors.outline.copy(alpha = .23f)
    return this.onGloballyPositioned { origin = it.positionInRoot() }
        .shadow(5.dp, shape, clip = false)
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
                Color.White.copy(alpha = if (dark) .075f else .27f),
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
    if (LocalGlobalGlassEnabled.current) return this.globalGlassMaterial(shape, emphasis = true)
    val top = lerp(colors.surface, colors.primary, if (dark) .14f else .17f)
    val end = lerp(colors.surface, colors.primary, if (dark) .035f else .045f)
    val highlight = if (dark) Color.White.copy(alpha = .18f) else Color.White.copy(alpha = .92f)
    return this.clip(shape)
        .background(Brush.linearGradient(listOf(top, colors.surface, end)))
        .border(1.dp, Brush.verticalGradient(listOf(highlight, colors.outlineVariant.copy(alpha = .54f))), shape)
}

/** Moving lens: separate translucent material, specular edges and directional glint. */
@Composable
internal fun Modifier.liquidLens(dragging: Boolean, movement: Float, morph: Float = 0f): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val shape = remember(morph) { liquidDropShape(morph) }
    val tint = colors.primaryContainer.copy(alpha = if (dragging) .68f else .72f)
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

/** A directional water-drop outline. The tail trails drag direction; its rounded
 * capsule outline morphs continuously into the bulb & tapered liquid tail. */
private fun liquidDropShape(signedMorph: Float) = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val r = minOf(w, h) / 2f
    val a = kotlin.math.abs(signedMorph).coerceIn(0f, 1f)
    val k = .5522848f
    val tailTop = (r + (w * .53f - r) * a).coerceIn(0f, w - r)
    fun x(px: Float): Float = if (signedMorph < 0f) w - px else px
    val cy = h / 2f
    val tipCtrlX = w * .14f * a
    val tipCtrlY = cy - r * k * (1f - a * .78f)
    val shoulderX = (r * (1f - k)) * (1f - a) + w * .34f * a
    moveTo(x(0f), cy)
    cubicTo(x(tipCtrlX), tipCtrlY, x(shoulderX), h * .055f * a, x(tailTop), 0f)
    lineTo(x(w - r), 0f)
    cubicTo(x(w - r + k * r), 0f, x(w), cy - k * r, x(w), cy)
    cubicTo(x(w), cy + k * r, x(w - r + k * r), h, x(w - r), h)
    lineTo(x(tailTop), h)
    cubicTo(x(shoulderX), h - h * .055f * a, x(tipCtrlX), h - tipCtrlY, x(0f), cy)
    close()
}
