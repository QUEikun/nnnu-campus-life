package com.qzc.campuslife.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.qzc.campuslife.data.CampusWeatherStore
import com.qzc.campuslife.data.weatherDescription
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** Compact, theme-aware homepage weather line. Touch weather to retry; source is a real link. */
@Composable
internal fun CampusWeatherBadge(modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val uriHandler = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    var reading by remember(context) { mutableStateOf(CampusWeatherStore.cached(context)) }
    var loading by remember { mutableStateOf(reading == null) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var refreshToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(context, refreshToken) {
        var force = refreshToken != 0
        while (true) {
            if (reading == null) loading = true
            reading = withContext(Dispatchers.IO) { CampusWeatherStore.refresh(context, force) }
            now = System.currentTimeMillis()
            loading = false
            force = false
            delay(5L * 60 * 1000)
        }
    }

    val value = reading?.takeIf { it.isUsable(now) }
    val status = if (value != null) {
        val clock = DateTimeFormatter.ofPattern("MM-dd HH:mm")
            .withZone(ZoneId.of("Asia/Shanghai")).format(Instant.ofEpochMilli(value.modelTimeMs))
        val cachedNote = if (value.isFresh(now)) " " else " · 缓存 "
        "南宁 ${value.temperatureC.roundToInt()}℃ · ${weatherDescription(value.weatherCode)}$cachedNote$clock"
    } else if (loading) {
        "南宁天气 · 加载中"
    } else {
        "南宁天气 · 暂不可用，点按重试"
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            status,
            modifier = Modifier.weight(1f).heightIn(min = 36.dp)
                .clickable(role = Role.Button, onClickLabel = "刷新南宁市天气") { refreshToken++ }
                .padding(vertical = 9.dp),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "Open-Meteo",
            modifier = Modifier.heightIn(min = 36.dp)
                .clickable(role = Role.Button, onClickLabel = "天气数据来源") {
                    runCatching { uriHandler.openUri(CampusWeatherStore.SOURCE_URL) }
                }
                .padding(vertical = 9.dp),
            color = colors.primary,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1
        )
    }
}
