package com.qzc.campuslife.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collect

/**
 * Campus service tile inspired by DawnUI Dimensions / Tilt Card.
 * Independently drawn in native Compose; no remote scripts or images.
 * All color values derive from the active Material color scheme.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DawnServiceCard(
    route: String,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    compact: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < .35f
    val shape = RoundedCornerShape(17.dp)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val context = LocalContext.current
    var dimensions by remember { mutableStateOf(IntSize.Zero) }
    var pressPoint by remember { mutableStateOf(Offset.Unspecified) }
    LaunchedEffect(source) {
        source.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> pressPoint = interaction.pressPosition
                is PressInteraction.Release, is PressInteraction.Cancel -> pressPoint = Offset.Unspecified
            }
        }
    }
    val animate = MotionTiming.animationsEnabled()
    val active = pressed && animate
    val positionKnown = active && pressPoint != Offset.Unspecified &&
        dimensions.width > 0 && dimensions.height > 0
    val targetX = if (positionKnown)
        ((.5f - pressPoint.y / dimensions.height) * 5f).coerceIn(-2.5f, 2.5f) else 0f
    val targetY = if (positionKnown)
        ((pressPoint.x / dimensions.width - .5f) * 5f).coerceIn(-2.5f, 2.5f) else 0f
    val travel by animateFloatAsState(
        if (active) 1f else 0f,
        if (!animate) tween(0) else if (active) tween(90) else spring(dampingRatio = .72f, stiffness = 620f),
        label = "serviceTravel"
    )
    val tiltX by animateFloatAsState(
        targetX,
        if (!animate) tween(0) else if (active) tween(90) else spring(dampingRatio = .78f, stiffness = 540f),
        label = "serviceTiltX"
    )
    val tiltY by animateFloatAsState(
        targetY,
        if (!animate) tween(0) else if (active) tween(90) else spring(dampingRatio = .78f, stiffness = 540f),
        label = "serviceTiltY"
    )
    val cardTop = colors.surface
    val cardBottom = lerp(cardTop, colors.primary, if (dark) .07f else .055f)
    val border = if (focused) colors.primary else lerp(
        cardTop, colors.primary, if (dark) .22f else .15f
    )
    val glassEnabled = LocalGlobalGlassEnabled.current
    val material = if (glassEnabled) {
        Modifier.globalGlassMaterial(shape).then(
            if (focused) Modifier.border(1.5.dp, colors.primary, shape) else Modifier
        )
    } else {
        Modifier.clip(shape)
            .background(Brush.linearGradient(listOf(cardTop, cardTop, cardBottom)))
            .border(if (focused) 1.5.dp else 0.8.dp, border, shape)
    }
    Column(
        modifier
            .heightIn(min = if (compact) 62.dp else 84.dp)
            .onSizeChanged { dimensions = it }
            .then(if (travel > .001f || kotlin.math.abs(tiltX) > .01f || kotlin.math.abs(tiltY) > .01f) {
                Modifier.graphicsLayer {
                    cameraDistance = 900.dp.toPx()
                    rotationX = tiltX
                    rotationY = tiltY
                    translationY = travel * 1.5.dp.toPx()
                    scaleX = 1f - travel * .025f
                    scaleY = 1f - travel * .025f
                }
            } else Modifier)
            .shadow(if (glassEnabled || dark || pressed) 0.dp else 1.5.dp, shape, clip = false)
            .then(material)
            .combinedClickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClick = { context.feedback(Touch.Tap); onClick() },
                onLongClick = { context.feedback(Touch.Hold); onLongClick() }
            )
            .padding(horizontal = if (compact) 8.dp else 12.dp, vertical = if (compact) 4.dp else 7.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                modifier = Modifier.weight(1f),
                style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(2.dp))
            ServiceArt(
                route,
                colors.primary,
                cardTop,
                dark,
                Modifier.width(if (compact) 37.dp else 52.dp).height(if (compact) 30.dp else 43.dp).then(
                    if (travel > .001f) Modifier.graphicsLayer {
                        translationY = travel * 1.dp.toPx()
                        scaleX = 1f - travel * .025f
                        scaleY = 1f - travel * .025f
                    } else Modifier
                )
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                subtitle,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis
            )
            Canvas(Modifier.padding(start = 4.dp).size(12.dp)) {
                val stroke = 1.5.dp.toPx()
                val p = Path().apply {
                    moveTo(size.width * .34f, size.height * .22f)
                    lineTo(size.width * .60f, size.height * .50f)
                    lineTo(size.width * .34f, size.height * .78f)
                }
                drawPath(p, colors.primary, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** A tiny, original vector illustration drawn in a 90-by-80 composition. */
