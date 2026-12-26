package com.qzc.campuslife.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/**
 * 仿 iOS 时钟/计时器的滚轮选择器：中间高亮选中，上下渐隐并带轻微透视倾斜，
 * 松手后自动吸附到最靠近中心的那一项。
 *
 * 用 LazyColumn + contentPadding 实现，不依赖实验性 snapping API：
 * contentPadding 让首尾项也能滚到中心，scrollToItem(index) 会把该项正好摆在中间。
 */
@Composable
fun WheelPicker(
    labels: List<String>,
    initialIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    visibleCount: Int = 5,
    itemHeight: Dp = 46.dp,
    backgroundColor: Color = MaterialTheme.colorScheme.surface
) {
    val startIndex = initialIndex.coerceIn(0, (labels.size - 1).coerceAtLeast(0))
    val state = rememberLazyListState(initialFirstVisibleItemIndex = startIndex)

    // 离视口中心最近的那一项就是当前选中项
    val centerIndex by remember(state) {
        derivedStateOf {
            val info = state.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
            info.visibleItemsInfo.minByOrNull {
                abs((it.offset + it.size / 2f) - center)
            }?.index ?: startIndex
        }
    }

    // 惯性滚动停下后吸附到中心项，并把结果回调出去（只在真正换项时回调）
    var lastSnapped by remember { mutableIntStateOf(startIndex) }
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }
            .collect { scrolling ->
                if (scrolling) return@collect
                val idx = centerIndex
                if (idx !in labels.indices) return@collect
                if (idx != lastSnapped) {
                    lastSnapped = idx
                    state.animateScrollToItem(idx)
                    onSelected(idx)
                } else {
                    // 已经落在目标项上，但可能还差几个像素，补一次对齐
                    val info = state.layoutInfo
                    val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                    val item = info.visibleItemsInfo.firstOrNull { it.index == idx }
                    if (item != null && abs((item.offset + item.size / 2f) - center) > 2f) {
                        state.animateScrollToItem(idx)
                    }
                }
            }
    }

    val bg = backgroundColor
    val primary = MaterialTheme.colorScheme.primary
    val line = MaterialTheme.colorScheme.surfaceVariant
    val half = visibleCount / 2

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(itemHeight * visibleCount),
        contentAlignment = Alignment.Center
    ) {
        // 中间选中条（含上下细分隔线），放在滚轮下层
        Box(
            Modifier
                .fillMaxWidth()
                .height(itemHeight + 2.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(line, primary.copy(alpha = 0.10f), line)
                    )
                )
        )

        LazyColumn(
            state = state,
            contentPadding = PaddingValues(vertical = itemHeight * half),
            modifier = Modifier.fillMaxWidth().height(itemHeight * visibleCount)
        ) {
            items(labels.size) { index ->
                val distance = abs(index - centerIndex)
                val scale = (1f - distance * 0.09f).coerceAtLeast(0.62f)
                val itemAlpha = (1f - distance * 0.26f).coerceAtLeast(0.26f)
                Box(
                    Modifier.fillMaxWidth().height(itemHeight),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labels[index],
                        fontSize = if (distance == 0) 21.sp else 18.sp,
                        fontWeight = if (distance == 0) FontWeight.Bold else FontWeight.Normal,
                        color = if (distance == 0) primary
                        else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(itemAlpha)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                rotationX = (index - centerIndex) * -10f
                                cameraDistance = 28f * density
                            }
                    )
                }
            }
        }

        // 上下渐隐，做出苹果时钟那种「远处淡出」的层次
        Box(
            Modifier
                .fillMaxWidth()
                .height(itemHeight * visibleCount)
                .background(
                    Brush.verticalGradient(
                        0f to bg,
                        0.30f to Color.Transparent,
                        0.70f to Color.Transparent,
                        1f to bg
                    )
                )
        )
    }
}
