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
// Other official entry and VPN published at https://www.nnnu.edu.cn/qt/kslj.htm.
internal const val EDU_OFFICIAL_SELECTION_URL = "https://jw.nnnu.edu.cn/jsxsd/sso.jsp"
internal const val EDU_OFFICIAL_VPN_URL = "https://atrust.nnnu.edu.cn:1443/"
// Exact HTTPS login redirect from the official HTTP SSO endpoint (school-registered callback).
internal const val EDU_COMPAT_LOGIN_URL =
    "https://sso.nnnu.edu.cn/login?service=http%3A%2F%2Fjw.nnnu.edu.cn%2Fsso.jsp"
// Enter through the actual school service first, so its own session and callback
// (including a server-generated path parameter when present) are carried by WebView.
internal const val EDU_COMPAT_SSO_ENTRY = "http://jw.nnnu.edu.cn/sso.jsp"
internal const val EDU_COMPAT_SSO_CONTEXT_ENTRY = "http://jw.nnnu.edu.cn/jsxsd/sso.jsp"
internal fun eduCompatEntry(alternate: Boolean): String =
    if (alternate) EDU_COMPAT_SSO_CONTEXT_ENTRY else EDU_COMPAT_SSO_ENTRY

// Only inspect route shape; never record a ticket, cookie, or query value.
internal fun isEduSsoCallback(url: String?): Boolean = runCatching {
    val uri = URI(url.orEmpty())
    eduOrigin(url, true) != null &&
        uri.path.substringBefore(';') in listOf("/sso.jsp", "/jsxsd/sso.jsp") &&
        uri.rawQuery.orEmpty().split('&').any { it.substringBefore('=').equals("ticket", true) }
}.getOrDefault(false)

internal fun canAssistEduLogin(url: String?): Boolean = runCatching {
    val u = URI(url.orEmpty())
    if (u.scheme != "https" || u.userInfo != null || u.port !in listOf(-1, 443)) return false
    if (u.host == "jw.nnnu.edu.cn") return u.path in listOf("/jsxsd", "/jsxsd/")
    if (u.host != "sso.nnnu.edu.cn" || u.path != "/login") return false
    val values = u.rawQuery.orEmpty().split('&').filter { it.substringBefore('=') == "service" }
    if (values.size != 1) return false
    val service = URI(java.net.URLDecoder.decode(values.single().substringAfter('='), "UTF-8"))
    eduOrigin(service.toString(), true) != null &&
      service.path.substringBefore(';') in listOf("/sso.jsp", "/jsxsd/sso.jsp") &&
      service.rawQuery == null && service.rawFragment == null
}.getOrDefault(false)

internal fun isEduIdentityLogin(url: String?): Boolean = runCatching {
    val uri = URI(url.orEmpty())
    isEduBrowserUrl(url) && uri.host.equals("sso.nnnu.edu.cn", true) && uri.path == "/login"
}.getOrDefault(false)

internal const val EDU_COMPAT_TRADITIONAL_URL = "http://jw.nnnu.edu.cn/jsxsd/"
internal const val EDU_COMPAT_ACK = "edu_compat_disclosed_v1"
private const val EDU_VERIFIED_ORIGIN = "edu_verified_origin"
private const val EDU_OLD_HTTP_KEY = "edu_allow_legacy_http"
private const val EDU_POLICY_MIGRATED = "edu_https_policy_v1"
private const val EDU_VERIFIED_SESSION = "edu_verified_https_session"
internal enum class EduReadKind { COURSES, EXAMS }
internal fun eduQueryPath(kind: EduReadKind): String = when(kind) {
    EduReadKind.COURSES -> "/jsxsd/xskb/xskb_list.do"
    EduReadKind.EXAMS -> "/jsxsd/xsks/xsksap_query"
}

internal fun eduOrigin(url: String?, allowCompat: Boolean = false): String? = runCatching {
    val u = URI(url.orEmpty())
    if (u.isOpaque || u.userInfo != null || !u.host.equals("jw.nnnu.edu.cn", true)) return null
    when {
        u.scheme.equals("https", true) && u.port in listOf(-1, 443) -> "https://jw.nnnu.edu.cn"
        allowCompat && u.scheme.equals("http", true) && u.port in listOf(-1, 80) -> "http://jw.nnnu.edu.cn"
        else -> null
    }
}.getOrNull()

internal fun isEduOrigin(url: String?, allowCompat: Boolean = false): Boolean = eduOrigin(url, allowCompat) != null

