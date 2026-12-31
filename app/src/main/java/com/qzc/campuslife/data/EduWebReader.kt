package com.qzc.campuslife.data

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import java.net.URI
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.time.LocalDate
import kotlin.coroutines.resume

/** URL values listed by the university's official publication:
 * https://www.nnnu.edu.cn/info/1243/44821.htm
 */
internal const val EDU_OFFICIAL_URL = "https://jw.nnnu.edu.cn/jsxsd/"
internal const val EDU_OFFICIAL_SSO_URL = "https://jw.nnnu.edu.cn/sso.jsp"
internal const val EDU_COMPAT_HTTP_URL = "http://jw.nnnu.edu.cn/jsxsd/"
internal const val EDU_COMPAT_HTTP_SSO_URL = "http://jw.nnnu.edu.cn/sso.jsp"
internal const val EDU_COMPAT_HTTP_KEY = "edu_allow_legacy_http"
internal enum class EduReadKind { COURSES, EXAMS }

/** Only the exact official education host may be used for extraction.
 * HTTP is never an automatic fallback; a user must opt in with an explicit warning.
 * Saved-account assistance always calls this with the default HTTPS-only policy.
 */
internal fun eduOrigin(url: String?, allowLegacyHttp: Boolean = false): String? = runCatching {
    val u = URI(url.orEmpty())
    if (u.isOpaque || u.userInfo != null || !u.host.equals("jw.nnnu.edu.cn", true)) return null
    when {
        u.scheme.equals("https", true) && u.port in listOf(-1, 443) -> "https://jw.nnnu.edu.cn"
        allowLegacyHttp && u.scheme.equals("http", true) && u.port in listOf(-1, 80) -> "http://jw.nnnu.edu.cn"
        else -> null
    }
}.getOrNull()

internal fun isEduOrigin(url: String?, allowLegacyHttp: Boolean = false): Boolean =
    eduOrigin(url, allowLegacyHttp) != null

internal fun isEduBrowserUrl(url: String?, allowLegacyHttp: Boolean = false): Boolean = runCatching {
    val u = URI(url.orEmpty())
    val host = u.host?.lowercase().orEmpty()
    if (u.isOpaque || u.userInfo != null) return false
    if (u.scheme.equals("http", true)) return allowLegacyHttp && eduOrigin(url, true) != null
    u.scheme.equals("https", true) && u.port in listOf(-1, 443) &&
        (host == "nnnu.edu.cn" || host.endsWith(".nnnu.edu.cn") ||
            host == "open.work.weixin.qq.com" || host == "work.weixin.qq.com")
}.getOrDefault(false)

internal fun eduEntryUrl(compatHttp: Boolean, sso: Boolean = false): String =
    if (compatHttp) {
        if (sso) EDU_COMPAT_HTTP_SSO_URL else EDU_COMPAT_HTTP_URL
    } else {
        if (sso) EDU_OFFICIAL_SSO_URL else EDU_OFFICIAL_URL
    }
/**
 * Expire only cookies seen on the official education-host paths. Shared identity-provider
 * cookies (including parent-domain cookies used by other university services) are not touched.
 * CookieManager cannot enumerate exact domain/path attributes, so this is deliberately
 * conservative; a shared SSO login may require logout from the school's official webpage.
 */
fun clearEduSessionCookies() {
    val manager = CookieManager.getInstance()
    val paths = listOf("/", "/jsxsd", "/jsxsd/", "/jsxsd/framework", "/jsxsd/framework/", "/sso.jsp")
    listOf("https://jw.nnnu.edu.cn", "http://jw.nnnu.edu.cn").forEach { origin ->
        paths.forEach { path ->
            val url = origin + path
            val names = manager.getCookie(url).orEmpty().split(';').mapNotNull {
                it.substringBefore('=').trim().takeIf { name -> name.matches(Regex("[A-Za-z0-9_.-]+")) }
            }.distinct()
            names.forEach { name ->
                val expired = "$name=; Max-Age=0; Path=$path" + if (origin.startsWith("https")) "; Secure" else ""
                runCatching { manager.setCookie(url, expired) }
                runCatching { manager.setCookie(url, "$expired; Domain=jw.nnnu.edu.cn") }
            }
        }
    }
    runCatching { manager.flush() }
}

