package com.qzc.campuslife.ui

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.TextButton
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import androidx.compose.runtime.mutableFloatStateOf
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.qzc.campuslife.LockGate
import com.qzc.campuslife.data.EduStore
import com.qzc.campuslife.data.ExamStore
import com.qzc.campuslife.data.IcsStore
import java.time.LocalDate

/** 云闪付小程序分享页：点开 → 云闪付打开「南师大热水沐浴」小程序 */
const val HOT_WATER_URL =
    "https://base.cup.com.cn/s/wl/WebAPP/helpAgree/page/appletShare/xL3s1I" +
            "?params=eyJlbmNyeXB0QXBwSWQiOiI2YmVlN2ViMzMyMmQwMDZlIiwidG9MaW5rIjoiaHR0cHMlM0ElMkYlMkZubnNmLnpqaG9uZS5jb20lMkZoNSUyRmluZGV4Lmh0bWwiLCJwYXJ0bmVySWQiOiIxYTY1NGRmNGNjNGE0MWRjOTRlYjVjNDk1NzQ4ZGZiNyJ9"

/** 首页 → 功能页的简单路由 */
@Composable
fun CampusApp(quickAction: String? = null, onQuickActionConsumed: () -> Unit = {}) {
    val ctx = LocalContext.current
    val prefs = remember { IcsStore.prefs(ctx) }
    var lockEnabled by remember { mutableStateOf(prefs.getBoolean("lock_enabled", true)) }

    // Android 15 起 targetSdk 35 强制 edge-to-edge，必须自己让开状态栏/挖孔/底部手势条
    // 背景铺满整窗（连状态栏、导航条区域一起），内容再按 safeDrawing 内缩，避免边上一道色差
    Box(Modifier.fillMaxSize().background(appBackgroundBrush())) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            LockGate(lockEnabled) {
            var route by rememberSaveable { mutableStateOf("home") }
            var parcelTarget by remember { mutableStateOf<String?>(null) }
            BackHandler(enabled = route != "home") { route = "home" }

            // 桌面小部件 / 长按快捷方式带进来的动作，解锁后执行一次
            LaunchedEffect(quickAction) {
                val act = quickAction ?: return@LaunchedEffect
                when {
                    act == "hot" -> openHotWater(ctx)
                    act == "alipay" -> openAlipayPay(ctx)
                    act == "wechat" || act == "wxpay" -> route = "wxpay"
                    act == "parcel" -> route = "parcel"
                    act.startsWith("parcel:") -> {
                        parcelTarget = act.removePrefix("parcel:")
                        route = "parcel"
                    }
                    act == "timetable" -> route = "timetable"
                    act == "exam" -> route = "exam"
                    act == "netauth" -> route = "netauth"
                }
                onQuickActionConsumed()
            }

            when (route) {
                "home" -> HomeScreen(
                    lockEnabled = lockEnabled,
                    onLockChange = { on ->
                        lockEnabled = on
                        prefs.edit().putBoolean("lock_enabled", on).apply()
                    },
                    onOpen = { route = it }
                )
                "parcel" -> FeaturePage("快递取件码", { route = "home" }) {
                    ParcelScreen(autoOpen = parcelTarget) { parcelTarget = null }
                }
                "timetable" -> FeaturePage("课表", { route = "home" }) { TimetableScreen() }
                "exam" -> FeaturePage("考试报名", { route = "home" }) { ExamScreen() }
                "netauth" -> FeaturePage("校园网", { route = "home" }) { NetAuthScreen() }
                "wxpay" -> FeaturePage("微信收款码", { route = "home" }) { WechatPayScreen() }
                else -> HomeScreen(lockEnabled, {}, { route = it })
            }
        }
        }
    }
}

/* ---------------- 首页：所有功能平铺 ---------------- */

/**
 * 整窗背景：从顶部淡紫一路渐到背景色。
 * 画在最外层（含状态栏/导航条区域），这样状态栏那条不会和页面内容出现一道色差边。
 */
@Composable
private fun appBackgroundBrush(): Brush = Brush.verticalGradient(
    listOf(
        MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
        MaterialTheme.colorScheme.background,
        MaterialTheme.colorScheme.background
    )
)

