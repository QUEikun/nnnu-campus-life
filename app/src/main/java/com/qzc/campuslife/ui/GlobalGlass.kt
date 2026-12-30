package com.qzc.campuslife.ui

import android.app.ActivityManager
import android.content.SharedPreferences
import android.os.Build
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.qzc.campuslife.data.IcsStore

internal const val GLOBAL_GLASS_ENABLED_KEY = "global_glass_enabled"

/** Independent of the floating navigation material, which always stays liquid. */
internal val LocalGlobalGlassEnabled = compositionLocalOf { true }

@Composable
internal fun rememberGlobalGlassEnabled(): Boolean {
    val context = LocalContext.current
    val prefs = remember(context) { IcsStore.prefs(context) }
    var enabled by remember(prefs) { mutableStateOf(prefs.getBoolean(GLOBAL_GLASS_ENABLED_KEY, true)) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == GLOBAL_GLASS_ENABLED_KEY || key == null) {
                enabled = prefs.getBoolean(GLOBAL_GLASS_ENABLED_KEY, true)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        enabled = prefs.getBoolean(GLOBAL_GLASS_ENABLED_KEY, true)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return enabled
}

/**
 * Standard Material dialogs and container components use solid, subtly tinted surfaces.
 * They must not use a transparent window as an ersatz backdrop: this maintains contrast
 * and keeps them correct even on devices that do not support GPU blur.
 */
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
 * Theme-aware, lightweight glass-inspired material for ordinary surfaces. Use a
 * limited translucent tint, an upper specular highlight and a finer refractive rim.
 * It never samples the entire screen, allocates bitmaps, or blurs interactive text.
 * The floating navigation retains its separate real backdrop sampling pipeline.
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
    val alpha = if (lowResource) .97f else if (dark) .91f else .86f
    val top = lerp(colors.surface, colors.primary, if (emphasis) {
        if (dark) .17f else .16f
    } else {
        if (dark) .08f else .045f
    })
    val bottom = lerp(colors.surface, colors.primary, if (emphasis) .055f else .035f)
    val highlight = Color.White.copy(alpha = if (dark) .24f else .94f)
    val edge = lerp(colors.outlineVariant, colors.primary, if (emphasis) .22f else .12f)
        .copy(alpha = if (dark) .75f else .72f)
    return this.clip(shape)
        .drawWithCache {
            val body = Brush.verticalGradient(listOf(
                top.copy(alpha = alpha),
                colors.surface.copy(alpha = if (lowResource) .99f else .95f),
                bottom.copy(alpha = alpha)
            ))
            val sheen = Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (dark) .045f else .43f),
                .36f to Color.Transparent,
                1f to Color.Transparent
            )
            val glint = if (!lowResource) Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (dark) .10f else .53f),
                    Color.Transparent
                ),
                center = Offset(size.width * .18f, 0f),
                radius = (size.width * .70f).coerceAtLeast(1f)
            ) else null
            onDrawBehind {
                drawRect(body)
                drawRect(sheen)
                if (glint != null) drawRect(glint)
            }
        }
        .border(1.dp, Brush.verticalGradient(listOf(
            highlight, edge.copy(alpha = .36f), edge
        )), shape)
}
