package com.qzc.campuslife.ui

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer

/** Shared timings keep screen, card, and touch feedback on the same rhythm. */
object MotionTiming {
    const val pageEnter = 240
    const val pageExit = 140

    private var reducedForDevice = false

    val richGlass: Boolean get() = !reducedForDevice

    fun configure(context: Context) {
        reducedForDevice = Build.VERSION.SDK_INT <= 28 ||
            context.getSystemService(ActivityManager::class.java).isLowRamDevice
    }

    fun animationsEnabled(): Boolean = !reducedForDevice && ValueAnimator.areAnimatorsEnabled()
    fun duration(millis: Int): Int = if (animationsEnabled()) millis else 0
}

/** Soft touch compression with a spring on release; no opaque ripple over the card. */
@Composable
fun Modifier.pressScale(onClick: () -> Unit, enabled: Boolean = true): Modifier {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(
        targetValue = if (pressed && MotionTiming.animationsEnabled()) 0.979f else 1f,
        animationSpec = if (!MotionTiming.animationsEnabled()) tween(0)
        else if (pressed) spring(dampingRatio = 0.82f, stiffness = 540f)
        else spring(dampingRatio = 0.58f, stiffness = 360f),
        label = "pressScale"
    )
    return this
        .graphicsLayer { scaleX = s; scaleY = s }
        .background(if (pressed) Color.White.copy(alpha=.09f) else Color.Transparent)
        .clickable(
            interactionSource = src,
            indication = null,
            enabled = enabled,
            onClick = { ctx.feedback(Touch.Tap); onClick() }
        )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.pressScaleCombined(onClick: () -> Unit, onLongClick: () -> Unit): Modifier {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(
        targetValue = if (pressed && MotionTiming.animationsEnabled()) 0.979f else 1f,
        animationSpec = if (!MotionTiming.animationsEnabled()) tween(0)
        else if (pressed) spring(dampingRatio = 0.82f, stiffness = 540f)
        else spring(dampingRatio = 0.58f, stiffness = 360f),
        label = "pressScaleCombined"
    )
    return this
        .graphicsLayer { scaleX = s; scaleY = s }
        .background(if (pressed) Color.White.copy(alpha=.09f) else Color.Transparent)
        .combinedClickable(
            interactionSource = src,
            indication = null,
            onClick = { ctx.feedback(Touch.Tap); onClick() },
            onLongClick = { ctx.feedback(Touch.Hold); onLongClick() }
        )
}


@Composable
internal fun Modifier.homeEntrance(delayMs: Int): Modifier {
    if (!MotionTiming.animationsEnabled()) return this
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = 280, delayMillis = delayMs))
    }
    return this.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 10.dp.toPx()
    }
}

