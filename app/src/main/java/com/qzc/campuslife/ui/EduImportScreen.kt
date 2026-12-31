package com.qzc.campuslife.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.qzc.campuslife.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

internal const val DEFAULT_EDU_URL = EDU_OFFICIAL_URL
internal const val CAS_URL = EDU_OFFICIAL_SSO_URL
internal const val WXWORK_URL = EDU_OFFICIAL_SSO_URL
internal const val KEY_URL = "edu_url"
internal const val KEY_USER = "edu_user"
internal const val KEY_PASS = "edu_pass"
internal const val KEY_MODE = "edu_login_mode"
internal const val MODE_DIRECT = "direct"
internal const val MODE_CAS = "cas"
internal const val MODE_WXWORK = "wxwork"
internal fun encodePass(raw: String): String = SecretBox.encrypt(raw)
internal fun decodePass(encoded: String): String = SecretBox.decrypt(encoded)
internal fun quoteJs(s: String): String = JSONObject.quote(s)

private enum class EduLoginMode { PAGE, ASSISTED, SCHOOL_SSO }

/** The first choice is always the official website. All verification is completed by the user. */
@Composable
fun EduImportScreen(
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit,
    onImported: (List<EduCourse>) -> Unit
) {
    val context = LocalContext.current
    EduPortalScreen(EduReadKind.COURSES, modifier, onDismiss) { payload ->
        val courses = parseEduCourses(payload)
        require(courses.isNotEmpty() && courses.size == payload.optJSONArray("items")?.length() &&
            (payload.optJSONObject("stat")?.optInt("skipped") ?: 0) == 0) {
            "课表未完整解析，原课表未改动。请进入网页的课表页后重试。"
        }
        val termMatches = eduTermMatches(payload.optString("term"), IcsStore.semesterStart(context))
        require(termMatches != false) { "网页的课表学期与当前学期不一致，请切换到对应学期后再导入。" }
        onImported(courses)
    }
}