private data class HomeEntry(
    val route: String,
    val title: String,
    val subtitle: String,
    val emoji: String,
    val tint: Color,
    val tint2: Color
)

/** 全部可选功能：首页「常用」从这里面挑，没挑中的落到「一点就走」 */
private val allFeatures = listOf(
    HomeEntry("parcel", "快递取件码", "菜鸟 · 拼多多", "📦", Color(0xFF7B61FF), Color(0xFFA48CFF)),
    HomeEntry("timetable", "课表", "本周 / 任意周", "🗓", Color(0xFF00A88B), Color(0xFF52D6B8)),
    HomeEntry("exam", "考试报名", "校内安排 · 等级考试", "📝", Color(0xFFFF7A59), Color(0xFFFFB08F)),
    HomeEntry("netauth", "校园网", "教室 / 图书馆认证", "📶", Color(0xFF2E8BFF), Color(0xFF74B6FF)),
    HomeEntry("hot", "热水澡", "拉起云闪付小程序", "💧", Color(0xFF18A0FB), Color(0xFF67C6FF)),
    HomeEntry("alipay", "支付宝付款码", "直接跳到付款码", "💳", Color(0xFF1677FF), Color(0xFF66A6FF)),
    HomeEntry("wxpay", "微信收款码", "存一张，点开全屏", "💚", Color(0xFF2FBF4E), Color(0xFF7ADE8F))
)

private const val KEY_HOME_QUICK = "home_quick"
private const val KEY_HOME_HIDDEN = "home_hidden"
private val DEFAULT_QUICK = listOf("parcel", "timetable", "exam", "netauth")

/** 读用户自定义的「常用」顺序；空/全无效就回到默认四个 */
private fun loadQuick(ctx: Context): List<String> {
    val raw = IcsStore.prefs(ctx).getString(KEY_HOME_QUICK, null) ?: return DEFAULT_QUICK
    val ids = raw.split(",").map { it.trim() }.filter { id -> allFeatures.any { it.route == id } }.distinct()
    return if (ids.isEmpty()) DEFAULT_QUICK else ids
}

private fun saveQuick(ctx: Context, ids: List<String>) {
    IcsStore.prefs(ctx).edit().putString(KEY_HOME_QUICK, ids.joinToString(",")).apply()
}

/** 「一点就走」里被用户收起来（不显示）的功能 */
private fun loadHidden(ctx: Context): List<String> {
    val raw = IcsStore.prefs(ctx).getString(KEY_HOME_HIDDEN, null) ?: return emptyList()
    return raw.split(",").map { it.trim() }.filter { id -> allFeatures.any { it.route == id } }.distinct()
}

private fun saveHidden(ctx: Context, ids: List<String>) {
    IcsStore.prefs(ctx).edit().putString(KEY_HOME_HIDDEN, ids.joinToString(",")).apply()
}

/** 首页顶部要显示的几个数：第几周、今天几节课、最近一场考试 */
private data class HomeStats(
    val greeting: String,
    val weekLine: String,
    val todayCount: Int,
    val firstClass: String,
    val examName: String,
    val examDays: Long?
)

