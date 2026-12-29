package com.qzc.campuslife.ui

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

private data class Backdrop(val plain: ImageBitmap, val soft: ImageBitmap, val frost: ImageBitmap)
private data class GlassScene(val image: Backdrop?, val width: Int, val height: Int)
private val LocalScene = staticCompositionLocalOf { GlassScene(null, 1, 1) }

// Sample the decorative background once. Both refraction and blur operate only on this layer.
private fun backdrop(dark: Boolean, width: Int, height: Int, pxPerDp: Float, frost: Boolean, palette: CampusPalette): Backdrop {
    val w = 144
    val h = (w * height.toFloat() / width).roundToInt().coerceIn(64, 480)
    val pixels = IntArray(w * h)
    val colors = if (dark) listOf(Color(0xFF14171D), lerp(Color(0xFF14171D),palette.dark,.32f), lerp(Color(0xFF14171D),palette.dark,.22f))
        else listOf(Color(0xFFF3F4F7), lerp(Color.White,palette.light,.34f), lerp(Color.White,palette.light,.19f))
    for (y in 0 until h) for (x in 0 until w) {
        val v = y.toFloat() / h
        val u = x.toFloat() / w
        val center = .10 + .14 * cos(u * 3.6)
        val band = exp(-((v-center) / .115).pow(2)).toFloat()
        val second = exp(-((v-.60-u*.23) / .145).pow(2)).toFloat()
        pixels[y*w+x] = lerp(lerp(colors[0], colors[1], band*.84f), colors[2], second*.65f).toArgb()
    }
    fun image(data: IntArray) = Bitmap.createBitmap(data,w,h,Bitmap.Config.ARGB_8888).asImageBitmap()
    val plain = image(pixels)
    if (!frost) return Backdrop(plain,plain,plain)
    fun blurred(dp: Int): ImageBitmap {
        val r = (dp * pxPerDp * w / width).roundToInt().coerceIn(1,14)
        fun pass(input: IntArray, horizontal: Boolean): IntArray = IntArray(input.size) { i ->
            val x = i % w
            val y = i / w
            var red=0; var green=0; var blue=0
            for (d in -r..r) {
                val p = if (horizontal) input[y*w+(x+d).coerceIn(0,w-1)] else input[(y+d).coerceIn(0,h-1)*w+x]
                red += (p ushr 16) and 255
                green += (p ushr 8) and 255
                blue += p and 255
            }
            android.graphics.Color.rgb(red/(2*r+1), green/(2*r+1), blue/(2*r+1))
        }
        return image(pass(pass(pixels,true),false))
    }
    return Backdrop(plain,blurred(8),blurred(16))
}

@Composable
internal fun GlassBackground(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val palette = LocalCampusPalette.current
    val density = LocalDensity.current.density
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val w = constraints.maxWidth.coerceAtLeast(1)
        val h = constraints.maxHeight.coerceAtLeast(1)
        val full = Build.VERSION.SDK_INT >= 31 && MotionTiming.richGlass
        val art by produceState<Backdrop?>(null, dark, w, h, density, full, palette) {
            value = withContext(Dispatchers.Default) { backdrop(dark,w,h,density,full,palette) }
        }
        val scene = remember(art,w,h) { GlassScene(art,w,h) }
        Box(Modifier.fillMaxSize().drawWithCache {
            onDrawBehind { art?.let { drawImage(it.plain,dstSize=IntSize(w,h)) } }
        }) { CompositionLocalProvider(LocalScene provides scene, content = content) }
    }
}

@Composable
internal fun Modifier.glass(primary: Boolean = false): Modifier {
    val scene = LocalScene.current
    val dark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(if (primary) 34.dp else 25.dp)
    val rich = Build.VERSION.SDK_INT >= 31 && MotionTiming.richGlass
    val tint = (if (dark) Color(0xFF20242B) else Color.White).copy(alpha =
        if (!rich) .85f else if (primary) .49f else .66f)
    val edge = Color.White.copy(alpha = if (dark) .18f else .66f)
    val xy = remember { mutableStateOf(Offset.Zero) }
    return this.clip(shape).onGloballyPositioned { xy.value = it.positionInRoot() }.drawWithCache {
        val shine = Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .065f else .17f), Color.Transparent),endY=size.height*.55f)
        onDrawBehind {
            val layer = if (primary) scene.image?.frost else scene.image?.soft
            if (rich && layer != null) {
                val sx = layer.width.toFloat()/scene.width
                val sy = layer.height.toFloat()/scene.height
                val sw = (size.width*sx*.98f).roundToInt().coerceIn(1,layer.width)
                val sh = (size.height*sy*.98f).roundToInt().coerceIn(1,layer.height)
                val pos = xy.value
                val x = ((pos.x+size.width*.01f)*sx).roundToInt().coerceIn(0,layer.width-sw)
                val y = ((pos.y+size.height*.01f)*sy).roundToInt().coerceIn(0,layer.height-sh)
                drawImage(layer,IntOffset(x,y),IntSize(sw,sh),dstSize=IntSize(size.width.roundToInt(),size.height.roundToInt()))
            }
            drawRect(tint)
            if (rich) drawRect(shine)
        }
    }.border(1.dp, Brush.verticalGradient(listOf(edge,edge.copy(alpha=if(dark) .06f else .24f))),shape)
}

