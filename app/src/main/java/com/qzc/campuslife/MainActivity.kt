package com.qzc.campuslife

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.graphics.Typeface
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.runtime.CompositionLocalProvider
import com.qzc.campuslife.ui.Touch
import com.qzc.campuslife.ui.feedback
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import com.qzc.campuslife.ui.CampusButton as Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.qzc.campuslife.data.CampusNetAuth
import com.qzc.campuslife.data.ReminderCenter
import com.qzc.campuslife.data.SecretBox
import com.qzc.campuslife.ui.CampusApp
import com.qzc.campuslife.ui.LocalGlobalGlassEnabled
import com.qzc.campuslife.ui.rememberGlobalGlassEnabled
import com.qzc.campuslife.ui.withGlobalGlassContainers
import java.util.concurrent.Executors
import android.os.Handler
import android.os.Looper

class MainActivity : ComponentActivity() {

    private val refreshRatePolicy = RefreshRatePolicy(this)

    /** 桌面小部件 / 长按快捷方式带进来的动作：hot / alipay / parcel / timetable */
    private var quickAction by mutableStateOf<String?>(null)

    /** 每次冷启动 / 回前台 / 收到新 Intent 都自增，驱动 Compose 侧重新读一遍本机数据 */
    private var refreshTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        // 白色背景 + 深色图标，否则状态栏的时间和电量在浅色界面上看不见
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        super.onCreate(savedInstanceState)
        quickAction = intent?.getStringExtra("do")
        // Remove the legacy private QR file from installations upgraded from v0.46.
        runCatching { java.io.File(filesDir, "wxpay_code.img").delete() }
        SecretBox.init(this)
        com.qzc.campuslife.data.initEduSecurityPolicy(this)
        ReminderCenter.ensureChannel(this)
        ReminderCenter.ensureDefaults(this)
        ensureLockDefault(this)
        pushShortcuts()
        registerNetWatch()
        // 仅 debug 包允许 chrome://inspect 连进 WebView；公开包不能把教务页面暴露出去
        if (BuildConfig.DEBUG) {
            android.webkit.WebView.setWebContentsDebuggingEnabled(true)
        }
        com.qzc.campuslife.ui.MotionTiming.configure(this)
        setContent {
            CampusTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    CampusApp(
                        quickAction = quickAction,
                        refreshTick = refreshTick,
                        onQuickActionConsumed = { quickAction = null }
                    )
                }
            }
        }
    }

    /**
     * 桌面长按图标的快捷方式，走 Android 原生 App Shortcuts（ShortcutManagerCompat），
     * 所有 Android 7.1+ 的桌面都认这套，不依赖某个厂商的定制桌面。
     * - 数量取系统上限（原生 / MIUI 常见 4~5 个），多出来的自动丢掉，不会报错
     * - 每次整体 [setDynamicShortcuts] 提交，旧残留被替换，顺序稳定
     * - 图标是按屏幕密度渲染的校园主题位图，各桌面都能显示（静态 xml 里没图标的项
     *   会被 MIUI 之类直接过滤，所以不用静态项）
     * - 系统限流或不支持时静默跳过，下次回到前台再试
     */
    private fun pushShortcuts() {
        runCatching {
            if (androidx.core.content.pm.ShortcutManagerCompat.isRateLimitingActive(this)) return
            val max = androidx.core.content.pm.ShortcutManagerCompat
                .getMaxShortcutCountPerActivity(this)
            if (max <= 0) return
            val all = listOf(
                Triple("parcel", "取件码", "取"),
                Triple("timetable", "课表", "课"),
                Triple("exam", "考试安排", "考"),
                Triple("netauth", "校园网", "网"),
                Triple("hot", "热水澡", "热"),
                Triple("alipay", "支付宝码", "付"),
                Triple("info", "校历速查", "历")
            )
            // 跟首页「常用」保持一致：先按用户自定义顺序，缺的按默认顺序补
            val quick = getSharedPreferences("campus", MODE_PRIVATE)
                .getString("home_quick", null)
                ?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
                ?: emptyList()
            val ordered = quick.mapNotNull { id -> all.firstOrNull { it.first == id } } +
                all.filter { it.first !in quick }
            val list = ordered.take(max).mapIndexed { index, (route, title, glyph) ->
                androidx.core.content.pm.ShortcutInfoCompat.Builder(this, route)
                    .setShortLabel(title)
                    .setLongLabel(title)
                    .setRank(index)
                    .setIcon(
                        androidx.core.graphics.drawable.IconCompat
                            .createWithBitmap(shortcutIcon(glyph))
                    )
                    .setIntent(
                        Intent(Intent.ACTION_VIEW)
                            .setClass(this, MainActivity::class.java)
                            .putExtra("do", route)
                    )
                    .build()
            }
            runCatching {
                androidx.core.content.pm.ShortcutManagerCompat.removeDynamicShortcuts(this, listOf("wxpay"))
            }
            androidx.core.content.pm.ShortcutManagerCompat.setDynamicShortcuts(this, list)
        }
    }

    /** Shortcut glyphs share the campus palette and calendar tile style. */
    private val shortcutIconCache = HashMap<String, android.graphics.Bitmap>()

    private fun shortcutIcon(glyph: String): android.graphics.Bitmap =
        shortcutIconCache.getOrPut(glyph) {
            val size = (108 * resources.displayMetrics.density).toInt().coerceAtLeast(144)
            val bmp = android.graphics.Bitmap.createBitmap(
                size, size, android.graphics.Bitmap.Config.ARGB_8888
            )
            val canvas = android.graphics.Canvas(bmp)
            val f = size.toFloat()
            val bg = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(
                    0f, 0f, f, f,
                    android.graphics.Color.parseColor("#5949D4"),
                    android.graphics.Color.parseColor("#38AA9C"),
                    android.graphics.Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(0f, 0f, f, f, f * 0.3f, f * 0.3f, bg)
            val tile = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(238, 255, 255, 255)
            }
            canvas.drawRoundRect(f * 0.21f, f * 0.15f, f * 0.79f, f * 0.85f, f * 0.10f, f * 0.10f, tile)
            val accent = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#55C8B6")
            }
            canvas.drawRoundRect(f * 0.21f, f * 0.15f, f * 0.79f, f * 0.27f, f * 0.08f, f * 0.08f, accent)
            val border = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = f * 0.015f
                color = android.graphics.Color.argb(95, 255, 255, 255)
            }
            canvas.drawRoundRect(f * 0.02f, f * 0.02f, f * 0.98f, f * 0.98f, f * 0.29f, f * 0.29f, border)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.parseColor("#493DB3")
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                textSize = f * 0.35f
                textAlign = android.graphics.Paint.Align.CENTER
            }
            val fm = paint.fontMetrics
            canvas.drawText(glyph, f / 2f, f * 0.59f - (fm.ascent + fm.descent) / 2f, paint)
            bmp
        }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        quickAction = intent.getStringExtra("do")
        refreshTick++
    }

    /** 改过「常用」顺序后，回到前台就把长按菜单重排一遍；同时触发一次数据重读 */
    override fun onResume() {
        super.onResume()
        refreshRatePolicy.start()
        pushShortcuts()
        refreshTick++
    }

    /** v0.45 起应用锁默认关闭：只在首次升级时把旧值关掉，之后不再覆盖用户选择 */
    private fun ensureLockDefault(ctx: Context) {
        val prefs = ctx.getSharedPreferences("campus", MODE_PRIVATE)
        if (prefs.getBoolean("lock_default_v45", false)) return
        prefs.edit()
            .putBoolean("lock_enabled", false)
            .putBoolean("lock_default_v45", true)
            .apply()
    }

    /**
     * 校园网「一次认证之后免认证」：
     * 系统一有可用网络（连上校园 WiFi、切回前台重连）就在后台静默重放认证。
     * 判断逻辑全在 [CampusNetAuth] 里：已联网 / 不是教学区校园网都直接跳过。
     */
    private var netCallback: android.net.ConnectivityManager.NetworkCallback? = null
    private val netHandler = Handler(Looper.getMainLooper())
    private val authExecutor = Executors.newSingleThreadExecutor()
    private var pendingAuth: Runnable? = null

    private fun registerNetWatch() {
        runCatching {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val cb = object : android.net.ConnectivityManager.NetworkCallback() {
                /** 4 秒去抖 + 单线程池：Wi-Fi 抖动/AP 切换时不会并发重放认证 */
                override fun onAvailable(network: android.net.Network) {
                    pendingAuth?.let { netHandler.removeCallbacks(it) }
                    val task = Runnable {
                        authExecutor.execute {
                            runCatching { CampusNetAuth.autoAuthOnce(this@MainActivity) }
                        }
                    }
                    pendingAuth = task
                    netHandler.postDelayed(task, 4_000L)
                }

                override fun onLost(network: android.net.Network) {
                    pendingAuth?.let { netHandler.removeCallbacks(it) }
                    pendingAuth = null
                }
            }
            cm.registerDefaultNetworkCallback(cb)
            netCallback = cb
        }
    }

    override fun onPause() {
        refreshRatePolicy.stop()
        super.onPause()
    }

    override fun onDestroy() {
        refreshRatePolicy.stop()
        pendingAuth?.let { netHandler.removeCallbacks(it) }
        netCallback?.let { cb ->
            runCatching {
                (getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager)
                    .unregisterNetworkCallback(cb)
            }
        }
        authExecutor.shutdownNow()
        super.onDestroy()
    }
}

