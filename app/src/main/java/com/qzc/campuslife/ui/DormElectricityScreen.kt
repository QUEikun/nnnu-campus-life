package com.qzc.campuslife.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.qzc.campuslife.data.ELECTRICITY_LOGIN_URL
import com.qzc.campuslife.data.ElectricityPortalPolicy
import com.qzc.campuslife.data.ElectricityReadingParser
import com.qzc.campuslife.data.ElectricitySnapshot
import com.qzc.campuslife.data.IcsStore
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val ELECTRICITY_CACHE_KEY = "dorm_electricity_snapshot_v1"

private object ElectricityCache {
    fun load(context: Context): ElectricitySnapshot? = runCatching {
        val raw = IcsStore.prefs(context).getString(ELECTRICITY_CACHE_KEY, "").orEmpty()
        if (raw.isBlank()) return null
        val json = JSONObject(raw)
        val timestamp = json.optLong("observedAt", 0L)
        if (timestamp <= 0L) return null
        val items = json.getJSONArray("readings")
        // Revalidate cached text with the same strict parser; never display arbitrary JSON.
        val lines = (0 until minOf(items.length(), 2)).map { i ->
            val item = items.getJSONObject(i)
            item.getString("label") + "：" + item.getString("value")
        }
        val readings = ElectricityReadingParser.parse("宿舍电费\n" + lines.joinToString("\n"))
        if (readings.isEmpty()) return null
        ElectricitySnapshot(readings, timestamp, ElectricityPortalPolicy.safeRefreshUrl(json.optString("refreshUrl")))
    }.getOrNull()

    fun save(context: Context, snapshot: ElectricitySnapshot) {
        val readings = JSONArray()
        snapshot.readings.forEach {
            readings.put(JSONObject().put("label", it.sourceLabel).put("value", it.value))
        }
        val json = JSONObject()
            .put("observedAt", snapshot.observedAt)
            .put("readings", readings)
            .put("refreshUrl", snapshot.refreshUrl.orEmpty())
        // Only actual displayed numeric fields, timestamp and a query-free verified GET route.
        // No full HTML, room/account identifiers, credentials, tokens or copied cookies.
        IcsStore.prefs(context).edit().putString(ELECTRICITY_CACHE_KEY, json.toString()).apply()
    }

    fun clear(context: Context) {
        IcsStore.prefs(context).edit().remove(ELECTRICITY_CACHE_KEY).apply()
    }
}

private enum class ElectricityState {
    CHECKING, CURRENT, NEED_LOGIN, NEED_SELECTION, FAILED
}

/** Only ask the trusted official page for visible labels and adjacent text. Read no
 * input values, no cookies, no account/password fields. No JS bridge or submission. */
private const val READ_ELECTRICITY_JS = """
    (() => {
      const visible = el => {
        const s = getComputedStyle(el);
        const r = el.getBoundingClientRect();
        return s.visibility !== 'hidden' && s.display !== 'none' && r.width > 0 && r.height > 0;
      };
      const login = Array.from(document.querySelectorAll('input[type=password]')).some(visible);
      if (login) return JSON.stringify({ login: true, text: '' });
      const body = document.body;
      if (!body) return JSON.stringify({ login: false, text: '' });
      const lines = body.innerText.slice(0, 80000).split(/\r?\n/).map(s => s.trim()).filter(Boolean);
      const picked = [];
      // Emit only a context marker plus exact label/number pairs, never general
      // page text which might contain a student's name, room or other details.
      if (lines.some(s => /(电费|电量|用电)/.test(s))) picked.push('宿舍电费');
      const label = /^(当前电费余额|宿舍电费余额|剩余电费|电费余额|剩余金额|当前余额|账户余额|可用余额|余额|当前剩余电量|宿舍剩余电量|剩余可用电量|剩余电量|可用电量|剩余度数|剩余用电量)\s*(?:[（(]\s*(?:元|度|千瓦时|kWh|CNY|RMB)\s*[）)])?\s*[:：]?\s*(.*)$/i;
      const value = /^(?:(?:¥|￥|CNY|RMB)\s*)?[+\-]?(?:\d{1,3}(?:,\d{3}){1,2}|\d{1,9})(?:\.\d{1,6})?\s*(?:元|度|千瓦时|kWh|CNY|RMB)?$/i;
      for (let i = 0; i < Math.min(lines.length, 4000); i++) {
        if (lines[i].length > 200) continue;
        const m = label.exec(lines[i]);
        if (!m) continue;
        if (m[2] && value.test(m[2].trim())) picked.push(lines[i]);
        else if (!m[2] && i + 1 < lines.length && value.test(lines[i + 1])) picked.push(lines[i], lines[i + 1]);
      }
      return JSON.stringify({login: false, text: picked.join('\n')});
    })()
"""

