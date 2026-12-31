package com.qzc.campuslife.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

/** v0.60 ink landscape treatment, adapted to the selected modern theme instead of forcing green. */
internal data class LegacyHeroPalette(val gradient: List<Color>, val ink: Color, val secondaryInk: Color,
    val selected: Color, val selectedInk: Color)

internal fun legacyHeroPalette(palette: CampusPalette, dark: Boolean): LegacyHeroPalette {
    val colors = when (palette) {
        CampusPalette.Jade -> if (dark) listOf(Color(0xFF193E34), Color(0xFF234C40), Color(0xFF2E5144))
            else listOf(Color(0xFF174337), Color(0xFF215548), Color(0xFF345E4F))
        CampusPalette.NewYear -> if (dark) listOf(Color(0xFF5A1B24), Color(0xFF72252E), Color(0xFF8B3038))
            else listOf(Color(0xFF76242B), Color(0xFF902B33), Color(0xFFA52F35))
        else -> listOf(lerp(palette.light, Color.Black, if (dark) .40f else .29f),
            lerp(palette.light, Color.Black, if (dark) .29f else .17f),
            lerp(palette.light, Color.Black, if (dark) .21f else .05f))
    }
    val cream = if (palette == CampusPalette.StarNewYear) Color(0xFFF4E3BC) else Color(0xFFF4EFD5)
    return LegacyHeroPalette(colors, Color.White, Color(0xFFF1EEE6), cream, colors.first())
}

@Composable
internal fun LegacyHomeHeroSurface(modifier: Modifier = Modifier, dark: Boolean = isSystemInDarkTheme(),
    content: @Composable BoxScope.() -> Unit) {
    val palette = LocalCampusPalette.current
    val hero = remember(palette, dark) { legacyHeroPalette(palette, dark) }
    val brush = remember(hero) { Brush.linearGradient(hero.gradient) }
    val shape = RoundedCornerShape(22.dp)
    val glass = LocalGlobalGlassEnabled.current
    val material = if (glass) Modifier.border(0.9.dp, Color.White.copy(alpha = .23f), shape) else Modifier
    Box(modifier.clip(shape).background(brush).then(material)) {
        // Recreate the five original v0.60 contour strokes. Static and clipped to this one card.
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            repeat(5) { i ->
                val y = h * .055f * i
                val ridge = Path().apply {
                    moveTo(w * .43f, -h * .10f + y)
                    cubicTo(w * .55f, h * .08f + y, w * .70f, -h * .12f + y, w * .82f, h * .06f + y)
                    quadraticTo(w * .91f, h * .22f + y, w * 1.04f, h * .11f + y)
                }
                drawPath(ridge, Color.White.copy(alpha = if (glass) .13f else .10f), style = Stroke(1.dp.toPx()))
            }
        }
        content()
    }
}