private val BrandLight = lightColorScheme(
    primary = Color(0xFF345A83), onPrimary = Color.White,
    primaryContainer = Color(0xFFD7E5F2), onPrimaryContainer = Color(0xFF213B54),
    secondary = Color(0xFF365D73), onSecondary = Color.White,
    tertiary = Color(0xFF855331), onTertiary = Color.White,
    background = Color(0xFFF5F5F3), onBackground = Color(0xFF1B2027),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1B2027),
    surfaceVariant = Color(0xFFE9EAE7), onSurfaceVariant = Color(0xFF505A67),
    surfaceContainer = Color(0xFFF1F2F5), surfaceContainerHigh = Color(0xFFEAECF0),
    surfaceContainerHighest = Color(0xFFE7EAF0),
    outline = Color(0xFF718077), outlineVariant = Color(0xFFDADDD8)
)

private val BrandDark = darkColorScheme(
    primary = Color(0xFFACCDEB), onPrimary = Color(0xFF1C344C),
    primaryContainer = Color(0xFF2D445A), onPrimaryContainer = Color(0xFFD8EAFE),
    secondary = Color(0xFFADCEE4), onSecondary = Color(0xFF173647),
    tertiary = Color(0xFFF0B68D), onTertiary = Color(0xFF462B17),
    background = Color(0xFF15171C), onBackground = Color(0xFFEDF0F5),
    surface = Color(0xFF202226), onSurface = Color(0xFFEDF0F5),
    surfaceVariant = Color(0xFF2A3039), onSurfaceVariant = Color(0xFFBDC5D0),
    surfaceContainer = Color(0xFF242A33), surfaceContainerHigh = Color(0xFF2B3038),
    surfaceContainerHighest = Color(0xFF303640),
    outline = Color(0xFF83958A), outlineVariant = Color(0xFF3C4652)
)