/**
 * Keeps the same official WebView alive when changing between the native view and
 * the user-controlled webpage. Session cookies remain in Android WebView. Refresh
 * loads only an observed and verified GET route, or the supplied login entry.
 */
private class ElectricitySession(private val context: Context) {
    var snapshot by mutableStateOf(ElectricityCache.load(context))
        private set
    var state by mutableStateOf(ElectricityState.CHECKING)
        private set
    var message by mutableStateOf("正在检查电费服务会话…")
        private set
    var showWeb by mutableStateOf(false)
        private set
    var loading by mutableStateOf(true)
        private set

    private val handler = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private var generation = 0
    private var mainFailed = false
    private var userOpenedOfficial = false
    @Volatile private var lastMainGet: String? = null

    @SuppressLint("SetJavaScriptEnabled")
    fun attach(view: WebView) {
        web = view
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            cacheMode = WebSettings.LOAD_NO_CACHE
            setGeolocationEnabled(false)
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, false)
        view.webChromeClient = WebChromeClient()
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (!request.isForMainFrame) return request.url.scheme != "https"
                if (ElectricityPortalPolicy.isSchoolUrl(url)) return false
                fail("已阻止离开学校 HTTPS 服务；请在官方网页完成相关操作。")
                return true
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (request.isForMainFrame) {
                    lastMainGet = request.url.toString().takeIf {
                        request.method.equals("GET", ignoreCase = true) && ElectricityPortalPolicy.isElectricityUrl(it)
                    }
                }
                return null
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                handler.removeCallbacksAndMessages(null)
                val token = ++generation
                mainFailed = false
                if (!ElectricityPortalPolicy.isSchoolUrl(url)) {
                    view.stopLoading()
                    fail("非学校 HTTPS 页面已被阻止。")
                    return
                }
                state = ElectricityState.CHECKING
                loading = true
                message = "正在访问学校电费服务…"
                handler.postDelayed({
                    if (generation == token && loading) {
                        view.stopLoading()
                        fail("打开学校电费网页超时。请确认校园网或网络连接后重试。")
                    }
                }, 20_000L)
            }

            override fun onPageFinished(view: WebView, url: String?) {
                super.onPageFinished(view, url)
                if (mainFailed || view !== web) return
                loading = false
                CookieManager.getInstance().flush()
                scheduleRead()
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) fail("学校电费网页暂时无法连接。请确认校园网或网络连接。")
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                if (!request.isForMainFrame) return
                if (errorResponse.statusCode == 401) {
                    handler.removeCallbacksAndMessages(null)
                    mainFailed = true
                    loading = false
                    state = ElectricityState.NEED_LOGIN
                    message = "学校电费会话需要重新登录。"
                } else fail("学校电费服务暂不可用（HTTP ${errorResponse.statusCode}）。")
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                // Never proceed through a certificate error.
                handler.cancel()
                fail("学校网页证书验证失败，已停止访问。")
            }
        }
        refresh()
    }

    private fun fail(reason: String) {
        handler.removeCallbacksAndMessages(null)
        ++generation
        mainFailed = true
        loading = false
        state = ElectricityState.FAILED
        message = reason
    }

    private fun loadEntry(url: String) {
        handler.removeCallbacksAndMessages(null)
        ++generation
        mainFailed = false
        lastMainGet = null
        state = ElectricityState.CHECKING
        loading = true
        message = "正在刷新学校电费数据…"
        web?.loadUrl(url)
    }

    fun refresh() {
        // GET the known query-free observed page; otherwise ask the official entry
        // to restore its session. Do not use WebView.reload() (could repeat a POST).
        val target = ElectricityPortalPolicy.safeRefreshUrl(snapshot?.refreshUrl) ?: ELECTRICITY_LOGIN_URL
        loadEntry(target)
    }

    fun openOfficial() {
        userOpenedOfficial = true
        showWeb = true
        val view = web ?: return
        if (mainFailed || !ElectricityPortalPolicy.isSchoolUrl(view.url)) {
            loadEntry(ELECTRICITY_LOGIN_URL)
        }
    }

    fun closeOfficial() {
        showWeb = false
        if (!mainFailed && !loading) scheduleRead()
    }

    fun readCurrent() {
        if (!loading && !mainFailed) scheduleRead()
        else if (mainFailed) loadEntry(ELECTRICITY_LOGIN_URL)
    }

    fun clearCache() {
        snapshot = null
        userOpenedOfficial = false
        ElectricityCache.clear(context)
        if (!mainFailed && !loading) {
            state = ElectricityState.NEED_SELECTION
            message = "已清除上次数据，可刷新或在官方网页查询。"
        }
    }

    private fun scheduleRead() {
        val view = web ?: return
        handler.removeCallbacksAndMessages(null)
        val token = ++generation
        if (ElectricityPortalPolicy.isLoginUrl(view.url)) {
            state = ElectricityState.NEED_LOGIN
            message = "请打开学校电费网页登录；登录由学校网页处理。"
            return
        }
        if (!ElectricityPortalPolicy.isElectricityUrl(view.url)) {
            state = ElectricityState.NEED_SELECTION
            message = "请在学校网页完成操作，再返回电费查询页。"
            return
        }
        if (snapshot == null && !userOpenedOfficial) {
            state = ElectricityState.NEED_SELECTION
            message = "请先打开官方网页完成授权和宿舍查询，应用才会读取电费数据。"
            return
        }
        state = ElectricityState.CHECKING
        message = "正在读取官方页面可见电费数据…"
        // Delayed reads also cover asynchronous content after navigation; users can
        // read again after choosing a dorm on a dynamically updated page.
        for ((delay, finalAttempt) in listOf(200L to false, 1000L to false, 2500L to false, 4500L to true)) {
            handler.postDelayed({
                if (token == generation && view === web && !mainFailed) {
                    read(view, token, finalAttempt)
                }
            }, delay)
        }
    }

    private fun read(view: WebView, token: Int, finalAttempt: Boolean) {
        val page = view.url
        if (!ElectricityPortalPolicy.isElectricityUrl(page) || ElectricityPortalPolicy.isLoginUrl(page)) return
        view.evaluateJavascript(READ_ELECTRICITY_JS) { raw ->
            if (token != generation || view !== web || view.url != page || mainFailed) return@evaluateJavascript
            val result = runCatching {
                val decoded = JSONTokener(raw ?: "null").nextValue()
                if (decoded is String) JSONObject(decoded) else decoded as? JSONObject
            }.getOrNull()
            if (result?.optBoolean("login") == true) {
                generation++
                state = ElectricityState.NEED_LOGIN
                message = "请打开学校电费网页重新登录。"
                return@evaluateJavascript
            }
            val readings = ElectricityReadingParser.parse(result?.optString("text").orEmpty())
            // Let asynchronously rendered fields settle, so a partial or temporarily
            // unambiguous page never replaces the cache before the final read.
            if (readings.isNotEmpty() && finalAttempt) {
                val refreshUrl = ElectricityPortalPolicy.safeRefreshUrl(page).takeIf { page == lastMainGet }
                val next = ElectricitySnapshot(readings, System.currentTimeMillis(), refreshUrl)
                snapshot = next
                ElectricityCache.save(context, next)
                state = ElectricityState.CURRENT
                message = "已读取学校网页显示的真实数据。"
            } else if (finalAttempt) {
                state = ElectricityState.NEED_SELECTION
                message = "未识别到明确的电费余额或剩余电量。请在官方网页选择宿舍并查询，再返回读取。"
            }
        }
    }

    fun release(view: WebView) {
        handler.removeCallbacksAndMessages(null)
        generation++
        if (web === view) web = null
        view.stopLoading()
        CookieManager.getInstance().flush()
        view.destroy()
    }
}

