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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
internal fun decodeEduAccount(stored: String): String =
    if (stored.startsWith("v2:")) SecretBox.decrypt(stored) else stored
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
    var mode by remember { mutableStateOf(EduLoginMode.ASSISTED) }
    var accepted by remember { mutableStateOf(prefs.getBoolean(EDU_COMPAT_ACK, false)) }
    var confirmTraditional by remember { mutableStateOf(false) }
    var user by remember { mutableStateOf(decodeEduAccount(prefs.getString(KEY_USER, "") ?: "")) }
    var pass by remember { mutableStateOf("") }
    var accountOpen by remember {
        mutableStateOf(user.isBlank() || decodePass(prefs.getString(KEY_PASS, "") ?: "").isBlank())
    }
    var view by remember { mutableStateOf<WebView?>(null) }
    var status by remember { mutableStateOf("正在打开学校官方教务网页…") }
    var loading by remember { mutableStateOf(true) }
    var traditionalAllowed by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    var generation by remember { mutableStateOf(0) }
    var successful by remember { mutableStateOf(false) }
    var readJob by remember { mutableStateOf<Job?>(null) }
    var pageJob by remember { mutableStateOf<Job?>(null) }
    var loadWatch by remember { mutableStateOf<Job?>(null) }
    var mainError by remember { mutableStateOf(false) }
    var alternateEntry by remember { mutableStateOf(false) }
    var reachedIdentity by remember { mutableStateOf(false) }
    var reachedCallback by remember { mutableStateOf(false) }
    var returnedToLogin by remember { mutableStateOf(false) }
    var fallbackAvailable by remember { mutableStateOf(false) }
    var fallbackOpen by remember { mutableStateOf(false) }
    var queryFallbackUsed by remember { mutableStateOf(false) }
    var autoFillGeneration by remember { mutableStateOf(-1) }

    val itemName = if (kind == EduReadKind.COURSES) "课表" else "考试安排"
    fun startUrl() = if (mode == EduLoginMode.PAGE && traditionalAllowed)
        EDU_COMPAT_TRADITIONAL_URL else eduCompatEntry(alternateEntry)

    if (!accepted) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("教务兼容登录") },
            text = { Text("默认通过学校 HTTPS 统一认证输入密码，登录后学校旧教务系统可能使用未加密的 HTTP，会话和课表数据存在被截获的风险。账号密码仅加密保存在本机，建议在可信校园网络中登录。此提示仅首次确认。") },
            confirmButton = { TextButton(onClick = {
                prefs.edit().putBoolean(EDU_COMPAT_ACK, true).apply()
                accepted = true
            }) { Text("继续登录") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("暂不登录") } }
        )
        return
    }
    fun reload() {
        val web = view ?: return
        readJob?.cancel()
        pageJob?.cancel()
        loadWatch?.cancel()
        reading = false
        loading = true
        successful = false
        mainError = false
        reachedIdentity = false
        reachedCallback = false
        returnedToLogin = false
        fallbackAvailable = false
        fallbackOpen = false
        queryFallbackUsed = false
        status = "正在打开学校官方网页…"
        web.stopLoading()
        web.loadUrl(startUrl())
    }

    fun openOfficialQuery(): Boolean {
        val web = view ?: return false
        val origin = eduOrigin(web.url, accepted) ?: return false
        queryFallbackUsed = true
        mainError = false
        fallbackOpen = false
        web.loadUrl(origin + eduQueryPath(kind))
        return true
    }

    fun grab(web: WebView, manual: Boolean = false) {
        if (successful || reading) return
        if (mainError || !isEduOrigin(web.url, accepted)) {
            if (manual) fallbackAvailable = true
            if (!isEduOrigin(web.url, accepted)) status = "请先通过学校网页完成登录，再点击抓取"
            return
        }
        val requestGeneration = generation
        reading = true
        status = "正在读取已登录的$itemName …"
        readJob = scope.launch {
            try {
                val payload = readAuthorizedEduPage(web, kind, accepted)
                if (view !== web || requestGeneration != generation) return@launch
                val verifiedOrigin = eduOrigin(web.url, accepted)
                finish(payload)
                successful = true
                fallbackOpen = false
                fallbackAvailable = false
                markEduSessionVerified(ctx, verifiedOrigin)
                status = "已读取并保存$itemName"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (view === web && requestGeneration == generation) {
                    val message = e.message ?: "读取失败，原有数据已保留"
                    val currentPath = runCatching { java.net.URI(web.url.orEmpty()).path }.getOrNull()
                    val canRetryQuery = manual && !queryFallbackUsed && currentPath != eduQueryPath(kind) &&
                        (message.contains("未识别到查询表格") || message.contains("查询接口无响应") ||
                            message.contains("查询超时"))
                    if (canRetryQuery && openOfficialQuery()) {
                        status = "首选读取未成功，正在尝试官方查询页…"
                    } else {
                        fallbackAvailable = true
                        status = message
                    }
                }
            } finally {
                if (view === web && requestGeneration == generation) reading = false
            }
        }
    }

    suspend fun fillEduAccount(web: WebView, account: String, password: String, manual: Boolean): String? {
        if (!canAssistEduLogin(web.url)) return "blocked"
        return web.evaluateEdu("""
            (function(u,p,manual){
              var orig=location.origin, path=location.pathname;
              if(orig==='https://sso.nnnu.edu.cn'){
                if(path!=='/login')return 'blocked';
                try{
                  var values=new URL(location.href).searchParams.getAll('service');
                  if(values.length!==1)return 'blocked';
                  var service=new URL(values[0]);
                  if(!['http://jw.nnnu.edu.cn','https://jw.nnnu.edu.cn'].includes(service.origin) ||
                     service.username||service.password||service.search||service.hash ||
                     !['/sso.jsp','/jsxsd/sso.jsp'].includes(service.pathname.split(';')[0]))return 'blocked';
                }catch(e){return 'blocked';}
              }else if(orig!=='https://jw.nnnu.edu.cn'||!['/jsxsd','/jsxsd/'].includes(path))return 'blocked';
              var root=orig==='https://sso.nnnu.edu.cn' ? document.getElementById('login-username') : document.getElementById('loginForm');
              if(!root)return 'noform';
              var visible=function(n){return n&&!n.disabled&&!n.readOnly&&(n.offsetWidth||n.offsetHeight)};
              var us=Array.from(root.querySelectorAll('input[type=text],input[type=tel],input[autocomplete=username],input:not([type])'))
                .filter(function(n){return visible(n)&&!/验证码|校验码|动态码|captcha|verify|sms|code/i.test((n.id||'')+' '+(n.name||'')+' '+(n.placeholder||''));});
              var ps=Array.from(root.querySelectorAll('input[type=password]')).filter(visible);
              if(us.length!==1||ps.length!==1)return 'noform';
              var ue=us[0],pe=ps[0];
              if(ue.form!==pe.form)return 'blocked';
              if(pe.form){try{if(new URL(pe.form.getAttribute('action')||location.href,location.href).origin!==orig)return 'blocked'}catch(e){return 'blocked'}}
              else if(orig!=='https://sso.nnnu.edu.cn')return 'blocked';
              var set=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set;
              function put(el,v){if(!manual&&el.value)return;set.call(el,v);el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));}
              put(ue,u);put(pe,p);
              return 'filled';
            })(${JSONObject.quote(account)},${JSONObject.quote(password)},$manual)
        """.trimIndent())
    }

    fun fillSavedAccount() {
        val web = view ?: return
        if (user.isBlank() || pass.isBlank()) {
            status = "请先填写学号与密码（仅保存在本机）"
            return
        }
        val account = user.trim()
        val password = pass
        runCatching {
            val encoded = encodePass(password)
            val encodedAccount = encodePass(account)
            require(encoded.startsWith("v2:") && encodedAccount.startsWith("v2:"))
            prefs.edit().putString(KEY_USER, encodedAccount).putString(KEY_PASS, encoded)
                .putString(KEY_URL, EDU_OFFICIAL_URL).apply()
        }.onFailure {
            status = "账号安全保存失败，仍可在官方网页手动登录"
            return
        }
        scope.launch {
            val response = fillEduAccount(web, account, password, manual = true)
            status = when(response) {
                "filled" -> "账号密码已辅助填入，请完成网页验证码并亲自点击登录"
                "blocked" -> "账号密码已加密保存在本机；请在学校 HTTPS 认证页辅助填表"
                else -> "账号密码已保存在本机；学校表单尚未就绪，可手动填写"
            }
            if (response == "filled") { accountOpen = false; pass = "" }
        }
    }

    suspend fun autoFillSavedAccount(web: WebView, g: Int): Boolean {
        if (mode != EduLoginMode.ASSISTED || autoFillGeneration == g || !canAssistEduLogin(web.url)) return false
        val account = decodeEduAccount(prefs.getString(KEY_USER, "") ?: "")
        val password = decodePass(prefs.getString(KEY_PASS, "") ?: "")
        if (account.isBlank() || password.isBlank()) { accountOpen = true; return false }
        autoFillGeneration = g
        repeat(12) {
            if (view !== web || generation != g || mainError || mode != EduLoginMode.ASSISTED) return false
            when(fillEduAccount(web, account, password, manual = false)) {
                "filled" -> { accountOpen = false; pass = ""; return true }
                "blocked" -> return false
            }
            delay(400)
        }
        fallbackAvailable = true
        return false
    }

    fun openOfficialBrowser() {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(startUrl())))
            status = "已打开官方浏览器入口；浏览器会话独立，App 无法读取外部浏览器登录数据"
        }.onFailure { status = "未找到浏览器，请在官方网页中重试" }
    }

    if (confirmTraditional) AlertDialog(
        onDismissRequest = { confirmTraditional = false },
        title = { Text("传统兼容登录") },
        text = { Text("传统教务页面使用 HTTP，输入的账号密码可能被截获。建议优先返回统一认证。若确实无法登录，请仅在你信任的网络手动操作；App 不会在 HTTP 页面辅助填密码。") },
        confirmButton = { TextButton(onClick = {
            confirmTraditional = false
            traditionalAllowed = true
            accountOpen = false
            pass = ""
            mode = EduLoginMode.PAGE
            reload()
        }) { Text("继续传统登录") } },
        dismissButton = { TextButton(onClick = { confirmTraditional = false }) { Text("返回统一认证") } }
    )

    BackHandler {
        if (fallbackOpen) fallbackOpen = false
        else if (accountOpen) { accountOpen = false; pass = "" }
        else onDismiss()
    }

    Surface(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Card(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(status, fontSize = 12.sp, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        CampusButton(onClick = { view?.let { grab(it, manual = true) } },
                            enabled = !loading && !reading && !successful,
                            modifier = Modifier.weight(1f)) {
                            Text(if (reading) "正在抓取…" else if (successful) "抓取完成" else "抓取$itemName", fontSize = 14.sp)
                        }
                        if ((fallbackAvailable || mainError || returnedToLogin) && !successful) {
                            androidx.compose.foundation.layout.Box {
                                TextButton(onClick = { fallbackOpen = true }) { Text("备用方式", fontSize = 12.sp) }
                                DropdownMenu(expanded = fallbackOpen, onDismissRequest = { fallbackOpen = false }) {
                                    if (isEduOrigin(view?.url, accepted)) {
                                        DropdownMenuItem(text = { Text("打开官方" + itemName + "查询页") },
                                            onClick = { openOfficialQuery() })
                                    }
                                    DropdownMenuItem(text = { Text(if (alternateEntry) "切换至校级认证入口" else "切换至教务系统认证入口") },
                                        onClick = {
                                            mode = EduLoginMode.SCHOOL_SSO
                                            accountOpen = false
                                            pass = ""
                                            alternateEntry = !alternateEntry
                                            reload()
                                        })
                                    DropdownMenuItem(text = { Text("账号辅助") }, onClick = {
                                        fallbackOpen = false
                                        val previous = mode
                                        mode = EduLoginMode.ASSISTED
                                        user = decodeEduAccount(prefs.getString(KEY_USER, "") ?: "")
                                        pass = decodePass(prefs.getString(KEY_PASS, "") ?: "")
                                        accountOpen = true
                                        if (previous == EduLoginMode.PAGE || !view?.url.orEmpty().startsWith("https://")) reload()
                                    })
                                    DropdownMenuItem(text = { Text("传统网页登录") }, onClick = {
                                        fallbackOpen = false
                                        if (!traditionalAllowed) confirmTraditional = true
                                        else {
                                            mode = EduLoginMode.PAGE
                                            accountOpen = false
                                            pass = ""
                                            reload()
                                        }
                                    })
                                    DropdownMenuItem(text = { Text("重试网页") }, onClick = { reload() })
                                    DropdownMenuItem(text = { Text("使用系统浏览器") }, onClick = {
                                        fallbackOpen = false
                                        openOfficialBrowser()
                                    })
                                    DropdownMenuItem(text = { Text("关闭") }, onClick = {
                                        fallbackOpen = false
                                        onDismiss()
                                    })
                                }
                            }
                        }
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
                                blockInsecureEduResource(r.url.toString(), accepted)
                            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                                if (!r.isForMainFrame) return false
                                if (isEduBrowserUrl(r.url.toString(), accepted)) return false
                                mainError = true
                                loading = false
                                status = "已阻止非学校官方入口的跳转，原数据已保留"
                                return true
                            }
                            override fun onPageStarted(v: WebView, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank() && url != "about:blank" && !isEduBrowserUrl(url, accepted)) {
                                    generation++
                                    readJob?.cancel()
                                    pageJob?.cancel()
                                    loadWatch?.cancel()
                                    mainError = true
                                    loading = false
                                    reading = false
                                    v.stopLoading()
                                    status = "已阻止不受支持的网页跳转；未向其他地址填入密码"
                                    return
                                }
                                if (isEduSsoCallback(url)) reachedCallback = true
                                if (isEduIdentityLogin(url)) {
                                    if (reachedCallback) returnedToLogin = true
                                    reachedIdentity = true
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
                                        fallbackAvailable = true
                                        status = "学校网页响应较慢，可尝试备用方式；原数据已保留"
                                    }
                                }
                            }
                            override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
                                if (r.isForMainFrame) {
                                    mainError = true
                                    loading = false
                                        status = "学校网页无法连接（${e.errorCode}）；请重试或选择传统网页登录，原数据已保留"
                                }
                            }
                            override fun onReceivedHttpError(v: WebView, r: WebResourceRequest, e: WebResourceResponse) {
                                if (r.isForMainFrame) {
                                    mainError = true
                                    loading = false
                                        status = "学校服务器返回 ${e.statusCode}；可重试或选择传统网页登录"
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
                                if (url != v.url) return
                                if (isEduSsoCallback(url)) reachedCallback = true
                                if (isEduIdentityLogin(url)) {
                                    if (reachedCallback) returnedToLogin = true
                                    reachedIdentity = true
                                }
                                loading = false
                                loadWatch?.cancel()
                                if (mainError || !isEduBrowserUrl(url, accepted)) return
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
                                    if (canAssistEduLogin(current) && autoFillSavedAccount(v, g)) {
                                        status = "已自动辅助填表，请按学校网页提示完成验证并点击登录"
                                        return@launch
                                    }
                                    if (view !== v || g != generation || mainError) return@launch
                                    when {
                                        state == "service_unavailable" -> {
                                            mainError = true
                                            invalidateEduVerification(ctx)
                                            status = "学校认证入口暂未对接，请选择传统网页登录，原数据已保留"
                                        }
                                        state == "blank" || state == null -> {
                                            fallbackAvailable = true
                                            status = "网页目前没有可见内容，可尝试备用方式"
                                        }
                                        returnedToLogin && isEduIdentityLogin(current) -> {
                                            invalidateEduVerification(ctx)
                                            status = "已返回学校统一认证登录页，认证会话尚未建立；可切换认证入口后重试。"
                                        }
                                        !isEduOrigin(current, accepted) || current.orEmpty().contains("/sso.jsp") -> {
                                            status = if (current.orEmpty().startsWith("https://sso.nnnu.edu.cn/"))
                                                if (state == "login") "已进入学校 HTTPS 统一认证，请手动完成；返回教务系统后读取$itemName"
                                                else "学校认证网页已加载，请按官网实际提示操作；未确认登录成功"
                                            else "请完成学校网页所要求的认证，返回教务系统后读取$itemName"
                                        }
                                        state == "login" -> {
                                            invalidateEduVerification(ctx)
                                            if (reachedIdentity) returnedToLogin = true
                                            status = if (reachedIdentity)
                                                "学校返回教务登录页，未建立教务会话；可切换认证入口或传统网页登录。"
                                            else "请按学校网页提示手动登录；HTTP 页面不会辅助填密码"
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

