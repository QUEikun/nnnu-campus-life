package com.qzc.campuslife.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.qzc.campuslife.R

@Composable
internal fun campusTopColor() = lerp(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.primary, .08f)

@Composable
internal fun CampusCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.campusSurface(),content = content)
}

@Composable
internal fun CampusMark(route: String, modifier: Modifier = Modifier, bare: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val icon = when (route) {
        "parcel" -> R.drawable.campus_parcel
        "timetable" -> R.drawable.campus_timetable
        "exam" -> R.drawable.campus_exam
        "netauth" -> R.drawable.campus_netauth
        "hot" -> R.drawable.campus_hot
        "alipay" -> R.drawable.campus_alipay
        "study_tasks" -> R.drawable.campus_study
        "campus_map" -> R.drawable.campus_map
        "electricity" -> R.drawable.campus_electricity
        else -> R.drawable.campus_info
    }
    val tint = colors.primary
    if (bare) {
        Icon(painterResource(icon), null, modifier, tint = tint)
    } else {
        Box(modifier.clip(MaterialTheme.shapes.small).background(colors.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.fillMaxSize(.58f), tint = tint)
        }
    }
}

@Composable
internal fun HeroLine(label: String, title: String, timing: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).pressScale(onClick).heightIn(min = 48.dp).padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(44.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        Column(Modifier.weight(1f)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (timing.isNotEmpty()) AnimatedContent(timing,
                transitionSpec = { fadeIn(tween(MotionTiming.duration(160))) togetherWith fadeOut(tween(MotionTiming.duration(100))) },
                label = "countdown") { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium) }
        }
        Text("›", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
    }
}