/** Shared official login/import UI, used identically for timetable and exam data. */
@Composable
internal fun EduPortalScreen(
    kind: EduReadKind,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit,
    onImported: (JSONObject) -> Unit
) {
    val ctx = LocalContext.current
    val prefs = remember(ctx) { IcsStore.prefs(ctx) }
    val scope = rememberCoroutineScope()
    val finish by rememberUpdatedState(onImported)
    var mode by remember { mutableStateOf(EduLoginMode.PAGE) }
    var fallbackUsed by remember { mutableStateOf(false) }
    var user by remember { mutableStateOf(prefs.getString(KEY_USER, "") ?: "") }
    var pass by remember { mutableStateOf("") }
    var accountOpen by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf<WebView?>(null) }
    var status by remember { mutableStateOf("正在打开学校官方教务网页…") }
    var loading by remember { mutableStateOf(true) }
    var canBack by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    var generation by remember { mutableStateOf(0) }
    var successful by remember { mutableStateOf(false) }
    var readJob by remember { mutableStateOf<Job?>(null) }
    var pageJob by remember { mutableStateOf<Job?>(null) }
    var loadWatch by remember { mutableStateOf<Job?>(null) }
    var mainError by remember { mutableStateOf(false) }

    val itemName = if (kind == EduReadKind.COURSES) "课表" else "考试安排"
    fun entryCandidates() = eduEntryCandidates(mode == EduLoginMode.SCHOOL_SSO)
    fun startUrl() = entryCandidates()[if (fallbackUsed) 1 else 0]

    fun trySecureFallback(web: WebView, failedUrl: String?): Boolean {
        if (!canTryEduFallback(failedUrl, entryCandidates().first(), fallbackUsed)) return false
        fallbackUsed = true
        accountOpen = false
        pass = ""
        generation++
        readJob?.cancel()
        pageJob?.cancel()
        loadWatch?.cancel()
        reading = false
        mainError = true // Ignore late callbacks for the failed request.
        loading = true
        status = "教务 HTTPS 入口暂不可用，正在尝试学校另一官方安全入口…"
        val alternative = entryCandidates()[1]
        web.stopLoading()
        web.post { if (view === web && fallbackUsed) web.loadUrl(alternative) }
        return true
    }

    fun reload() {
        val web = view ?: return
        readJob?.cancel()
        pageJob?.cancel()
        loadWatch?.cancel()
        reading = false
        loading = true
        successful = false
        fallbackUsed = false
        mainError = false
        status = "正在打开学校官方网页…"
        web.stopLoading()
        web.loadUrl(startUrl())
    }

    fun grab(web: WebView) {
        if (successful || reading || mainError || !isEduOrigin(web.url)) {
            if (!isEduOrigin(web.url)) status = "请先通过学校网页完成登录，再返回教务页面"
            return
        }
        val requestGeneration = generation
        reading = true
        status = "正在读取已登录的$itemName …"
        readJob = scope.launch {
            try {
                val payload = readAuthorizedEduPage(web, kind)
                if (view !== web || requestGeneration != generation) return@launch
                finish(payload)
                successful = true
                markEduSessionVerified(ctx)
                status = "已读取并保存$itemName"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (view === web && requestGeneration == generation) {
                    status = e.message ?: "读取失败，原有数据已保留"
                }
            } finally {
                if (view === web && requestGeneration == generation) reading = false
            }
        }
    }

    fun fillSavedAccount() {
        val web = view ?: return
        if (user.isBlank() || pass.isBlank()) {
            status = "请先填写学号与密码（仅保存在本机）"
            return
        }
        // User explicitly requests filling; never auto-submit, solve CAPTCHA, or inject into SSO.
        if (!isEduOrigin(web.url)) {
            status = "仅在学校官方传统教务登录页辅助填表，请在统一认证页手动登录"
            return
        }
        val account = user.trim()
        val password = pass
        // Encrypt before persisting. A failed encryption must not store plaintext.
        runCatching {
            val encoded = encodePass(password)
            require(encoded.startsWith("v2:")) { "密码无法安全保存" }
            prefs.edit().putString(KEY_USER, account).putString(KEY_PASS, encoded)
                .putString(KEY_URL, EDU_OFFICIAL_URL).apply()
        }.onFailure {
            status = "账号安全保存失败，仍可在官方网页手动登录"
            return
        }
        scope.launch {
            val response = web.evaluateEdu("""
                (function(u,p){
                  if(location.origin!=='https://jw.nnnu.edu.cn')return 'blocked';
                  var ue=document.querySelector('#userAccount,input[name=userAccount]');
                  var pe=document.querySelector('#userPassword,input[name=userPassword]');
                  if(!ue||!pe||pe.type!=='password'||(!ue.offsetWidth&&!ue.offsetHeight)||(!pe.offsetWidth&&!pe.offsetHeight))return 'noform';
                  if(ue.form!==pe.form)return 'blocked';
                  if(pe.form){try{if(new URL(pe.form.getAttribute('action')||location.href,location.href).origin!=='https://jw.nnnu.edu.cn')return 'blocked'}catch(e){return 'blocked'}}
                  var set=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;
                  set.call(ue,u);ue.dispatchEvent(new Event('input',{bubbles:true}));ue.dispatchEvent(new Event('change',{bubbles:true}));
                  set.call(pe,p);pe.dispatchEvent(new Event('input',{bubbles:true}));pe.dispatchEvent(new Event('change',{bubbles:true}));
                  return 'filled';
                })(${JSONObject.quote(account)},${JSONObject.quote(password)})
            """.trimIndent())
            status = if (response == "filled") "账号密码已辅助填入，请完成网页验证码并亲自点击登录"
                else "尚未识别到官方传统登录表单，请手动登录或再次打开网页登录"
            if (response == "filled") accountOpen = false
        }
    }

    fun openOfficialBrowser() {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(startUrl())))
            status = "已打开官方浏览器入口；浏览器会话独立；请确认地址仍为学校 HTTPS，App 无法读取外部浏览器登录数据"
        }.onFailure { status = "未找到浏览器，请在官方网页中重试" }
    }

    fun openOfficialVpn() {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(EDU_OFFICIAL_VPN_URL)))
            status = "已打开学校官网公布的 VPN；如已连接，可返回重试 HTTPS 教务。VPN 是否支持学生访问需以学校实际服务为准。"
        }.onFailure { status = "无法打开学校官方 VPN，可通过学校官网的快速链接访问" }
    }

    BackHandler { if (canBack && view?.canGoBack() == true) view?.goBack() else onDismiss() }

    Surface(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Card(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(
                            EduLoginMode.PAGE to "官方网页登录",
                            EduLoginMode.ASSISTED to "账号辅助",
                            EduLoginMode.SCHOOL_SSO to "统一认证入口"
                        ).forEach { (choice, label) ->
                            val choose: () -> Unit = {
                                if (choice != mode) {
                                    val previous = mode
                                    mode = choice
                                    accountOpen = choice == EduLoginMode.ASSISTED
                                    if (accountOpen) {
                                        user = prefs.getString(KEY_USER, "") ?: ""
                                        pass = decodePass(prefs.getString(KEY_PASS, "") ?: "")
                                    } else pass = ""
                                    if (choice == EduLoginMode.SCHOOL_SSO || previous == EduLoginMode.SCHOOL_SSO || fallbackUsed) reload()
                                } else if (choice == EduLoginMode.ASSISTED) accountOpen = !accountOpen
                            }
                            if (mode == choice) {
                                CampusButton(choose, modifier = Modifier.weight(1f)) { Text(label, fontSize = 11.sp) }
                            } else {
                                CampusOutlinedButton(choose, modifier = Modifier.weight(1f)) { Text(label, fontSize = 11.sp) }
                            }
                        }
                    }
                    Text(status, fontSize = 12.sp, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("HTTPS 安全模式 · 不传输明文凭据；无连接时保留离线课表。",
                            modifier = Modifier.weight(1f), fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { openOfficialVpn() }) { Text("官方 VPN", fontSize = 11.sp) }
                    }
                    if (mode == EduLoginMode.SCHOOL_SSO) {
                        Text("学校官网公布此入口为企业微信扫码登录；若网页提供统一身份认证，请按其实际提示操作。",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (mode == EduLoginMode.ASSISTED && accountOpen) {
                        Column(Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(user, { user = it }, label = { Text("学号") }, singleLine = true,
                                    modifier = Modifier.weight(1f))
                                OutlinedTextField(pass, { pass = it }, label = { Text("密码") }, singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    modifier = Modifier.weight(1f))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CampusButton(onClick = { fillSavedAccount() }, modifier = Modifier.weight(1f)) {
                                    Text("保存并辅助填表", fontSize = 12.sp)
                                }
                                TextButton(onClick = { accountOpen = false; pass = "" }) { Text("收起") }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        CampusOutlinedButton(onClick = { reload() }, modifier = Modifier.weight(1f)) {
                            Text("重试网页", fontSize = 12.sp)
                        }
                        CampusButton(onClick = { view?.let { grab(it) } }, enabled = !loading && !reading && !mainError,
                            modifier = Modifier.weight(1f)) { Text("读取$itemName", fontSize = 12.sp) }
                        TextButton(onClick = { openOfficialBrowser() }) { Text("浏览器", fontSize = 12.sp) }
                        TextButton(onClick = onDismiss) { Text("关闭", fontSize = 12.sp) }
                    }
                }
            }

            AndroidView(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                factory = { context ->
                    WebView(context).apply {
                        setupEduWebView(this)
                        setBackgroundColor(android.graphics.Color.WHITE)
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? =
                                blockInsecureEduResource(r.url.toString())
                            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                                if (!r.isForMainFrame) return false
                                if (isEduBrowserUrl(r.url.toString())) return false
                                mainError = true
                                loading = false
                                status = "已阻止不安全或非官方的网页跳转；请使用学校 HTTPS 或官方 VPN，原数据已保留"
                                return true
                            }
                            override fun onPageStarted(v: WebView, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank() && url != "about:blank" && !isEduBrowserUrl(url)) {
                                    generation++
                                    readJob?.cancel()
                                    pageJob?.cancel()
                                    loadWatch?.cancel()
                                    mainError = true
                                    loading = false
                                    reading = false
                                    v.stopLoading()
                                    status = "已阻止不受支持的网页跳转；未自动降级或填入密码"
                                    return
                                }
                                generation++
                                val g = generation
                                readJob?.cancel()
                                pageJob?.cancel()
                                loadWatch?.cancel()
                                reading = false
                                mainError = false
                                loading = true
                                status = "正在加载学校网页…"
                                loadWatch = scope.launch {
                                    delay(15_000)
                                    if (view === v && generation == g && loading) {
                                        if (!trySecureFallback(v, url)) status = "安全网页响应较慢，请检查校园网或官方 VPN；原数据已保留"
                                    }
                                }
                            }
                            override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
                                if (r.isForMainFrame) {
                                    if (fallbackUsed && r.url.toString().trimEnd('/') == entryCandidates().first().trimEnd('/')) return
                                    mainError = true
                                    loading = false
                                    if (!trySecureFallback(v, r.url.toString()))
                                        status = "学校 HTTPS 网页无法连接（${e.errorCode}）；请检查校园网或官方 VPN，原数据已保留"
                                }
                            }
                            override fun onReceivedHttpError(v: WebView, r: WebResourceRequest, e: WebResourceResponse) {
                                if (r.isForMainFrame) {
                                    if (fallbackUsed && r.url.toString().trimEnd('/') == entryCandidates().first().trimEnd('/')) return
                                    mainError = true
                                    loading = false
                                    if (!trySecureFallback(v, r.url.toString()))
                                        status = "安全入口返回 ${e.statusCode}；可稍后重试或通过学校官方 VPN 访问"
                                }
                            }
                            override fun onReceivedSslError(v: WebView, handler: SslErrorHandler, error: SslError) {
                                handler.cancel()
                                mainError = true
                                loading = false
                                invalidateEduVerification(ctx)
                                status = "学校网页 HTTPS 证书验证失败，已停止连接；不会绕过证书验证"
                            }
                            override fun onPageFinished(v: WebView, url: String?) {
                                if (url != v.url || (fallbackUsed && mainError && url != entryCandidates()[1])) return
                                loading = false
                                canBack = v.canGoBack()
                                loadWatch?.cancel()
                                if (mainError || !isEduBrowserUrl(url)) return
                                val g = generation
                                pageJob = scope.launch {
                                    // SSO writes its login form asynchronously after onPageFinished.
                                    // A blank first paint is not a failure and must not leave a stale error.
                                    var state: String? = null
                                    repeat(16) {
                                        if (state == null || state == "blank") {
                                            delay(500)
                                            if (view !== v || g != generation || mainError) return@launch
                                            state = v.evaluateEdu(EDU_PAGE_STATE)
                                            if (state == null || state == "blank") status = "学校网页正在加载内容，请稍候…"
                                        }
                                    }
                                    if (view !== v || g != generation || mainError) return@launch
                                    val current = v.url ?: url
                                    when {
                                        state == "service_unavailable" -> {
                                            mainError = true
                                            invalidateEduVerification(ctx)
                                            status = "学校认证提示应用未对接安全服务；请通过官方 VPN 后重试，原数据已保留"
                                        }
                                        state == "blank" || state == null -> {
                                            status = "网页目前没有可见内容，可重试或用浏览器打开官方入口"
                                        }
                                        !isEduOrigin(current) || current.orEmpty().contains("/sso.jsp") -> {
                                            status = if (current.orEmpty().startsWith("https://sso.nnnu.edu.cn/"))
                                                if (state == "login") "已进入学校 HTTPS 统一认证，请手动完成；仅在安全返回教务后读取$itemName"
                                                else "学校认证网页已加载，请按官网实际提示操作；未确认登录成功"
                                            else "请完成学校网页所要求的认证，返回教务系统后读取$itemName"
                                        }
                                        state == "login" -> {
                                            invalidateEduVerification(ctx)
                                            status = "请在学校 HTTPS 网页完成登录及验证码；账号辅助只填表，不自动提交"
                                        }
                                        state == "page" && !successful -> {
                                            status = "学校网页已加载，正在检查是否已登录"
                                            grab(v)
                                        }
                                        else -> status = "官方网页已加载"
                                    }
                                }
                            }
                        }
                        view = this
                        loadUrl(startUrl())
                    }
                },
                onRelease = {
                    readJob?.cancel()
                    pageJob?.cancel()
                    loadWatch?.cancel()
                    view = null
                    it.stopLoading()
                    it.destroy()
                }
            )
        }
    }
}