@Composable
fun DormElectricityScreen() {
    val context = LocalContext.current
    val session = remember(context) { ElectricitySession(context) }
    BackHandler(enabled = session.showWeb) { session.closeOfficial() }
    Column(Modifier.fillMaxSize()) {
        if (session.showWeb) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text("学校官方电费网页", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(session.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CampusOutlinedButton(
                        onClick = { session.readCurrent() },
                        enabled = !session.loading,
                        modifier = Modifier.weight(1f)
                    ) { Text(if (session.state == ElectricityState.FAILED) "重试官方入口" else "读取当前页") }
                    CampusButton(onClick = { session.closeOfficial() }, modifier = Modifier.weight(1f)) {
                        Text("返回电费页")
                    }
                }
            }
            if (session.loading || session.state == ElectricityState.CHECKING) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx -> WebView(ctx).apply { session.attach(this) } },
                update = { view ->
                    // Keep the viewport intact so the official page can render normally
                    // and never take focus/touches while hidden beneath the native view.
                    view.visibility = if (session.showWeb) View.VISIBLE else View.INVISIBLE
                    view.importantForAccessibility = if (session.showWeb)
                        View.IMPORTANT_FOR_ACCESSIBILITY_AUTO else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    view.isFocusable = session.showWeb
                    view.isFocusableInTouchMode = session.showWeb
                },
                onRelease = { session.release(it) }
            )
            if (!session.showWeb) ElectricityNativeContent(session)
        }
    }
}

