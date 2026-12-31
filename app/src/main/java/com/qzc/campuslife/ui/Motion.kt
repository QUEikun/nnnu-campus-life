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
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** Short, interruptible transitions; honor the system's reduced-motion setting. */
object MotionTiming {
    const val pageEnter = 180
    const val pageExit = 120
    private var reducedForDevice = false

    fun configure(context: Context) {
        reducedForDevice = Build.VERSION.SDK_INT <= 28 ||
            context.getSystemService(ActivityManager::class.java).isLowRamDevice
        if (com.qzc.campuslife.BuildConfig.DEBUG) android.util.Log.d("CampusMotion", "enabled=" + animationsEnabled() + ", lowResource=" + reducedForDevice)
    }

    fun animationsEnabled(): Boolean = !reducedForDevice && ValueAnimator.areAnimatorsEnabled()
    fun duration(millis: Int): Int = if (animationsEnabled()) millis else 0
}

/** Native key travel: small downward displacement and a controlled spring return.
 * Interaction concept reference: DawnUI Key Press. Independently implemented in Compose.
 */
@Composable
internal fun Modifier.keyTravel(source: MutableInteractionSource, enabled: Boolean = true): Modifier {
    val pressed by source.collectIsPressedAsState()
    return this.keyTravelPressed(pressed, enabled)
}

@Composable
private fun Modifier.keyTravelPressed(pressed: Boolean, enabled: Boolean): Modifier {
    val animate = MotionTiming.animationsEnabled()
    val travel = animateFloatAsState(
        targetValue = if (enabled && pressed && animate) 1f else 0f,
        animationSpec = if (!animate) tween(0)
            else if (pressed) tween(80)
            else spring(dampingRatio = 0.88f, stiffness = 650f),
        label = "keyTravel"
    )
    val moving by remember(travel) { derivedStateOf { travel.value > .001f } }
    // Static keys do not need a graphics layer. Only retain it through press/release travel.
    if (!enabled || !animate || (!pressed && !moving)) return this
    return this.graphicsLayer {
        val offset = travel.value
        translationY = offset * 1.5.dp.toPx()
        scaleX = 1f - offset * .012f
        scaleY = 1f - offset * .012f
    }
}

@Composable
private fun Modifier.touchSurface(source: MutableInteractionSource, enabled: Boolean = true): Modifier {
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val ink = MaterialTheme.colorScheme.onSurface
    return this.keyTravelPressed(pressed, enabled).background(
        when {
            enabled && pressed -> ink.copy(alpha = .07f)
            enabled && focused -> ink.copy(alpha = .05f)
            else -> Color.Transparent
        }
    )
}

/** Keep click semantics, state feedback and touch vibration without decorative bounce. */
@Composable
fun Modifier.pressScale(onClick: () -> Unit, enabled: Boolean = true): Modifier {
    val ctx = LocalContext.current
    val source = remember { MutableInteractionSource() }
    return this.touchSurface(source, enabled).clickable(
        interactionSource = source,
        indication = null,
        enabled = enabled,
        role = Role.Button,
        onClick = { ctx.feedback(Touch.Tap); onClick() }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.pressScaleCombined(onClick: () -> Unit, onLongClick: () -> Unit): Modifier {
    val ctx = LocalContext.current
    val source = remember { MutableInteractionSource() }
    return this.touchSurface(source).combinedClickable(
        interactionSource = source,
        indication = null,
        role = Role.Button,
        onClick = { ctx.feedback(Touch.Tap); onClick() },
        onLongClick = { ctx.feedback(Touch.Hold); onLongClick() }
    )
}
