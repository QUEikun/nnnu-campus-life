package com.qzc.campuslife.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp

/**
 * 轻量动效集合：入场淡入上浮、按压缩放、Hero 渐变流光。
 * 全部只用 Compose 基础动画，不引第三方库、不额外占权限。
 */

/** 列表 / 卡片依次淡入上浮；delayMillis 用来做错峰 */
@Composable
fun Modifier.appearIn(delayMillis: Int = 0): Modifier {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val t by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(420, delayMillis, FastOutSlowInEasing),
        label = "appearIn"
    )
    return this.graphicsLayer {
        alpha = t
        translationY = (1f - t) * 42f
        scaleX = 0.98f + 0.02f * t
        scaleY = 0.98f + 0.02f * t
    }
}

/** 点击时轻微回弹，松手复原；indication 关掉默认的灰色水波纹，保持卡片干净 */
@Composable
fun Modifier.pressScale(onClick: () -> Unit, enabled: Boolean = true): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(
        targetValue = if (pressed) 0.955f else 1f,
        animationSpec = tween(130, easing = FastOutSlowInEasing),
        label = "pressScale"
    )
    return this
        .graphicsLayer { scaleX = s; scaleY = s }
        .clickable(
            interactionSource = src,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

/** 长按 + 点击并存的卡片按压缩放 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.pressScaleCombined(onClick: () -> Unit, onLongClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = tween(130, easing = FastOutSlowInEasing),
        label = "pressScaleCombined"
    )
    return this
        .graphicsLayer { scaleX = s; scaleY = s }
        .combinedClickable(
            interactionSource = src,
            indication = null,
            onClick = onClick,
            onLongClick = onLongClick
        )
}

/** Hero 卡缓慢呼吸的三色渐变，7 秒一个来回 */
@Composable
fun heroGradient(): Brush {
    val transition = rememberInfiniteTransition(label = "heroGradient")
    val p by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(7000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "heroPhase"
    )
    val a = lerp(Color(0xFF5B4BE0), Color(0xFF6D5DF5), p)
    val b = lerp(Color(0xFF8A6BFF), Color(0xFFB36BFF), p)
    val c = lerp(Color(0xFFB36BFF), Color(0xFF74C7FF), p)
    return Brush.linearGradient(listOf(a, b, c))
}
