package com.qzc.campuslife.ui

import android.app.ActivityManager
import android.content.SharedPreferences
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.border
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.qzc.campuslife.data.IcsStore

internal const val GLOBAL_GLASS_ENABLED_KEY = "global_glass_enabled"
internal const val DOCK_GLASS_ENABLED_KEY = "dock_glass_enabled"
internal const val SMOOTH_MODE_ENABLED_KEY = "smooth_mode_enabled"

/** The card/page and the floating dock optical materials are independent. */
internal val LocalGlobalGlassEnabled = compositionLocalOf { true }
internal val LocalDockGlassEnabled = compositionLocalOf { true }

@Composable
private fun rememberGlassPreference(preference: String): Boolean {
    val context = LocalContext.current
    val prefs = remember(context) { IcsStore.prefs(context) }
    var enabled by remember(prefs, preference) { mutableStateOf(prefs.getBoolean(preference, true)) }
    DisposableEffect(prefs, preference) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == preference || key == null) {
                enabled = prefs.getBoolean(preference, true)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        enabled = prefs.getBoolean(preference, true)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return enabled
}

@Composable
internal fun rememberGlobalGlassEnabled(): Boolean = rememberGlassPreference(GLOBAL_GLASS_ENABLED_KEY)

@Composable
internal fun rememberDockGlassEnabled(): Boolean = rememberGlassPreference(DOCK_GLASS_ENABLED_KEY)

/** Read the persisted mode independently from both material switches.
 * Older installs with both switches off retain their smooth state on upgrade.
 */
private fun readAppearanceMode(prefs: SharedPreferences): AppearanceModeState {
    val global = prefs.getBoolean(GLOBAL_GLASS_ENABLED_KEY, true)
    val dock = prefs.getBoolean(DOCK_GLASS_ENABLED_KEY, true)
    return AppearanceModeState.fromPreferences(
        global, dock,
        if (prefs.contains(SMOOTH_MODE_ENABLED_KEY)) prefs.getBoolean(SMOOTH_MODE_ENABLED_KEY, false) else null
    )
}

