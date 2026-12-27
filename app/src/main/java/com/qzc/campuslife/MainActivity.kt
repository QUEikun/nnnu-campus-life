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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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
import java.util.concurrent.Executors
import android.os.Handler
import android.os.Looper

class MainActivity : ComponentActivity() {

    /** 桌面小部件 / 长按快捷方式带进来的动作：hot / alipay / parcel / timetable */
    private var quickAction by mutableStateOf<String?>(null)

    /** 每次冷启动 / 回前台 / 收到新 Intent 都自增，驱动 Compose 侧重新读一遍本机数据 */
    private var refreshTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        // 白色背景 + 深色图标，否则状态栏的时间和电量在浅色界面上看不见
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        super.onCreate(savedInstanceState)
        quickAction = intent?.getStringExtra("do")
        // Remove the legacy private QR file from installations upgraded from v0.46.
        runCatching { java.io.File(filesDir, "wxpay_code.img").delete() }
        SecretBox.init(this)
        ReminderCenter.ensureChannel(this)
        ReminderCenter.ensureDefaults(this)
        ensureLockDefault(this)
        pushShortcuts()
        registerNetWatch()
        // 仅 debug 包允许 chrome://inspect 连进 WebView；公开包不能把教务页面暴露出去
        if (BuildConfig.DEBUG) {
            android.webkit.WebView.setWebContentsDebuggingEnabled(true)
        }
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

    override fun onDestroy() {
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

/** 品牌色：靛紫主色 + 冷调中性色，圆角统一由组件里给 */
private val BrandLight = lightColorScheme(
    primary = Color(0xFF5B4BE0),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7E3FF),
    onPrimaryContainer = Color(0xFF1B0F5E),
    secondary = Color(0xFF00A88B),
    onSecondary = Color.White,
    tertiary = Color(0xFFFF7A59),
    background = Color(0xFFF5F4FB),
    onBackground = Color(0xFF1B1B22),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1B22),
    surfaceVariant = Color(0xFFEAE7F7),
    onSurfaceVariant = Color(0xFF6B6A7A),
    outline = Color(0xFFCFCBDF),
    outlineVariant = Color(0xFFE4E1F0)
)

private val BrandDark = darkColorScheme(
    primary = Color(0xFFB9B1FF),
    onPrimary = Color(0xFF241A66),
    primaryContainer = Color(0xFF352A7A),
    onPrimaryContainer = Color(0xFFE7E3FF),
    secondary = Color(0xFF6FE0C6),
    onSecondary = Color(0xFF00352C),
    tertiary = Color(0xFFFFB59F),
    background = Color(0xFF111019),
    onBackground = Color(0xFFEDEBF6),
    surface = Color(0xFF1A1926),
    onSurface = Color(0xFFEDEBF6),
    surfaceVariant = Color(0xFF232231),
    onSurfaceVariant = Color(0xFFADAABD),
    outline = Color(0xFF4A4859),
    outlineVariant = Color(0xFF2C2B3A)
)

@Composable
fun CampusTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (dark) BrandDark else BrandLight,
        content = content
    )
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
