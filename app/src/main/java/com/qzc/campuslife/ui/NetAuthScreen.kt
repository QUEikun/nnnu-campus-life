package com.qzc.campuslife.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.qzc.campuslife.data.CampusNetAuth
import com.qzc.campuslife.data.IcsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 校园网（教学办公区）：教室 / 图书馆 / 办公室的实名认证。
 * 账号只录一次，之后靠后台静默重放认证，用户感受就是「免认证」。
 */
@Composable
fun NetAuthScreen() {
    val ctx = LocalContext.current
    val prefs = remember { IcsStore.prefs(ctx) }
    val scope = rememberCoroutineScope()

    var user by remember { mutableStateOf(prefs.getString(CampusNetAuth.KEY_USER, "") ?: "") }
    var pass by remember {
        mutableStateOf(decodePass(prefs.getString(CampusNetAuth.KEY_PASS, "") ?: ""))
    }
    var auto by remember { mutableStateOf(prefs.getBoolean(CampusNetAuth.KEY_AUTO, false)) }
    // 认证网关地址由使用者自己填，代码里不带任何学校地址
    var gwText by remember {
        mutableStateOf(prefs.getString(CampusNetAuth.KEY_GATEWAYS, "") ?: "")
    }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("点「检测状态」看看现在是不是已经能上网") }
    var gateway by remember { mutableStateOf<String?>(null) }
    var showWeb by remember { mutableStateOf(false) }
    var webUrl by remember { mutableStateOf<String?>(null) }
    var webAuto by remember { mutableStateOf(false) }

    fun save() {
        prefs.edit()
            .putString(CampusNetAuth.KEY_USER, user.trim())
            .putString(CampusNetAuth.KEY_PASS, encodePass(pass))
            .putBoolean(CampusNetAuth.KEY_AUTO, auto)
            .putString(CampusNetAuth.KEY_GATEWAYS, gwText.trim())
            .apply()
    }

    fun check() {
        busy = true
        status = "检测中…"
        scope.launch {
            val st = withContext(Dispatchers.IO) { CampusNetAuth.probe(ctx) }
            gateway = st.gateway
            status = when {
                st.online -> "已认证，能从 Wi-Fi 正常上外网。"
                !st.onWifi -> st.detail
                st.gateway != null ->
                    "还没认证：${st.detail} 当前是教学区校园网（网关 ${st.gateway}），点「一键认证」。"
                else -> "${st.detail} 也连不上学校认证网关，你可能不在教学区校园网里。"
            }
            busy = false
        }
    }

    fun oneKey() {
        save()
        if (user.isBlank() || pass.isBlank()) {
            status = "先把学号和密码填上（只存本机）"
            return
        }
        busy = true
        status = "正在检查现在的网络…"
        scope.launch {
            // 先快速探一次：已经能上网就别再走一遍门户发现 + 登录（要十来秒，纯浪费）
            val st0 = withContext(Dispatchers.IO) { CampusNetAuth.probe(ctx) }
            gateway = st0.gateway
            if (st0.online) {
                busy = false
                status = "现在已经能上外网了，不用再认证。"
                return@launch
            }
            status = "正在找认证门户并认证…"
            val res = withContext(Dispatchers.IO) {
                // 门户地址靠劫持发现；网关在 /18 这种大内网里常常没有 HTTP，不能当唯一入口
                val portal = CampusNetAuth.discoverPortal(ctx)
                val gw = CampusNetAuth.reachableGateway(ctx) ?: portal
                if (gw == null) CampusNetAuth.Result(false, "没发现认证门户，也连不上学校认证网关——先确认连着教室/图书馆的校园 WiFi")
                else CampusNetAuth.login(gw, user.trim(), pass, ctx)
            }
            status = res.message
            busy = false
            if (res.ok) {
                status = "认证成功，已能上外网"
            } else {
                // 接口打不通就让门户自己登录：内嵌页会自动填账号密码并点「登录」
                webUrl = withContext(Dispatchers.IO) { CampusNetAuth.discoverPortal(ctx) } ?: gateway
                webAuto = true
                showWeb = true
                status = res.message + " 正在用认证页兜底登录…"
            }
        }
    }

    fun openPortal() {
        busy = true
        status = "正在找认证门户…"
        scope.launch {
            // 先看现在到底通不通：已经能上网就不用开认证页（否则会打开百度之类，毫无意义）
            val st = withContext(Dispatchers.IO) { CampusNetAuth.probe(ctx) }
            gateway = st.gateway
            if (st.online) {
                busy = false
                status = "现在已经能上外网了，不用再认证。要重新认证先断开 Wi-Fi 重连。"
                return@launch
            }
            val url = withContext(Dispatchers.IO) {
                CampusNetAuth.discoverPortal(ctx) ?: st.gateway
            }
            if (url == null) {
                busy = false
                status = "没找到学校的认证门户：${st.detail} 可能不在教学区校园网里。"
                return@launch
            }
            webUrl = url
            webAuto = false
            showWeb = true
            busy = false
            status = "认证页：$url"
        }
    }

    // 进页面时：已认证就直说，没认证且开关开着就自动认证一次（不用手动点）
    LaunchedEffect(Unit) {
        val st = withContext(Dispatchers.IO) { CampusNetAuth.probe(ctx) }
        if (st.online) {
            status = "已认证：连着 Wi-Fi，也确实能上外网。"
            return@LaunchedEffect
        }
        if (prefs.getBoolean(CampusNetAuth.KEY_AUTO, false)) oneKey()
    }

    if (showWeb) {
        PortalWebView(
            url = webUrl ?: gateway ?: CampusNetAuth.gateways(ctx).firstOrNull() ?: "about:blank",
            user = user,
            pass = pass,
            autoSubmit = webAuto,
            onClose = {
                showWeb = false
                webAuto = false
                check()
            }
        )
        return
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("校园网认证", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "只对教室 / 图书馆 / 办公室的校园 WiFi 生效。宿舍是运营商代拨，这里不处理。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = user,
                        onValueChange = { user = it },
                        label = { Text("校园网账号（学号）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text("密码（和统一身份认证同一套）") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = gwText,
                        onValueChange = { gwText = it },
                        label = { Text("认证网关地址（可不填）") },
                        placeholder = { Text("例如 http://10.0.0.1，多个用逗号隔开") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "不填也能用：App 会先看联网探测被 302 劫持到哪里，从跳转地址里认出认证门户。" +
                                "填了只是多一条兜底（劫持探测偶尔拿不到跳转地址）。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { oneKey() }, enabled = !busy) { Text("一键认证") }
                        OutlinedButton(onClick = { check() }, enabled = !busy) { Text("检测状态") }
                        OutlinedButton(onClick = { openPortal() }, enabled = !busy) { Text("打开认证页") }
                    }
                    Text(status, style = MaterialTheme.typography.bodySmall)
                }
            }

            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("连上就自动认证", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "进这一页或打开 App 发现没认证就自动认证；宿舍不会误触发",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = auto,
                        onCheckedChange = {
                            auto = it
                            save()
                        }
                    )
                }
            }

            Text(
                "说明：学校的实名认证是服务端会话，绑 IP + MAC，有租期，换位置或换 AP 后会话会失效。" +
                        "所以做不到「认证一次永久免认证」，本页做的是：凭据只录一次，之后由 App 在后台静默重放，" +
                        "你看到的效果就是不用再管。",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

/* ---------------- 兜底：内嵌认证页，自动填账号密码 ---------------- */

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun PortalWebView(url: String, user: String, pass: String, autoSubmit: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var ready by remember { mutableStateOf(false) }
    var logged by remember { mutableStateOf(false) }
    var noField by remember { mutableStateOf(false) }

    // 关键：手机开着移动数据时，进程默认走 5G，校园内网 <门户IP> 会打不开（白屏）。
    // 认证页必须把整个进程绑到 Wi-Fi 这个 Network 上。
    DisposableEffect(Unit) {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val wifi = cm.allNetworks.firstOrNull {
            cm.getNetworkCapabilities(it)
                ?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
        }
        if (wifi != null) cm.bindProcessToNetwork(wifi)
        onDispose { cm.bindProcessToNetwork(null) }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    when {
                        noField -> "这一页里没有登录表单（可能已经认证了），点「关闭」回去看状态"
                        logged -> "已点登录，正在等门户结果…"
                        ready -> if (autoSubmit) "账号密码已填好，正在自动点登录…" else "账号密码已填好，点页面上的登录"
                        else -> "正在打开认证页…"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(onClick = onClose) { Text("关闭") }
            }
            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f),
                factory = { c: Context ->
                    WebView(c).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        addJavascriptInterface(object {
                            @JavascriptInterface
                            fun done() {
                                Handler(Looper.getMainLooper()).post { ready = true }
                            }

                            /** 重试几次仍然没有密码框：说明这页不是登录页，别一直假装“正在打开” */
                            @JavascriptInterface
                            fun nofield() {
                                Handler(Looper.getMainLooper()).post { noField = true }
                            }

                            /** 诊断用：把门户页自己发出的登录请求原样记下来（files/portal_submit.txt） */
                            @JavascriptInterface
                            fun log(s: String) {
                                runCatching {
                                    java.io.File(ctx.filesDir, "portal_submit.txt")
                                        .appendText(s + "\n")
                                }
                            }
                        }, "portalBridge")
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, u: String?) {
                                // 门户页面是 JS 动态拼出来的，表单一不一定在 onPageFinished 时就有，重试几次
                                val h = Handler(Looper.getMainLooper())
                                for ((delay, last) in listOf(0L to false, 1200L to false, 2600L to false, 4200L to true)) {
                                    val js = "($PORTAL_FILL_JS)(${quoteJs(user.trim())},${quoteJs(pass)},$autoSubmit,$last)"
                                    h.postDelayed({ runCatching { view?.evaluateJavascript(js, null) } }, delay)
                                }
                                if (autoSubmit) {
                                    h.postDelayed({ logged = true }, 500)
                                    // 门户登录后一般会跳成功页，留 8 秒再回去复检
                                    h.postDelayed({ onClose() }, 8000)
                                }
                            }
                        }
                        loadUrl(url)
                    }
                }
            )
        }
    }
}