@Composable
private fun ServiceArt(route: String, accent: Color, base: Color, dark: Boolean, modifier: Modifier) {
    // The dark palette uses its light accent, so raise the shaded surfaces rather than dimming the icon.
    val top = lerp(accent, base, if (dark) .36f else .86f)
    val hi = lerp(accent, base, if (dark) .49f else .70f)
    val mid = lerp(accent, base, if (dark) .59f else .43f)
    val deep = lerp(accent, base, .10f)
    val faint = lerp(accent, base, .90f)
    Canvas(modifier) {
        scale(size.width / 90f, size.height / 80f, pivot = Offset.Zero) {
            when (route) {
                "parcel" -> {
                    poly(hi, 12f,26f,44f,10f,78f,26f,44f,43f)
                    poly(mid, 12f,26f,44f,43f,44f,75f,12f,60f)
                    poly(deep, 44f,43f,78f,26f,78f,60f,44f,75f)
                    poly(top, 22f,21f,29f,17f,62f,34f,62f,45f,55f,49f,55f,37f)
                    poly(hi, 52f,57f,68f,50f,68f,58f,52f,65f)
                    line(deep, 55f,58f,65f,54f, 1.5f)
                    line(deep, 55f,61f,62f,58f, 1.5f)
                }
                "timetable" -> {
                    rotate(-7f, Offset(45f,44f)) { rounded(mid,15f,15f,60f,57f,9f) }
                    rounded(top,18f,12f,58f,54f,9f)
                    rounded(hi,18f,12f,58f,16f,8f)
                    line(deep, 32f,8f,32f,18f, 4f)
                    line(deep, 62f,8f,62f,18f, 4f)
                    for (x in listOf(27f, 42f, 57f)) {
                        rounded(mid,x,35f,9f,7f,2f)
                        if (x != 42f) rounded(mid,x,48f,9f,7f,2f)
                    }
                    rounded(deep,41f,47f,11f,10f,3f)
                }
                "exam", "study_tasks", "todo", "tasks", "homework" -> {
                    rotate(10f, Offset(48f,43f)) { rounded(mid,24f,12f,48f,62f,7f) }
                    val page = Path().apply {
                        moveTo(21f,8f); lineTo(58f,8f); lineTo(72f,22f); lineTo(72f,67f)
                        quadraticBezierTo(72f,72f,67f,72f); lineTo(21f,72f)
                        quadraticBezierTo(16f,72f,16f,67f); lineTo(16f,13f)
                        quadraticBezierTo(16f,8f,21f,8f); close()
                    }
                    drawPath(page, top)
                    poly(mid,58f,8f,58f,22f,72f,22f)
                    for (y in listOf(32f,44f,56f)) {
                        val check = Path().apply { moveTo(26f,y); lineTo(29f,y+3); lineTo(34f,y-3) }
                        drawPath(check, deep, style=Stroke(2.6f, cap=StrokeCap.Round, join=StrokeJoin.Round))
                        line(mid, 39f,y+1,60f-(if (y == 56f) 4f else 0f),y+1, 3f)
                    }
                }
                "netauth" -> {
                    drawCircle(faint, 34f, Offset(45f,43f))
                    drawCircle(mid.copy(alpha=.38f), 27f, Offset(45f,43f), style=Stroke(1f))
                    drawCircle(mid.copy(alpha=.38f), 20f, Offset(45f,43f), style=Stroke(1f))
                    for ((x,y,h) in listOf(Triple(16f,30f,6f), Triple(25f,40f,22f), Triple(35f,50f,39f))) {
                        val wave = Path().apply { moveTo(x,y); quadraticBezierTo(45f,h,90f-x,y) }
                        drawPath(wave, deep, style=Stroke(6.5f, cap=StrokeCap.Round))
                    }
                    drawCircle(deep,4.5f,Offset(45f,61f))
                }
                "hot", "water" -> {
                    val drop = Path().apply {
                        moveTo(45f,6f); cubicTo(37f,25f,17f,43f,18f,56f)
                        cubicTo(18f,70f,31f,77f,45f,77f); cubicTo(60f,77f,72f,67f,72f,54f)
                        cubicTo(72f,39f,52f,20f,45f,6f); close()
                    }
                    drawPath(drop, hi)
                    val shine = Path().apply { moveTo(31f,38f); quadraticBezierTo(17f,53f,30f,64f) }
                    drawPath(shine, top, style=Stroke(6f, cap=StrokeCap.Round))
                    val ripple = Path().apply { moveTo(37f,62f); quadraticBezierTo(52f,70f,61f,54f) }
                    drawPath(ripple, deep, style=Stroke(3.2f, cap=StrokeCap.Round))
                }
                "map", "campusmap", "campus_map" -> {
                    poly(hi,11f,23f,32f,15f,55f,23f,78f,15f,78f,65f,55f,73f,32f,65f,11f,73f)
                    poly(mid,32f,15f,55f,23f,55f,73f,32f,65f)
                    val pin = Path().apply {
                        moveTo(45f,59f); cubicTo(28f,36f,25f,13f,45f,13f)
                        cubicTo(65f,13f,62f,36f,45f,59f); close()
                    }
                    drawPath(pin, deep)
                    drawCircle(top,6f,Offset(45f,27f))
                }
                "electricity", "electric", "power", "dorm_power" -> {
                    rotate(-7f, Offset(45f,42f)) { rounded(mid,22f,10f,49f,64f,10f) }
                    rounded(hi,18f,8f,49f,64f,9f)
                    poly(deep,46f,16f,30f,43f,43f,43f,38f,64f,58f,33f,46f,33f)
                }
                "alipay" -> {
                    rotate(-8f, Offset(45f,42f)) { rounded(mid,14f,13f,60f,55f,8f) }
                    rounded(hi,17f,9f,60f,53f,8f)
                    for ((x,y) in listOf(24f to 16f, 48f to 16f, 24f to 40f)) {
                        rounded(deep,x,y,14f,14f,2f)
                        rounded(top,x+4f,y+4f,6f,6f,1f)
                    }
                    rounded(deep,48f,40f,6f,6f,1f)
                    rounded(deep,56f,48f,6f,6f,1f)
                    rounded(deep,48f,53f,5f,4f,1f)
                }
                else -> {
                    rotate(-9f, Offset(45f,43f)) { rounded(mid,17f,13f,60f,57f,9f) }
                    rounded(hi,21f,10f,57f,57f,9f)
                    drawCircle(deep,9f,Offset(49f,28f))
                    line(top,49f,26f,49f,31f,2f)
                    drawCircle(top,1f,Offset(49f,24f))
                    line(mid,32f,45f,67f,45f,3f)
                    line(mid,32f,54f,57f,54f,3f)
                }
            }
        }
    }
}

private fun DrawScope.poly(color: Color, vararg points: Float) {
    if (points.size < 6) return
    val path = Path().apply {
        moveTo(points[0],points[1])
        for (i in 2 until points.size step 2) lineTo(points[i],points[i+1])
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.rounded(color: Color, x: Float, y: Float, w: Float, h: Float, r: Float) {
    drawRoundRect(color, Offset(x,y), Size(w,h), CornerRadius(r,r))
}

private fun DrawScope.line(color: Color, x1: Float, y1: Float, x2: Float, y2: Float, width: Float) {
    drawLine(color, Offset(x1,y1), Offset(x2,y2), width, cap=StrokeCap.Round)
}
