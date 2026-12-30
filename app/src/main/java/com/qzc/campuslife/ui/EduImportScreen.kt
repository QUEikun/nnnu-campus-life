package com.qzc.campuslife.ui

import com.qzc.campuslife.data.WebScripts

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.qzc.campuslife.ui.CampusButton as Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import com.qzc.campuslife.ui.CampusOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.qzc.campuslife.data.EduCourse
import com.qzc.campuslife.data.EduStore
import com.qzc.campuslife.data.IcsStore
import com.qzc.campuslife.widget.CampusWidgets
import org.json.JSONArray
import org.json.JSONObject

internal const val DEFAULT_EDU_URL = "http://jw.nnnu.edu.cn/jsxsd/"
internal const val CAS_URL =
    "https://sso.nnnu.edu.cn/login?service=http%3A%2F%2Fjw.nnnu.edu.cn%2Fsso.jsp"
internal const val WXWORK_URL = "http://jw.nnnu.edu.cn/sso.jsp"
internal const val KEY_URL = "edu_url"
internal const val KEY_USER = "edu_user"
internal const val KEY_PASS = "edu_pass"
internal const val KEY_MODE = "edu_login_mode"

/** 三种登录方式：教务直登 / 统一身份认证 / 企业微信 */
internal const val MODE_DIRECT = "direct"
internal const val MODE_CAS = "cas"
internal const val MODE_WXWORK = "wxwork"

/** 进页面时的默认提示：操作面板默认收起，按钮藏在「设置 / 操作」里 */
internal const val INITIAL_STATUS = "点右下「设置 / 操作」，再点「一键登录取课表」"