/** No JavaScript bridge, personal page HTML capture, certificate bypass, or cookie deletion. */
@SuppressLint("SetJavaScriptEnabled")
internal fun setupEduWebView(view: WebView, allowOfficialSso: Boolean = true) {
    view.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        loadsImagesAutomatically = true
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        allowFileAccess = false
        allowContentAccess = false
        useWideViewPort = true
        loadWithOverviewMode = true
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        textZoom = 100
        cacheMode = WebSettings.LOAD_DEFAULT
        javaScriptCanOpenWindowsAutomatically = false
    }
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(view, allowOfficialSso)
}

internal suspend fun WebView.evaluateEdu(script: String): String? =
    suspendCancellableCoroutine { continuation ->
        try {
            evaluateJavascript(script) { encoded ->
                if (continuation.isActive) continuation.resume(
                    runCatching { JSONTokener(encoded ?: "null").nextValue() }
                        .getOrNull()?.takeUnless { it == JSONObject.NULL }?.toString()
                )
            }
        } catch (_: Exception) {
            if (continuation.isActive) continuation.resume(null)
        }
    }

internal const val EDU_PAGE_STATE = """
(function(){
  if(location.protocol !== 'https:' && location.origin !== 'http://jw.nnnu.edu.cn') return 'blocked';
  var pwd=document.querySelector('input[type=password]');
  if(pwd || document.querySelector('#userAccount,#loginForm,#RANDOMCODE')) return 'login';
  if(!document.body) return 'blank';
  if((document.body.innerText||'').trim().length<2 && !document.querySelector('input,iframe,canvas,img')) return 'blank';
  return 'page';
})()
"""

/** Same-origin, read-only extraction using the existing table parsers.
 * Results are polled from a page-scoped closure instead of exposing a native JavaScript bridge.
 * Raw HTML, error dumps and cookies are not returned to native code.
 */
internal suspend fun readAuthorizedEduPage(view: WebView, kind: EduReadKind, allowLegacyHttp: Boolean = false): JSONObject {
    val expectedOrigin = eduOrigin(view.url, allowLegacyHttp) ?: error("请在官方教务网页登录后重试")
    if (view.evaluateEdu(EDU_PAGE_STATE) in listOf("login", "blocked", "blank")) error("教务登录已失效或页面尚未就绪，请重新登录")
    val quotedOrigin = JSONObject.quote(expectedOrigin)
    val name = "__campusRead_" + java.util.UUID.randomUUID().toString().replace("-", "")
    val parser = if (kind == EduReadKind.COURSES) WebScripts.GRAB_JS else WebScripts.GRAB_EXAM_JS
    val key = JSONObject.quote(name)
    val launched = view.evaluateEdu("""
        (function(){
          if(location.origin !== $quotedOrigin) return false;
          window[$key]=null;
          var campusBridge = {post:function(raw){
            try{
              var r=JSON.parse(raw);
              if(r.type==='grabbed') window[$key]=JSON.stringify({type:'grabbed',items:r.items,stat:r.stat,term:r.term,emptyConfirmed:r.emptyConfirmed});
              else if(r.type==='login') window[$key]=JSON.stringify({type:'login'});
              else if(r.type==='html'||r.type==='unparsed'||r.type==='network') window[$key]=JSON.stringify({type:r.type});
            }catch(e){}
          }};
          $parser;
          return true;
        })()
    """.trimIndent())
    check(launched == "true") { "教务页面尚未就绪，请登录后重试" }
    return try {
        val payload = withTimeoutOrNull(15_000L) {
            var result: JSONObject? = null
            while (result == null) {
                delay(350)
                check(eduOrigin(view.url, allowLegacyHttp) == expectedOrigin) { "教务登录已失效，请重新登录" }
                result = view.evaluateEdu("window[$key]")?.let { runCatching { JSONObject(it) }.getOrNull() }
            }
            result
        } ?: error("教务查询超时，原数据已保留")
        when (payload.optString("type")) {
            "grabbed" -> payload
            "login" -> error("教务登录已失效，请重新登录")
            "network" -> error("教务网络不可用，原数据已保留")
            else -> error("未读到可确认的教务数据，原数据已保留；可进入官方网页查看后重试")
        }
    } finally {
        if (eduOrigin(view.url, allowLegacyHttp) == expectedOrigin) runCatching { view.evaluateJavascript("delete window[$key]", null) }
    }
}

