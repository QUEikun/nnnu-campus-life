package com.qzc.campuslife.ui

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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

                    AnimatedVisibility(panelOpen) {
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

/* ---------------- 账号密码本地保存（简单异或 + Base64，不是加密，别用公共密码） ---------------- */

private const val PASS_SALT = "campuslife-2026"

internal fun encodePass(raw: String): String {
    if (raw.isEmpty()) return ""
    val bytes = ByteArray(raw.length)
    for (i in raw.indices) bytes[i] = (raw[i].code xor PASS_SALT[i % PASS_SALT.length].code).toByte()
    return Base64.encodeToString(bytes, Base64.NO_WRAP)
}

internal fun decodePass(encoded: String): String {
    if (encoded.isEmpty()) return ""
    val bytes = runCatching { Base64.decode(encoded, Base64.NO_WRAP) }.getOrNull() ?: return ""
    val sb = StringBuilder()
    for (i in bytes.indices) sb.append((bytes[i].toInt() xor PASS_SALT[i % PASS_SALT.length].code).toChar())
    return sb.toString()
}

internal fun quoteJs(s: String): String = JSONObject.quote(s)

/**
 * 登录页是 1163px 定宽的桌面页，手机上会被压成一小坨。
 * 这里把登录表单改成手机排版（隐藏左侧插画、输入框铺满、按钮整行），只作用于登录页。
 */
internal const val MOBILE_CSS_JS = """
(function(){
  if(!document.getElementById('loginForm')) return;
  if(document.getElementById('campusMobileCss')) return;
  var W='100vw';
  var css = ''
   + 'html,body{margin:0!important;padding:0!important;width:'+W+'!important;max-width:'+W+'!important;'
   + 'min-width:0!important;overflow-x:hidden!important;background:#fff!important;}'
   + '.edu-container-new,.edu-content-new{width:'+W+'!important;max-width:'+W+'!important;min-width:0!important;'
   + 'height:auto!important;position:static!important;top:0!important;left:0!important;margin:0!important;'
   + 'padding:0!important;display:block!important;background:#fff!important;box-shadow:none!important;'
   + 'border-radius:0!important;}'
   + '.lf{display:none!important;}'
   + '#loginForm,.rt.login-form-new{width:'+W+'!important;max-width:'+W+'!important;min-width:0!important;'
   + 'height:auto!important;float:none!important;margin:0!important;padding:18px 16px 28px!important;'
   + 'box-sizing:border-box!important;background:#fff!important;box-shadow:none!important;border-radius:0!important;}'
   + 'form{width:'+W+'!important;margin:0!important;padding:0!important;display:block!important;}'
   + '.rt.login-form-new h2{font-size:22px!important;text-align:center!important;margin:0 0 18px!important;}'
   + '.form-item-new{display:block!important;width:auto!important;height:auto!important;'
   + 'margin:0 0 14px!important;position:relative!important;box-sizing:border-box!important;}'
   + '.form-item-new>span{display:block!important;font-size:15px!important;margin-bottom:6px!important;'
   + 'color:#333!important;}'
   + '.form-item-new input{width:100%!important;max-width:100%!important;height:46px!important;'
   + 'min-width:0!important;font-size:17px!important;box-sizing:border-box!important;border-radius:8px!important;'
   + 'border:1px solid #dcdfe6!important;padding:0 12px!important;display:block!important;}'
   + '#RANDOMCODE{width:auto!important;flex:1 1 auto!important;display:block!important;}'
   + '.auth-code-img{height:46px!important;width:110px!important;max-width:110px!important;'
   + 'display:block!important;margin:0 0 0 10px!important;border-radius:6px!important;flex:0 0 110px!important;}'
   + '#btn-login{display:block!important;width:100%!important;height:50px!important;line-height:50px!important;'
   + 'font-size:18px!important;text-align:center!important;margin:12px 0 0!important;border-radius:8px!important;'
   + 'box-sizing:border-box!important;}'
   + '.login-cr,.rt.login-form-new>p{position:static!important;width:auto!important;left:auto!important;'
   + 'bottom:auto!important;font-size:12px!important;line-height:1.6!important;'
   + 'margin:6px 0 0!important;text-align:center!important;}'
   + '#showMsg{font-size:13px!important;}';
  var st=document.createElement('style');
  st.id='campusMobileCss';
  st.appendChild(document.createTextNode(css));
  document.head.appendChild(st);
  var r=document.getElementById('RANDOMCODE');
  if(r && r.parentNode){
    r.parentNode.style.display='flex';
    r.parentNode.style.alignItems='center';
    r.parentNode.style.flexWrap='nowrap';
  }
  window.scrollTo(0,0);
})()
"""


/**
 * 页面自检：是登录页就填账号密码并回报 type=login；
 * 已经是登录后的页面就回报 type=ready，由 Kotlin 侧触发抓取。
 */
internal const val DETECT_JS = """
function(u,p,quiet){
  try{
    // 页面上的红字（「该账号不存在或密码错误」「验证码错误!!」）原样报上去，不再静默失败
    var sm = document.querySelector('#showMsg') || document.querySelector('.showMsg');
    if(sm){
      var mt = (sm.innerText||'').replace(/\s+/g,' ').trim();
      if(mt && /错误|不存在|失败|不能为空|过期|锁定/.test(mt)){
        campusBridge.post(JSON.stringify({type:'msg', text:mt}));
      }
    }

    var ue = document.querySelector('#userAccount')
          || document.querySelector('input[name=userAccount]');
    var pe = document.querySelector('#userPassword')
          || document.querySelector('input[name=userPassword]');

    if(ue && pe){
      // 同一次页面加载只填一次：反复注入会把值覆盖成重复串，正是「encoded 与真实值不一致」的元凶
      if(ue.dataset.campusFilled==='1' && pe.dataset.campusFilled==='1'){
        campusBridge.post(JSON.stringify({type:'login', filled:!!(u&&p)}));
        return;
      }
      function set(el,v){
        if(!v) return false;
        el.value=v;
        el.setAttribute('value',v);
        el.dispatchEvent(new Event('input',{bubbles:true}));
        el.dispatchEvent(new Event('change',{bubbles:true}));
        el.dataset.campusFilled='1';
        return true;
      }
      var okU = set(ue, u);
      var okP = set(pe, p);

      // 验证码图片强制绕过缓存：浏览器缓存旧图会导致「图和答案对不上」
      var img = document.querySelector('#SafeCodeImg') || document.querySelector('.auth-code-img');
      if(img){
        var base = (img.getAttribute('src')||'/jsxsd/verifycode.servlet').split('?')[0];
        img.src = base + '?t=' + Date.now();
      }
      var ce = document.querySelector('#RANDOMCODE')
            || document.querySelector('input[name=RANDOMCODE]')
            || document.querySelector('input[placeholder*="验证码"]');
      if(ce){ ce.value=''; ce.focus(); }

      campusBridge.post(JSON.stringify({type:'login', filled:!!(okU&&okP)}));
      return;
    }
    // 统一身份认证页不是教务登录页：别在这里报 ready，否则会把认证页 HTML 当课表抓
    if(quiet) return;
    setTimeout(function(){ campusBridge.post(JSON.stringify({type:'ready'})); }, 800);
  }catch(e){
    campusBridge.post(JSON.stringify({type:'login', filled:false, msg:String(e)}));
  }
}
"""

/**
 * 统一身份认证（锐捷新版 CAS）在 App 内自动登录。
 *
 * 这个页面的白屏不是脚本跑不起来（它的接口全都会正常请求），而是 `html, body { height: 100% }`
 * 在这台机器的 WebView 里算出来是 0，整页高度塌成 0 像素就看不见了。所以第一步是钉死高度，
 * 第二步用原生 setter + input 事件把学号密码灌进 Angular 表单（直接改 value 它不认），
 * 按钮变可点了才点，登录成功 CAS 会自己 302 回 jw.nnnu.edu.cn，那边再走抓取。
 */
internal const val CAS_AUTOFILL_JS = """
function(u,p){
  if(window.__campusCas){ return; }
  window.__campusCas = true;
  var tries = 0;
  function setVal(el, v){
    var set = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
    set.call(el, v);
    el.dispatchEvent(new Event('input', {bubbles:true}));
    el.dispatchEvent(new Event('change', {bubbles:true}));
  }
  function fixHeight(){
    var h = window.innerHeight || 640;
    var d = document.documentElement, b = document.body;
    if(!d) return;
    d.style.setProperty('height', h + 'px', 'important');
    if(b) b.style.setProperty('height', h + 'px', 'important');
    var s = document.getElementById('campus_hfix');
    if(!s){
      s = document.createElement('style');
      s.id = 'campus_hfix';
      (document.head || d).appendChild(s);
    }
    s.textContent = 'html,body{height:' + h + 'px!important;min-height:' + h + 'px!important}';
  }
  var timer = setInterval(function(){
    tries++;
    try{ fixHeight(); }catch(e){}
    try{
      var pw = null, un = null, i, el;
      var inputs = document.querySelectorAll('input');
      for(i = 0; i < inputs.length; i++){
        el = inputs[i];
        if(el.type === 'password' && !pw){ pw = el; }
        else if((el.type === 'text' || el.type === 'tel') && !un){ un = el; }
      }
      if(un && u && un.value.length === 0){ setVal(un, u); }
      if(pw && p && pw.value.length === 0){ setVal(pw, p); }
      // 出现验证码框就停手，交给用户自己填，别在这儿空转
      var cap = document.querySelector('input[id*=aptcha], input[placeholder*=验证码], input[placeholder*=校验码]');
      if(cap && cap.offsetHeight > 0){
        clearInterval(timer);
        campusBridge.post(JSON.stringify({type:'note', text:'这一页要填验证码：输完点「登录」，回来自动抓'}));
        return;
      }
      var btn = document.querySelector('button.login-button') || document.querySelector('button.ant-btn-primary');
      if(btn && pw && pw.value.length > 0 && !window.__campusClicked){
        var cls = (btn.className || '') + '';
        if(cls.indexOf('disabled') < 0 && !btn.disabled){
          window.__campusClicked = true;
          campusBridge.post(JSON.stringify({type:'note', text:'正在用存好的学号密码自动登录…'}));
          btn.click();
          try{ clearInterval(timer); }catch(e){}
        }
      }
    }catch(e){}
    if(tries > 40){ clearInterval(timer); }
  }, 400);
}
"""

/**
 * 抓取：先 fetch 课表接口（避开 iframe / 菜单跳转），失败再解析当前文档。
 *
 * 强智课表的单元格长这样：先一堆「课名 / 周次(周) / 地点」的摘要行（用 ----- 分隔），
 * 后面才是权威的详情行「课名 / 教师 / 周次(周)[01-02节] / 【楼】教室 / 通知单编号…」。
 * 摘要行常常三五门课连在一起没有分隔符，按行切会把课漏掉，所以主解析走「详情行」：
 * 认 周次(周)[节次] 这一行，往上取课名、往下取【楼】地点，一门课一条。
 * 没有详情行的格子退回摘要解析，节次用行首大节（第3大节 (05小节) / 第6大节 (10,11,12小节)）。
 */
private const val GRAB_JS = """
(function(){
  var BLOCKS=[[1,2],[3,4],[5],[6,7],[8,9],[10,11,12],[13]];
  var ORD={1:[1,2],2:[3,4],3:[5],4:[6,7],5:[8,9],6:[10,11,12],7:[13]};
  var stat={cells:0,parsed:0,skipped:0,samples:[]};

  function pairs(mn,mx){
    var out=[];
    if(!mn) return out;
    if(!mx||mx<mn) mx=mn;
    for(var i=0;i<BLOCKS.length;i++){
      var b=BLOCKS[i], lo=b[0], hi=b[b.length-1];
      if(hi<mn||lo>mx) continue;
      var a=Math.max(lo,mn), z=Math.min(hi,mx);
      out.push(a===z?('第'+a+'节'):('第'+a+'-'+z+'节'));
    }
    return out;
  }
  /** 直接读 innerText 在这台机器上不带换行，必须先把 <br> 换回换行再取文本 */
  function cellText(cell){
    try{
      var h=(cell.innerHTML||'').replace(/<br\s*\/?>/gi,'\n').replace(/<\/(p|div|li|tr)>/gi,'\n');
      var d=document.createElement('div'); d.innerHTML=h;
      return (d.textContent||'')+'\n';
    }catch(e){ return cell.innerText||''; }
  }
  function norm(s){ return (s||'').replace(/\u00a0/g,' ').replace(/\r/g,''); }
  function linesOf(txt){
    return norm(txt).split(/\n+/).map(function(x){return x.replace(/\s+$/,'').trim()})
      .filter(function(x){return x.length>0});
  }
  function isTeacher(l){
    return /讲师|副教授|教授|医师|工程师|研究员|助教/.test(l) || /--$/.test(l) || /^\S+（人工）/.test(l);
  }
  function isSummary(l){ return /^(通知单编号|班级|备注)/.test(l) || /^\(+理论|^\(+实践/.test(l); }
  function weekText(s){ return (s||'').replace(/，/g,',').replace(/、/g,',').replace(/~/g,'-'); }

  /** 详情行：2,4-13(周)[03-04节] / 10,13,15(周)[10-11节] */
  var DETAIL=/(?:第)?(\d[\d,，、\-~]*)\s*[（(]\s*周\s*[)）]\s*[\[［]\s*([\d\-,，]+)\s*节/;
  /** 摘要行里的周次：3-16(周) / 1-16周 */
  function weekOf(l){
    var m=l.match(/(?:第)?(\d[\d,，、\-~]*)\s*[（(]\s*周\s*[)）]/);
    if(!m) m=l.match(/(?:第)?(\d[\d,，、\-~]*)\s*周/);
    return m?weekText(m[1]):'';
  }
  function rowSections(label){
    var lab=(label||'').replace(/\s/g,'');
    var m=lab.match(/[（(]([\d,，]+)小节[)）]/);
    if(m){
      var ns=(m[1].match(/\d+/g)||[]).map(function(x){return parseInt(x,10)});
      if(ns.length) return [Math.min.apply(null,ns), Math.max.apply(null,ns)];
    }
    var m2=lab.match(/第(\d+)大节/);
    if(m2 && ORD[parseInt(m2[1],10)]){
      var o=ORD[parseInt(m2[1],10)];
      return [o[0], o[o.length-1]];
    }
    return [0,0];
  }
  function rowLabel(cell){
    var parts=[].slice.call(cell.querySelectorAll('*')).map(function(e){return e.innerText||''});
    return ((cell.innerText||'')+' '+parts.join(' ')).replace(/\s+/g,' ');
  }

  /** 详情驱动：一门课一条，按大节拆成多个格子 */
  function parseDetailCell(txt, day, rowMin, rowMax, out){
    var lines=linesOf(txt), hit=0;
    for(var i=0;i<lines.length;i++){
      var m=DETAIL.exec(lines[i]);
      if(!m) continue;
      var wt=weekText(m[1]);
      var ns=(m[2].match(/\d+/g)||[]).map(function(x){return parseInt(x,10)});
      if(!ns.length) continue;
      var j=i-1, name='';
      while(j>=0){
        var l=lines[j];
        if(isTeacher(l)||isSummary(l)||weekOf(l)){ j--; continue; }
        name=l;
        if(name.charAt(0)==='(' && j-1>=0) name=lines[j-1]+name;
        break;
      }
      if(!name) continue;
      var place='';
      for(var k=i+1;k<Math.min(i+5,lines.length);k++){
        if(lines[k].indexOf('【')>=0){
          var t=lines[k].replace(/^【[^】]*】/,'').trim();
          if(!t && k+1<lines.length && lines[k+1].indexOf('【')<0) t=lines[k+1].trim();
          if(t){ place=t; break; }
        }
      }
      if(!place){
        for(var k2=i+1;k2<lines.length;k2++){
          if(/楼|馆|场|机房|教室|中心|语音|报告厅/.test(lines[k2])){ place=lines[k2]; break; }
        }
      }
      var labels=pairs(Math.min.apply(null,ns), Math.max.apply(null,ns));
      if(!labels.length) labels=['第'+Math.min.apply(null,ns)+'节'];
      stat.cells++;
      hit++;
      labels.forEach(function(sec){
        out.push({t:name.trim(),p:place.trim(),d:day,s:sec,wt:wt});
        stat.parsed++;
      });
    }
    return hit;
  }

  /** 摘要驱动：没有详情行的格子，节次用行首大节 */
  function parseSummaryCell(txt, day, rowMin, rowMax, out){
    norm(txt).split(/-{3,}/).forEach(function(ch){
      var lines=linesOf(ch);
      if(!lines.length) return;
      var name=lines[0].replace(/\s+/g,' ').trim();
      if(!name||/^(无|未排课|空|-)$/.test(name)) return;
      if(isSummary(name)) return;
      var wt='';
      for(var i=0;i<lines.length;i++){ wt=weekOf(lines[i]); if(wt) break; }
      if(!wt){ stat.skipped++; if(stat.samples.length<6) stat.samples.push((name+' | '+lines.join(' / ')).slice(0,140)); return; }
      var place='';
      for(var k=lines.length-1;k>=1;k--){
        if(weekOf(lines[k])) continue;
        if(/楼|馆|场|机房|教室|中心|语音|报告厅/.test(lines[k])){ place=lines[k]; break; }
      }
      if(!place) place=lines[lines.length-1];
      var labels=pairs(rowMin,rowMax);
      if(!labels.length) { stat.skipped++; return; }
      stat.cells++;
      labels.forEach(function(sec){
        out.push({t:name,p:place.trim(),d:day,s:sec,wt:wt});
        stat.parsed++;
      });
    });
  }

  function parseTable(root){
    var tables=[].slice.call(root.querySelectorAll('table'));
    var best=null,score=-1;
    tables.forEach(function(t){
      var txt=t.innerText||'';
      if(txt.indexOf('星期')<0) return;
      var s=t.querySelectorAll('td').length+(txt.match(/星期/g)||[]).length*20;
      if(s>score){score=s;best=t;}
    });
    if(!best) return null;

    var rows=best.rows, grid=[];
    for(var r=0;r<rows.length;r++){
      var cells=rows[r].cells,c=0;
      for(var i=0;i<cells.length;i++){
        var cell=cells[i];
        while(grid[r]&&grid[r][c]!==undefined) c++;
        var cs=cell.colSpan||1, rs=cell.rowSpan||1;
        for(var rr=0;rr<rs;rr++){
          grid[r+rr]=grid[r+rr]||[];
          for(var cc=0;cc<cs;cc++){ grid[r+rr][c+cc]={cell:cell,first:(rr===0&&cc===0)}; }
        }
        c+=cs;
      }
    }

    var dayCol={}, dayMap={'一':1,'二':2,'三':3,'四':4,'五':5,'六':6,'日':7,'天':7};
    for(var r2=0;r2<Math.min(4,grid.length);r2++){
      var line=grid[r2]||[];
      for(var c2=0;c2<line.length;c2++){
        var g=line[c2];
        if(!g||!g.first) continue;
        var t0=(g.cell.innerText||'').replace(/\s/g,'');
        var m=t0.match(/星期([一二三四五六日天])/);
        if(m) dayCol[c2]=dayMap[m[1]];
      }
    }

    var out=[];
    for(var r3=0;r3<grid.length;r3++){
      var line3=grid[r3]||[], rowMin=0, rowMax=0;
      for(var c3=0;c3<line3.length;c3++){
        var g3=line3[c3];
        if(!g3||!g3.first) continue;
        if(dayCol[c3]) continue;
        var rs3=rowSections(cellText(g3.cell).replace(/\s+/g,' '));
        rowMin=rs3[0]; rowMax=rs3[1];
        break;
      }
      for(var key in dayCol){
        var c4=parseInt(key,10), g4=line3[c4];
        if(!g4||!g4.first) continue;
        var body=cellText(g4.cell);
        if(body.replace(/\s/g,'').length<2) continue;
        if(parseDetailCell(body, dayCol[key], rowMin, rowMax, out)===0){
          parseSummaryCell(body, dayCol[key], rowMin, rowMax, out);
        }
      }
    }

    // 同一门课同一节次重复出现（摘要+详情、或页面里有两份表）只留一条，地点取信息最全的那条
    var seen={}, order=[], uniq=[];
    out.forEach(function(it){
      var k=it.d+'|'+it.s+'|'+it.t+'|'+it.wt;
      var old=seen[k];
      if(old===undefined){ seen[k]=uniq.length; uniq.push(it); return; }
      if((it.p||'').length>(uniq[old].p||'').length) uniq[old]=it;
    });
    return uniq;
  }

  function dump(){
    try{
      var src = window.__campusSrc || document.documentElement.outerHTML || '';
      campusBridge.post(JSON.stringify({type:'dump', html: src.slice(0,600000)}));
    }catch(e){}
  }
  function done(items){
    dump();
    if(items && items.length){
      campusBridge.post(JSON.stringify({type:'grabbed', items:items, stat:stat}));
    }else{
      campusBridge.post(JSON.stringify({type:'html', html:document.documentElement.outerHTML.slice(0,200000), stat:stat}));
    }
  }

  try{
    fetch('/jsxsd/xskb/xskb_list.do',{credentials:'include'})
      .then(function(r){return r.text();})
      .then(function(t){
        // 未登录时服务器会把登录页直接返回，别把它当课表解析
        if(t.indexOf('id="loginForm"')>=0 || t.indexOf('id="userAccount"')>=0){
          campusBridge.post(JSON.stringify({type:'login', filled:false}));
          return;
        }
        window.__campusSrc = t;
        var div=document.createElement('div');
        div.innerHTML=t;
        var items=parseTable(div);
        if(items && items.length){ done(items); return; }
        done(parseTable(document));
      })
      .catch(function(){ done(parseTable(document)); });
  }catch(e){
    done(parseTable(document));
  }
})()
"""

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