/**
 * 教务课表导入（一键版）：
 * 网址 + 学号 + 密码存一次，之后点「一键登录取课表」→ 自动填好账号密码 →
 * 你只需要看一眼验证码输 4 位 → 登录成功后自动把课表抓回来。
 * 验证码是学校故意加的，脚本绕不过去，这已经是能自动化到的极限。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EduImportScreen(
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit,
    onImported: (List<EduCourse>) -> Unit
) {
    val ctx = LocalContext.current
    val prefs = remember { IcsStore.prefs(ctx) }

    var url by remember { mutableStateOf(prefs.getString(KEY_URL, DEFAULT_EDU_URL) ?: DEFAULT_EDU_URL) }
    var user by remember { mutableStateOf(prefs.getString(KEY_USER, "") ?: "") }
    var pass by remember { mutableStateOf(decodePass(prefs.getString(KEY_PASS, "") ?: "")) }
    var mode by remember { mutableStateOf(prefs.getString(KEY_MODE, MODE_DIRECT) ?: MODE_DIRECT) }

    var webRef by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(INITIAL_STATUS) }
    var autoMode by remember { mutableStateOf(false) }
    var grabbed by remember { mutableStateOf(false) }
    var grabTries by remember { mutableStateOf(0) }
    /** 用户自己点了「只抓当前页」：抓不到才把页面 HTML 复制到剪贴板，自动抓取时不动剪贴板 */
    var manualGrab by remember { mutableStateOf(false) }
    /** 页面正在加载：期间把按钮置灰，避免连点造成「同一页面重复提交/重复登录」 */
    var loading by remember { mutableStateOf(true) }
    /**
     * 账号/按钮那一块是否展开。默认展开一次，页面一加载完就自动收起，
     * 把高度全让给网页（网页太小的话，键盘一弹上来就只剩一条缝）。
     */
    var panelOpen by remember { mutableStateOf(true) }
    /** 上一次加载失败过：onReceivedError 之后 onPageFinished 还会回来，别让它把错误盖成「已就绪」 */
    var lastError by remember { mutableStateOf(false) }

    fun targetUrl(): String = when {
        mode == MODE_CAS -> CAS_URL
        url.isBlank() -> DEFAULT_EDU_URL
        else -> url.trim()
    }

    /**
     * 切换登录方式 / 重新登录时统一走这里：清掉上一次的页面与 Cookie 再重新加载。
     * 不清会话的话，旧的 jw / sso Cookie 会在新页面上立刻把你「当成已登录」再弹回来，
     * 表现出来就是登不上、或者要登好几遍。
     */
    fun reload(clearSession: Boolean) {
        val wv = webRef ?: return
        grabbed = false
        grabTries = 0
        autoMode = false
        manualGrab = false
        if (clearSession) {
            runCatching {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                wv.clearCache(true)
                wv.clearHistory()
            }
        }
        runCatching { wv.stopLoading() }
        loading = true
        // 一加载就把操作面板收起来，网页占满剩下的高度
        panelOpen = false
        status = when (mode) {
            MODE_CAS -> "正在打开统一身份认证…"
            else -> "正在打开教务…"
        }
        wv.loadUrl(targetUrl())
    }

    fun saveAccount() {
        prefs.edit()
            .putString(KEY_URL, url.trim())
            .putString(KEY_USER, user.trim())
            .putString(KEY_PASS, encodePass(pass))
            .putString(KEY_MODE, mode)
            .apply()
    }

    fun requestGrab(wv: WebView) {
        grabTries++
        status = "正在抓课表…"
        wv.evaluateJavascript(GRAB_JS, null)
    }

    fun acceptCourses(items: JSONArray?): Boolean {
        if (items == null || items.length() == 0) return false
        val courses = mutableListOf<EduCourse>()
        for (i in 0 until items.length()) {
            val o = items.getJSONObject(i)
            val weeks = EduStore.parseWeeks(o.optString("wt"))
            if (weeks.isEmpty()) continue
            courses += EduCourse(
                title = o.optString("t").trim(),
                place = o.optString("p").trim(),
                day = o.optInt("d", 1).coerceIn(1, 7),
                section = o.optString("s").ifBlank { "第?节" },
                weeks = weeks
            )
        }
        if (courses.isEmpty()) return false
        grabbed = true
        autoMode = false
        status = "抓到 ${courses.size} 节课，已写进课表"
        onImported(courses)
        // 课表变了，桌面小部件跟着刷新
        runCatching { CampusWidgets.refreshAll(ctx) }
        return true
    }

    fun handlePayload(json: String) {
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return
        when (obj.optString("type")) {
            "login" -> {
                status = when {
                    obj.optBoolean("filled") -> "账号密码已填好，输入验证码后点页面上的「登录」"
                    obj.optString("msg").isNotBlank() -> "服务器返回：${obj.optString("msg")}"
                    else -> "没认出登录框，请手动填账号密码再登录"
                }
            }

            /** 流程提示（正在自动登录 / 需要验证码），就是一句人话 */
            "note" -> {
                val text = obj.optString("text").trim()
                if (text.isNotBlank()) status = text
            }

            /** 页面上的红字（比如「该账号不存在或密码错误」）直接搬过来，不再静默失败 */
            "msg" -> {
                val text = obj.optString("text").trim()
                if (text.isNotBlank()) status = "服务器返回：$text"
            }

            "ready" -> {
                // 已经是登录后的页面：不管是点「一键登录」还是自己在网页里输的密码，
                // 只要看到登录后的教务页就自动抓一次（最多 3 次，抓过就不再抓）
                if (grabbed || grabTries >= 3) return
                val wv = webRef ?: return
                Handler(Looper.getMainLooper()).postDelayed({ requestGrab(wv) }, 700)
            }

            "grabbed" -> {
                val skipped = obj.optJSONObject("stat")?.optInt("skipped") ?: 0
                if (!acceptCourses(obj.optJSONArray("items"))) {
                    status = "这一页没抓到课程，点「只抓当前页」再试一次"
                } else if (skipped > 0) {
                    status = "抓到 ${obj.optJSONArray("items")?.length() ?: 0} 节，" +
                            "另有 $skipped 个格子没认出周次（原页面已存 last_grab.html）"
                }
            }

            /** 抓取时顺手把源页面存到 files/last_grab.html：解析漏了课，照着原页面补规则就行 */
            "dump" -> {
                val html = obj.optString("html")
                if (html.length > 500) {
                    val file = java.io.File(ctx.filesDir, "last_grab.html")
                    Thread { runCatching { file.writeText(html) } }.start()
                }
            }

            "html" -> {
                // 一键流程里没抓到就是还没登录成功（CAS 未登录会被弹回 sso.jsp），别去动用户剪贴板
                if (autoMode) {
                    status = "还没登录成功，登进去之后会自动抓课表"
                } else if (manualGrab) {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("教务页面", obj.optString("html")))
                    status = "没解析出课程，页面已复制到剪贴板，发给我就能改规则"
                } else {
                    status = "这一页没抓到课程：点「设置 / 操作」→「只抓当前页」再试，或先登录"
                }
                manualGrab = false
            }
        }
    }

    fun startOneKey() {
        val wv = webRef ?: return

        // 企业微信这条路只能在企业微信里走 OAuth，第三方 WebView 做不了，所以只把链接递过去
        if (mode == MODE_WXWORK) {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("教务登录", WXWORK_URL))
            status = "链接已复制，去企业微信粘贴打开，会自动免密进教务；课表回来用「导入文件」"
            return
        }

        if (mode == MODE_DIRECT && (user.isBlank() || pass.isBlank())) {
            status = "先把学号和密码填上（只存本机）"
            return
        }
        saveAccount()
        reload(clearSession = true)
        // reload 里会把 autoMode 复位，这里再打开「一键流程」
        autoMode = true
        status = if (mode == MODE_CAS) "正在打开统一身份认证…" else "正在打开教务…"
    }

    BackHandler { if (canGoBack) webRef?.goBack() else onDismiss() }

    Surface(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {

            Card(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // 登录方式 + 状态 + 展开/收起：平时只占两行，剩下的高度全给网页
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ModeBtn("教务直登", mode == MODE_DIRECT, Modifier.weight(1f)) {
                            if (mode != MODE_DIRECT) {
                                mode = MODE_DIRECT
                                saveAccount()
                                reload(clearSession = true)
                            }
                        }
                        ModeBtn("统一身份", mode == MODE_CAS, Modifier.weight(1f)) {
                            if (mode != MODE_CAS) {
                                mode = MODE_CAS
                                saveAccount()
                                reload(clearSession = true)
                            }
                        }
                        ModeBtn("企业微信", mode == MODE_WXWORK, Modifier.weight(1f)) {
                            if (mode != MODE_WXWORK) {
                                mode = MODE_WXWORK
                                saveAccount()
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (loading) "页面加载中…" else status,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 12.sp,
                            maxLines = 2,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { panelOpen = !panelOpen }) {
                            Text(if (panelOpen) "收起" else "设置 / 操作", maxLines = 1, fontSize = 13.sp)
                        }
                    }

                    AnimatedVisibility(
                        visible = panelOpen,
                        enter = expandVertically(tween(MotionTiming.duration(230))) +
                                fadeIn(tween(MotionTiming.duration(230))),
                        exit = shrinkVertically(tween(MotionTiming.duration(175))) +
                                fadeOut(tween(MotionTiming.duration(175)))
                    ) {
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            when (mode) {
                                MODE_DIRECT -> {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = user,
                                            onValueChange = { user = it },
                                            label = { Text("学号") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = pass,
                                            onValueChange = { pass = it },
                                            label = { Text("教务密码") },
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Text(
                                        "直登：自动填好学号密码，你只输 4 位验证码。",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                MODE_CAS -> {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = user,
                                            onValueChange = { user = it },
                                            label = { Text("学号（可留空）") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = pass,
                                            onValueChange = { pass = it },
                                            label = { Text("统一身份认证密码") },
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Text(
                                        "认证页脚本填不进去，打开后自己输账号或手机验证码，登进来自动抓课表。",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                else -> {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = {
                                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("教务登录", WXWORK_URL))
                                            // 能拉起企业微信就直接送过去，让它自己粘一下；没装就浏览器开
                                            if (!launchFirstAvailable(ctx, listOf("com.tencent.wework"))) {
                                                runCatching {
                                                    ctx.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse(WXWORK_URL))
                                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    )
                                                }
                                            }
                                            status = "链接已复制，在企业微信里粘贴打开就是免密登录"
                                        }) { Text("复制链接并去打开") }
                                    }
                                    Text(
                                        "企业微信扫码登录只在企业微信App 里生效，外部 WebView 做不了。",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { startOneKey() },
                                    enabled = !loading,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        when {
                                            mode == MODE_WXWORK -> "复制链接"
                                            loading -> "加载中…"
                                            else -> "一键登录取课表"
                                        },
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                OutlinedButton(
                                    onClick = { reload(clearSession = true) },
                                    enabled = !loading
                                ) {
                                    Text("刷新", maxLines = 1, softWrap = false)
                                }
                            }
                            OutlinedButton(
                                onClick = { manualGrab = true; webRef?.let { requestGrab(it) } },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("只抓当前页", maxLines = 1)
                            }
                        }
                    }
                }
            }
            // 剩下的高度全给网页：面板收起后这里约能占到屏幕的 3/4
            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 6.dp),
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.loadsImagesAutomatically = true
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        // 教务登录页自带 viewport meta，按设备宽度排版；课表页是 1920 定宽桌面页，仍可双指放大
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = false
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.textZoom = 100
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        // 旧的 conwork.js / 登录页缓存是「encoded 和真实密码不一致」的常见元凶，每次进来先清
                        clearCache(true)

                        addJavascriptInterface(object {
                            @JavascriptInterface
                            fun post(json: String) {
                                Handler(Looper.getMainLooper()).post { handlePayload(json) }
                            }
                        }, "campusBridge")

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                loading = true
                                lastError = false
                                super.onPageStarted(view, url, favicon)
                            }

                            /** 打不开就直说，别把浏览器的错误页当成「已就绪」 */
                            override fun onReceivedError(
                                view: WebView?,
                                request: android.webkit.WebResourceRequest?,
                                error: android.webkit.WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    loading = false
                                    lastError = true
                                    status = "网页打不开（${error?.description ?: "网络错误"}）：先确认网络，再点「设置 / 操作」→「刷新」"
                                }
                            }

                            override fun onPageFinished(view: WebView?, pageUrl: String?) {
                                loading = false
                                // 页面出来了就收起操作面板，把高度让给网页
                                panelOpen = false
                                if (!lastError && (status.startsWith("正在打开") || status == INITIAL_STATUS)) {
                                    status = if (mode == MODE_CAS)
                                        "统一身份认证页已就绪：输账号密码或手机验证码登录，登进来会自动抓课表"
                                    else
                                        "教务登录页已就绪：账号密码已填好，输 4 位验证码点「登录」"
                                }
                                canGoBack = view?.canGoBack() == true
                                if (view == null) return
                                view.evaluateJavascript(MOBILE_CSS_JS, null)
                                if (mode == MODE_CAS && pageUrl?.contains("sso.nnnu.edu.cn") == true) {
                                    // 统一身份认证页：钉高度 + 自动填 + 自动点登录
                                    view.evaluateJavascript(
                                        "($CAS_AUTOFILL_JS)(${quoteJs(user.trim())},${quoteJs(pass)})",
                                        null
                                    )
                                }
                                // 只有直登模式才往页面里写账号密码；统一身份认证页是动态渲染的，写了也白写
                                val u = if (mode == MODE_DIRECT) user.trim() else ""
                                val p = if (mode == MODE_DIRECT) pass else ""
                                val quiet = if (mode == MODE_CAS) "true" else "false"
                                view.evaluateJavascript(
                                    "($DETECT_JS)(${quoteJs(u)},${quoteJs(p)},$quiet)",
                                    null
                                )
                                // 只要落到教务域名的非登录页（不管是点一键登录，还是自己在网页里登录的），
                                // 就自动抓一次课表；排除 sso.jsp：没登录时它也会被弹回来，不是登录成功的信号
                                // 统一身份认证成功后 CAS 会把页面带回 jw.nnnu.edu.cn，这时候再抓课表。
                                // 注意排除 sso.jsp：没登录时它也会被弹回来，那不是登录成功的信号。
                                // 直登模式不用这条：它的登录页也在 jw 域名下，只能靠页面自检回报 ready
                                if (mode == MODE_CAS && pageUrl?.contains("jw.nnnu.edu.cn") == true &&
                                    !pageUrl.contains("sso.jsp") &&
                                    !grabbed && grabTries < 3
                                ) {
                                    Handler(Looper.getMainLooper()).postDelayed({ requestGrab(view) }, 1200)
                                }
                            }
                        }
                        loadUrl(
                            when {
                                mode == MODE_CAS -> CAS_URL
                                url.isBlank() -> DEFAULT_EDU_URL
                                else -> url.trim()
                            }
                        )
                        webRef = this
                    }
                },
                onRelease = {
                    it.stopLoading()
                    it.destroy()
                }
            )
        }
    }
}

