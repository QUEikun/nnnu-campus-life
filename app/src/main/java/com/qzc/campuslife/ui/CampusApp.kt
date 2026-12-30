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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.layout.onSizeChanged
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import com.qzc.campuslife.ui.CampusButton as Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.qzc.campuslife.ui.CampusOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.zIndex
import androidx.compose.runtime.mutableFloatStateOf
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.qzc.campuslife.LockGate
import com.qzc.campuslife.R
import com.qzc.campuslife.data.CampusNetAuth
import com.qzc.campuslife.data.Countdown
import com.qzc.campuslife.data.DataHooks
import com.qzc.campuslife.data.EduStore
import com.qzc.campuslife.data.ExamItem
import com.qzc.campuslife.data.countdown
import com.qzc.campuslife.data.homeExam
import com.qzc.campuslife.data.ExamStore
import com.qzc.campuslife.data.IcsParser
import com.qzc.campuslife.data.IcsStore
import com.qzc.campuslife.data.ParcelMemoStore
import com.qzc.campuslife.data.CampusQuote
import com.qzc.campuslife.data.QuoteStore
import com.qzc.campuslife.data.ReminderCenter
import com.qzc.campuslife.widget.CampusWidgets
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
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
    // 背景铺满整窗（连状态栏、导航条区域一起），内容再按 safeDrawing 内缩，避免边上一道色差
    CampusBackground {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            LockGate(lockEnabled) {
            var route by rememberSaveable { mutableStateOf("home") }
            var parcelTarget by remember { mutableStateOf<String?>(null) }
            /** 「两个都刷新」时，第一项抓完后自动接第二个登录页 */
            var pendingRefresh by remember { mutableStateOf<String?>(null) }
            var fromProfile by rememberSaveable { mutableStateOf(false) }
            fun returnToParent() {
                route = if (fromProfile) "profile" else "home"
                fromProfile = false
            }
            BackHandler(enabled = route != "home") {
                pendingRefresh = null
                returnToParent()
            }

            // 桌面小部件 / 长按快捷方式带进来的动作，解锁后执行一次
            LaunchedEffect(quickAction) {
                val act = quickAction ?: return@LaunchedEffect
                fromProfile = false
                pendingRefresh = null
                when {
                    act == "hot" -> if (hotWaterReady(ctx)) openHotWater(ctx) else route = "hotconf"
                    act == "alipay" -> openAlipayPay(ctx)
                    act == "parcel" -> route = "parcel"
                    act.startsWith("parcel:") -> {
                        parcelTarget = act.removePrefix("parcel:")
                        route = "parcel"
                    }
                    act == "timetable" -> route = "timetable"
                    act == "refresh_timetable" -> route = "timetable_login"
                    act == "exam" -> route = "exam"
                    act == "refresh_exam" -> route = "exam_login"
                    act == "netauth" -> route = "netauth"
                    act == "info" -> route = "info"
                }
                onQuickActionConsumed()
            }

            // Keep the last snapshot while the returning page refreshes, including after an import.
            var homeSnapshot by remember { mutableStateOf<HomeStats?>(null) }
            LaunchedEffect(route, refreshTick) {
                if (route == "home") homeSnapshot = withContext(Dispatchers.Default) { homeStats(ctx) }
            }
            val showBottomBar = route in listOf("home", "timetable", "exam", "profile") && !fromProfile
            val backdrop = rememberGlassBackdrop()
            Box(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = route,
                modifier = Modifier.fillMaxSize()
                    .recordGlassBackdrop(backdrop, showBottomBar && route == "home")
                    .padding(bottom = if (showBottomBar && route != "home") 82.dp else 0.dp),
                transitionSpec = {
                    fadeIn(tween(MotionTiming.duration(MotionTiming.pageEnter))) togetherWith
                        fadeOut(tween(MotionTiming.duration(MotionTiming.pageExit)))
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
                    onOpen = { route = it },
                    onRefreshBoth = {
                        pendingRefresh = "exam_login"
                        route = "timetable_login"
                    }
                )
                "profile" -> FeaturePage("我的", { route = "home" }, showBack = false) {
                    ProfileScreen(lockEnabled, { on ->
                        lockEnabled = on
                        prefs.edit().putBoolean("lock_enabled", on).apply()
                    },refreshTick) { next -> fromProfile = true; route = next }
                }
                "parcel" -> FeaturePage("快递取件码", { route = "home" }) {
                    ParcelScreen(autoOpen = parcelTarget) { parcelTarget = null }
                }
                "timetable", "timetable_login" -> FeaturePage("课表", {
                    pendingRefresh = null
                    returnToParent()
                }, showBack = target != "timetable" || fromProfile) {
                    TimetableScreen(
                        autoOpenLogin = target == "timetable_login",
                        onLoginFinished = { ok ->
                            val next = pendingRefresh
                            pendingRefresh = null
                            if (ok && next != null) route = next
                        }
                    )
                }
                "exam", "exam_login" -> FeaturePage("考试报名", {
                    pendingRefresh = null
                    returnToParent()
                }, showBack = target != "exam" || fromProfile) {
                    ExamScreen(
                        autoOpenLogin = target == "exam_login",
                        onLoginFinished = { ok ->
                            val next = pendingRefresh
                            pendingRefresh = null
                            if (ok && next != null) route = next
                            else if (ok && next == null) {
                                Toast.makeText(ctx, "考试安排已刷新", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
                "netauth" -> FeaturePage("校园网", { returnToParent() }) { NetAuthScreen() }
                "info" -> FeaturePage("校历与速查", { route = "home" }) { CampusInfoScreen() }
                "hotconf" -> FeaturePage("热水小程序", { returnToParent() }) {
                    HotWaterConfigScreen(onBack = { returnToParent() })
                }
                else -> HomeScreen(lockEnabled, homeSnapshot, {}, { route = it }, {})
                }
            }
            if (showBottomBar) {
                CampusBottomBar(
                    selectedRoute = route,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                        .widthIn(max = 460.dp).fillMaxWidth()
                        .floatingGlass(backdrop, sample = route == "home")
                ) { next ->
                    if (route != next) {
                        pendingRefresh = null
                        parcelTarget = null
                        fromProfile = false
                        route = next
                    }
                }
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
    BoxWithConstraints(modifier.padding(5.dp).heightIn(min = 58.dp)) {
        val cell = maxWidth / tabs.size
        val lensX by animateDpAsState(
            targetValue = cell * index,
            animationSpec = if (MotionTiming.animationsEnabled())
                spring(dampingRatio = .77f, stiffness = 420f) else tween(0),
            label = "glassLens"
        )
        Box(Modifier.offset(x = lensX).width(cell).height(58.dp).padding(horizontal = 2.dp)
            .clip(RoundedCornerShape(29.dp))
            .background(colors.primaryContainer.copy(alpha = .76f))
            .border(1.dp, colors.primary.copy(alpha = .13f), RoundedCornerShape(29.dp)))
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            tabs.forEach { (route, label) ->
                val selected = route == selectedRoute
                val ink by animateColorAsState(
                    if (selected) colors.primary else colors.onSurfaceVariant,
                    animationSpec = tween(MotionTiming.duration(180)), label = "glassTabInk"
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
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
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
    HomeEntry("info", "校历与速查", "教学周 · 常用网址")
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
    val weekLine: String,
    val todayCount: Int,
    val firstClass: String,
    val nextClass: String,
    val nextClassCountdown: String,
    val exams: List<ExamItem>,
    val syncDays: Long?
)

private fun homeStats(ctx: Context): HomeStats {
    val prefs = IcsStore.prefs(ctx)
    val today = LocalDate.now()
    val now = LocalDateTime.now()
    val hour = now.hour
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
    val week = start?.let { ChronoUnit.WEEKS.between(it, today).toInt() + 1 }
    val dayName = when (today.dayOfWeek.value) {
        1 -> "周一"; 2 -> "周二"; 3 -> "周三"; 4 -> "周四"; 5 -> "周五"; 6 -> "周六"; else -> "周日"
    }
    val weekLine = if (week != null && week in 1..30) "第 $week 周 · $dayName" else dayName

    val all = runCatching {
        if (start == null) emptyList()
        else IcsParser.parse(IcsStore.loadIcs(ctx), start) + EduStore.occurrences(ctx, start)
    }.getOrDefault(emptyList())
    val todays = all.filter { it.date == today }
        .distinctBy { it.title to it.start }
        .sortedBy { it.start }
    val first = todays.firstOrNull()?.let {
        String.format("%02d:%02d", it.start.hour, it.start.minute) + " " + it.title
    } ?: "今天没课"

    val upcoming = all.filter { it.date.atTime(it.start).isAfter(now) }
        .minByOrNull { it.date.atTime(it.start) }
    val nextClassCountdown = upcoming?.let { Countdown.until(now, it.date.atTime(it.start)) } ?: ""
    val nextClass = upcoming?.let { c ->
        val dayPrefix = if (c.date != today) {
            when (c.date.dayOfWeek.value) {
                1 -> "周一"; 2 -> "周二"; 3 -> "周三"; 4 -> "周四"
                5 -> "周五"; 6 -> "周六"; else -> "周日"
            } + " "
        } else ""
        val place = c.location.ifBlank { "地点见课表" }
        "$dayPrefix${"%02d:%02d".format(c.start.hour, c.start.minute)} ${c.title} · $place"
    } ?: "暂无后续课程"

    val exams = ExamStore.load(ctx)
    val syncDays = DataHooks.daysSince(maxOf(EduStore.lastUpdated(ctx), IcsStore.lastIcsUpdated(ctx)))

    return HomeStats(
        greeting = greeting,
        weekLine = weekLine,
        todayCount = todays.size,
        firstClass = first,
        nextClass = nextClass,
        nextClassCountdown = nextClassCountdown,
        exams = exams,
        syncDays = syncDays
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeScreen(
    lockEnabled: Boolean,
    stats: HomeStats?,
    onLockChange: (Boolean) -> Unit,
    onOpen: (String) -> Unit,
    onRefreshBoth: () -> Unit,
    bottomInset: androidx.compose.ui.unit.Dp = 0.dp
) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var netOnline by remember { mutableStateOf<Boolean?>(null) }
    val probeExec = remember { Executors.newSingleThreadExecutor() }

    fun refresh() {
        probeExec.execute {
            // 没连 Wi-Fi 时不显示「校园网未认证」，避免移动数据下误报
            val st = runCatching { CampusNetAuth.probe(ctx) }.getOrNull()
            netOnline = if (st?.onWifi == true) st.online else null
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
    var showRefresh by remember { mutableStateOf(false) }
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
    val open: (String) -> Unit = { route ->
        when (route) {
            "hot" -> if (hotWaterReady(ctx)) openHotWater(ctx) else onOpen("hotconf")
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

    if (showRefresh) {
        AlertDialog(
            onDismissRequest = { showRefresh = false },
            title = { Text("刷新校内数据") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "复用已保存的教务账号登录一次（验证码需自己输），抓回最新课表或考试安排。" +
                                "选「两个都刷新」会先刷课表，成功后再接着刷考试。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    // 三个刷新入口统一竖排成一列，不再分散在正文和底部按钮行
                    OutlinedButton(
                        onClick = { showRefresh = false; onOpen("timetable_login") },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("刷新课表") }
                    OutlinedButton(
                        onClick = { showRefresh = false; onOpen("exam_login") },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("刷新考试") }
                    Button(
                        onClick = { showRefresh = false; onRefreshBoth() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("刷新课表和考试") }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRefresh = false }) { Text("取消") }
            }
        )
    }

    val scroll = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = scroll,
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
            contentPadding = PaddingValues(bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "校园生活",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.width(8.dp))

                        }
                        Text(
                            stats?.let { it.greeting + " · 南宁师范大学" } ?: "南宁师范大学",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Avatar(avatarId(IcsStore.prefs(ctx)), Modifier.size(48.dp).clip(CircleShape)
                        .semantics { contentDescription = "我的" }.pressScale({ onOpen("profile") }))
                }
            }

            item {
                if (stats == null) {
                    Box(Modifier.fillMaxWidth().height(144.dp).campusSurface(primary = true), contentAlignment = Alignment.Center) {
                        Text("正在读取周历…", color = MaterialTheme.colorScheme.onSurface)
                    }
                } else HeroCard(
                    stats,
                    netOnline,
                    onRefresh = { showRefresh = true },
                    onOpenTimetable = { onOpen("timetable") },
                    onOpenExam = { onOpen("exam") },
                    onOpenNetAuth = { onOpen("netauth") },
                    modifier = Modifier
                )
            }

            item {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel("常用服务")
                    Spacer(Modifier.weight(1f))
                    Text(
                        "自定义",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .pressScale({ editing = true })
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            item {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    quick.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { e ->
                                QuickTile(e, Modifier.weight(1f),
                                    onClick = { open(e.route) }, onLongClick = { editing = true })
                            }
                            repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }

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

            item {
                Row(Modifier.fillMaxWidth().campusSurface().padding(14.dp), verticalAlignment = Alignment.Top) {
                    Text("每日一言", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, end = 12.dp))
                    Box(Modifier.weight(1f)) {
                        AnimatedContent(
                            targetState = quote,
                            transitionSpec = {
                                fadeIn(tween(MotionTiming.duration(300))) togetherWith
                                        fadeOut(tween(MotionTiming.duration(MotionTiming.pageExit)))
                            },
                            label = "quote"
                        ) { item ->
                            Column(
                                Modifier
                                    .clip(RoundedCornerShape(12.dp))

                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { refreshQuote(force = true) }
                                    .padding(top = 4.dp, end = 8.dp, bottom = 2.dp)
                            ) {
                                Text(
                                    item.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val attribution = listOfNotNull(item.author, item.source).distinct().joinToString(" · ")
                                if (attribution.isNotBlank()) {
                                    Text(
                                        "— $attribution",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { ReminderSettingsCard() }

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

/** Date card, agenda card and two campus status cards: clear hierarchy without ornamental gradients. */
@Composable
private fun HeroCard(
    s: HomeStats,
    netOnline: Boolean?,
    onRefresh: () -> Unit,
    onOpenTimetable: () -> Unit,
    onOpenExam: () -> Unit,
    onOpenNetAuth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val display = rememberExamDisplay(s.exams)
    val exam = display.rows.homeExam(display.now)
    val today = display.now.toLocalDate()
    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.fillMaxWidth().campusSurface(primary = true).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.weekLine, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    Text("${today.monthValue}月${today.dayOfMonth}日",
                        fontSize = 27.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                }
                TextButton(onClick = onRefresh) { Text("刷新") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(7) { offset ->
                    val date = monday.plusDays(offset.toLong())
                    val selected = date == today
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(if (selected) colors.primaryContainer else Color.Transparent)
                        .padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("一二三四五六日"[offset].toString(),
                            color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall)
                        Spacer(Modifier.height(3.dp))
                        Text(date.dayOfMonth.toString(),
                            color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }
        CampusCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text("今日日程", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 4.dp))
                HeroLine("下一节", s.nextClass, s.nextClassCountdown, onOpenTimetable)
                HorizontalDivider(color = colors.outlineVariant.copy(alpha = .7f))
                HeroLine("考试", exam?.item?.name?.ifBlank { "未命名考试" } ?: "近期无考试",
                    exam?.countdown(display.now).orEmpty(), onOpenExam)
                if (s.syncDays != null && s.syncDays >= 7) {
                    Text("课表 · ${s.syncDays} 天前同步", color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).campusSurface().pressScale(onOpenTimetable).padding(12.dp)) {
                Text("今日课程", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Text("${s.todayCount} 节  ·  ${s.firstClass}", style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Column(Modifier.weight(1f).campusSurface().pressScale(onOpenNetAuth).padding(12.dp)) {
                Text("校园网", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Text(when (netOnline) { true -> "已认证"; false -> "未认证"; null -> "点击认证" },
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                    color = if (netOnline == false) colors.error else colors.primary)
            }
        }
    }
}

/** 提醒设置：默认折叠；标题右侧提供一键取消全部提醒。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReminderSettingsCard() {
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

    val activeCount = listOf(classOn, examOn, netOn).count { it }
    val summary = when {
        activeCount == 0 -> "已全部关闭 · 点开设置提示时间"
        else -> buildString {
            append("已开启 $activeCount 项")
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
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    val label = when (e.route) {
        "parcel" -> "取件码"
        "alipay" -> "付款码"
        "exam" -> "考试"
        else -> e.title
    }
    Row(modifier.heightIn(min = 72.dp).campusSurface()
        .pressScaleCombined(onClick, onLongClick).padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        CampusMark(e.route, Modifier.size(38.dp))
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(e.subtitle, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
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
private fun FeaturePage(title: String, onBack: () -> Unit, showBack: Boolean = true, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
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
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Box(Modifier.weight(1f)) { content() }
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


