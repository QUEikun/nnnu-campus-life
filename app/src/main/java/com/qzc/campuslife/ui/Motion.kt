package com.qzc.campuslife.ui

import android.animation.ValueAnimator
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
    const val pageEnter = 290
    const val pageExit = 205
    const val itemEnter = 350
    const val press = 130
    const val underline = 210

    /** Android's disabled animator scale is the platform signal for reduced motion. */
    fun animationsEnabled(): Boolean = ValueAnimator.areAnimatorsEnabled()
    fun duration(millis: Int): Int = if (animationsEnabled()) millis else 0
    fun stagger(delayMillis: Int): Int =
        if (animationsEnabled()) (delayMillis * 0.55f).toInt().coerceAtMost(165) else 0
}

/** Lists and cards ease in with a short, restrained lift. */
@Composable
fun Modifier.appearIn(delayMillis: Int = 0): Modifier {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val t by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(
            MotionTiming.duration(MotionTiming.itemEnter),
            MotionTiming.stagger(delayMillis),
            FastOutSlowInEasing
        ),
        label = "appearIn"
    )
    return this.graphicsLayer {
        alpha = t
        translationY = (1f - t) * 14f
        scaleX = 0.99f + 0.01f * t
        scaleY = 0.99f + 0.01f * t
    }
}

/** Soft touch compression with a spring on release; no opaque ripple over the card. */
@Composable
fun Modifier.pressScale(onClick: () -> Unit, enabled: Boolean = true): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(
        targetValue = if (pressed && MotionTiming.animationsEnabled()) 0.988f else 1f,
        animationSpec = if (!MotionTiming.animationsEnabled()) tween(0)
        else if (pressed) tween(MotionTiming.press, easing = FastOutSlowInEasing)
        else spring(dampingRatio = 0.78f, stiffness = 560f),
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
        targetValue = if (pressed && MotionTiming.animationsEnabled()) 0.99f else 1f,
        animationSpec = if (!MotionTiming.animationsEnabled()) tween(0)
        else if (pressed) tween(MotionTiming.press, easing = FastOutSlowInEasing)
        else spring(dampingRatio = 0.78f, stiffness = 560f),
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
    if (!MotionTiming.animationsEnabled()) {
        return Brush.linearGradient(listOf(Color(0xFF5D51D3), Color(0xFF766BE0), Color(0xFF7D99D4)))
    }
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
    val a = lerp(Color(0xFF5B50D3), Color(0xFF6258DA), p)
    val b = lerp(Color(0xFF7569E0), Color(0xFF7F74E4), p)
    val c = lerp(Color(0xFF7D91D3), Color(0xFF71A1CF), p)
    return Brush.linearGradient(listOf(a, b, c))
}