private val CampusShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

@Composable
fun CampusTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val palette = com.qzc.campuslife.ui.rememberCampusPalette()
    val globalGlass = rememberGlobalGlassEnabled()
    val dark = isSystemInDarkTheme()
    val base = if (dark) BrandDark else BrandLight
    val colors = remember(palette, dark, globalGlass) { palette.applyTo(base, dark).withGlobalGlassContainers(globalGlass) }
    val haptics = remember(ctx) {
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                ctx.feedback(if (hapticFeedbackType == HapticFeedbackType.LongPress) Touch.Hold else Touch.Select)
            }
        }
    }
    CompositionLocalProvider(LocalHapticFeedback provides haptics, com.qzc.campuslife.ui.LocalCampusPalette provides palette, LocalGlobalGlassEnabled provides globalGlass) {
        MaterialTheme(colorScheme = colors,
            shapes = CampusShapes, content = content)
    }
}

/**
 * 应用锁：调用系统锁屏密码/图案验证，零额外依赖。
 * - enabled=false 直接放行
 * - 冷启动验证一次
 * - 退到后台超过 30 秒，回来要重新验证
 */
@Composable
fun LockGate(enabled: Boolean, content: @Composable () -> Unit) {
    if (!enabled) {
        content()
        return
    }
    val context = LocalContext.current
    var unlocked by remember { mutableStateOf(false) }
    val km = remember { context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result -> unlocked = result.resultCode == Activity.RESULT_OK }

    fun prompt() {
        val intent = km.createConfirmDeviceCredentialIntent("校园生活", "验证设备密码后进入")
        if (intent == null) {
            unlocked = true // 手机没设锁屏密码，直接放行
        } else {
            launcher.launch(intent)
        }
    }

    LaunchedEffect(unlocked) {
        if (!unlocked) prompt()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var stoppedAt = 0L
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> stoppedAt = System.currentTimeMillis()
                Lifecycle.Event.ON_START -> {
                    if (stoppedAt > 0 && System.currentTimeMillis() - stoppedAt > 30_000L) {
                        unlocked = false
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (unlocked) {
        content()
    } else {
        Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.padding(bottom = 16.dp))
            Text("已锁定", style = MaterialTheme.typography.titleLarge)
            Text(
                "验证设备密码即可进入",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
            )
            Button(onClick = { prompt() }) { Text("解锁") }
        }
    }
}