internal fun isEduBrowserUrl(url: String?, allowCompat: Boolean = false): Boolean = runCatching {
    val u = URI(url.orEmpty())
    val host = u.host?.lowercase().orEmpty()
    if (allowCompat && eduOrigin(url, true) == "http://jw.nnnu.edu.cn") return true
    !u.isOpaque && u.userInfo == null &&
        u.scheme.equals("https", true) && u.port in listOf(-1, 443) &&
        (host == "jw.nnnu.edu.cn" || host == "sso.nnnu.edu.cn" ||
            host == "open.work.weixin.qq.com" || host == "work.weixin.qq.com")
}.getOrDefault(false)

internal fun eduEntryCandidates(sso: Boolean): List<String> =
    if (sso) listOf(EDU_OFFICIAL_SSO_URL, EDU_OFFICIAL_SELECTION_URL)
    else listOf(EDU_OFFICIAL_URL, EDU_OFFICIAL_SSO_URL)

/** Only a failed initial entry may fall back; never restart a login that has already redirected. */
internal fun canTryEduFallback(failedUrl: String?, initial: String, fallbackUsed: Boolean): Boolean =
    !fallbackUsed && failedUrl?.trimEnd('/') == initial.trimEnd('/')

/** A previously exposed legacy session must never be reused for silent synchronization. */
fun initEduSecurityPolicy(ctx: Context) {
    val prefs = IcsStore.prefs(ctx)
    if (prefs.getBoolean(EDU_POLICY_MIGRATED, false)) return
    clearEduSessionCookies(ctx)
    prefs.edit().remove(EDU_OLD_HTTP_KEY).putBoolean(EDU_POLICY_MIGRATED, true).apply()
}

internal fun markEduSessionVerified(ctx: Context, origin: String?) {
    require(origin != null && origin == eduOrigin(origin, true)) { "非官方教务会话" }
    require(origin.startsWith("https://") ||
        IcsStore.prefs(ctx).getBoolean(EDU_COMPAT_ACK, false)) { "尚未确认兼容读取风险" }
    CookieManager.getInstance().flush()
    IcsStore.prefs(ctx).edit().putBoolean(EDU_VERIFIED_SESSION, true)
        .putString(EDU_VERIFIED_ORIGIN, origin).apply()
}

internal fun invalidateEduVerification(ctx: Context) {
    IcsStore.prefs(ctx).edit().remove(EDU_VERIFIED_SESSION).remove(EDU_VERIFIED_ORIGIN).apply()
}

/** Explicitly reject unencrypted resources, including iframe and script requests. */
internal fun blockInsecureEduResource(url: String?, allowCompat: Boolean = false): WebResourceResponse? {
    val scheme = runCatching { URI(url.orEmpty()).scheme?.lowercase() }.getOrNull()
    if (scheme == "https" || scheme == "data" || scheme == "blob" || scheme == "about" ||
        (allowCompat && eduOrigin(url, true) == "http://jw.nnnu.edu.cn")) return null
    return WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(),
        java.io.ByteArrayInputStream(ByteArray(0)))
}
/**
 * Expire only cookies seen on the official education-host paths. Shared identity-provider
 * cookies (including parent-domain cookies used by other university services) are not touched.
 * CookieManager cannot enumerate exact domain/path attributes, so this is deliberately
 * conservative; a shared SSO login may require logout from the school's official webpage.
 */