internal fun parseEduCourses(payload: JSONObject): List<EduCourse> {
    val items = payload.optJSONArray("items") ?: JSONArray()
    return (0 until items.length()).mapNotNull { i ->
        val item = items.optJSONObject(i) ?: return@mapNotNull null
        val title = item.optString("t").trim()
        val weeks = EduStore.parseWeeks(item.optString("wt"))
        val day = item.optInt("d", 0)
        val section = item.optString("s").trim()
        if (title.isBlank() || day !in 1..7 || weeks.isEmpty() ||
            !section.matches(Regex("第\\d+(?:-\\d+)?节"))) return@mapNotNull null
        EduCourse(title, item.optString("p").trim(), day, section, weeks)
    }.distinct()
}

internal fun parseEduExams(payload: JSONObject): List<ExamItem> {
    val items = payload.optJSONArray("items") ?: JSONArray()
    return (0 until items.length()).mapNotNull { i ->
        val row = items.optJSONObject(i) ?: return@mapNotNull null
        val title = row.optString("n").trim()
        val time = row.optString("t").trim()
        val place = row.optString("p").trim()
        if (title.isBlank() || (time.isBlank() && place.isBlank())) return@mapNotNull null
        ExamItem(title, time, place, row.optString("s").trim())
    }.distinct()
}

/** An explicit empty result is distinct from a failed, partial, or unrecognized exam query. */
internal fun isConfirmedEmptyExam(payload: JSONObject): Boolean =
    payload.optString("type") == "grabbed" && payload.optBoolean("emptyConfirmed") &&
        payload.optJSONArray("items")?.length() == 0

/** Map a server term returned by the timetable form to our explicit local semester date. */
internal fun eduTermMatches(term: String, start: LocalDate): Boolean? {
    val m = Regex("(\\d{4})\\s*[-－/]\\s*(\\d{4})\\s*(?:学年)?\\s*[-－/]?\\s*(?:第)?([12一二])(?!\\d)")
        .find(term) ?: return null
    val year = m.groupValues[1].toInt()
    val nextYear = m.groupValues[2].toInt()
    val first = m.groupValues[3] in listOf("1", "一")
    if (nextYear != year + 1) return null
    val localFall = start.monthValue >= 8
    val localYear = if (localFall) start.year else start.year - 1
    return year == localYear && first == localFall
}

private val backgroundReadLock = Mutex()