/** 填账号密码；(auto=true 时) 顺手点掉页面的登录按钮 —— 让门户自己的 JS 去发请求，兼容各种加密/验证码逻辑 */
private const val PORTAL_FILL_JS = """
function(u,p,auto,last){
  try{
    var pw = document.querySelector('input[type=password]');
    if(!pw){
      if(last && window.portalBridge) window.portalBridge.nofield();
      return;
    }
    var form = pw.form || document;
    var texts = [].slice.call(form.querySelectorAll('input[type=text],input:not([type])'));
    function set(el,v){
      if(!el||!v) return;
      if(el.dataset && el.dataset.cfFilled==='1') return;
      el.value=v;
      if(el.dataset) el.dataset.cfFilled='1';
      el.dispatchEvent(new Event('input',{bubbles:true}));
      el.dispatchEvent(new Event('change',{bubbles:true}));
    }
    if(texts.length) set(texts[0],u);
    set(pw,p);
    window.portalBridge && window.portalBridge.done();
    if(auto){
      // 先把门户自己的登录请求记录下来（诊断），再点登录
      try{
        if(!window.__cfCap){
          window.__cfCap = 1;
          document.addEventListener('submit', function(ev){
            try{
              var f = ev.target, o = {t:'submit', action:f.action, method:(f.method||'get').toUpperCase()};
              [].forEach.call(f.elements||[], function(e){ if(e.name) o[e.name]=e.value; });
              window.portalBridge && window.portalBridge.log(JSON.stringify(o));
            }catch(e){}
          }, true);
          var ox = XMLHttpRequest.prototype.open;
          XMLHttpRequest.prototype.open = function(m,u){
            try{ window.portalBridge && window.portalBridge.log(JSON.stringify({t:'xhr', m:m, u:String(u)})); }catch(e){}
            return ox.apply(this, arguments);
          };
          var os = XMLHttpRequest.prototype.send;
          XMLHttpRequest.prototype.send = function(b){
            try{ if(b) window.portalBridge && window.portalBridge.log(JSON.stringify({t:'xhrbody', b:String(b).slice(0,2000)})); }catch(e){}
            return os.apply(this, arguments);
          };
        }
      }catch(e){}
      var btn = form.querySelector('input[type=submit],button[type=submit],button');
      if(btn){ btn.click(); }
      else if(form.requestSubmit){ form.requestSubmit(); }
      else { form.submit(); }
    }
  }catch(e){}
}
"""