fun clearEduSessionCookies(ctx: Context) {
    invalidateEduVerification(ctx)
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
  var bodyText=(document.body&&document.body.innerText||'').trim();
  if(/应用未对接认证服务|尚未接入统一身份认证|Unauthorized Service/i.test(bodyText))return 'service_unavailable';
  var pwd=document.querySelector('input[type=password]');
  if(document.querySelector('#userAccount,#loginForm,#RANDOMCODE') ||
    (pwd && (pwd.offsetWidth||pwd.offsetHeight) && document.querySelector('input[name=username],#username'))) return 'login';
  // Legacy academic portal uses a frameset without text in the top-level document.
  if(document.querySelector('frame,iframe')) return 'page';
  if(!document.body) return 'blank';
  if((document.body.innerText||'').trim().length<2 && !document.querySelector('input,iframe,canvas,img')) return 'blank';
  return 'page';
})()
"""

/** Same-origin, read-only extraction using the existing table parsers.
 * Results are polled from a page-scoped closure instead of exposing a native JavaScript bridge.
 * Raw HTML, error dumps and cookies are not returned to native code.
 */
internal suspend fun readAuthorizedEduPage(view: WebView, kind: EduReadKind, allowCompat: Boolean = false): JSONObject {
    val expectedOrigin = eduOrigin(view.url, allowCompat) ?: error("请在官方教务网页登录后重试")
    if (view.evaluateEdu(EDU_PAGE_STATE) != "page") error("教务登录已失效或页面尚未就绪，请重新登录")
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
              else if(r.type==='partial') window[$key]=JSON.stringify({type:'partial',stat:r.stat});
              else if(r.type==='html'||r.type==='unparsed'||r.type==='network') window[$key]=JSON.stringify({type:r.type});
            }catch(e){}
          }};
          $parser;
          return true;
        })()
    """.trimIndent())
    check(launched == "true") { "教务页面尚未就绪，请登录后重试" }
    return try {
        val payload = withTimeoutOrNull(25_000L) {
            var result: JSONObject? = null
            while (result == null) {
                delay(350)
                check(eduOrigin(view.url, allowCompat) == expectedOrigin) { "教务登录已失效，请重新登录" }
                result = view.evaluateEdu("window[$key]")?.let { runCatching { JSONObject(it) }.getOrNull() }
            }
            result
        } ?: error("教务查询超时，原数据已保留")
        when (payload.optString("type")) {
            "grabbed" -> payload
            "login" -> error("教务登录已失效，请重新登录")
            "network" -> error("教务查询接口无响应，原数据已保留；可打开官方查询页后再读取")
            "partial" -> {
                val stat = payload.optJSONObject("stat")
                val parsed = stat?.optInt("parsed") ?: 0
                val weeks = stat?.optInt("missingWeek") ?: 0
                val sections = stat?.optInt("missingSection") ?: 0
                error("已识别 ${parsed} 节，缺周次 ${weeks} 格、缺节次 ${sections} 格；原课表已保留")
            }
            "unparsed" -> error("已连接教务，但未识别到查询表格；请打开官方查询页后再读取")
            else -> error("未读到可确认的教务数据，原数据已保留；可进入官方网页查看后重试")
        }
    } finally {
        if (eduOrigin(view.url, allowCompat) == expectedOrigin) runCatching { view.evaluateJavascript("delete window[$key]", null) }
    }
}

private fun courseFromRow(item: JSONObject): EduCourse? {
    val title = item.optString("t").trim()
    val weeks = EduStore.parseWeeks(item.optString("wt"))
    val day = item.optInt("d", 0)
    val section = item.optString("s").trim()
    val bounds = Regex("第(\\d+)(?:-(\\d+))?节").matchEntire(section) ?: return null
    val first = bounds.groupValues[1].toIntOrNull() ?: return null
    val last = bounds.groupValues[2].toIntOrNull() ?: first
    if (title.isBlank() || day !in 1..7 || weeks.isEmpty() || first !in 1..13 || last !in first..13) return null
    return EduCourse(title, item.optString("p").trim(), day, section, weeks)
}

internal fun parseEduCourses(payload: JSONObject): List<EduCourse> {
    val items = payload.optJSONArray("items") ?: JSONArray()
    return (0 until items.length()).mapNotNull { i ->
        items.optJSONObject(i)?.let(::courseFromRow)
    }.distinct()
}