/* ---------------- 账号密码本地保存：Android Keystore AES-GCM（见 data/SecretBox.kt） ---------------- */

internal fun encodePass(raw: String): String = com.qzc.campuslife.data.SecretBox.encrypt(raw)

internal fun decodePass(encoded: String): String = com.qzc.campuslife.data.SecretBox.decrypt(encoded)

internal fun quoteJs(s: String): String = JSONObject.quote(s)

/**
 * 登录页是 1163px 定宽的桌面页，手机上会被压成一小坨。
 * 这里把登录表单改成手机排版（隐藏左侧插画、输入框铺满、按钮整行），只作用于登录页。
 */
internal const val MOBILE_CSS_JS = WebScripts.MOBILE_CSS_JS


/**
 * 页面自检：是登录页就填账号密码并回报 type=login；
 * 已经是登录后的页面就回报 type=ready，由 Kotlin 侧触发抓取。
 */
internal const val DETECT_JS = WebScripts.DETECT_JS

/**
 * 统一身份认证（锐捷新版 CAS）在 App 内自动登录。
 *
 * 这个页面的白屏不是脚本跑不起来（它的接口全都会正常请求），而是 `html, body { height: 100% }`
 * 在这台机器的 WebView 里算出来是 0，整页高度塌成 0 像素就看不见了。所以第一步是钉死高度，
 * 第二步用原生 setter + input 事件把学号密码灌进 Angular 表单（直接改 value 它不认），
 * 按钮变可点了才点，登录成功 CAS 会自己 302 回 jw.nnnu.edu.cn，那边再走抓取。
 */
internal const val CAS_AUTOFILL_JS = WebScripts.CAS_AUTOFILL_JS

/**
 * 抓取：先 fetch 课表接口（避开 iframe / 菜单跳转），失败再解析当前文档。
 *
 * 强智课表的单元格长这样：先一堆「课名 / 周次(周) / 地点」的摘要行（用 ----- 分隔），
 * 后面才是权威的详情行「课名 / 教师 / 周次(周)[01-02节] / 【楼】教室 / 通知单编号…」。
 * 摘要行常常三五门课连在一起没有分隔符，按行切会把课漏掉，所以主解析走「详情行」：
 * 认 周次(周)[节次] 这一行，往上取课名、往下取【楼】地点，一门课一条。
 * 没有详情行的格子退回摘要解析，节次用行首大节（第3大节 (05小节) / 第6大节 (10,11,12小节)）。
 */
private const val GRAB_JS = WebScripts.GRAB_JS

/** 登录方式切换按钮：选中显实心，其余描边（课表和考试查询共用） */
@Composable
internal fun ModeBtn(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (selected) {
        Button(onClick = onClick, modifier = modifier) {
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) {
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

