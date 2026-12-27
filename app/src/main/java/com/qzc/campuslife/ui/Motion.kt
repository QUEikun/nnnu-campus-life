package com.qzc.campuslife.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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

/** Shared timings keep screen, card, and touch feedback on the same rhythm. */
object MotionTiming {
    const val pageEnter = 240
    const val pageExit = 170
    const val itemEnter = 320
    const val press = 150
}

/** Lists and cards ease in with a short, restrained lift. */
@Composable
fun Modifier.appearIn(delayMillis: Int = 0): Modifier {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val t by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(MotionTiming.itemEnter, delayMillis, FastOutSlowInEasing),
        label = "appearIn"
    )
    return this.graphicsLayer {
        alpha = t
        translationY = (1f - t) * 18f
        scaleX = 0.985f + 0.015f * t
        scaleY = 0.985f + 0.015f * t
    }
}

/** Soft touch compression with a spring on release; no opaque ripple over the card. */
@Composable
fun Modifier.pressScale(onClick: () -> Unit, enabled: Boolean = true): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = if (pressed) tween(MotionTiming.press, easing = FastOutSlowInEasing)
        else spring(dampingRatio = 0.72f, stiffness = 520f),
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.pressScaleCombined(onClick: () -> Unit, onLongClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = if (pressed) tween(MotionTiming.press, easing = FastOutSlowInEasing)
        else spring(dampingRatio = 0.72f, stiffness = 520f),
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

/** Low-contrast ambient gradient with a slow, even color drift. */
@Composable
fun heroGradient(): Brush {
    val transition = rememberInfiniteTransition(label = "heroGradient")
    val p by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(10_000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "heroPhase"
    )
    val a = lerp(Color(0xFF5849D6), Color(0xFF6657E8), p)
    val b = lerp(Color(0xFF7360E8), Color(0xFF8970F0), p)
    val c = lerp(Color(0xFF9075EA), Color(0xFF56B9AE), p)
    return Brush.linearGradient(listOf(a, b, c))
}