internal fun parseCourseCapture(payload: JSONObject, start: LocalDate, now: LocalDate = LocalDate.now()): CourseCapture {
    val courses = parseEduCourses(payload)
    require(courses.isNotEmpty()) { "没有读到有效课程，原课表已保留" }
    val stat = payload.optJSONObject("stat")
    val issues = CourseCaptureIssue.decode(stat?.optJSONArray("issues")?.toString()).toMutableList()
    val skipped = maxOf(stat?.optInt("skipped") ?: 0, issues.size)
    val items = payload.optJSONArray("items") ?: JSONArray()
    var invalid = 0
    for (i in 0 until items.length()) {
        val row = items.optJSONObject(i)
        if (row != null && courseFromRow(row) != null) continue
        invalid++
        val reason = when {
            row == null -> "课程记录格式异常"
            row.optString("t").isBlank() -> "缺少可识别课程名称"
            row.optInt("d", 0) !in 1..7 -> "缺少有效星期"
            EduStore.parseWeeks(row.optString("wt")).isEmpty() -> "缺少可识别周次"
            else -> "节次格式异常"
        }
        issues += CourseCaptureIssue.fromJson((row ?: JSONObject()).let {
            JSONObject().put("t", it.optString("t")).put("d", it.optInt("d", 0))
                .put("s", it.optString("s")).put("wt", it.optString("wt")).put("reason", reason)
        })
    }
    val missing = skipped + invalid
    val matches = eduTermMatches(payload.optString("term"), start)
    require(matches != false) { "教务返回的学期与当前学期不一致，原课表已保留" }
    if (matches == null) require(start <= now && now < start.plusWeeks(26)) {
        "教务未提供可确认的学期，原课表已保留"
    }
    return CourseCapture(courses, missing, issues)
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
private suspend fun readEduInBackground(ctx: Context, kind: EduReadKind, alternateCoursePath: Boolean = false): JSONObject =
    withContext(Dispatchers.Main) {
        val prefs = IcsStore.prefs(ctx)
        val allowCompat = prefs.getBoolean(EDU_COMPAT_ACK, false)
        val expectedOrigin = eduOrigin(prefs.getString(EDU_VERIFIED_ORIGIN, null), allowCompat)
        val queryPath = if (kind == EduReadKind.COURSES && alternateCoursePath)
            "/jsxsd/xskb/xskb_list" else eduQueryPath(kind)
        val endpoint = expectedOrigin?.plus(queryPath)
        if (!prefs.getBoolean(EDU_VERIFIED_SESSION, false) || endpoint == null ||
            CookieManager.getInstance().getCookie(endpoint).isNullOrBlank()) {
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
                override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? =
                    blockInsecureEduResource(r.url.toString(), allowCompat)
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    if (!r.isForMainFrame) return false
                    if (eduOrigin(r.url.toString(), allowCompat) != expectedOrigin) {
                        invalidateEduVerification(ctx)
                        result.completeExceptionally(IllegalStateException("教务登录已失效，请重新登录"))
                        return true
                    }
                    return false
                }
                override fun onPageStarted(v: WebView, url: String?, favicon: Bitmap?) {
                    if (url != "about:blank" && eduOrigin(url, allowCompat) != expectedOrigin) {
                        v.stopLoading()
                        invalidateEduVerification(ctx)
                        result.completeExceptionally(IllegalStateException("已阻止非已授权教务会话来源跳转，请重新登录；原数据已保留"))
                    }
                }
                override fun onPageFinished(v: WebView, url: String) {
                    if (eduOrigin(url, allowCompat) == expectedOrigin) result.complete(Unit)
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
                    invalidateEduVerification(ctx)
                    result.completeExceptionally(IllegalStateException("教务 HTTPS 证书验证失败，原数据已保留"))
                }
            }
            view.loadUrl(endpoint)
            withTimeoutOrNull(15_000L) { result.await() }
                ?: error("教务连接超时，请检查网络；原数据已保留")
            delay(500)
            if (view.evaluateEdu(EDU_PAGE_STATE) == "login") {
                invalidateEduVerification(ctx)
                error("教务登录已失效，请重新登录；原数据已保留")
            }
            readAuthorizedEduPage(view, kind, allowCompat)
        } finally {
            view.stopLoading()
            view.destroy()
        }
    }

suspend fun refreshTimetableInBackground(ctx: Context, supplement: Boolean = false) = backgroundReadLock.withLock {
    val snapshot = withContext(Dispatchers.IO) {
        val (id, entries) = SemesterStore.entries(ctx)
        val entry = entries.single { it.id == id }
        require(!entry.backup) { "当前是历史备份学期，请切回当前学期后刷新" }
        Triple(id, entry.start, EduStore.lastUpdated(ctx))
    }
    val first = parseCourseCapture(readEduInBackground(ctx, EduReadKind.COURSES), snapshot.second)
    val capture = if (supplement && first.missing > 0) {
        try {
            val second = parseCourseCapture(readEduInBackground(ctx, EduReadKind.COURSES, alternateCoursePath = true), snapshot.second)
            if (second.missing == 0) second else {
                // List only the omissions from the most complete source; keep its count and list together.
                val best = if (second.missing < first.missing) second else first
                best.copy(courses = mergeCapturedCourses(first.courses, second.courses, true))
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
          catch (_: Exception) { first }
    } else first
    withContext(Dispatchers.IO) {
        synchronized(SemesterStore) {
            val (id, entries) = SemesterStore.entries(ctx)
            require(id == snapshot.first && entries.single { it.id == id }.start == snapshot.second &&
                EduStore.lastUpdated(ctx) == snapshot.third) { "学期或课表已更改，本次同步未覆盖原数据" }
            EduStore.saveCapture(ctx, capture)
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
