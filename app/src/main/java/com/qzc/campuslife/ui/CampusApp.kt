package com.qzc.campuslife.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import com.qzc.campuslife.ui.CampusButton as Button
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.qzc.campuslife.ui.CampusOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.zIndex
import androidx.compose.runtime.mutableFloatStateOf
import kotlin.math.roundToInt
import kotlin.math.abs
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.qzc.campuslife.LockGate
import com.qzc.campuslife.R
import com.qzc.campuslife.data.CampusNetAuth
import com.qzc.campuslife.data.Occurrence
import com.qzc.campuslife.data.Countdown
import com.qzc.campuslife.data.homeDayAgenda
import com.qzc.campuslife.data.nextHomeCourse
import com.qzc.campuslife.data.window
import com.qzc.campuslife.data.DataHooks
import com.qzc.campuslife.data.EduStore
import com.qzc.campuslife.data.ExamItem
import com.qzc.campuslife.data.ExamStore
import com.qzc.campuslife.data.IcsParser
import com.qzc.campuslife.data.IcsStore
import com.qzc.campuslife.data.ParcelMemoStore
import com.qzc.campuslife.data.CampusQuote
import com.qzc.campuslife.data.QuoteStore
import com.qzc.campuslife.data.ReminderCenter
import com.qzc.campuslife.widget.CampusWidgets
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.key
import com.qzc.campuslife.data.refreshTimetableInBackground
import com.qzc.campuslife.data.refreshExamsInBackground
import kotlinx.coroutines.withContext

