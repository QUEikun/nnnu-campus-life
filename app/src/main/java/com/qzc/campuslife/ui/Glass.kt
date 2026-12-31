package com.qzc.campuslife.ui

import android.os.Build
import android.app.ActivityManager
import android.graphics.RuntimeShader
import android.graphics.Shader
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
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/** Keep the canvas neutral; only interactive surfaces get a glass treatment. */
@Composable
internal fun CampusBackground(content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val global = LocalGlobalGlassEnabled.current
    val foundation = if (global) globalGlassBackgroundBrush()
        else Brush.verticalGradient(listOf(colors.background, colors.background))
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
internal fun rememberGlassBackdrop(active: Boolean): GlassBackdrop? {
    val context = LocalContext.current
    val enabled = remember(context) {
        Build.VERSION.SDK_INT >= 31 && !context.getSystemService(ActivityManager::class.java).isLowRamDevice
    }
    // Allocate the full-page display list only while a supported visible Dock needs it.
    if (!active || !enabled) return null
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdrop(layer, true) }
}

@Composable
internal fun Modifier.recordGlassBackdrop(backdrop: GlassBackdrop?, active: Boolean): Modifier {
    if (backdrop == null || !backdrop.enabled || !active) return this
    val colors = MaterialTheme.colorScheme
    val background = if (LocalGlobalGlassEnabled.current) globalGlassBackgroundBrush()
        else Brush.verticalGradient(listOf(colors.background, colors.background))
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
internal fun Modifier.floatingGlass(backdrop: GlassBackdrop?, sample: Boolean): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(34.dp)
    val useSample = sample && backdrop?.enabled == true
    val blur = if (useSample) rememberGraphicsLayer() else null
    var origin by remember { mutableStateOf(Offset.Zero) }
    var measured by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val radius = with(density) { 7.dp.toPx() }
    val bend = with(density) { 18.dp.toPx() }
    val roundness = with(density) { 34.dp.toPx() }
    val effect = remember(useSample, measured, radius, bend, roundness) {
        if (useSample && measured.width > 1 && measured.height > 1) createGlassRefraction(measured, radius, bend, roundness) else null
    }
    // Clear glass: reveal the locally refracted page rather than covering with milk-white.
    val surface = colors.surface.copy(alpha = if (useSample) (if (dark) .32f else .25f) else .72f)
    val highlight = if (dark) Color.White.copy(alpha = .20f) else Color.White.copy(alpha = .95f)
    val edge = if (dark) Color.White.copy(alpha = .10f) else colors.outline.copy(alpha = .23f)
    return this.onGloballyPositioned {
        origin = it.positionInRoot()
        measured = it.size
    }
        .shadow(5.dp, shape, clip = false)
        .clip(shape)
        .drawWithContent {
            if (useSample && backdrop != null && blur != null && effect != null && backdrop.layer.size.width > 0 && backdrop.layer.size.height > 0) {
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
                Color.White.copy(alpha = if (dark) .10f else .20f),
                Color.Transparent,
                colors.primary.copy(alpha = if (dark) .07f else .035f)
            )))
            drawContent()
        }
        .border(1.dp, Brush.verticalGradient(listOf(highlight, edge, edge)), shape)
}

/** Lightweight suspended dock: no capture, RenderEffect, refraction or glass sheen. */
@Composable
internal fun Modifier.plainDockSurface(): Modifier {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(34.dp)
    return this.shadow(3.dp, shape, clip = false)
        .clip(shape)
        .background(colors.surface)
        .border(.8.dp, colors.outlineVariant, shape)
}

/** Preserve the moving selection capsule in smooth mode without any optical shader. */
@Composable
internal fun Modifier.plainDockLens(): Modifier {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(percent = 50)
    return this.clip(shape).background(lerp(colors.surface, colors.primary, .13f))
}

/** The official v0.63 hero treatment stays local to the top card, not the whole page. */
@Composable
internal fun Modifier.officialHeroSurface(): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(34.dp)
    if (LocalGlobalGlassEnabled.current) return this.globalGlassMaterial(shape, emphasis = true).starHeroGlints()
    val top = lerp(colors.surface, colors.primary, if (dark) .14f else .17f)
    val end = lerp(colors.surface, colors.primary, if (dark) .035f else .045f)
    val highlight = if (dark) Color.White.copy(alpha = .18f) else Color.White.copy(alpha = .92f)
    return this.clip(shape)
        .background(Brush.linearGradient(listOf(top, colors.surface, end)))
        .border(1.dp, Brush.verticalGradient(listOf(highlight, colors.outlineVariant.copy(alpha = .54f))), shape)
        .starHeroGlints()
}

