package com.qzc.campuslife.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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

/** Compact homepage weather. Data source and manual refresh live in weather details. */
@Composable
internal fun CampusWeatherBadge(modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val uriHandler = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    var reading by remember(context) { mutableStateOf(CampusWeatherStore.cached(context)) }
    var loading by remember { mutableStateOf(reading == null) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var detailOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(context, refreshToken) {
        var force = refreshToken != 0
        while (true) {
            loading = true
            reading = withContext(Dispatchers.IO) { CampusWeatherStore.refresh(context, force) }
            now = System.currentTimeMillis()
            loading = false
            force = false
            delay(5L * 60 * 1000)
        }
    }

    val value = reading?.takeIf { it.isUsable(now) }
    fun displayTime(ms: Long): String = DateTimeFormatter.ofPattern("MM-dd HH:mm")
        .withZone(ZoneId.of("Asia/Shanghai")).format(Instant.ofEpochMilli(ms))
    val status = if (value != null) {
        val cachedNote = if (value.isFresh(now)) " " else " · 缓存 "
        "南宁 ${value.temperatureC.roundToInt()}℃ · ${weatherDescription(value.weatherCode)}$cachedNote${displayTime(value.modelTimeMs)}"
    } else if (loading) {
        "南宁天气 · 加载中"
    } else {
        "南宁天气 · 暂不可用，点按查看"
    }

    Text(
        status,
        modifier = modifier.fillMaxWidth().heightIn(min = 28.dp)
            .clickable(role = Role.Button, onClickLabel = "查看南宁市天气详情") {
                detailOpen = true
                if (value == null && !loading) refreshToken++
            }.padding(vertical = 5.dp),
        style = MaterialTheme.typography.labelMedium,
        color = colors.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )

    if (detailOpen) {
        AlertDialog(
            onDismissRequest = { detailOpen = false },
            title = { Text("南宁天气详情") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (value != null) {
                        Text("${value.temperatureC.roundToInt()}℃ · ${weatherDescription(value.weatherCode)}",
                            style = MaterialTheme.typography.headlineSmall)
                        Text("观测模型时间：${displayTime(value.modelTimeMs)}",
                            style = MaterialTheme.typography.bodyMedium)
                        Text(if (value.isFresh(now)) "已更新：${displayTime(value.fetchedAtMs)}"
                            else "网络或模型更新较慢，当前显示缓存数据",
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    } else {
                        Text(if (loading) "正在获取天气…" else "暂无法获取天气，请稍后重试。")
                    }
                    Text("南宁市区的天气模型估计，不读取手机定位。",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Text(
                        "数据来源：Open-Meteo（CC BY 4.0）",
                        modifier = Modifier.clickable(role = Role.Button, onClickLabel = "打开天气数据来源") {
                            runCatching { uriHandler.openUri(CampusWeatherStore.SOURCE_URL) }
                        }.padding(vertical = 5.dp),
                        color = colors.primary,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            },
            confirmButton = { TextButton(onClick = { detailOpen = false }) { Text("关闭") } },
            dismissButton = { TextButton(onClick = { refreshToken++ }, enabled = !loading) {
                Text(if (loading) "刷新中…" else "刷新")
            } }
        )
    }
}