/** 首页 → 功能页的简单路由 */
@Composable
fun CampusApp(
    quickAction: String? = null,
    onQuickActionConsumed: () -> Unit = {},
    refreshTick: Int = 0
) {
    val ctx = LocalContext.current
    val prefs = remember { IcsStore.prefs(ctx) }
    var lockEnabled by remember { mutableStateOf(prefs.getBoolean("lock_enabled", false)) }

    // 每次重新打开 / 回到前台 / 收到新 Intent：重读本地数据、重排提醒、刷新小部件
    LaunchedEffect(refreshTick) {
        if (refreshTick <= 0) return@LaunchedEffect
        runCatching { CampusWidgets.refreshAll(ctx) }
        runCatching { ReminderCenter.reschedule(ctx) }
    }

    // Android 15 起 targetSdk 35 强制 edge-to-edge，必须自己让开状态栏/挖孔/底部手势条
    // The page owns the status inset, letting scroll content softly pass behind the status bar.
    // Keep horizontal cutout and bottom system gesture insets safe.
    val dockGlass = rememberDockGlassEnabled()
    val globalGlass = LocalGlobalGlassEnabled.current
    CompositionLocalProvider(LocalDockGlassEnabled provides dockGlass) {
    CampusBackground {
        val statusInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
        Box(Modifier.fillMaxSize().windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
        )) {
            LockGate(lockEnabled) {
            var route by rememberSaveable { mutableStateOf("home") }
            var parcelTarget by remember { mutableStateOf<String?>(null) }
            var fromProfile by rememberSaveable { mutableStateOf(false) }
            var zoomRoute by remember { mutableStateOf<String?>(null) }
            var zoomOrigin by remember { mutableStateOf(TransformOrigin.Center) }
            var transitionBounds by remember { mutableStateOf<Rect?>(null) }
            val homeScroll = rememberLazyListState()
            val profileScroll = rememberLazyListState()
            var timetableQuickVersion by remember { mutableIntStateOf(0) }
            var examQuickVersion by remember { mutableIntStateOf(0) }
            suspend fun syncMessage(action: suspend () -> Unit): String? {
                return try {
                    action()
                    null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (e: Exception) {
                    e.message ?: "同步失败，已保留本地数据"
                }
            }
            fun openFromCard(next: String, bounds: Rect) {
                val area = transitionBounds
                zoomOrigin = if (area == null || area.width <= 0f || area.height <= 0f) TransformOrigin.Center
                else TransformOrigin(
                    ((bounds.center.x - area.left) / area.width).coerceIn(0f, 1f),
                    ((bounds.center.y - area.top) / area.height).coerceIn(0f, 1f)
                )
                zoomRoute = next
                route = next
            }
            fun returnToParent() {
                route = if (fromProfile) "profile" else "home"
                fromProfile = false
            }
            BackHandler(enabled = route != "home") {
                returnToParent()
            }

            // 桌面小部件 / 长按快捷方式带进来的动作，解锁后执行一次
            LaunchedEffect(quickAction) {
                val act = quickAction ?: return@LaunchedEffect
                fromProfile = false
                zoomRoute = null
                when {
                    act == "hot" -> if (hotWaterReady(ctx)) openHotWater(ctx) else route = "hotconf"
                    act == "alipay" -> openAlipayPay(ctx)
                    act == "parcel" -> route = "parcel"
                    act.startsWith("parcel:") -> {
                        parcelTarget = act.removePrefix("parcel:")
                        route = "parcel"
                    }
                    act == "timetable" -> route = "timetable"
                    act == "refresh_timetable" -> {
                        route = "timetable"
                        val error = syncMessage { refreshTimetableInBackground(ctx) }
                        if (error == null) timetableQuickVersion++
                        Toast.makeText(ctx, error ?: "课表已刷新", Toast.LENGTH_LONG).show()
                    }
                    act == "exam" -> route = "exam"
                    act == "refresh_exam" -> {
                        route = "exam"
                        val error = syncMessage { refreshExamsInBackground(ctx) }
                        if (error == null) examQuickVersion++
                        Toast.makeText(ctx, error ?: "考试安排已刷新", Toast.LENGTH_LONG).show()
                    }
                    act == "netauth" -> route = "netauth"
                    act == "info" -> route = "info"
                    act == "study_tasks" -> route = "study_tasks"
                    act == "campus_map" -> route = "campus_map"
                    act == "electricity" -> route = "electricity"
                }
                onQuickActionConsumed()
            }

            // Keep the last snapshot while the returning page refreshes, including after an import.
            var homeSnapshot by remember { mutableStateOf<HomeStats?>(null) }
            var homeReload by remember { mutableIntStateOf(0) }
            var lastReload by remember { mutableIntStateOf(0) }
            var homeRefreshing by remember { mutableStateOf(false) }
            var selectedDayIso by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
            LaunchedEffect(route, refreshTick, homeReload) {
                if (route == "home") {
                    homeRefreshing = true
                    try {
                        // Initial display/foreground reads local data. Only an explicit refresh
                        // performs authorized network synchronization, never navigates to login.
                        homeSnapshot = withContext(Dispatchers.IO) { homeStats(ctx) }
                        if (homeReload != lastReload) {
                            lastReload = homeReload
                            val timetableError = syncMessage { refreshTimetableInBackground(ctx) }
                            val examError = syncMessage { refreshExamsInBackground(ctx) }
                            homeSnapshot = withContext(Dispatchers.IO) { homeStats(ctx) }
                            val failures = listOfNotNull(
                                timetableError?.let { "课表：$it" },
                                examError?.let { "考试：$it" }
                            )
                            Toast.makeText(ctx,
                                if (failures.isEmpty()) "课表和考试已刷新"
                                else failures.joinToString("；"),
                                Toast.LENGTH_LONG).show()
                        }
                    } finally { homeRefreshing = false }
                }
            }
            val showBottomBar = route in listOf("home", "timetable", "exam", "profile") && !fromProfile
            val backdrop = rememberGlassBackdrop(showBottomBar && dockGlass)
            Box(Modifier.fillMaxSize().onGloballyPositioned { transitionBounds = it.boundsInRoot() }) {
            AnimatedContent(
                targetState = route,
                modifier = Modifier.fillMaxSize()
                    .recordGlassBackdrop(backdrop, showBottomBar && dockGlass),
                transitionSpec = {
                    val enter = MotionTiming.duration(320)
                    val exit = MotionTiming.duration(250)
                    when {
                        MotionTiming.animationsEnabled() && initialState == "home" && targetState == zoomRoute ->
                            (scaleIn(tween(enter), initialScale = .48f, transformOrigin = zoomOrigin) +
                                fadeIn(tween(enter))) togetherWith fadeOut(tween(180))
                        MotionTiming.animationsEnabled() && targetState == "home" && initialState == zoomRoute ->
                            fadeIn(tween(enter)) togetherWith
                                (scaleOut(tween(exit), targetScale = .48f, transformOrigin = zoomOrigin) +
                                    fadeOut(tween(exit)))
                        else -> fadeIn(tween(MotionTiming.duration(MotionTiming.pageEnter))) togetherWith
                            fadeOut(tween(MotionTiming.duration(MotionTiming.pageExit)))
                    }
                },
                label = "routeTransition"
            ) { target ->
                when (target) {
                "home" -> HomeScreen(
                    lockEnabled = lockEnabled,
                    stats = homeSnapshot,
                    bottomInset = if (showBottomBar) 88.dp else 0.dp,
                    onLockChange = { on ->
                        lockEnabled = on
                        prefs.edit().putBoolean("lock_enabled", on).apply()
                    },
                    onOpen = { zoomRoute = null; route = it },
                    onOpenService = ::openFromCard,
                    scrollState = homeScroll,
                    selectedDate = LocalDate.parse(selectedDayIso),
                    onSelectDate = { selectedDayIso = it.toString() },
                    refreshing = homeRefreshing,
                    onRefreshLocal = {
                        if (!homeRefreshing) { homeRefreshing = true; homeReload++ }
                    }
                )
                "profile" -> FeaturePage("我的", { route = "home" }, showBack = false,
                    scrollProgress = { if (profileScroll.canScrollBackward) 1f else 0f }) {
                    ProfileScreen(lockEnabled, { on ->
                        lockEnabled = on
                        prefs.edit().putBoolean("lock_enabled", on).apply()
                    },refreshTick, bottomInset = if (showBottomBar) 88.dp else 0.dp, scrollState = profileScroll) { next -> fromProfile = true; route = next }
                }
                "parcel" -> FeaturePage("快递取件码", { route = "home" }) {
                    ParcelScreen(autoOpen = parcelTarget) { parcelTarget = null }
                }
                "timetable", "timetable_login" -> FeaturePage("课表", {
                    returnToParent()
                }, showBack = target != "timetable" || fromProfile) {
                    key(timetableQuickVersion) {
                        TimetableScreen(
                            autoOpenLogin = target == "timetable_login",
                            bottomInset = if (showBottomBar) 88.dp else 0.dp,
                            onRefreshTimetable = { refreshTimetableInBackground(ctx) }
                        )
                    }
                }
                "exam", "exam_login" -> FeaturePage("考试报名", { returnToParent() },
                    showBack = target != "exam" || fromProfile) {
                    key(examQuickVersion) {
                        ExamScreen(
                            autoOpenLogin = target == "exam_login",
                            bottomInset = if (showBottomBar) 88.dp else 0.dp,
                            onRefreshExams = { refreshExamsInBackground(ctx) }
                        ) { ok ->
                            if (ok) Toast.makeText(ctx, "考试安排已刷新", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                "netauth" -> FeaturePage("校园网", { returnToParent() }) { NetAuthScreen() }
                "info" -> FeaturePage("校历与速查", { route = "home" }) { CampusInfoScreen() }
                "study_tasks", "study_tasks_add" -> FeaturePage("作业与待办", { returnToParent() }) { StudyTasksScreen(initialAdd = target == "study_tasks_add") }
                "campus_map" -> FeaturePage("校园地图", { returnToParent() }) { CampusMapScreen() }
                "electricity" -> FeaturePage("宿舍电费", { returnToParent() }) { DormElectricityScreen() }
                "hotconf" -> FeaturePage("热水小程序", { returnToParent() }) {
                    HotWaterConfigScreen(onBack = { returnToParent() })
                }
                else -> HomeScreen(lockEnabled, homeSnapshot, {}, { route = it }, LocalDate.parse(selectedDayIso), { selectedDayIso = it.toString() }, homeRefreshing, { homeReload++ })
                }
            }
            if (showBottomBar) {
                CampusBottomBar(
                    selectedRoute = route,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                        .widthIn(max = 460.dp).fillMaxWidth()
                        .then(if (dockGlass) Modifier.floatingGlass(backdrop, sample = true)
                            else Modifier.plainDockSurface())
                ) { next ->
                    if (route != next) {
                        parcelTarget = null
                        fromProfile = false
                        zoomRoute = null
                        route = next
                    }
                }
            }
            if (route == "home") StatusBarFrost(
                topInset = statusInset,
                progress = { if (homeScroll.canScrollBackward) 1f else 0f },
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
            )
            }
        }
        }
    }
    }
}

@Composable
private fun CampusBottomBar(selectedRoute: String, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    val ctx = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val tabs = listOf("home" to "首页", "timetable" to "课表", "exam" to "考试", "profile" to "我的")
    val index = tabs.indexOfFirst { it.first == selectedRoute }.coerceAtLeast(0)
    val currentIndex by rememberUpdatedState(index)
    val selectTab by rememberUpdatedState(onSelect)
    val effects = MotionTiming.animationsEnabled()
    val dockGlass = LocalDockGlassEnabled.current
    var dragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableFloatStateOf(index.toFloat()) }
    var dragMovement by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(modifier.padding(5.dp).heightIn(min = 58.dp)) {
        val cell = maxWidth / tabs.size
        val cellPx = with(LocalDensity.current) { cell.toPx() }
        val position by animateFloatAsState(
            targetValue = if (dragging) dragPosition else index.toFloat(),
            animationSpec = if (dragging || !effects) snap()
                else spring(dampingRatio = .75f, stiffness = 365f),
            label = "glassLensPosition"
        )
        val deformation by animateFloatAsState(
            targetValue = if (dragging && effects && dockGlass) .13f + abs(dragMovement) * .13f else 0f,
            animationSpec = if (!effects || !dockGlass) snap() else spring(dampingRatio = .74f, stiffness = 420f),
            label = "glassDeformation"
        )
        val glintMovement by animateFloatAsState(
            if (dragging && effects && dockGlass) dragMovement else 0f,
            animationSpec = if (effects && dockGlass) spring(dampingRatio = .82f, stiffness = 480f) else snap(),
            label = "glassDirectionalGlint"
        )
        val lensWidth = (cell * (1f + deformation)).coerceAtMost(maxWidth)
        val lensHeight = 58.dp * (1f - deformation * .23f)
        val lensLeft = (cell * (position.coerceIn(0f, (tabs.size - 1).toFloat()) + .5f) - lensWidth / 2)
            .coerceIn(0.dp, (maxWidth - lensWidth).coerceAtLeast(0.dp))
        val hoverIndex = if (dragging) liquidTabIndex(dragPosition, tabs.size) else index
        Box(Modifier.fillMaxWidth().heightIn(min = 58.dp)
            .pointerInput(cellPx, tabs.size) {
                detectHorizontalDragGestures(
                    onDragStart = { point ->
                        dragPosition = liquidTabPosition(point.x, cellPx, tabs.size)
                        dragMovement = 0f
                        dragging = true
                    },
                    onHorizontalDrag = { change, delta ->
                        change.consume()
                        dragPosition = liquidTabPosition(change.position.x, cellPx, tabs.size)
                        dragMovement = (delta / (cellPx * .18f).coerceAtLeast(1f)).coerceIn(-1f, 1f)
                    },
                    onDragEnd = {
                        val next = liquidTabIndex(dragPosition, tabs.size)
                        dragging = false
                        dragMovement = 0f
                        if (next != currentIndex) {
                            ctx.feedback(Touch.Select)
                            selectTab(tabs[next].first)
                        }
                    },
                    onDragCancel = {
                        dragging = false
                        dragMovement = 0f
                    }
                )
            }) {
            Box(Modifier.offset(x = lensLeft, y = (58.dp - lensHeight) / 2)
                .width(lensWidth).height(lensHeight).padding(horizontal = 2.dp)
                .then(if (dockGlass) Modifier.liquidLens(dragging, glintMovement) else Modifier.plainDockLens()))
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                tabs.forEachIndexed { tabIndex, (route, label) ->
                    val selected = route == selectedRoute
                    val highlighted = tabIndex == hoverIndex
                    val ink by animateColorAsState(
                        if (highlighted) colors.primary else colors.onSurfaceVariant,
                        animationSpec = tween(MotionTiming.duration(130)), label = "glassTabInk"
                    )
                    val source = remember { MutableInteractionSource() }
                    Column(
                        Modifier.weight(1f).heightIn(min = 58.dp)
                            .clip(RoundedCornerShape(29.dp))
                            .keyTravel(source)
                            .selectable(selected = selected, role = Role.Tab, interactionSource = source,
                                indication = null, onClick = {
                                    if (!selected) { ctx.feedback(Touch.Select); onSelect(route) }
                                }).padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        when (route) {
                            "home" -> Icon(Icons.Default.Home, null, Modifier.size(23.dp), tint = ink)
                            "profile" -> Icon(Icons.Default.Person, null, Modifier.size(23.dp), tint = ink)
                            "timetable" -> Icon(painterResource(R.drawable.campus_timetable), null, Modifier.size(23.dp), tint = ink)
                            else -> Icon(painterResource(R.drawable.campus_exam), null, Modifier.size(23.dp), tint = ink)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(label, color = ink, style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

/* ---------------- 首页：所有功能平铺 ---------------- */

private data class HomeEntry(
    val route: String,
    val title: String,
    val subtitle: String
)

/** 全部可选功能：首页「常用」从这里面挑，没挑中的落到「一点就走」 */
private val allFeatures = listOf(
    HomeEntry("parcel", "快递取件码", "菜鸟 · 拼多多"),
    HomeEntry("timetable", "课表", "本周 / 任意周"),
    HomeEntry("exam", "考试报名", "校内安排 · 等级考试"),
    HomeEntry("netauth", "校园网", "教室 / 图书馆认证"),
    HomeEntry("hot", "热水澡", "拉起云闪付小程序"),
    HomeEntry("alipay", "支付宝付款码", "直接跳到付款码"),
    HomeEntry("info", "校历与速查", "教学周 · 常用网址"),
    HomeEntry("study_tasks", "作业与待办", "课程任务 · 截止提醒"),
    HomeEntry("campus_map", "校园地图", "五校区 · 地点搜索"),
    HomeEntry("electricity", "宿舍电费", "电费入口 · 待接入")
)

/** 大标题旁边轮着显示的小语录，点一下换一条 */
private val CAMPUS_QUOTES = listOf(
    "今天也要好好上课呀",
    "慢慢来，比较快",
    "把日子过成喜欢的样子",
    "努力的人运气都不会太差",
    "别急，花会沿路开",
    "每一节课都算数",
    "早八的风也会为你让路",
    "你正在成为更好的自己",
    "星光不问赶路人",
    "好好吃饭，好好上课"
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

/** 首页顶部要显示的几个数：第几周、今天几节课、下一节课、最近一场考试、同步新鲜度 */
private data class HomeStats(
    val greeting: String,
    val semesterStart: LocalDate,
    val courses: List<Occurrence>,
    val exams: List<ExamItem>,
    val hasCourseData: Boolean,
    val hasExamData: Boolean,
    val syncDays: Long?
)

private fun homeStats(ctx: Context): HomeStats {
    val greeting = campusGreeting(java.time.LocalDateTime.now())
    val start = IcsStore.semesterStart(ctx)
    val courses = runCatching {
        IcsParser.parse(IcsStore.loadIcs(ctx), start) + EduStore.occurrences(ctx, start)
    }.getOrDefault(emptyList())
    val exams = ExamStore.load(ctx)
    val courseUpdated = maxOf(EduStore.lastUpdated(ctx), IcsStore.lastIcsUpdated(ctx))
    return HomeStats(greeting, start, courses, exams, courses.isNotEmpty() || courseUpdated > 0,
        exams.isNotEmpty() || ExamStore.lastUpdated(ctx) > 0, DataHooks.daysSince(courseUpdated))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeScreen(
    lockEnabled: Boolean,
    stats: HomeStats?,
    onLockChange: (Boolean) -> Unit,
    onOpen: (String) -> Unit,
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    refreshing: Boolean,
    onRefreshLocal: () -> Unit,
    bottomInset: androidx.compose.ui.unit.Dp = 0.dp,
    onOpenService: ((String, Rect) -> Unit)? = null,
    scrollState: LazyListState = rememberLazyListState()
) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val profilePrefs = remember { IcsStore.prefs(ctx) }
    val nickname = profileName(profilePrefs)
    var netOnline by remember { mutableStateOf<Boolean?>(null) }
    val probeExec = remember { Executors.newSingleThreadExecutor() }

    fun refresh() {
        probeExec.execute {
            // 没连 Wi-Fi 时不显示「校园网未认证」，避免移动数据下误报
            val st = runCatching { CampusNetAuth.probe(ctx) }.getOrNull()
            Handler(Looper.getMainLooper()).post { netOnline = if (st?.onWifi == true) st.online else null }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            probeExec.shutdownNow()
        }
    }
    var quickIds by remember { mutableStateOf(loadQuick(ctx)) }
    var hiddenIds by remember { mutableStateOf(loadHidden(ctx)) }
    var editing by remember { mutableStateOf(false) }
    var quote by remember {
        mutableStateOf(
            QuoteStore.cached(ctx) ?: CampusQuote(CAMPUS_QUOTES[LocalDate.now().dayOfYear % CAMPUS_QUOTES.size])
        )
    }
    var quoteLoading by remember { mutableStateOf(false) }
    fun refreshQuote(force: Boolean) {
        if (quoteLoading || (!force && !QuoteStore.needsRefresh(ctx))) return
        quoteLoading = true
        probeExec.execute {
            val result = QuoteStore.fetch()
            Handler(Looper.getMainLooper()).post {
                if (result != null) {
                    QuoteStore.save(ctx, result)
                    quote = result
                } else if (QuoteStore.cached(ctx) != null) {
                    quote = QuoteStore.cached(ctx)!!
                }
                quoteLoading = false
            }
        }
    }
    LaunchedEffect(Unit) { refreshQuote(force = false) }
    fun open(route: String, bounds: Rect? = null) {
        fun page(next: String) {
            if (bounds != null && onOpenService != null) onOpenService(next, bounds) else onOpen(next)
        }
        when (route) {
            "hot" -> if (hotWaterReady(ctx)) openHotWater(ctx) else page("hotconf")
            "alipay" -> openAlipayPay(ctx)
            else -> page(route)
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

    val scroll = scrollState
    // Entering the home tab always returns to the first viewport of four shortcuts.
    LaunchedEffect(Unit) { scroll.scrollToItem(0) }
    val homeTasks = rememberStudyTasks()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
        val availableHeight = (maxHeight - topInset - bottomInset).coerceAtLeast(0.dp)
        val compact = availableHeight < 620.dp || LocalDensity.current.fontScale > 1.2f
        val wideShort = maxWidth >= 560.dp && availableHeight < 500.dp
        val horizontalPadding = if (compact) 12.dp else 20.dp
        val firstServices = quick.take(4)
        val extraServices = quick.drop(4)
        LazyColumn(
            state = scroll,
            modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPadding),
            contentPadding = PaddingValues(top = topInset, bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
        ) {
            item(key = "home_first_viewport") {
                HomeFirstViewport(
                    viewport = availableHeight,
                    gap = if (compact) 4.dp else 8.dp,
                    heroLimit = if (compact) 245.dp else 330.dp,
                    header = {
                        Row(Modifier.fillMaxWidth().padding(top = if (compact) 2.dp else 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                Text("校园生活", style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold)
                                if (!compact) HeaderQuote(quote, Modifier.fillMaxWidth().padding(top = 3.dp),
                                    marqueePaused = { scroll.isScrollInProgress }, onClick = { refreshQuote(force = true) })
                                Text(stats?.let { it.greeting + "，" + nickname + " · 南宁师范大学" } ?: nickname + " · 南宁师范大学",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!compact) CampusWeatherBadge(Modifier.padding(top = 1.dp))
                            }
                            Avatar(avatarId(profilePrefs), Modifier.size(if (compact) 38.dp else 48.dp).clip(CircleShape)
                                .semantics { contentDescription = "我的，$nickname" }.pressScale({ onOpen("profile") }), nickname)
                        }
                    },
                    hero = {
                        if (stats == null) {
                            Box(Modifier.fillMaxWidth().heightIn(min = 56.dp, max = 90.dp).officialHeroSurface(), contentAlignment = Alignment.Center) {
                                Text("正在读取周历…", color = MaterialTheme.colorScheme.onSurface)
                            }
                        } else HeroCard(stats, netOnline, selectedDate = selectedDate, onSelectDate = onSelectDate,
                            refreshing = refreshing, onRefresh = { onRefreshLocal(); refresh(); refreshQuote(force = true) },
                            onOpenTimetable = { onOpen("timetable") }, onOpenExam = { onOpen("exam") },
                            onOpenNetAuth = { onOpen("netauth") }, compact = compact)
                    },
                    section = {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            SectionLabel("常用服务")
                            Spacer(Modifier.weight(1f))
                            Text("自定义", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clip(MaterialTheme.shapes.small).pressScale({ editing = true })
                                    .padding(horizontal = 12.dp, vertical = if (compact) 4.dp else 6.dp))
                        }
                    },
                    tiles = {
                        HomeServiceGrid(firstServices, columns = if (wideShort) 4 else 2, compact = compact,
                            onOpen = { entry, bounds -> open(entry.route, bounds) }, onEdit = { editing = true })
                    }
                )
            }
            if (extraServices.isNotEmpty()) item(key = "home_extra_quick") {
                HomeServiceGrid(extraServices, columns = if (wideShort) 4 else 2, compact = compact,
                    onOpen = { entry, bounds -> open(entry.route, bounds) }, onEdit = { editing = true })
            }
            if (compact) item(key = "home_compact_quote_weather") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    HeaderQuote(quote, Modifier.fillMaxWidth(), marqueePaused = { scroll.isScrollInProgress }, onClick = { refreshQuote(force = true) })
                    CampusWeatherBadge(Modifier.padding(top = 2.dp))
                }
            }

            item { StudyTasksHome(onClick = { onOpen("study_tasks") }, modifier = Modifier.fillMaxWidth(), onAdd = { onOpen("study_tasks_add") }, tasks = homeTasks) }

            if (rest.isNotEmpty()) {
                item { SectionLabel("更多服务") }

                item {
                    CampusCard(Modifier.fillMaxWidth()) {
                        rest.forEachIndexed { index, e ->
                            if (index > 0) HorizontalDivider(Modifier.padding(start = 50.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            LiteRow(
                                e,
                                onClick = { open(e.route) },
                                onLongClick = { editing = true }
                            )
                        }
                    }
                }
            }

            item { ReminderSettingsCard(homeTasks) }

            item {
                CampusCard(Modifier.fillMaxWidth()) {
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
                                ctx.feedback(Touch.Select)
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
                    "v${com.qzc.campuslife.BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 22.dp)
                )
            }
        }


    }
}

/** Reserve exact measured space for the header and first four service tiles before the hero.
 * The outer lazy list remains scrollable; only an impossibly short window prioritizes the services above the hero.
 */
@Composable
private fun HomeFirstViewport(
    viewport: Dp, gap: Dp, heroLimit: Dp,
    header: @Composable () -> Unit, hero: @Composable () -> Unit,
    section: @Composable () -> Unit, tiles: @Composable () -> Unit
) {
    SubcomposeLayout(Modifier.fillMaxWidth()) { constraints ->
        val base = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        fun measure(slot: String, content: @Composable () -> Unit) =
            subcompose(slot) { Box(Modifier.fillMaxWidth()) { content() } }.single().measure(base)
        val headerPlaceable = measure("header", header)
        val sectionPlaceable = measure("section", section)
        val tilesPlaceable = measure("tiles", tiles)
        val spacing = gap.roundToPx()
        val plan = homeViewportPlan(viewport.roundToPx(), headerPlaceable.height, sectionPlaceable.height,
            tilesPlaceable.height, spacing, heroLimit.roundToPx(), 100.dp.roundToPx(), 6.dp.roundToPx())
        val heroPlaceable = subcompose("hero") { Box(Modifier.fillMaxWidth()) { hero() } }.single()
            .measure(base.copy(maxHeight = plan.heroHeight))
        val ordered = if (plan.servicesFirst) listOf(headerPlaceable, sectionPlaceable, tilesPlaceable, heroPlaceable)
            else listOf(headerPlaceable, heroPlaceable, sectionPlaceable, tilesPlaceable)
        val totalHeight = ordered.sumOf { it.height } + spacing * (ordered.size - 1)
        layout(constraints.maxWidth, totalHeight) {
            var y = 0
            ordered.forEach { it.placeRelative(0, y); y += it.height + spacing }
        }
    }
}

@Composable
private fun HomeServiceGrid(entries: List<HomeEntry>, columns: Int, compact: Boolean,
    onOpen: (HomeEntry, Rect?) -> Unit, onEdit: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)) {
        entries.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp)) {
                row.forEach { entry -> QuickTile(entry, Modifier.weight(1f),
                    onClick = { bounds -> onOpen(entry, bounds) }, onLongClick = onEdit, compact = compact) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Daily quote below the title. Native marquee only runs when text actually overflows. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HeaderQuote(quote: CampusQuote, modifier: Modifier = Modifier, marqueePaused: () -> Boolean = { false }, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val animate = MotionTiming.animationsEnabled()
    AnimatedContent(
        targetState = quote,
        modifier = modifier.clip(RoundedCornerShape(8.dp))
            .semantics { contentDescription = "每日一言，${quote.text}，点击换一句" }
            .pressScale(onClick),
        transitionSpec = {
            fadeIn(tween(MotionTiming.duration(240))) togetherWith
                fadeOut(tween(MotionTiming.duration(MotionTiming.pageExit)))
        },
        label = "headerQuote"
    ) { item ->
        val attribution = listOfNotNull(item.author, item.source).distinct().joinToString(" · ")
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = "「${item.text}」",
                color = colors.primary,
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                    .then(if (animate && !marqueePaused()) Modifier.basicMarquee(
                        iterations = Int.MAX_VALUE, initialDelayMillis = 1200,
                        repeatDelayMillis = 900, velocity = 26.dp
                    ) else Modifier),
                style = MaterialTheme.typography.labelMedium,
                maxLines = if (animate) 1 else 3,
                softWrap = !animate,
                overflow = if (animate) TextOverflow.Clip else TextOverflow.Ellipsis
            )
            if (attribution.isNotBlank()) {
                Text("— $attribution", color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
            }
        }
    }
}
@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 2.dp)
    )
}

/** A single hero card contains the calendar, next class and complete day agenda. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun HeroCard(
    s: HomeStats,
    netOnline: Boolean?,
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenTimetable: () -> Unit,
    onOpenExam: () -> Unit,
    onOpenNetAuth: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val now = rememberExamDisplay(s.exams).now
    val today = now.toLocalDate()
    val monday = selectedDate.minusDays((selectedDate.dayOfWeek.value - 1).toLong())
    val week = ChronoUnit.WEEKS.between(s.semesterStart, monday).toInt() + 1
    val dayName = "周" + "一二三四五六日"[selectedDate.dayOfWeek.value - 1]
    val weekLabel = if (week in 1..30) "第 $week 周 · $dayName" else dayName
    val agenda = remember(selectedDate, s.courses, s.exams) {
        homeDayAgenda(selectedDate, s.courses, s.exams)
    }
    val weekAgendas = remember(monday, s.courses, s.exams) {
        (0..6).map { homeDayAgenda(monday.plusDays(it.toLong()), s.courses, s.exams) }
    }
    val nextCourse = if (selectedDate == today) nextHomeCourse(s.courses, now) else null
    val shownNextIndex = if (nextCourse != null) agenda.courses.indexOf(nextCourse) else -1
    val todayRemaining = if (selectedDate == today && agenda.courses.isNotEmpty()) agenda.courses.count { it.date.atTime(it.start).isAfter(now) } else null
    val colors = MaterialTheme.colorScheme
    var datePicker by rememberSaveable { mutableStateOf(false) }
    if (datePicker) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(onDismissRequest = { datePicker = false },
            confirmButton = { TextButton(onClick = {
                picker.selectedDateMillis?.let { onSelectDate(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate()) }
                datePicker = false
            }, enabled = picker.selectedDateMillis != null) { Text("确定") } },
            dismissButton = { TextButton(onClick = { datePicker = false }) { Text("取消") } }) {
            DatePicker(state = picker, title = { Text("选择日期", Modifier.padding(start = 24.dp, top = 16.dp)) },
                headline = {
                    val chosen = picker.selectedDateMillis?.let { Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate() }
                    Text(chosen?.let { "${it.year}年${it.monthValue}月${it.dayOfMonth}日" } ?: "请选择日期",
                        style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 24.dp, bottom = 12.dp))
                })
        }
    }

    val heroScroll = rememberScrollState()
    var agendaExpanded by remember(selectedDate) { mutableStateOf(false) }
    LaunchedEffect(agendaExpanded, selectedDate) { if (!agendaExpanded) heroScroll.scrollTo(0) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
    val dense = compact || maxHeight < 235.dp || LocalDensity.current.fontScale > 1.2f
    val tinyHero = maxHeight < 175.dp
    Column(Modifier.fillMaxWidth().officialHeroSurface().clip(RoundedCornerShape(20.dp))
        .verticalScroll(heroScroll).padding(horizontal = if (compact) 10.dp else 14.dp,
            vertical = if (compact) 6.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).pressScale({ datePicker = true })) {
                Text("${selectedDate.year} 年 ${selectedDate.monthValue} 月 ${selectedDate.dayOfMonth} 日 ▾",
                    style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
                Text(weekLabel, color = colors.onSurface, style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold)
            }
            if (selectedDate != today) TextButton(onClick = { onSelectDate(today) }) { Text("今天") }
            Box(Modifier.clip(CircleShape).background(colors.primary.copy(alpha = .09f))
                .pressScale(onRefresh, enabled = !refreshing).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(if (refreshing) "刷新中" else "↻ 刷新", color = colors.onSurface,
                    style = MaterialTheme.typography.labelLarge)
            }
        }
        if (agendaExpanded && heroScroll.maxValue in 1 until Int.MAX_VALUE) Text("上下滑动查看完整日程",
            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(7) { offset ->
                val date = monday.plusDays(offset.toLong())
                val selected = date == selectedDate
                val entry = weekAgendas[offset]
                val hasAgenda = entry.courses.isNotEmpty() || entry.exams.isNotEmpty()
                val ink = if (selected) colors.onPrimary else colors.onSurface
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .background(if (selected) colors.primary else Color.Transparent)
                    .selectable(selected = selected, role = Role.Button, onClick = { onSelectDate(date) })
                    .semantics { contentDescription = "${date.monthValue}月${date.dayOfMonth}日，${entry.courses.size}门课程，${entry.exams.size}场考试" }
                    .heightIn(min = 40.dp).padding(vertical = if (compact) 1.dp else 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("一二三四五六日"[offset].toString(), color = ink, style = MaterialTheme.typography.labelSmall)
                    Text(date.dayOfMonth.toString(), color = ink,
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Box(Modifier.size(4.dp).background(if (hasAgenda) ink else Color.Transparent, CircleShape))
                }
            }
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).pressScale({ agendaExpanded = !agendaExpanded })
            .padding(vertical = if (dense) 3.dp else 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val dateTitle = if (selectedDate == today) "今日日程" else "${selectedDate.monthValue}月${selectedDate.dayOfMonth}日日程"
                Text(if (dense) "$dateTitle  ${agenda.courses.size}课 · ${agenda.exams.size}考" else dateTitle,
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!dense) Text("${agenda.courses.size} 门课 · ${agenda.exams.size} 场考试${todayRemaining?.let { " · 待上 $it 节" }.orEmpty()}",
                    style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(if (agendaExpanded) "收起 ▲" else "展开日程 ›", style = MaterialTheme.typography.labelMedium,
                color = colors.primary, maxLines = 1)
        }
        if (nextCourse != null) {
            val start = nextCourse.date.atTime(nextCourse.start)
            val countdown = if (java.time.Duration.between(now, start).toSeconds() < 60)
                "不到 1 分钟后" else Countdown.until(now, start)
            val timeLabel = "%02d:%02d–%02d:%02d".format(nextCourse.start.hour, nextCourse.start.minute,
                nextCourse.end.hour, nextCourse.end.minute)
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(colors.primary.copy(alpha = .09f))
                    .border(1.dp, colors.primary.copy(alpha = .14f), RoundedCornerShape(14.dp))
                    .pressScale(onOpenTimetable).padding(horizontal = 12.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (dense && !agendaExpanded) "下一节 · ${nextCourse.title}" else "下一节课", color = colors.primary, style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(countdown, color = colors.primary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
                if (!dense || agendaExpanded) Text(nextCourse.title, color = colors.onSurface, style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold, maxLines = if (dense) 1 else 2, overflow = TextOverflow.Ellipsis)
                val dateText = if (nextCourse.date == today) "" else "%d月%d日".format(nextCourse.date.monthValue, nextCourse.date.dayOfMonth)
                if (!tinyHero || agendaExpanded) Text(listOf(dateText, timeLabel, nextCourse.sectionLabel, nextCourse.location).filter { it.isNotBlank() }.joinToString(" · "),
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                    maxLines = if (dense && !agendaExpanded) 1 else 2, overflow = TextOverflow.Ellipsis)
            }
        }
        // Expand in place, still within the same height-limited hero; all courses/exams remain reachable by scrolling.
        if (agendaExpanded) {
        HorizontalDivider(color = colors.outlineVariant.copy(alpha = .48f))
        if (agenda.courses.isEmpty()) {
            HeroLine("课程", if (s.hasCourseData) "当天没有课程" else "尚未导入课表", "", onOpenTimetable)
        } else agenda.courses.filterIndexed { index, _ -> index != shownNextIndex }.forEachIndexed { index, course ->
            if (index > 0) HorizontalDivider(color = colors.outlineVariant.copy(alpha = .48f))
            HeroCourseTimelineRow(course, false, onOpenTimetable)
        }
        if (agenda.exams.isEmpty()) {
            HeroLine("考试", if (s.hasExamData) "当天无考试" else "暂无考试记录", "", onOpenExam)
        } else agenda.exams.forEachIndexed { index, exam ->
            if (index > 0) HorizontalDivider(color = colors.outlineVariant.copy(alpha = .48f))
            val countdown = exam.window()?.start?.takeIf { selectedDate == today && it.isAfter(now) }?.let { Countdown.until(now, it) }.orEmpty()
            // The selected date is already shown in the calendar. Omit only its exact
            // repeated date prefix for recognized same-day exams; keep other text intact.
            val window = exam.window()
            val displayTime = if (window != null && window.start.toLocalDate() == selectedDate &&
                (window.end == null || window.end.toLocalDate() == selectedDate)) {
                exam.time.removePrefix(selectedDate.toString()).trimStart()
            } else exam.time
            val info = listOf(displayTime, exam.place, exam.seat.takeIf { it.isNotBlank() }?.let { "座位 $it" }.orEmpty(), countdown)
                .filter { it.isNotBlank() }.joinToString(" · ")
            HeroLine("考试", exam.name.ifBlank { "未命名考试" }, info, onOpenExam)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HeroStatChip(if (selectedDate == today) "今日" else "所选日", "${agenda.courses.size} 门课", onClick = onOpenTimetable)
            HeroStatChip("校园网", when (netOnline) { true -> "已认证"; false -> "未认证"; null -> "点击认证" },
                valueColor = if (netOnline == false) colors.error else colors.onSurface, onClick = onOpenNetAuth)
            if (s.syncDays != null && s.syncDays >= 7) HeroStatChip("课表", "${s.syncDays} 天前")
        }
        } else if (!dense) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).pressScale(onOpenNetAuth),
                verticalAlignment = Alignment.CenterVertically) {
                Text("校园网 · ${when (netOnline) { true -> "已认证"; false -> "未认证"; null -> "点击认证" }}",
                    color = if (netOnline == false) colors.error else colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), maxLines = 1)
                if (s.syncDays != null && s.syncDays >= 7) Text("课表 ${s.syncDays} 天前", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
        }
    }
    }
}

/** Clear daily timeline: clock, quiet accent indicator, title and actual classroom. */
@Composable
private fun HeroCourseTimelineRow(course: Occurrence, next: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).pressScale(onClick)
            .heightIn(min = 48.dp).padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.width(48.dp)) {
            Text("%02d:%02d".format(course.start.hour, course.start.minute),
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                color = colors.onSurface)
            Text("%02d:%02d".format(course.end.hour, course.end.minute),
                style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
        Box(Modifier.width(3.dp).height(27.dp).clip(RoundedCornerShape(2.dp))
            .background(colors.primary.copy(alpha = if (next) .95f else .50f)))
        Column(Modifier.weight(1f).padding(horizontal = 7.dp)) {
            Text(course.title, color = colors.onSurface, style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val info = listOf(course.sectionLabel, course.location).filter { it.isNotBlank() }.joinToString(" · ")
            if (info.isNotBlank()) Text(info, color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (next) Text("下一节", color = colors.primary, style = MaterialTheme.typography.labelSmall)
        else Text("›", color = colors.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun HeroStatChip(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface, onClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.clip(CircleShape).background(colors.primary.copy(alpha = .09f))
        .then(if (onClick != null) Modifier.pressScale(onClick) else Modifier)
        .padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.width(5.dp))
        Text(value, color = valueColor, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

/** 提醒设置：默认折叠；标题右侧提供一键取消全部提醒。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReminderSettingsCard(studyTasks: List<com.qzc.campuslife.data.StudyTask> = rememberStudyTasks()) {
    val ctx = LocalContext.current
    val prefs = remember { IcsStore.prefs(ctx) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var classOn by remember { mutableStateOf(prefs.getBoolean(ReminderCenter.KEY_CLASS, false)) }
    var examOn by remember { mutableStateOf(prefs.getBoolean(ReminderCenter.KEY_EXAM, false)) }
    var netOn by remember { mutableStateOf(prefs.getBoolean(ReminderCenter.KEY_NET, false)) }
    var classMins by remember { mutableStateOf(ReminderCenter.selectedMins(ctx)) }
    var examDays by remember { mutableStateOf(ReminderCenter.selectedExamDays(ctx)) }
    val headerInteraction = remember { MutableInteractionSource() }
    val headerPressed by headerInteraction.collectIsPressedAsState()
    val headerTint by animateFloatAsState(
        targetValue = if (headerPressed) 0.065f else 0f,
        animationSpec = tween(MotionTiming.duration(120)),
        label = "reminderHeaderPress"
    )
    val cancelInteraction = remember { MutableInteractionSource() }
    val cancelPressed by cancelInteraction.collectIsPressedAsState()
    val cancelTint by animateFloatAsState(
        targetValue = if (cancelPressed) 0.10f else 0f,
        animationSpec = tween(MotionTiming.duration(120)),
        label = "cancelReminderPress"
    )

    /** 一键取消后把界面状态同步回 prefs */
    fun syncFromPrefs() {
        classOn = prefs.getBoolean(ReminderCenter.KEY_CLASS, false)
        examOn = prefs.getBoolean(ReminderCenter.KEY_EXAM, false)
        netOn = prefs.getBoolean(ReminderCenter.KEY_NET, false)
        classMins = ReminderCenter.selectedMins(ctx)
        examDays = ReminderCenter.selectedExamDays(ctx)
    }

    val studyCount = studyTasks.count { !it.completed && it.remindMinutes != null }
    val activeCount = listOf(classOn, examOn, netOn, studyCount > 0).count { it }
    val summary = when {
        activeCount == 0 -> "已全部关闭 · 点开设置提示时间"
        else -> buildString {
            append("已开启 $activeCount 项")
            if (studyCount > 0) append(" · 待办 " + studyCount + " 项")
            if (classOn && classMins.isNotEmpty()) append(" · 课前 ${classMins.joinToString("/")} 分")
            if (examOn && examDays.isNotEmpty())
                append(" · 考试 ${examDays.joinToString("/") { if (it == 0L) "当天" else "${it}天" }}")
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) { ctx.feedback(Touch.Error); Toast.makeText(ctx, "没给通知权限，提醒不会弹出", Toast.LENGTH_LONG).show() }
        else ReminderCenter.reschedule(ctx)
    }

    fun ensurePermissions() {
        if (!ReminderCenter.hasPermission(ctx)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (!ReminderCenter.canScheduleExact(ctx) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                ctx.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    @Composable
    fun switchRow(title: String, desc: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = { ctx.feedback(Touch.Select); onChecked(it) })
        }
    }

    CampusCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = headerTint))
                        .clickable(
                            interactionSource = headerInteraction,
                            indication = null
                        ) { expanded = !expanded }
                        .padding(vertical = 4.dp)
                ) {
                    Text("提醒", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.error.copy(alpha = cancelTint))
                        .clickable(
                            interactionSource = cancelInteraction,
                            indication = null,
                            role = Role.Button
                        ) {
                        val n = ReminderCenter.cancelEverything(ctx)
                        syncFromPrefs()
                        Toast.makeText(ctx, "已取消全部提醒${if (n > 0) "（$n 个）" else ""}", Toast.LENGTH_SHORT).show()
                    }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        "一键取消全部",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(MotionTiming.duration(180))) +
                        fadeIn(tween(MotionTiming.duration(140))),
                exit = shrinkVertically(tween(MotionTiming.duration(150))) +
                        fadeOut(tween(MotionTiming.duration(100)))
            ) {
                Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    Text(
                        "默认全部关闭；勾几个提示时间就提前几次提醒",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 18.dp, bottom = 4.dp)
                    )
                    switchRow("课前提醒", "按下面选的提前时间提醒，课名 + 地点", classOn) { on ->
                        classOn = on
                        prefs.edit().putBoolean(ReminderCenter.KEY_CLASS, on).apply()
                        if (on && classMins.isEmpty()) {
                            ReminderCenter.toggleMin(ctx, 10)
                            classMins = ReminderCenter.selectedMins(ctx)
                        }
                        if (on) ensurePermissions()
                        ReminderCenter.reschedule(ctx)
                    }
                    Text(
                        "提示时间（可多选）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 18.dp, top = 2.dp, bottom = 4.dp)
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ReminderCenter.CLASS_LEAD_MINS.forEach { m ->
                            val selected = m in classMins
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    ctx.feedback(Touch.Select)
                                    ReminderCenter.toggleMin(ctx, m)
                                    classMins = ReminderCenter.selectedMins(ctx)
                                    if (!selected) ensurePermissions()
                                },
                                label = { Text("提前 $m 分钟") }
                            )
                        }
                    }
                    switchRow("考试提醒", "按下面选的提前时间提醒，含地点", examOn) { on ->
                        examOn = on
                        prefs.edit().putBoolean(ReminderCenter.KEY_EXAM, on).apply()
                        if (on && examDays.isEmpty()) {
                            ReminderCenter.toggleExamDay(ctx, 1L)
                            examDays = ReminderCenter.selectedExamDays(ctx)
                        }
                        if (on) ensurePermissions()
                        ReminderCenter.reschedule(ctx)
                    }
                    Text(
                        "提示时间（可多选）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 18.dp, top = 6.dp, bottom = 4.dp)
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ReminderCenter.EXAM_LEAD_DAYS.forEach { d ->
                            val selected = d in examDays
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    ctx.feedback(Touch.Select)
                                    ReminderCenter.toggleExamDay(ctx, d)
                                    examDays = ReminderCenter.selectedExamDays(ctx)
                                    if (!selected) ensurePermissions()
                                },
                                label = { Text(if (d == 0L) "考试当天" else "提前 $d 天") }
                            )
                        }
                    }
                    switchRow("校园网未认证", "在教学区连上 Wi-Fi 但认证失败时提醒", netOn) { on ->
                        netOn = on
                        prefs.edit().putBoolean(ReminderCenter.KEY_NET, on).apply()
                        if (on) ensurePermissions()
                        ReminderCenter.reschedule(ctx)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickTile(
    e: HomeEntry,
    modifier: Modifier = Modifier,
    onClick: (Rect?) -> Unit,
    onLongClick: () -> Unit = {},
    compact: Boolean = false
) {
    val label = when (e.route) {
        "parcel" -> "取件码"
        "alipay" -> "付款码"
        "exam" -> "考试"
        else -> e.title
    }
    val position = remember { object { var coordinates: LayoutCoordinates? = null } }
    DawnServiceCard(
        route = e.route, title = label, subtitle = e.subtitle, compact = compact,
        modifier = modifier.onGloballyPositioned { position.coordinates = it },
        onClick = { onClick(position.coordinates?.takeIf { it.isAttached }?.boundsInRoot()) }, onLongClick = onLongClick
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LiteRow(e: HomeEntry, onClick: () -> Unit, onLongClick: () -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .pressScaleCombined(onClick, onLongClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CampusMark(e.route, Modifier.size(24.dp), bare = true)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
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
 * 自定义首页：勾选 = 放「常用」大卡（最多 6 个，拖动把手调顺序）；
 * 不勾的进「一点就走」，点右边的眼睛可以彻底隐藏。
 */
@Composable
private fun QuickEditDialog(
    selected: List<String>,
    hidden: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>, List<String>) -> Unit
) {
    val ctx = LocalContext.current
    var draft by remember {
        mutableStateOf(selected.filter { id -> allFeatures.any { it.route == id } })
    }
    var hiddenDraft by remember {
        mutableStateOf(hidden.filter { id -> allFeatures.any { it.route == id } })
    }
    var dragging by remember { mutableStateOf<String?>(null) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    var rowPx by remember { mutableFloatStateOf(1f) }
    // 已选中的按 draft 顺序排在最前（拖动才看得到效果），没选中的按固定顺序排在后面
    val rows = draft.mapNotNull { id -> allFeatures.firstOrNull { it.route == id } } +
            allFeatures.filter { it.route !in draft }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义首页") },
        text = {
            LazyColumn(Modifier.heightIn(max = 440.dp)) {
                item {
                    Text("最多选 6 个常用入口。拖动把手调整顺序，点眼睛可隐藏其余入口。",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                }
                items(rows, key = { it.route }) { f ->
                    val idx = draft.indexOf(f.route)
                    val checked = idx >= 0
                    val hiddenRow = hiddenDraft.contains(f.route)
                    val isDragging = dragging == f.route
                    val rowColor by animateColorAsState(
                        if (isDragging) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        tween(MotionTiming.duration(150)), label = "dragSurface"
                    )
                    Row(
                        Modifier
                            .fillMaxWidth().heightIn(min = 48.dp).onSizeChanged { if (checked) rowPx = it.height.toFloat() }
                            .animateItem(fadeInSpec = null, placementSpec = tween(MotionTiming.duration(180)), fadeOutSpec = null)
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer { translationY = if (isDragging) dragDy else 0f }
                            .clip(RoundedCornerShape(12.dp))
                            .background(rowColor)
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
                        CampusMark(f.route,Modifier.size(30.dp))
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
                ctx.feedback(Touch.Success)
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
    val ctx = LocalContext.current
    val start by rememberUpdatedState(onStart)
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onEnd)
    val cancel by rememberUpdatedState(onCancel)
    Box(
        Modifier
            .size(48.dp).semantics { contentDescription = "拖动排序" }.padding(5.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { ctx.feedback(Touch.Select); start() },
                    onDragEnd = { ctx.feedback(Touch.Select); end() },
                    onDragCancel = { cancel() },
                    onDrag = { change, amount ->
                        change.consume()
                        drag(amount.y)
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
private fun FeaturePage(title: String, onBack: () -> Unit, showBack: Boolean = true,
    scrollProgress: (() -> Float)? = null, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(top = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding())) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showBack) {
                Box(Modifier.size(48.dp).clip(MaterialTheme.shapes.small).pressScale(onBack),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "返回",
                        tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                }
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
        // The page title sits on the same continuous background, without a hard separator line.
        Spacer(Modifier.height(2.dp))
        Box(Modifier.weight(1f)) {
            content()
            if (scrollProgress != null) FeatureHeaderFeather(scrollProgress, Modifier.align(Alignment.TopCenter))
        }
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
        items(parcelEntries, key = { it.name }) { entry ->
            CampusCard(Modifier.fillMaxWidth()) {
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
            ParcelMemoCard()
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

/** 手动抄录取件码：不抓动态码，只在本机保存并在到期当天提醒 */
@Composable
private fun ParcelMemoCard() {
    val ctx = LocalContext.current
    var memos by remember { mutableStateOf(ParcelMemoStore.load(ctx)) }
    var code by remember { mutableStateOf("") }
    var cabinet by remember { mutableStateOf("") }
    var expires by remember { mutableStateOf("") }

    CampusCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("手动记一条取件码", style = MaterialTheme.typography.titleMedium)
            Text(
                "不抓动态身份码；自己抄下来存本机，填了到期日期会在当天 10:00 提醒一次。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("取件码") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = cabinet, onValueChange = { cabinet = it }, label = { Text("柜号 / 驿站（可不填）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = expires, onValueChange = { expires = it }, label = { Text("到期日 2026-12-30（可不填）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(onClick = {
                if (code.isBlank() && cabinet.isBlank()) return@Button
                val parsed = expires.trim().takeIf { it.isNotBlank() }
                if (parsed != null && runCatching { LocalDate.parse(parsed) }.getOrNull() == null) {
                    Toast.makeText(ctx, "到期日格式：2026-12-30", Toast.LENGTH_SHORT).show()
                    return@Button
                }
                ParcelMemoStore.add(ctx, code, cabinet, parsed.orEmpty(), "")
                memos = ParcelMemoStore.load(ctx)
                code = ""; cabinet = ""; expires = ""
                Toast.makeText(ctx, "已记下，只存在本机", Toast.LENGTH_SHORT).show()
            }) { Text("记下") }

            memos.forEach { m ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            listOfNotNull(m.code.ifBlank { null }, m.cabinet.ifBlank { null }).joinToString(" · ")
                                .ifBlank { "（未填）" },
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (m.expiresOn.isNotBlank()) {
                            Text("到期 ${m.expiresOn}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    TextButton(onClick = {
                        ParcelMemoStore.remove(ctx, m.id)
                        memos = ParcelMemoStore.load(ctx)
                    }) { Text("删") }
                }
            }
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