@Composable
internal fun rememberSmoothModeEnabled(): Boolean {
    val context = LocalContext.current
    val prefs = remember(context) { IcsStore.prefs(context) }
    var enabled by remember(prefs) { mutableStateOf(readAppearanceMode(prefs).smoothMode) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == SMOOTH_MODE_ENABLED_KEY ||
                key == GLOBAL_GLASS_ENABLED_KEY || key == DOCK_GLASS_ENABLED_KEY) {
                enabled = readAppearanceMode(prefs).smoothMode
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        enabled = readAppearanceMode(prefs).smoothMode
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return enabled
}

private fun writeAppearanceMode(prefs: SharedPreferences, state: AppearanceModeState) {
    prefs.edit()
        .putBoolean(SMOOTH_MODE_ENABLED_KEY, state.smoothMode)
        .putBoolean(GLOBAL_GLASS_ENABLED_KEY, state.globalGlass)
        .putBoolean(DOCK_GLASS_ENABLED_KEY, state.dockGlass)
        .apply()
}

/** Smooth mode can turn optical materials off, never turn them on. */
internal fun setSmoothMode(prefs: SharedPreferences, enabled: Boolean) {
    writeAppearanceMode(prefs, readAppearanceMode(prefs).setSmooth(enabled))
}

internal fun setGlobalGlassEnabled(prefs: SharedPreferences, enabled: Boolean) {
    writeAppearanceMode(prefs, readAppearanceMode(prefs).setGlobal(enabled))
}

internal fun setDockGlassEnabled(prefs: SharedPreferences, enabled: Boolean) {
    writeAppearanceMode(prefs, readAppearanceMode(prefs).setDock(enabled))
}

/** Subtle, opaque containers for standard Material dialogs, without muddying text/inputs. */
internal fun ColorScheme.withGlobalGlassContainers(enabled: Boolean): ColorScheme {
    if (!enabled) return this
    val dark = background.luminance() < .35f
    val tint = if (dark) .045f else .035f
    return copy(
        surfaceContainer = lerp(surfaceContainer, primary, tint),
        surfaceContainerHigh = lerp(surfaceContainerHigh, primary, tint),
        surfaceContainerHighest = lerp(surfaceContainerHighest, primary, tint)
    )
}

/**
 * The lightfield is the same for both the actual page canvas and the refracting
 * procedural lenses. It follows the selected campus primary accent, not one
 * hard-coded glass color. No bitmap/texture or off-screen screen capture.
 */
private data class GlassLightfield(val top: Color, val shoulder: Color, val middle: Color, val bloom: Color, val bottom: Color)

private fun ColorScheme.glassLightfield(): GlassLightfield {
    val dark = background.luminance() < .35f
    return GlassLightfield(
        lerp(background, primary, if (dark) .115f else .18f),
        lerp(background, primary, if (dark) .055f else .065f),
        background,
        lerp(background, primary, if (dark) .085f else .11f),
        lerp(background, primary, if (dark) .025f else .035f)
    )
}

/** Match the actual canvas color at a root-relative position, avoiding a visible tint seam. */
internal fun ColorScheme.campusBackgroundAt(fraction: Float, glass: Boolean): Color {
    if (!glass) return background
    val y = fraction.coerceIn(0f, 1f)
    val f = glassLightfield()
    return when {
        y <= .30f -> lerp(f.top, f.shoulder, y / .30f)
        y <= .54f -> lerp(f.shoulder, f.middle, (y - .30f) / .24f)
        y <= .80f -> lerp(f.middle, f.bloom, (y - .54f) / .26f)
        else -> lerp(f.bloom, f.bottom, (y - .80f) / .20f)
    }
}
/** Canvas shared with the static lenses; call in the full-screen page/recorded backdrop. */
@Composable
internal fun globalGlassBackgroundBrush(): Brush {
    val colors = MaterialTheme.colorScheme
    return remember(colors) {
        val f = colors.glassLightfield()
        Brush.verticalGradient(
            0f to f.top, .30f to f.shoulder, .54f to f.middle,
            .80f to f.bloom, 1f to f.bottom
        )
    }
}

private data class LensGeometry(val origin: Offset = Offset.Zero, val rootSize: IntSize = IntSize.Zero)

/** No screen captures or blur passes for each global service card. */
private interface OpticalLens {
    val brush: Brush
    fun prepare(size: Size, geometry: LensGeometry, radius: Float, density: Float): Boolean
}

/**
 * A rounded-rectangle analytical lens. Near the beveled edge, the ray direction
 * follows the SDF normal and distorts the theme lightfield. A directional
 * Fresnel-like specular edge and shadow define the curved glass silhouette.
 *
 * AGSL reads only the procedural lightfield, never adjacent app text/images;
 * the transparent output also allows the actual canvas behind it to show.
 */
private const val OPTICAL_SHADER = """
    uniform float2 cardSize;
    uniform float2 cardOrigin;
    uniform float2 rootSize;
    uniform float radius;
    uniform float density;
    uniform float3 cTop;
    uniform float3 cShoulder;
    uniform float3 cMiddle;
    uniform float3 cBloom;
    uniform float3 cBottom;
    uniform float3 cSurface;
    uniform float3 cAccent;
    uniform float darkMode;
    uniform float strong;

    float3 field(float2 p) {
        float t = clamp(p.y / max(rootSize.y, 1.0), 0.0, 1.0);
        if (t < 0.30) return mix(cTop, cShoulder, t / 0.30);
        if (t < 0.54) return mix(cShoulder, cMiddle, (t - 0.30) / 0.24);
        if (t < 0.80) return mix(cMiddle, cBloom, (t - 0.54) / 0.26);
        return mix(cBloom, cBottom, (t - 0.80) / 0.20);
    }

    half4 main(float2 p) {
        float2 halfSize = cardSize * 0.5;
        float r = clamp(radius, 0.0, min(halfSize.x, halfSize.y));
        float2 q = abs(p - halfSize) - (halfSize - float2(r));
        float2 exterior = max(q, float2(0.0));
        float d = length(exterior) + min(max(q.x, q.y), 0.0) - r;
        float edge = max(-d, 0.0);
        float2 side = sign(p - halfSize);
        float2 n;
        if (length(exterior) > 0.01) {
            n = normalize(exterior) * side;
        } else if (q.x > q.y) {
            n = float2(side.x, 0.0);
        } else {
            n = float2(0.0, side.y);
        }

        float bevel = 1.0 - smoothstep(0.0, 13.0 * density, edge);
        float lens = bevel * bevel;
        float2 origin = p + cardOrigin;
        float2 bent = origin + n * lens * density * (38.0 + 12.0 * strong);
        float3 refracted = field(bent);
        float3 body = mix(refracted, cSurface, mix(0.23, 0.17, darkMode));
        body = mix(body, cAccent, lens * mix(0.12, 0.08, darkMode));

        // The bright northern rim and darker southern rim have an opposite light angle.
        float face = dot(n, normalize(float2(-0.66, -0.75)));
        float north = pow(clamp(face, 0.0, 1.0), 1.2);
        float south = pow(clamp(-face, 0.0, 1.0), 1.1);
        float hair = 1.0 - smoothstep(0.25 * density, 1.65 * density, edge);
        float inner = smoothstep(1.6 * density, 2.9 * density, edge)
                    * (1.0 - smoothstep(3.3 * density, 5.0 * density, edge));
        float light = (0.72 * hair + 0.18 * inner) * north;
        float shade = (0.30 * hair + 0.17 * inner) * south;
        body = mix(body, float3(1.0), light * mix(1.0, 0.62, darkMode));
        body = mix(body, mix(cAccent, float3(0.0), darkMode * 0.7 + 0.3), shade);

        float alpha = mix(0.36, 0.30, darkMode) + strong * 0.09;
        alpha = max(alpha + bevel * 0.16, hair * (0.55 + north * 0.28));
        return half4(half3(body * alpha), half(alpha));
    }
"""

@RequiresApi(33)
private class AgslOpticalLens(field: GlassLightfield, colors: ColorScheme, dark: Boolean, emphasis: Boolean) : OpticalLens {
    private val shader = RuntimeShader(OPTICAL_SHADER)
    override val brush: Brush = ShaderBrush(shader)
    private var previousSize = Size.Zero
    private var previousGeometry = LensGeometry()
    private var previousRadius = -1f
    private var previousDensity = -1f
    private var failed = false

    init {
        fun color(name: String, color: Color) {
            shader.setFloatUniform(name, color.red, color.green, color.blue)
        }
        color("cTop", field.top)
        color("cShoulder", field.shoulder)
        color("cMiddle", field.middle)
        color("cBloom", field.bloom)
        color("cBottom", field.bottom)
        color("cSurface", colors.surface)
        color("cAccent", colors.primary)
        shader.setFloatUniform("darkMode", if (dark) 1f else 0f)
        shader.setFloatUniform("strong", if (emphasis) 1f else 0f)
    }

    override fun prepare(size: Size, geometry: LensGeometry, radius: Float, density: Float): Boolean {
        if (failed) return false
        return runCatching {
        if (size != previousSize || radius != previousRadius || density != previousDensity) {
            shader.setFloatUniform("cardSize", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
            shader.setFloatUniform("radius", radius)
            shader.setFloatUniform("density", density)
            previousSize = size
            previousRadius = radius
            previousDensity = density
        }
        if (geometry != previousGeometry || geometry.rootSize == IntSize.Zero) {
            shader.setFloatUniform("cardOrigin", geometry.origin.x, geometry.origin.y)
            shader.setFloatUniform(
                "rootSize",
                geometry.rootSize.width.toFloat().coerceAtLeast(size.width).coerceAtLeast(1f),
                geometry.rootSize.height.toFloat().coerceAtLeast(size.height).coerceAtLeast(1f)
            )
            previousGeometry = geometry
        }
            true
        }.getOrElse {
            failed = true
            false
        }
    }
}

/**
 * iOS-style clear lens material for all global surface callers.
 *
 * API 33+ uses a cached AGSL analytical edge refraction; old/low-RAM phones use
 * the same translucent body plus static layered optical edges. Neither blurs text
 * or captures the entire screen. Navigation continues using real captured content
 * as its separate, always-on effect.
 */
@Composable
internal fun Modifier.globalGlassMaterial(shape: Shape, emphasis: Boolean = false): Modifier {
    if (!LocalGlobalGlassEnabled.current) return this
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val dark = colors.background.luminance() < .35f
    val lowResource = remember(context) {
        Build.VERSION.SDK_INT <= 28 || context.getSystemService(ActivityManager::class.java).isLowRamDevice
    }
    val hardware = LocalView.current.isHardwareAccelerated
    val lens = remember(colors, dark, emphasis, lowResource, hardware) {
        if (Build.VERSION.SDK_INT >= 33 && !lowResource && hardware)
            runCatching<OpticalLens> { AgslOpticalLens(colors.glassLightfield(), colors, dark, emphasis) }.getOrNull()
        else null
    }
    var geometry by remember { mutableStateOf(LensGeometry()) }
    val positioned = if (lens == null) this else this.onGloballyPositioned { coordinates ->
        geometry = LensGeometry(coordinates.positionInRoot(), coordinates.findRootCoordinates().size)
    }
    val highlight = Color.White.copy(alpha = if (dark) .52f else .96f)
    val shadow = lerp(colors.primary, Color.Black, if (dark) .70f else .28f)
        .copy(alpha = if (dark) .42f else .30f)
    val ambient = lerp(colors.surface, colors.primary, if (emphasis) .13f else .047f)
    val bodyAlpha = if (dark) .30f else .34f

    return positioned.clip(shape)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val radius = (outline as? Outline.Rounded)?.roundRect?.topLeftCornerRadius?.x ?: 0f
            val fallbackBody = Brush.verticalGradient(
                0f to ambient.copy(alpha = bodyAlpha + .12f),
                .38f to colors.surface.copy(alpha = bodyAlpha),
                .72f to Color.Transparent,
                1f to ambient.copy(alpha = bodyAlpha + .03f)
            )
            val innerRim = Brush.linearGradient(listOf(
                Color.White.copy(alpha = if (dark) .22f else .70f),
                Color.Transparent,
                shadow.copy(alpha = if (dark) .20f else .22f)
            ))
            val glint = if (!lowResource) Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (dark) .11f else .47f),
                    Color.Transparent
                ),
                center = Offset(size.width * .14f, -size.height * .10f),
                radius = (size.width * .64f).coerceAtLeast(1f)
            ) else null
            val rimInset = 2.3.dp.toPx()
            val rimWidth = .8.dp.toPx()
            onDrawBehind {
                if (lens != null && lens.prepare(size, geometry, radius, density)) {
                    drawRect(lens.brush)
                } else {
                    drawRect(fallbackBody)
                    if (glint != null) drawRect(glint)
                    if (!lowResource && size.width > rimInset * 2 && size.height > rimInset * 2) {
                        drawRoundRect(
                            brush = innerRim,
                            topLeft = Offset(rimInset, rimInset),
                            size = Size(size.width - rimInset * 2, size.height - rimInset * 2),
                            cornerRadius = CornerRadius((radius - rimInset).coerceAtLeast(0f)),
                            style = Stroke(rimWidth)
                        )
                    }
                }
            }
        }
        .border(
            .8.dp,
            Brush.linearGradient(listOf(highlight, highlight.copy(alpha = .26f), shadow)),
            shape
        )
}