private fun homeStats(ctx: Context): HomeStats {
    val prefs = IcsStore.prefs(ctx)
    val today = LocalDate.now()
    val hour = java.time.LocalTime.now().hour
    val greeting = when {
        hour < 6 -> "夜深了"
        hour < 11 -> "早上好"
        hour < 14 -> "中午好"
        hour < 18 -> "下午好"
        else -> "晚上好"
    }
    val start = runCatching {
        prefs.getString("semester_start", "")?.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) }
    }.getOrNull()
    val week = start?.let { java.time.temporal.ChronoUnit.WEEKS.between(it, today).toInt() + 1 }
    val dayName = when (today.dayOfWeek.value) {
        1 -> "周一"; 2 -> "周二"; 3 -> "周三"; 4 -> "周四"; 5 -> "周五"; 6 -> "周六"; else -> "周日"
    }
    val weekLine = if (week != null && week in 1..30) "第 $week 周 · $dayName" else dayName

    val todays = runCatching {
        if (start == null) emptyList()
        else EduStore.occurrences(ctx, start).filter { it.date == today }
            .distinctBy { it.title to it.start }
            .sortedBy { it.start }
    }.getOrDefault(emptyList())
    val first = todays.firstOrNull()?.let {
        String.format("%02d:%02d", it.start.hour, it.start.minute) + " " + it.title
    } ?: "今天没课"

    val exams = ExamStore.load(ctx)
    val next = exams.mapNotNull { e ->
        val d = runCatching { LocalDate.parse(e.time.take(10)) }.getOrNull()
        if (d != null && !d.isBefore(today)) d to e.name else null
    }.minByOrNull { it.first }
    val days = next?.let { java.time.temporal.ChronoUnit.DAYS.between(today, it.first) }

    return HomeStats(
        greeting = greeting,
        weekLine = weekLine,
        todayCount = todays.size,
        firstClass = first,
        examName = next?.second ?: "暂无安排",
        examDays = days
    )
}