/** Static fine champagne-gold glints; never animate or change layout height. */
@Composable
private fun Modifier.starHeroGlints(): Modifier {
    if (LocalCampusPalette.current != CampusPalette.StarNewYear) return this
    val gold = MaterialTheme.colorScheme.tertiary
    val dark = isSystemInDarkTheme()
    return this.drawWithContent {
        val ink = gold.copy(alpha = if (dark) .21f else .13f)
        val stars = listOf(Offset(.62f, .055f), Offset(.92f, .31f), Offset(.14f, .70f), Offset(.87f, .88f))
        stars.forEachIndexed { index, at ->
            val center = Offset(size.width * at.x, size.height * at.y)
            val arm = (if (index == 0) 5.dp else 3.dp).toPx()
            drawLine(ink, center - Offset(arm, 0f), center + Offset(arm, 0f), strokeWidth = .7.dp.toPx())
            drawLine(ink, center - Offset(0f, arm), center + Offset(0f, arm), strokeWidth = .7.dp.toPx())
        }
        drawContent()
    }
}
/** Moving lens: separate translucent material, specular edges and directional glint. */
@Composable
internal fun Modifier.liquidLens(dragging: Boolean, movement: Float): Modifier {
    val colors = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(percent = 50)
    val tint = lerp(colors.surface, colors.primary, if (dragging) .24f else .17f)
        .copy(alpha = if (dragging) .61f else .43f)
    val glint = Color.White.copy(alpha = if (dark) .49f else .96f)
    val edge = colors.primary.copy(alpha = if (dragging) .55f else .28f)
    return this.clip(shape)
        .drawWithContent {
            drawRect(tint)
            val x = size.width * (.5f + movement.coerceIn(-1f, 1f) * .27f)
            drawRect(Brush.radialGradient(
                listOf(glint.copy(alpha = if (dark) .29f else .62f), Color.Transparent),
                center = Offset(x, 0f),
                radius = size.width.coerceAtLeast(1f) * .75f
            ))
            drawRect(Brush.verticalGradient(listOf(glint.copy(alpha = if (dark) .07f else .27f),
                Color.Transparent, colors.primary.copy(alpha = .08f))))
            drawContent()
        }
        .border(if (dragging) 1.6.dp else 1.15.dp, Brush.linearGradient(listOf(glint, edge.copy(alpha = .12f), edge)), shape)
}

/** Actual optical displacement of the recorded content beneath the nav capsule.
 * API31-32 use the same local, light blur without the runtime shader. */
private const val NAV_REFRACTION_SHADER = """
    uniform shader content;
    uniform float2 resolution;
    uniform float radius;
    uniform float bend;
    half4 main(float2 p) {
        float2 halfSize = resolution * 0.5;
        float r = clamp(radius, 1.0, min(halfSize.x, halfSize.y));
        float2 v = p - halfSize;
        float2 core = halfSize - float2(r);
        float2 q = abs(v) - core;
        float2 exterior = max(q, float2(0.0));
        float d = length(exterior) + min(max(q.x, q.y), 0.0) - r;
        float edge = max(-d, 0.0);
        float2 axis = sign(v);
        float2 normal;
        if (length(exterior) > 0.01) {
            normal = normalize(exterior) * axis;
        } else if (q.x > q.y) {
            normal = float2(axis.x, 0.0);
        } else {
            normal = float2(0.0, axis.y);
        }
        float bevel = 1.0 - smoothstep(0.0, max(bend, 1.0), edge);
        float2 warp = p + normal * bevel * bevel * bend * 0.8;
        float2 lo = float2(0.5);
        float2 hi = max(resolution - lo, lo);
        half4 center = content.eval(clamp(warp, lo, hi));
        half4 red = content.eval(clamp(warp + normal * bevel * 1.2, lo, hi));
        half4 blue = content.eval(clamp(warp - normal * bevel * 1.2, lo, hi));
        return half4(red.r, center.g, blue.b, center.a);
    }
"""

private fun createGlassRefraction(size: IntSize, blurRadius: Float, bend: Float, radius: Float): RenderEffect {
    val fallback = BlurEffect(blurRadius, blurRadius, TileMode.Clamp)
    if (Build.VERSION.SDK_INT < 33 || size.width <= 1 || size.height <= 1) return fallback
    return runCatching {
        val shader = RuntimeShader(NAV_REFRACTION_SHADER)
        shader.setFloatUniform("resolution", size.width.toFloat(), size.height.toFloat())
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("bend", bend)
        val refract = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
        val blur = android.graphics.RenderEffect.createBlurEffect(blurRadius, blurRadius, Shader.TileMode.CLAMP)
        android.graphics.RenderEffect.createChainEffect(refract, blur).asComposeRenderEffect()
    }.getOrElse { fallback }
}