/** Detached WebView using ONLY the browser's existing session; no credential reads/submits. */
private suspend fun readEduInBackground(ctx: Context, kind: EduReadKind): JSONObject =
    withContext(Dispatchers.Main) {
        val compatHttp = IcsStore.prefs(ctx).getBoolean(EDU_COMPAT_HTTP_KEY, false)
        val endpoint = eduEntryUrl(compatHttp)
        val expectedOrigin = eduOrigin(endpoint, compatHttp)
        if (CookieManager.getInstance().getCookie(endpoint).isNullOrBlank()) {
            error("尚未登录教务，请先在教务登录页完成官方认证")
        }
        val result = CompletableDeferred<Unit>()
        val view = WebView(ctx.applicationContext)
        try {
            setupEduWebView(view, allowOfficialSso = false)
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(720, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(1280, android.view.View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, 720, 1280)
            view.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    if (!r.isForMainFrame) return false
                    if (eduOrigin(r.url.toString(), compatHttp) != expectedOrigin) {
                        result.completeExceptionally(IllegalStateException("教务登录已失效，请重新登录"))
                        return true
                    }
                    return false
                }
                override fun onPageFinished(v: WebView, url: String) {
                    if (eduOrigin(url, compatHttp) == expectedOrigin) result.complete(Unit)
                    else if (url != "about:blank") result.completeExceptionally(
                        IllegalStateException("教务登录已失效，请重新登录"))
                }
                override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
                    if (r.isForMainFrame) result.completeExceptionally(IllegalStateException(
                        "教务页面连接失败，请检查校园网；原数据已保留"))
                }
                override fun onReceivedHttpError(v: WebView, r: WebResourceRequest, e: WebResourceResponse) {
                    if (r.isForMainFrame) result.completeExceptionally(IllegalStateException(
                        "教务服务器暂不可用（${e.statusCode}），原数据已保留"))
                }
                override fun onReceivedSslError(v: WebView, handler: SslErrorHandler, error: SslError) {
                    handler.cancel()
                    result.completeExceptionally(IllegalStateException("教务 HTTPS 证书验证失败，原数据已保留"))
                }
            }
            view.loadUrl(endpoint)
            withTimeoutOrNull(15_000L) { result.await() }
                ?: error("教务连接超时，请检查网络；原数据已保留")
            delay(500)
            readAuthorizedEduPage(view, kind, compatHttp)
        } finally {
            view.stopLoading()
            view.destroy()
        }
    }

suspend fun refreshTimetableInBackground(ctx: Context) = backgroundReadLock.withLock {
    val snapshot = withContext(Dispatchers.IO) {
        val (id, entries) = SemesterStore.entries(ctx)
        val entry = entries.single { it.id == id }
        require(!entry.backup) { "当前是历史备份学期，请切回当前学期后刷新" }
        Triple(id, entry.start, EduStore.lastUpdated(ctx))
    }
    val payload = readEduInBackground(ctx, EduReadKind.COURSES)
    val courses = parseEduCourses(payload)
    val skipped = payload.optJSONObject("stat")?.optInt("skipped", 0) ?: 0
    require(courses.isNotEmpty() && skipped == 0 &&
        courses.size <= (payload.optJSONArray("items")?.length() ?: 0)) {
        "教务课表未完整解析，原课表已保留"
    }
    require(payload.optJSONArray("items")?.length() == courses.size) {
        "教务课表存在未识别课程，原课表已保留"
    }
    val matches = eduTermMatches(payload.optString("term"), snapshot.second)
    require(matches != false) { "教务返回的学期与当前学期不一致，原课表已保留" }
    // If the server does not report a recognizable term, do not overwrite a historical
    // or future semester. Current term is the only safe fallback for the current-term URL.
    if (matches == null) {
        val now = LocalDate.now()
        require(snapshot.second <= now && now < snapshot.second.plusWeeks(26)) {
            "教务未提供可确认的学期，当前学期课表已保留"
        }
    }
    withContext(Dispatchers.IO) {
        synchronized(SemesterStore) {
            val (id, entries) = SemesterStore.entries(ctx)
            require(id == snapshot.first && entries.single { it.id == id }.start == snapshot.second &&
                EduStore.lastUpdated(ctx) == snapshot.third) { "学期或课表已更改，本次同步未覆盖原数据" }
            EduStore.save(ctx, courses)
        }
        DataHooks.afterTimetableChanged(ctx)
    }
}

suspend fun refreshExamsInBackground(ctx: Context) = backgroundReadLock.withLock {
    val previousUpdate = ExamStore.lastUpdated(ctx)
    val payload = readEduInBackground(ctx, EduReadKind.EXAMS)
    val exams = parseEduExams(payload)
    require((exams.isNotEmpty() || isConfirmedEmptyExam(payload)) && exams.size == payload.optJSONArray("items")?.length()) {
        "没有读取到完整的考试安排，原记录已保留"
    }
    withContext(Dispatchers.IO) {
        require(ExamStore.lastUpdated(ctx) == previousUpdate) { "考试数据已改变，本次同步未覆盖原记录" }
        ExamStore.save(ctx, exams)
        DataHooks.afterExamChanged(ctx)
    }
}