@Composable
private fun HomeScreen(lockEnabled: Boolean, onLockChange: (Boolean) -> Unit, onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val stats = remember { homeStats(ctx) }
    var quickIds by remember { mutableStateOf(loadQuick(ctx)) }
    var hiddenIds by remember { mutableStateOf(loadHidden(ctx)) }
    var editing by remember { mutableStateOf(false) }
    val open: (String) -> Unit = { route ->
        when (route) {
            "hot" -> openHotWater(ctx)
            "alipay" -> openAlipayPay(ctx)
            else -> onOpen(route)
        }
    }
    val quick = quickIds.mapNotNull { id -> allFeatures.firstOrNull { it.route == id } }
    val rest = allFeatures.filter { it.route !in quickIds && it.route !in hiddenIds }

    if (editing) {
        QuickEditDialog(
            selected = quickIds,
            hidden = hiddenIds,
            onDismiss = { editing = false },
            onSave = { q, h ->
                quickIds = q
                hiddenIds = h
                saveQuick(ctx, q)
                saveHidden(ctx, h)
                editing = false
            }
        )
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "校园生活",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            stats.greeting + " · 南宁师范大学",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Text("🏫", style = MaterialTheme.typography.headlineSmall)
                }
            }

            item { HeroCard(stats) }

            item {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "常用",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "自定义",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
                            .clickable { editing = true }
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    quick.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { e ->
                                QuickTile(
                                    e,
                                    Modifier.weight(1f),
                                    onClick = { open(e.route) },
                                    onLongClick = { editing = true }
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            if (rest.isNotEmpty()) {
                item { SectionLabel("一点就走") }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rest.forEach { e ->
                            LiteRow(
                                e,
                                onClick = { open(e.route) },
                                onLongClick = { editing = true }
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("应用锁", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "用系统密码验证；切后台 30 秒后重新上锁",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = lockEnabled,
                            onCheckedChange = {
                                onLockChange(it)
                                Toast.makeText(
                                    ctx,
                                    if (it) "下次进入需验证" else "已关闭应用锁",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }
                }
            }

            item {
                Text(
                    "v0.40 · 自用单机版",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 22.dp)
                )
            }
        }

        // 顶部渐隐：滚动内容顶到状态栏时化成背景色，不出现一刀切的硬边
        val topColor = lerp(
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.primary,
            0.16f
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(26.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to topColor,
                            0.45f to topColor,
                            1f to topColor.copy(alpha = 0f)
                        )
                    )
                )
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}

/** 顶部渐变大卡：第几周 + 今天几节课 + 最近一场考试 */
@Composable
private fun HeroCard(s: HomeStats) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(listOf(Color(0xFF5B4BE0), Color(0xFF8A6BFF), Color(0xFFB36BFF)))
            )
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    s.weekLine,
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "今天 ${s.todayCount} 节课 · 首节 ${s.firstClass}",
                    color = Color.White.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatChip("待考", if (s.examDays != null) "D-${s.examDays}" else "—")
                    StatChip("今日", "${s.todayCount} 节")
                }
                Text(
                    "最近考试 · ${s.examName}",
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.20f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.width(6.dp))
        Text(
            value,
            color = Color.White,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickTile(
    e: HomeEntry,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    Column(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surface)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(16.dp)
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.linearGradient(listOf(e.tint, e.tint2))),
            contentAlignment = Alignment.Center
        ) {
            Text(e.emoji, style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(12.dp))
        Text(e.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            e.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LiteRow(e: HomeEntry, onClick: () -> Unit, onLongClick: () -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.linearGradient(listOf(e.tint, e.tint2))),
            contentAlignment = Alignment.Center
        ) { Text(e.emoji, style = MaterialTheme.typography.titleMedium) }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(e.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
            Text(
                e.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            "›",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * 自定义首页：勾选 = 放「常用」大卡（最多 6 个，↑↓ 调顺序）；
 * 不勾的进「一点就走」，点右边的眼睛可以彻底隐藏。
 */
@Composable
private fun QuickEditDialog(
    selected: List<String>,
    hidden: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>, List<String>) -> Unit
) {
    var draft by remember {
        mutableStateOf(selected.filter { id -> allFeatures.any { it.route == id } })
    }
    var hiddenDraft by remember {
        mutableStateOf(hidden.filter { id -> allFeatures.any { it.route == id } })
    }
    var dragging by remember { mutableStateOf<String?>(null) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    val rowPx = with(LocalDensity.current) { 40.dp.toPx() }
    // 已选中的按 draft 顺序排在最前（拖动才看得到效果），没选中的按固定顺序排在后面
    val rows = draft.mapNotNull { id -> allFeatures.firstOrNull { it.route == id } } +
            allFeatures.filter { it.route !in draft }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义首页") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "勾上 = 放「常用」大卡（最多 6 个）；不勾的进「一点就走」，点眼睛能整个藏起来。大卡通住右边的 ⠿ 上下拖动可排序。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                rows.forEach { f ->
                    val idx = draft.indexOf(f.route)
                    val checked = idx >= 0
                    val hiddenRow = hiddenDraft.contains(f.route)
                    val isDragging = dragging == f.route
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer { translationY = if (isDragging) dragDy else 0f }
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isDragging) MaterialTheme.colorScheme.surfaceVariant
                                else Color.Transparent
                            )
                            .clickable {
                                if (checked) {
                                    draft = draft - f.route
                                } else if (draft.size < 6) {
                                    draft = draft + f.route
                                    hiddenDraft = hiddenDraft - f.route
                                }
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Text(
                            f.emoji,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.alpha(if (hiddenRow) 0.4f else 1f)
                        )
                        Text(
                            f.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (hiddenRow) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(start = 8.dp).alpha(if (hiddenRow) 0.5f else 1f)
                        )
                        Spacer(Modifier.weight(1f))
                        if (checked) {
                            DragHandle(
                                onStart = { dragging = f.route; dragDy = 0f },
                                onDrag = { dragDy += it },
                                onEnd = {
                                    val from = draft.indexOf(f.route)
                                    val to = (from + (dragDy / rowPx).roundToInt())
                                        .coerceIn(0, draft.size - 1)
                                    if (from >= 0 && to != from) {
                                        draft = draft.toMutableList().also {
                                            it.removeAt(from)
                                            it.add(to, f.route)
                                        }
                                    }
                                    dragging = null
                                    dragDy = 0f
                                },
                                onCancel = { dragging = null; dragDy = 0f }
                            )
                        } else {
                            StepButton(if (hiddenRow) "🚫" else "👁") {
                                hiddenDraft = if (hiddenRow) hiddenDraft - f.route else hiddenDraft + f.route
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val q = if (draft.isEmpty()) DEFAULT_QUICK else draft
                onSave(q, hiddenDraft.filter { it !in q })
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

/** 拖动排序把手：只接手自己的手势，点行本身仍然是勾选/取消 */
@Composable
private fun DragHandle(
    onStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit
) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { onStart() },
                    onDragEnd = { onEnd() },
                    onDragCancel = { onCancel() },
                    onDrag = { change, amount ->
                        change.consume()
                        onDrag(amount.y)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Text("⠿", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

/** 功能页统一外壳：圆形返回键 + 标题 */
@Composable
private fun FeaturePage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.ArrowBack,
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 12.dp)
            )
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

/* ---------------- 微信收款码（内置图片） ---------------- */

@Composable
private fun WechatPayScreen() {
    val ctx = LocalContext.current
    var version by remember { mutableStateOf(0) }
    val hasImage = remember(version) { WechatPayCode.exists(ctx) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val ok = WechatPayCode.save(ctx, uri)
            Toast.makeText(ctx, if (ok) "收款码已存好，以后点一下就是大图" else "保存失败", Toast.LENGTH_SHORT).show()
            version++
        }
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (hasImage) {
            val bmp = remember(version) {
                runCatching { BitmapFactory.decodeFile(WechatPayCode.file(ctx).absolutePath) }.getOrNull()
            }
            if (bmp != null) {
                Card(Modifier.fillMaxWidth()) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "微信收款码",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { picker.launch("image/*") }) { Text("换一张") }
                OutlinedButton(onClick = {
                    WechatPayCode.clear(ctx)
                    version++
                }) { Text("删除") }
                OutlinedButton(onClick = { openWechatApp(ctx) }) { Text("打开微信") }
            }
        } else {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("还没存收款码", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "微信没有公开的跳转接口，点了打不开「二维码收款」页。" +
                                "改成把收款码存在 App 里：在微信里点「我 → 服务 → 收付款 → 二维码收款」," +
                                "截个图，回来选这张图。以后首页点一下就全屏显示，对方直接扫。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { picker.launch("image/*") }) { Text("选择收款码图片") }
                        OutlinedButton(onClick = { openWechatApp(ctx) }) { Text("先去微信截图") }
                    }
                }
            }
        }
        Text(
            "提示：收款码图片只存在 App 私有目录，不进相册、不上传。",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

/* ---------------- 取件码 ---------------- */

/**
 * 取件码入口。装了就跳 App 的取件码页（先试深链，再试 App Links），
 * 没装就走支付宝小程序；再不行复制小程序名并打开微信；最后用浏览器开网页版。
 */
private data class ParcelEntry(
    val name: String,
    val hint: String,
    val packages: List<String>,
    val storeId: String,
    val alipayAppId: String? = null,
    val miniName: String = name,
    val h5: String? = null,
    /** App 自己的 scheme（未公开、随版本变，所以放在最前面逐个试，失败不影响后面） */
    val deepLinks: List<String> = emptyList(),
    /** 用 setPackage 强制该 App 接自己的网页版链接，很多 App 会落到对应功能页 */
    val webDeep: String? = null,
    /**
     * 首选走微信小程序：App 对外只开放「跳首页」的入口、取件码页没导出的那类快递，
     * 小程序首页就有查件，走小程序比开 App 少绕两层。
     */
    val miniFirst: Boolean = false,
    /** 深链能直达的页面名（如「我的快递」），有值就在提示里直说，不让用户自己找 */
    val directPage: String? = null,
    /**
     * App 已在后台时，不带 flag 的同一条 scheme 只会把旧任务拉到前台、不再重新路由
     * （拼多多实测：第二次点击会停在首页）。置 true 就用「新任务 + 清空旧任务」重开一次，
     * 跟长按图标那个快捷方式的行为一致，保证每次点击都落到目标页。
     */
    val freshTask: Boolean = false
)

private val parcelEntries = listOf(
    ParcelEntry(
        "菜鸟", "动态身份码 / 驿站取件",
        listOf("com.cainiao.wireless"), "com.cainiao.wireless",
        alipayAppId = "2021001141626787", miniName = "菜鸟",
        h5 = "https://m.cainiao.com/",
        deepLinks = listOf(
            "cainiao://cainiao.com/pages/parcel/pickupCode/index",
            "cainiao://cainiao.com/pages/mypage/index"
        ),
        webDeep = "https://m.cainiao.com/"
    ),
    ParcelEntry(
        "拼多多", "查物流 / 我的快递（取件码）",
        listOf("com.xunmeng.pinduoduo"), "com.xunmeng.pinduoduo",
        miniName = "拼多多", h5 = "https://mobile.yangkeduo.com/",
        // 长按拼多多图标的「查物流」快捷方式内部就是这个页面（psnl_goods_help → 我的快递），
        // 在真机上用 adb shell dumpsys shortcut 抓到后发现光靠 scheme 就能直达，不用走快捷方式的转发 Activity
        deepLinks = listOf(
            "pinduoduo://com.xunmeng.pinduoduo/psnl_goods_help.html?_t_module_name=assistant_search&tab_id=400&tab_type=1&_ex_campaign=signin&refer_page_sn=10441&refer_page_el_sn=535590&shortcut_mnfc_fuc=0&oper_from=shortcut",
            "pinduoduo://com.xunmeng.pinduoduo/"
        ),
        directPage = "我的快递",
        // 拼多多已在运行时，同一条 scheme 会被忽略（第二次点击停在首页），所以要重开任务
        freshTask = true,
        webDeep = "https://mobile.yangkeduo.com/"
    )
)

@Composable
private fun ParcelScreen(autoOpen: String? = null, onAutoOpenDone: () -> Unit = {}) {
    val ctx = LocalContext.current

    LaunchedEffect(autoOpen) {
        val target = autoOpen ?: return@LaunchedEffect
        parcelEntries.firstOrNull { it.name == target }?.let { openParcel(ctx, it) }
        onAutoOpenDone()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(parcelEntries) { entry ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(entry.name, style = MaterialTheme.typography.titleMedium)
                    Text(entry.hint, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                    Text(
                        when {
                            entry.miniFirst ->
                                "默认走「${entry.miniName}」小程序：首页就能查件看取件码，比开 App 少绕两层"
                            entry.directPage != null ->
                                "点一下直达 App 里的「${entry.directPage}」，跟长按图标那个快捷方式是同一个页面"
                            else ->
                                "先直达 App 里的取件页，不行再转支付宝 / 微信小程序"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { openParcel(ctx, entry) }) {
                            Text(if (entry.miniFirst) "微信小程序" else "一键打开")
                        }
                        if (entry.miniFirst) {
                            OutlinedButton(onClick = { openParcel(ctx, entry, forceApp = true) }) {
                                Text("${entry.name}App")
                            }
                        } else if (entry.directPage != null) {
                            OutlinedButton(onClick = { openMiniFlow(ctx, entry) }) {
                                Text("微信小程序")
                            }
                        } else {
                            OutlinedButton(onClick = {
                                openUrl(ctx, "market://details?id=" + entry.storeId)
                            }) { Text("应用商店") }
                        }
                    }
                }
            }
        }
        item {
            Text(
                "说明：取件码、动态身份码只在对应 App 或小程序里生成，本页只负责把你送进去。" +
                        "各家 App 的「取件码」内部深链是不公开的，会随版本变化，所以做成逐个尝试、失败自动回落到首页。",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

/** 微信小程序没有公开的「按名字拉起」接口，只能把名字放剪贴板再把微信拉到前台 */
private fun openMiniFlow(ctx: Context, e: ParcelEntry): Boolean {
    copyText(ctx, e.miniName)
    if (launchFirstAvailable(ctx, listOf("com.tencent.mm")) || tryStart(ctx, "weixin://")) {
        Toast.makeText(
            ctx,
            "已复制「${e.miniName}」：在微信「微信」页顶部搜索框长按粘贴，进去就是小程序首页，能直接查件看取件码",
            Toast.LENGTH_LONG
        ).show()
        return true
    }
    return false
}

/** 深链直达 → App Links → App 首页 → 支付宝小程序 → 微信（复制名字）→ 网页版，逐级降级 */
private fun openParcel(ctx: Context, e: ParcelEntry, forceApp: Boolean = false) {
    // 0) 首选小程序的那几家：直接把小程序名放进剪贴板并打开微信
    if (e.miniFirst && !forceApp) {
        // 微信首页（不是 weixin:// 那种会落到奇怪内页的入口），用户粘一下就能搜到小程序
        if (openMiniFlow(ctx, e)) return
    }

    // 1) App 自有 scheme，能直达取件页就最好
    for (uri in e.deepLinks) {
        if (tryStart(ctx, uri, e.freshTask)) {
            val page = e.directPage
            Toast.makeText(
                ctx,
                if (page != null) "已直达${e.name}「${page}」，待取件 / 运输中的都在里面"
                else "${e.name}里点「我的 → 寄件 / 我的快递」找取件码",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
    }
    // 2) 强制它接自己的网页链接，部分 App 会落到对应功能页
    val webDeep = e.webDeep
    if (webDeep != null && e.packages.any { tryStartIn(ctx, it, webDeep) }) return

    // 3) 只能到 App 首页：拉起来 + 明确告诉用户点哪儿
    if (launchFirstAvailable(ctx, e.packages)) {
        Toast.makeText(ctx, "${e.name}里点「我的 / 取件」找取件码", Toast.LENGTH_SHORT).show()
        return
    }

    // 4) 没装 App → 支付宝小程序
    val appId = e.alipayAppId
    if (!appId.isNullOrBlank() && tryStart(ctx, "alipays://platformapi/startapp?appId=$appId")) {
        Toast.makeText(ctx, "没装${e.name}，已用支付宝打开「${e.miniName}」小程序", Toast.LENGTH_SHORT).show()
        return
    }

    // 5) 微信小程序没有公开 scheme，只能把名字放剪贴板再把人送到微信
    copyText(ctx, e.miniName)
    if (tryStart(ctx, "weixin://")) {
        Toast.makeText(ctx, "没装${e.name}，已复制「${e.miniName}」，在微信搜索框粘一下就能进小程序", Toast.LENGTH_LONG).show()
        return
    }

    // 6) 网页版
    val h5 = e.h5
    if (h5 != null && tryStart(ctx, h5)) {
        Toast.makeText(ctx, "没装${e.name}，先用浏览器开网页版", Toast.LENGTH_SHORT).show()
        return
    }
    Toast.makeText(ctx, "没找到能打开${e.name}的应用，点「应用商店」装一个", Toast.LENGTH_LONG).show()
}

/**
 * 起一个 scheme。
 * freshTask=true 时：① 链接追加时间戳去重参数（App 常按 URL 判断「这个页面已经开过了」直接忽略）；
 * ② 带 NEW_TASK + CLEAR_TASK，把目标 App 的旧任务清掉重开——和长按图标快捷方式的行为一致，
 * 这样即使它已经在后台跑着，也会老老实实按 scheme 重新路由到目标页，而不是停在上次那个页面。
 */
private fun tryStart(ctx: Context, uri: String, freshTask: Boolean = false): Boolean = runCatching {
    val target = if (freshTask) {
        uri + (if (uri.contains('?')) "&" else "?") + "_cl_ts=" + System.currentTimeMillis()
    } else uri
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (freshTask) intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
    ctx.startActivity(intent)
}.isSuccess

/** 指定包名去处理这个链接；该 App 没注册这个 scheme/域名时 startActivity 会抛，正好跳过 */
private fun tryStartIn(ctx: Context, pkg: String, uri: String): Boolean = runCatching {
    ctx.startActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse(uri))
            .setPackage(pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}.isSuccess

private fun copyText(ctx: Context, s: String) {
    runCatching {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("campuslife", s))
    }
}

/**
 * 依次尝试启动列表里的包。不先用 resolveActivity 判断——
 * Android 11+ 包可见性限制下，那个判断会误报「没装」。直接起，起不来再换下一个。
 */
internal fun launchFirstAvailable(ctx: Context, packages: List<String>): Boolean {
    val pm = ctx.packageManager
    for (pkg in packages) {
        val byPkg = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { ctx.startActivity(byPkg) }.isSuccess) return true
        pm.getLaunchIntentForPackage(pkg)?.let { it ->
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { ctx.startActivity(it) }.isSuccess) return true
        }
    }
    return false
}

private fun openUrl(ctx: Context, url: String, fallback: String? = null) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        if (fallback != null) {
            runCatching {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fallback)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } else {
            Toast.makeText(ctx, "没有找到可以处理的应用", Toast.LENGTH_SHORT).show()
        }
    }
}