@Composable
private fun ElectricityNativeContent(session: ElectricitySession) {
    val colors = MaterialTheme.colorScheme
    val snapshot = session.snapshot
    val checking = session.loading || session.state == ElectricityState.CHECKING
    val current = session.state == ElectricityState.CURRENT
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 16.dp)
    ) {
        item {
            CampusCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("宿舍电费", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        when (session.state) {
                            ElectricityState.CHECKING -> "正在刷新"
                            ElectricityState.CURRENT -> "本次读取成功"
                            ElectricityState.NEED_LOGIN -> "需要网页登录"
                            ElectricityState.NEED_SELECTION -> "需要网页查询"
                            ElectricityState.FAILED -> "暂时无法刷新"
                        },
                        style = MaterialTheme.typography.labelLarge, color = colors.primary
                    )
                    Text(session.message, style = MaterialTheme.typography.bodyMedium)
                    if (checking) LinearProgressIndicator(Modifier.fillMaxWidth())
                    HorizontalDivider(color = colors.surfaceVariant)
                    if (snapshot == null) {
                        Text("尚未读取到真实电费数据", style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
                    } else {
                        snapshot.readings.forEach { reading ->
                            Text(reading.sourceLabel, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                            Text(reading.value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                        }
                        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(snapshot.observedAt))
                        Text(
                            (if (current) "读取时间：" else "上次成功读取（缓存，非实时）：") + timestamp,
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant
                        )
                        if (!current) Text("上次数据可能已变化，也可能不是本次所选宿舍。请以官方网页为准。", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    CampusButton(onClick = { session.refresh() }, enabled = !checking, modifier = Modifier.fillMaxWidth()) {
                        Text("刷新数据")
                    }
                    if (session.state == ElectricityState.NEED_LOGIN || session.state == ElectricityState.NEED_SELECTION) {
                        CampusOutlinedButton(onClick = { session.openOfficial() }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (session.state == ElectricityState.NEED_LOGIN) "打开官方网页登录" else "打开官方网页查询")
                        }
                    }
                }
            }
        }
        item {
            CampusCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("官方网页服务", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("登录、选择宿舍和充值均由学校官方网页处理。应用只读取网页明确显示的电费字段，不保存账号密码、不自动提交充值。", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    CampusOutlinedButton(onClick = { session.openOfficial() }, modifier = Modifier.fillMaxWidth()) {
                        Text("进入官方网页 / 充值")
                    }
                    Text("wpp.nnnu.edu.cn", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    if (snapshot != null) {
                        TextButton(onClick = { session.clearCache() }, enabled = !checking) { Text("清除本地电费缓存") }
                    }
                }
            }
        }
    }
}
