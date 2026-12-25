package com.qzc.campuslife.ui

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
import com.qzc.campuslife.data.ExamItem
import com.qzc.campuslife.data.IcsStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * 校内考试安排查询（App 内完成，不跳浏览器）。
 *
 * 登录方式和课表完全共用一套「三态登录」（同读 edu_login_mode）：
 * ① 教务直登：自动填学号密码，你只输 4 位验证码；
 * ② 统一身份认证：打开 CAS，你自己登（脚本填不进去），回到 jw 域名后自动抓；
 * ③ 企业微信：只在企业微信 App 里免密生效，这里只负责复制链接过去。
 *
 * 教务内页结构各校不同，所以解析是「先按候选地址找、再顺着学期参数找、实在不行解析当前页」。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EduExamScreen(onDismiss: () -> Unit, onImported: (List<ExamItem>) -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { IcsStore.prefs(ctx) }

    var url by remember { mutableStateOf(prefs.getString(KEY_URL, DEFAULT_EDU_URL) ?: DEFAULT_EDU_URL) }
    var user by remember { mutableStateOf(prefs.getString(KEY_USER, "") ?: "") }
    var pass by remember { mutableStateOf(decodePass(prefs.getString(KEY_PASS, "") ?: "")) }
    // 和课表同一个键：在哪儿切的登录方式，另一边也跟着走
    var mode by remember { mutableStateOf(prefs.getString(KEY_MODE, MODE_DIRECT) ?: MODE_DIRECT) }

    var webRef by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    // 初始文案必须和 reload() 一致地以「正在打开」开头，否则 onPageFinished 不会把它换成「已就绪」
    var status by remember {
        mutableStateOf(if (mode == MODE_CAS) "正在打开统一身份认证…" else "正在打开教务…")
    }
    var autoMode by remember { mutableStateOf(false) }
    var grabbed by remember { mutableStateOf(false) }
    var grabTries by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var panelOpen by remember { mutableStateOf(true) }
    var lastError by remember { mutableStateOf(false) }

    fun targetUrl(): String = when {
        mode == MODE_CAS -> CAS_URL
        url.isBlank() -> DEFAULT_EDU_URL
        else -> url.trim()
    }

    fun saveAccount() {
        prefs.edit()
            .putString(KEY_URL, url.trim())
            .putString(KEY_USER, user.trim())
            .putString(KEY_PASS, encodePass(pass))
            .putString(KEY_MODE, mode)
            .apply()
    }

    /** 切方式 / 刷新都走这里：清 Cookie 与缓存再重新加载，否则旧会话会把人立刻「当成已登录」弹回去 */
    fun reload(clearSession: Boolean) {
        val wv = webRef ?: return
        // 统一身份认证页用系统默认 UA 就好：移动版页面本身没问题，之前白屏是页面高度塌成 0
        runCatching {
            wv.settings.userAgentString = null
            wv.settings.loadWithOverviewMode = false
        }
        grabbed = false
        grabTries = 0
        autoMode = false
        lastError = false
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
        panelOpen = false
        status = if (mode == MODE_CAS) "正在打开统一身份认证…" else "正在打开教务…"
        wv.loadUrl(targetUrl())
    }

    fun requestGrab(wv: WebView) {
        grabTries++
        status = "正在找考试安排…"
        wv.evaluateJavascript(GRAB_EXAM_JS, null)
    }

    fun acceptExams(items: JSONArray?): Boolean {
        if (items == null || items.length() == 0) return false
        val list = mutableListOf<ExamItem>()
        for (i in 0 until items.length()) {
            val o = items.getJSONObject(i)
            val name = o.optString("n").trim()
            val time = o.optString("t").trim()
            val place = o.optString("p").trim()
            val seat = o.optString("s").trim()
            if (name.isBlank() && time.isBlank()) continue
            list += ExamItem(name, time, place, seat)
        }
        if (list.isEmpty()) return false
        grabbed = true
        autoMode = false
        status = "抓到 ${list.size} 条考试安排，已存下"
        onImported(list)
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

            /** 页面红字（「该账号不存在或密码错误」之类）原样搬过来，不再静默失败 */
            "msg" -> {
                val text = obj.optString("text").trim()
                if (text.isNotBlank()) status = "服务器返回：$text"
            }

            "ready" -> {
                if (!autoMode || grabbed || grabTries >= 3) return
                val wv = webRef ?: return
                Handler(Looper.getMainLooper()).postDelayed({ requestGrab(wv) }, 700)
            }

            "grabbed" -> {
                if (!acceptExams(obj.optJSONArray("items"))) {
                    status = "这一页没找到考试表，先用页面上的菜单点到「考试安排」，再点「抓当前页」"
                }
            }

            "html" -> {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("教务页面", obj.optString("html")))
                status = "没认出考试表，页面已复制到剪贴板，发给我就能改规则"
            }
        }
    }

    fun startOneKey() {
        // 企业微信只能在企业微信 App 里走 OAuth，第三方 WebView 做不了，所以只把链接递过去
        if (mode == MODE_WXWORK) {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("教务登录", WXWORK_URL))
            launchFirstAvailable(ctx, listOf("com.tencent.wework"))
            status = "链接已复制：在企业微信里粘贴打开就是免密进教务，考试安排在那边看"
            return
        }
        val wv = webRef ?: return
        if (pass.isBlank()) {
            status = if (mode == MODE_CAS) "先把统一身份认证密码填上（和校园网、课表共用一份）"
            else "先把学号和密码填上（和课表共用一份）"
            return
        }
        if (mode == MODE_DIRECT && user.isBlank()) {
            status = "先把学号填上（和课表共用一份）"
            return
        }
        saveAccount()
        reload(clearSession = true)
        autoMode = true
        status = if (mode == MODE_CAS) "正在打开统一身份认证…" else "正在打开教务…"
    }

    BackHandler { if (canGoBack) webRef?.goBack() else onDismiss() }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Card(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // 三态登录：教务直登 / 统一身份认证 / 企业微信，和课表同一套
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ModeBtn("教务直登", mode == MODE_DIRECT, Modifier.weight(1f)) {
                            // 再点一次当前方式＝重来一遍，省得找不到「刷新」
                            mode = MODE_DIRECT
                            saveAccount()
                            reload(clearSession = true)
                        }
                        ModeBtn("统一身份", mode == MODE_CAS, Modifier.weight(1f)) {
                            mode = MODE_CAS
                            saveAccount()
                            reload(clearSession = true)
                        }
                        ModeBtn("企业微信", mode == MODE_WXWORK, Modifier.weight(1f)) {
                            if (mode != MODE_WXWORK) {
                                mode = MODE_WXWORK
                                saveAccount()
                                status = "企业微信：点「复制链接」去企业微信里打开教务，考试安排在那边看"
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
                                    OutlinedTextField(
                                        value = url,
                                        onValueChange = { url = it },
                                        label = { Text("教务网址") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        "直登：自动填好学号密码，你只输 4 位验证码，登进来自动抓考试安排。",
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
                                        "学号密码会自动填进认证页并自动点登录，成功后被带回教务，直接抓考试安排；" +
                                                "要是这一页出现验证码，填一下再点「登录」就行。这里用的是统一身份认证密码。",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                else -> {
                                    OutlinedButton(onClick = {
                                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("教务登录", WXWORK_URL))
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
                                    Text(
                                        "企业微信扫码登录只在企业微信App 里生效，外部 WebView 接管不了那个会话。" +
                                                "所以这条路是在企业微信里看考试安排；想抓进 App，换成「教务直登」或「统一身份」。",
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
                                            else -> "一键登录查考试"
                                        },
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                OutlinedButton(
                                    onClick = { reload(clearSession = true) },
                                    enabled = !loading
                                ) { Text("刷新", maxLines = 1, softWrap = false) }
                                OutlinedButton(onClick = onDismiss) { Text("关闭", maxLines = 1, softWrap = false) }
                            }
                            OutlinedButton(
                                onClick = {
                                    autoMode = false
                                    webRef?.let { requestGrab(it) }
                                },
                                enabled = !loading,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("抓当前页", maxLines = 1) }
                            // 统一身份认证页在 App 内嵌 WebView 里会被页面自己的脚本卡成白屏，
                            // 用手机浏览器打开同一个地址是正常的，所以留一个出口
                            if (mode == MODE_CAS) {
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            ctx.startActivity(
                                                android.content.Intent(
                                                    android.content.Intent.ACTION_VIEW,
                                                    android.net.Uri.parse(CAS_URL)
                                                )
                                            )
                                        }
                                        status = "已交给手机浏览器打开；在浏览器里登录完，回 App 点「刷新」再看"
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("改用手机浏览器", maxLines = 1) }
                            }
                        }
                    }
                }
            }

            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 6.dp),
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.loadsImagesAutomatically = true
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = false
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.textZoom = 100
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        // 旧的 conwork.js 缓存是「encoded 与真实密码不一致」的常见元凶，进来先清
                        clearCache(true)

                        addJavascriptInterface(object {
                            @JavascriptInterface
                            fun post(json: String) {
                                Handler(Looper.getMainLooper()).post { handlePayload(json) }
                            }
                        }, "campusBridge")

                        // 页面自己抛错时把话搬出来，省得只见白屏
                        webChromeClient = object : android.webkit.WebChromeClient() {
                            override fun onConsoleMessage(m: android.webkit.ConsoleMessage?): Boolean {
                                val t = m?.message().orEmpty()
                                android.util.Log.e("CAMPUS_JS", "${m?.messageLevel()} ${m?.sourceId()}:${m?.lineNumber()} $t")
                                if (t.contains("Uncaught") || t.contains("ERROR", true)) {
                                    status = "页面报错：${t.take(80)}"
                                }
                                return true
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(
                                view: WebView?,
                                url: String?,
                                favicon: android.graphics.Bitmap?
                            ) {
                                loading = true
                                lastError = false
                                super.onPageStarted(view, url, favicon)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: android.webkit.WebResourceRequest?,
                                error: android.webkit.WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    loading = false
                                    lastError = true
                                    status = "网页打不开（${error?.description ?: "网络错误"}）：先确认网络，再点「刷新」"
                                }
                            }

                            override fun onPageFinished(view: WebView?, pageUrl: String?) {
                                loading = false
                                panelOpen = false
                                if (!lastError && status.startsWith("正在打开")) {
                                    status = if (mode == MODE_CAS)
                                        "统一身份认证页已打开：优先用存好的学号密码自动登录；要验证码就在这里填一下"
                                    else
                                        "教务登录页已就绪：账号密码已填好，输 4 位验证码点「登录」"
                                }
                                canGoBack = view?.canGoBack() == true
                                if (view == null) return
                                view.evaluateJavascript(MOBILE_CSS_JS, null)
                                if (mode == MODE_CAS && pageUrl?.contains("sso.nnnu.edu.cn") == true) {
                                    // 统一身份认证页：钉高度（否则整页高度算成 0、看着是白屏）+ 自动填 + 自动点登录
                                    view.evaluateJavascript(
                                        "($CAS_AUTOFILL_JS)(${quoteJs(user.trim())},${quoteJs(pass)})",
                                        null
                                    )
                                }
                                // 只有直登模式才往页面里写账号密码；统一身份认证走上面的自动登录
                                val u = if (mode == MODE_DIRECT) user.trim() else ""
                                val p = if (mode == MODE_DIRECT) pass else ""
                                val quiet = if (mode == MODE_CAS) "true" else "false"
                                view.evaluateJavascript(
                                    "($DETECT_JS)(${quoteJs(u)},${quoteJs(p)},$quiet)",
                                    null
                                )
                                // CAS 成功后会被带回 jw.nnnu.edu.cn，这时候自动抓；sso.jsp 是未登录时的回弹，不算成功
                                if (mode == MODE_CAS && pageUrl?.contains("jw.nnnu.edu.cn") == true &&
                                    !pageUrl.contains("sso.jsp") && !grabbed && grabTries < 3
                                ) {
                                    Handler(Looper.getMainLooper()).postDelayed({ requestGrab(view) }, 1200)
                                }
                            }
                        }
                        // 统一身份认证页用系统默认 UA（之前误以为要桌面 UA，其实白屏是页面高度算成 0）
                        if (mode == MODE_CAS) {
                            settings.userAgentString = null
                            settings.loadWithOverviewMode = false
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

/**
 * 抓考试安排（按强智教务的真实路径）：
 * 1. 先看当前页 / iframe 里有没有考试表（用户可能已经点到考试安排页了）；
 * 2. 空就取当前学年学期（#xnxqid），直接 GET catalog/xsksap_list?xnxqid=学期；
 * 3. 再不行拉 xsksap_query 表单页，从里面读学期再查一次；
 * 4. 最后试不带参数的列表页。
 * 表格按列头认列：课程名称 → 名称，考试时间 → 时间，考场/考试地点 → 地点，座位号 → 座位。
 */
private const val GRAB_EXAM_JS = """
(function(){
  function txt(el){ return (el.innerText||'').replace(/\s+/g,' ').trim(); }
  function norm(s){ return (s||'').replace(/\s/g,''); }
  function parseTables(root){
    var out=[];
    var tables=[].slice.call(root.querySelectorAll('table'));
    for(var ti=0;ti<tables.length;ti++){
      var rows=[].slice.call(tables[ti].rows||[]);
      if(rows.length<2) continue;
      for(var hi=0;hi<Math.min(4,rows.length);hi++){
        var head=[].slice.call(rows[hi].cells).map(txt);
        var joined=norm(head.join('|'));
        if(!/考试|时间|地点|考场|座位/.test(joined)) continue;
        var cName=-1,cTime=-1,cPlace=-1,cSeat=-1,cNo=-1,k,h;
        for(k=0;k<head.length;k++){
          h=norm(head[k]);
          if(cName<0 && /^(课程名称|科目名称|考试名称|课程名|科目)$/.test(h)) cName=k;
          if(cTime<0 && /^(考试时间|考试日期|时间|日期)$/.test(h)) cTime=k;
          if(cPlace<0 && /^(考场|考试地点|地点|教室)$/.test(h)) cPlace=k;
          if(cSeat<0 && /^座位号?$/.test(h)) cSeat=k;
          if(cNo<0 && /^序号$/.test(h)) cNo=k;
        }
        for(k=0;k<head.length && cName<0;k++){ if(/课程|科目/.test(norm(head[k]))) cName=k; }
        for(k=0;k<head.length && cTime<0;k++){ if(/时间|日期/.test(norm(head[k]))) cTime=k; }
        for(k=0;k<head.length && cPlace<0;k++){ if(/地点|教室|考场/.test(norm(head[k]))) cPlace=k; }
        if(cTime<0 && cPlace<0) continue;
        var got=[];
        for(var ri=hi+1;ri<rows.length;ri++){
          var cs=[].slice.call(rows[ri].cells).map(txt);
          var n=cName>=0?(cs[cName]||''):'';
          if(!n && cNo>=0) n=(cs[cNo+1]||'');
          var t=cTime>=0?(cs[cTime]||''):'';
          var p=cPlace>=0?(cs[cPlace]||''):'';
          var s=cSeat>=0?(cs[cSeat]||''):'';
          if(!n) continue;
          if(/^(序号|课程名称|课程编号|课程|科目|未查询到数据)$/.test(norm(n))) continue;
          if(!t && !p) continue;
          got.push({n:n,t:t,p:p,s:s});
          if(got.length>=300) break;
        }
        if(got.length) out=out.concat(got);
        if(out.length) return out;
      }
    }
    return out;
  }
  function scanFrames(){
    var r=[];
    try{ r=r.concat(parseTables(document)); }catch(e){}
    var fs=[];
    try{ fs=[].slice.call(document.querySelectorAll('iframe,frame')); }catch(e){}
    for(var i=0;i<fs.length;i++){
      try{
        var doc=fs[i].contentDocument;
        if(doc) r=r.concat(parseTables(doc));
      }catch(e){}
    }
    return r;
  }
  function finish(items){
    if(items && items.length){
      campusBridge.post(JSON.stringify({type:'grabbed',items:items}));
    }else{
      campusBridge.post(JSON.stringify({type:'html',html:document.documentElement.outerHTML.slice(0,200000)}));
    }
  }
  function isLogin(t){
    return t.indexOf('id="loginForm"')>=0 || t.indexOf('id="userAccount"')>=0;
  }
  function termOf(doc){
    try{
      var el=doc.querySelector('#xnxqid');
      if(!el) return '';
      if(el.tagName==='SELECT'){
        var op=el.options[el.selectedIndex];
        return (op && op.value) || el.value || '';
      }
      return el.value || '';
    }catch(e){ return ''; }
  }

  var now=scanFrames();
  if(now && now.length){ finish(now); return; }

  function get(u){
    return fetch(u,{credentials:'include'}).then(function(r){ return r.text(); });
  }
  function parseHtml(t){
    var d=document.createElement('div');
    d.innerHTML=t;
    return d;
  }

  var steps=['/jsxsd/xsks/xsksap_query','/jsxsd/xsks/xsksap_list'];
  var t0=termOf(document);
  if(t0) steps.unshift('/jsxsd/xsks/xsksap_list?xnxqid='+encodeURIComponent(t0));

  var i=0;
  function next(){
    if(i>=steps.length){ finish(scanFrames()); return; }
    var u=steps[i++];
    get(u).then(function(t){
      if(isLogin(t)){ campusBridge.post(JSON.stringify({type:'login',filled:false})); return; }
      var d=parseHtml(t);
      var items=parseTables(d);
      if(items && items.length){ finish(items); return; }
      if(u.indexOf('xsksap_query')>=0){
        var v=termOf(d);
        if(v){
          get('/jsxsd/xsks/xsksap_list?xnxqid='+encodeURIComponent(v)).then(function(t2){
            if(isLogin(t2)){ campusBridge.post(JSON.stringify({type:'login',filled:false})); return; }
            var it2=parseTables(parseHtml(t2));
            if(it2 && it2.length){ finish(it2); } else { next(); }
          }).catch(function(){ next(); });
          return;
        }
      }
      next();
    }).catch(function(){ next(); });
  }
  next();
})()
"""

