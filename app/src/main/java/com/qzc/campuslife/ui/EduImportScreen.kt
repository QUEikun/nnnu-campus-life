package com.qzc.campuslife.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.webkit.CookieManager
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
import androidx.compose.material3.AlertDialog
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
    var compatHttp by remember { mutableStateOf(prefs.getBoolean(EDU_COMPAT_HTTP_KEY, false)) }
    var confirmCompat by remember { mutableStateOf(false) }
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
    fun startUrl() = eduEntryUrl(compatHttp, mode == EduLoginMode.SCHOOL_SSO)

    fun reload() {
        val web = view ?: return
        readJob?.cancel()
        pageJob?.cancel()
        loadWatch?.cancel()
        reading = false
        loading = true
        successful = false
        mainError = false
        status = "正在打开学校官方网页…"
        web.stopLoading()
        web.loadUrl(startUrl())
    }

    fun grab(web: WebView) {
        if (successful || reading || !isEduOrigin(web.url, compatHttp)) {
            if (!isEduOrigin(web.url, compatHttp)) status = "请先通过学校网页完成登录，再返回教务页面"
            return
        }
        val requestGeneration = generation
        reading = true
        status = "正在读取已登录的$itemName …"
        readJob = scope.launch {
            try {
                val payload = readAuthorizedEduPage(web, kind, compatHttp)
                if (view !== web || requestGeneration != generation) return@launch
                finish(payload)
                successful = true
                CookieManager.getInstance().flush()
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
        if (compatHttp) {
            status = "HTTP 连接未加密，不允许辅助填入保存的密码；请切回 HTTPS 或自行确认学校网页。"
            return
        }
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
            status = "已打开官方浏览器入口；浏览器与 App 会话独立，不能自动读取浏览器中的登录数据"
        }.onFailure { status = "未找到浏览器，请在官方网页中重试" }
    }

    if (confirmCompat) AlertDialog(
        onDismissRequest = { confirmCompat = false },
        title = { Text("启用校园网兼容入口？") },
        text = { Text("学校 HTTPS 入口可能暂时不可用。HTTP 连接未加密，登录凭据、会话和教务数据可能被网络截获。建议优先使用官网 HTTPS 或学校官方 VPN；仅在你信任的校园网络中自行决定是否继续。App 不会在 HTTP 模式自动填入或提交密码。本设置会记在本机，也可随时切回 HTTPS。") },
        confirmButton = { TextButton(onClick = {
            confirmCompat = false
            compatHttp = true
            accountOpen = false
            pass = ""
            if (mode == EduLoginMode.ASSISTED) mode = EduLoginMode.PAGE
            prefs.edit().putBoolean(EDU_COMPAT_HTTP_KEY, true).apply()
            reload()
        }) { Text("我了解风险，继续 HTTP") } },
        dismissButton = { TextButton(onClick = { confirmCompat = false }) { Text("保持 HTTPS") } }
    )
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
                                if (choice == EduLoginMode.ASSISTED && compatHttp) {
                                    accountOpen = false
                                    pass = ""
                                    status = "HTTP 兼容模式不允许辅助填入密码，请切回 HTTPS 或手动登录。"
                                } else if (choice != mode) {
                                    val previous = mode
                                    mode = choice
                                    accountOpen = choice == EduLoginMode.ASSISTED
                                    if (accountOpen) {
                                        user = prefs.getString(KEY_USER, "") ?: ""
                                        pass = decodePass(prefs.getString(KEY_PASS, "") ?: "")
                                    } else pass = ""
                                    if (choice == EduLoginMode.SCHOOL_SSO || previous == EduLoginMode.SCHOOL_SSO) reload()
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
                        Text(
                            if (compatHttp) "HTTP 兼容 · 未加密，请勿在不可信网络登录"
                            else "HTTPS 安全入口 · 连接失败时可选择校园网兼容",
                            fontSize = 11.sp,
                            color = if (compatHttp) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            if (compatHttp) {
                                compatHttp = false
                                accountOpen = false
                                pass = ""
                                prefs.edit().remove(EDU_COMPAT_HTTP_KEY).apply()
                                reload()
                            } else confirmCompat = true
                        }) { Text(if (compatHttp) "切回 HTTPS" else "HTTP 兼容", fontSize = 11.sp) }
                    }
                    if (mode == EduLoginMode.SCHOOL_SSO) {
                        Text("学校官网公布此入口为企业微信扫码登录；若网页提供统一身份认证，请按其实际提示操作。",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (mode == EduLoginMode.ASSISTED && accountOpen && !compatHttp) {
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
                        CampusButton(onClick = { view?.let { grab(it) } }, enabled = !loading && !reading,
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
                            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                                if (!r.isForMainFrame) return false
                                if (isEduBrowserUrl(r.url.toString(), compatHttp)) return false
                                mainError = true
                                loading = false
                                status = "网页尝试打开 App 不支持的入口，请用学校官方浏览器继续；不会向该地址填表"
                                return true
                            }
                            override fun onPageStarted(v: WebView, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank() && url != "about:blank" && !isEduBrowserUrl(url, compatHttp)) {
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
                                        status = "网页响应较慢，请检查校园网；可重试网页或使用浏览器"
                                    }
                                }
                            }
                            override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
                                if (r.isForMainFrame) {
                                    mainError = true
                                    loading = false
                                    status = "学校网页无法连接（${e.errorCode}），请检查校园网或选择兼容入口重试"
                                }
                            }
                            override fun onReceivedHttpError(v: WebView, r: WebResourceRequest, e: WebResourceResponse) {
                                if (r.isForMainFrame) {
                                    mainError = true
                                    loading = false
                                    status = "学校服务器返回 ${e.statusCode}，可稍后重试、使用浏览器或选择兼容入口"
                                }
                            }
                            override fun onReceivedSslError(v: WebView, handler: SslErrorHandler, error: SslError) {
                                handler.cancel()
                                mainError = true
                                loading = false
                                status = "学校网页 HTTPS 证书验证失败，已停止连接；不会绕过证书验证"
                            }
                            override fun onPageFinished(v: WebView, url: String?) {
                                loading = false
                                canBack = v.canGoBack()
                                loadWatch?.cancel()
                                if (mainError || !isEduBrowserUrl(url, compatHttp)) return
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
                                        state == "blank" || state == null -> {
                                            status = "网页目前没有可见内容，可重试或用浏览器打开官方入口"
                                        }
                                        !isEduOrigin(current, compatHttp) || current.orEmpty().contains("/sso.jsp") -> {
                                            status = if (current.orEmpty().startsWith("https://sso.nnnu.edu.cn/"))
                                                "已进入学校 HTTPS 统一认证，请手动完成；返回教务后读取$itemName"
                                            else "请完成学校网页所要求的认证，返回教务系统后读取$itemName"
                                        }
                                        state == "login" -> {
                                            status = if (compatHttp) "HTTP 未加密，请自行确认是否在可信网络手动登录；App 不会填入密码。" else "请在官方网页完成登录及验证码；账号辅助只填表，不自动提交"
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

