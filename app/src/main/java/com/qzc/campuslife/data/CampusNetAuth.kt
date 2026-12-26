package com.qzc.campuslife.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import java.io.BufferedReader
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 校园网实名认证（只针对教学办公区：教室 / 图书馆 / 办公室）。
 *
 * 学校的实名认证是服务端会话制：认证结果绑在 IP + MAC + 服务端在线表上，有租期，
 * 换 AP、开关 WiFi、DHCP 换 IP 之后旧会话就失效了。所以客户端做不到「认证一次永久免认证」，
 * 能做到的是：凭据只录一次，之后每次断线由 App 在后台静默重放认证，用户感觉就是免认证。
 *
 * 判定「是否在教学区校园网」三条同时满足才动作，避免在宿舍（运营商代拨）误触发：
 *   1) 能连上校园 WiFi 且网关可达
 *   2) 网关在使用者自己填的认证网关列表里（`net_gateways`）
 *   3) 联网探测（generate_204）被拦截
 */
object CampusNetAuth {

    const val KEY_GATEWAYS = "net_gateways"

    /**
     * 认证网关候选。代码里不写死任何校方地址，由使用者自己在「校园网」页填
     * （英文逗号 / 中文逗号 / 空格 / 换行分隔，可以填多个）；填了优先用它，
     * 不填也不影响使用 —— 门户地址默认靠劫持探测（generate_204 的 302 Location）自动发现。
     */
    fun gateways(ctx: Context): List<String> =
        (IcsStore.prefs(ctx).getString(KEY_GATEWAYS, "") ?: "")
            .split(',', '，', ' ', '\n')
            .map { it.trim().trimEnd('/') }
            // 明文 HTTP 只允许私网地址，防止把校园网账号密码发到公网；公网一律要 https
            .filter { (it.startsWith("https://") || (it.startsWith("http://") && isIntranet(it))) }
            .distinct()

    const val KEY_USER = "net_user"
    const val KEY_PASS = "net_pass"
    const val KEY_AUTO = "net_auto"

    data class Result(val ok: Boolean, val message: String)

    /**
     * 一次检测的完整结论。
     *
     * 关键点：探测必须**绑在 Wi-Fi 这个 Network 上**。
     * 手机开着 5G 时，普通 `URL().openConnection()` 走的是系统默认网络（移动数据），
     * Wi-Fi 根本没认证也会返回「能上网」——这就是之前「没认证却显示能用外网」的假绿灯。
     */
    data class NetStatus(
        val onWifi: Boolean,
        val httpsOk: Boolean,
        val portalCode: Int,
        val gateway: String?,
        val detail: String
    ) {
        /** 只有「连着 Wi-Fi」且「从 Wi-Fi 上真能拿到 HTTPS 响应」才算已认证 */
        val online: Boolean get() = onWifi && httpsOk
    }

    /* ---------------- 状态探测 ---------------- */

    private fun wifiNetwork(ctx: Context): Network? = runCatching {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.allNetworks.firstOrNull { n ->
            cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
    }.getOrNull()

    /** 把这个请求死死绑在指定网络上（否则会走移动数据） */
    private fun openOn(net: Network, url: String, method: String = "GET"): HttpURLConnection =
        (net.openConnection(URL(url)) as HttpURLConnection).apply {
            connectTimeout = 3500
            readTimeout = 4000
            instanceFollowRedirects = false
            requestMethod = method
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Cache-Control", "no-cache")
        }

    /** 走 Wi-Fi 拿一次状态码，失败返回 -1 */
    private fun codeOn(net: Network, url: String): Int = runCatching {
        val c = openOn(net, url)
        val code = c.responseCode
        runCatching { c.disconnect() }
        code
    }.getOrDefault(-1)

    fun probe(ctx: Context): NetStatus {
        val net = wifiNetwork(ctx)
            ?: return NetStatus(
                onWifi = false, httpsOk = false, portalCode = -1, gateway = null,
                detail = "当前没连 Wi-Fi（Wi-Fi 关着或没连上）。这时测出来的「能上网」是移动数据给的，" +
                        "跟校园网认证没关系，不算数。"
            )

        // 认证前门户会劫持 HTTP（返回 200 / 302，不是 204）；HTTPS 门户劫持不了，能通才算真能上外网
        val portal = codeOn(net, "http://connect.rom.miui.com/generate_204")
        val https = codeOn(net, "https://www.baidu.com/")
        val httpsOk = https in 200..399
        val gw = reachableGateway(ctx)

        val detail = when {
            httpsOk -> "已连 Wi-Fi，并且从 Wi-Fi 上真能打开 HTTPS 外网，认证是有效的。"
            portal == 204 && !httpsOk ->
                "已连 Wi-Fi：HTTP 探测被放行（204），但 HTTPS 打不开——典型的「门户只放行部分地址」，" +
                        "仍算未认证。"
            portal in 200..399 ->
                "已连 Wi-Fi，但外网请求被劫持到认证门户（返回 $portal），还没认证。"
            else ->
                "已连 Wi-Fi，但连探测请求都发不出去（返回 $portal），可能要先把校园网认证页打开。"
        }
        return NetStatus(true, httpsOk, portal, gw, detail)
    }

    /** 网关可达就返回它的地址，不可达返回 null（说明不是教学区校园网） */
    fun reachableGateway(ctx: Context? = null): String? {
        val net = ctx?.let { wifiNetwork(it) }
        val candidates = ctx?.let { gateways(it) } ?: emptyList()
        for (g in candidates) {
            val code = if (net != null) codeOn(net, g) else runCatching {
                val c = (URL(g).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 2000
                    readTimeout = 2500
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                }
                val r = c.responseCode
                c.disconnect()
                r
            }.getOrDefault(-1)
            if (code > 0) return g
        }
        return null
    }

    /* ---------------- 认证 ---------------- */

    /**
     * 一键认证：按门户类型逐个协议试。
     * 本校实测是「城市热点 Dr.COM（哆点）」新版门户：
     *   门户页 http://<门户IP>/（被 302 劫持过去），登录接口在 801 端口的
     *   /eportal/portal/login?callback=dr1003&login_method=0&user_account=,0,<学号>&user_password=...
     * 锐捷 ePortal、通用表单只作兜底（换校区/换设备时可能命中）。
     */
    fun login(gateway: String, user: String, pass: String, ctx: Context): Result {
        if (user.isBlank() || pass.isBlank()) return Result(false, "先把校园网账号和密码填上")

        // 0) 先问出「真实的认证门户」——劫持地址不一定是网关 IP，硬编码网关很容易打空
        val portal = discoverPortal(ctx)
        val bases = LinkedHashSet<String>()
        portal?.let { origin(it)?.let(bases::add) }
        bases.add(gateway)

        var lastMsg: String? = null
        for (base in bases) {
            // 1) 城市热点 Dr.COM（哆点）——本校实际用的就是这个
            runCatching { drcomLogin(base, user, pass, ctx) }.getOrNull()?.let { body ->
                val ok = Regex("\"result\"\\s*:\\s*1").containsMatchIn(body)
                val msg = Regex("\"msg\"\\s*:\\s*\"([^\"]*)\"").find(body)?.groupValues?.get(1)
                if (!ok && !msg.isNullOrBlank()) lastMsg = msg
            }
            // 2) 锐捷 ePortal（多数高校在用）
            runCatching { eportal(base, user, pass, ctx) }
            // 3) 通用表单提交（深澜 / 其它 portal 的登录页大多是一个含密码框的表单）
            runCatching { genericForm(base, user, pass, ctx) }
            // 每个候选网关只做一次最终探测，不再每试一种协议就发两次网络请求
            if (probe(ctx).online) return Result(true, "认证成功，已能上外网")
        }

        // 全都不行：把门户源码落盘，便于按它的真实接口适配
        val saved = runCatching { dumpPortal(ctx) }.getOrNull()
        val st = probe(ctx)
        return Result(
            false,
            "自动认证没成功" + (lastMsg?.let { "（门户回：$it）" } ?: "") + "：${st.detail}" +
                    (if (saved != null) "，门户源码已存到 $saved" else "")
        )
    }

    /** 城市热点 Dr.COM（哆点）新版门户登录：JSONP 回调 dr1003 */
    private fun drcomLogin(base: String, user: String, pass: String, ctx: Context): String? {
        val net = wifiNetwork(ctx) ?: return null
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val lp = cm.getLinkProperties(net) ?: return null
        val ip = lp.linkAddresses?.firstOrNull { it.address is java.net.Inet4Address }?.address?.hostAddress
            ?: return null
        val origin = origin(base) ?: return null
        val port = Regex(":(\\d+)").find(base)?.groupValues?.get(1) ?: "801"
        val epPort = if (port == "80") 801 else port.toInt()
        val v = System.currentTimeMillis() / 1000
        val url = "$origin:$epPort/eportal/portal/login?callback=dr1003&login_method=0" +
                "&user_account=" + enc(",0,$user") +
                "&user_password=" + enc(pass) +
                "&wlan_user_ip=$ip&wlan_user_ipv6=&wlan_user_mac=000000000000" +
                "&wlan_ac_ip=&wlan_ac_name=&jsVersion=4.1&terminal_type=1&lang=zh-cn&v=$v&lang=zh"
        val body = httpGet(net, url)
        runCatching {
            File(ctx.filesDir, "net_debug.txt").appendText("\n[$v] drcom $url\n-> $body\n")
        }
        return body
    }

    private fun eportal(gateway: String, user: String, pass: String, ctx: Context) {
        val net = wifiNetwork(ctx)
        val qsRe = Regex("queryString[\"']?\\s*[:=]\\s*[\"']([^\"']+)")
        val pageInfo = httpGet(net, "$gateway/eportal/InterFace.do?method=pageInfo")
        var queryString = pageInfo?.let { qsRe.find(it)?.groupValues?.get(1) }
        if (queryString == null) {
            val page = httpGet(net, "$gateway/eportal/portal/login.jsp") ?: httpGet(net, gateway)
            queryString = page?.let { qsRe.find(it)?.groupValues?.get(1) }
        }
        if (queryString == null) return
        val body = buildString {
            append("userId=").append(enc(user))
            append("&password=").append(enc(pass))
            append("&service=").append(enc(""))
            append("&queryString=").append(enc(queryString))
            append("&operatorPwd=").append(enc(""))
            append("&operatorUserId=").append(enc(""))
            append("&validcode=").append(enc(""))
            append("&passwordEncrypt=false")
        }
        httpPost(net, "$gateway/eportal/InterFace.do?method=login", body)
    }

    /**
     * 通用：取登录页 → 找唯一含 password 的表单 → 按字段名猜哪个是账号、哪个是密码 →
     * 连隐藏域原样带回去 POST。对「学号 + 密码」型 portal 基本通吃。
     */
    private fun genericForm(gateway: String, user: String, pass: String, ctx: Context) {
        val net = wifiNetwork(ctx)
        val html = httpGet(net, gateway) ?: return
        val forms = Regex("<form[^>]*>.*?</form>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .findAll(html).map { it.value }.filter { it.contains("password", true) }.toList()
        if (forms.isEmpty()) return

        val form = forms.first()
        val actionRaw = Regex("<form[^>]*action=[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE)
            .find(form)?.groupValues?.get(1)?.ifBlank { null } ?: gateway
        val action = if (actionRaw.startsWith("http")) actionRaw
        else gateway.trimEnd('/') + "/" + actionRaw.trimStart('/')

        val params = StringBuilder()
        Regex("<input[^>]*>", RegexOption.IGNORE_CASE).findAll(form).forEach { m ->
            val tag = m.value
            val name = Regex("name=[\"']([^\"']*)[\"']").find(tag)?.groupValues?.get(1) ?: return@forEach
            if (name.isBlank()) return@forEach
            val type = Regex("type=[\"']([^\"']*)[\"']").find(tag)?.groupValues?.get(1)?.lowercase() ?: "text"
            val value = Regex("value=[\"']([^\"']*)[\"']").find(tag)?.groupValues?.get(1) ?: ""
            val filled = when {
                type == "password" -> pass
                looksLikeAccount(name) -> user
                else -> value
            }
            if (params.isNotEmpty()) params.append('&')
            params.append(enc(name)).append('=').append(enc(filled))
        }
        if (params.isEmpty()) return
        httpPost(net, action, params.toString())
    }

    private fun looksLikeAccount(name: String): Boolean {
        val n = name.lowercase()
        if (n.contains("pass") || n.contains("pwd") || n.contains("psw")) return false
        return n.contains("user") || n.contains("account") || n.contains("name") ||
                n.contains("id") || n == "0"
    }

    /* ---------------- HTTP ---------------- */

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun openUrl(net: Network?, url: String, method: String): HttpURLConnection {
        val conn = if (net != null) net.openConnection(URL(url)) else URL(url).openConnection()
        return (conn as HttpURLConnection).apply {
            connectTimeout = 4000
            readTimeout = 5000
            requestMethod = method
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Cache-Control", "no-cache")
        }
    }

    private fun httpGet(net: Network?, url: String): String? = runCatching {
        val c = openUrl(net, url, "GET").apply { instanceFollowRedirects = true }
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val text = stream?.bufferedReader()?.use(BufferedReader::readText)
        c.disconnect()
        text
    }.getOrNull()

    private fun httpPost(net: Network?, url: String, body: String): String? = runCatching {
        val c = openUrl(net, url, "POST").apply {
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
        }
        c.outputStream.use { it.write(body.toByteArray()) }
        val text = c.inputStream.bufferedReader().use(BufferedReader::readText)
        c.disconnect()
        text
    }.getOrNull()

    /* ---------------- 门户发现（劫持地址不一定是网关 IP） ---------------- */

    private fun wifiLink(ctx: Context): Pair<Network, LinkProperties>? = runCatching {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val n = cm.allNetworks.firstOrNull { n ->
            cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } ?: return null
        val lp = cm.getLinkProperties(n) ?: return null
        n to lp
    }.getOrNull()

    private fun defaultGateway(lp: LinkProperties): String? =
        lp.routes?.firstOrNull { it.isDefaultRoute }?.gateway?.hostAddress

    /** 不跟随重定向，拿状态码和 Location —— 门户劫持就藏在 Location 里 */
    private fun headOn(net: Network, url: String): Pair<Int, String?> = runCatching {
        val c = openUrl(net, url, "GET").apply { instanceFollowRedirects = false }
        val code = c.responseCode
        val loc = c.getHeaderField("Location")
        runCatching { c.disconnect() }
        code to loc
    }.getOrDefault(-1 to null)

    private fun absolutize(from: String, loc: String): String = when {
        loc.startsWith("http") -> loc
        loc.startsWith("//") -> "http:$loc"
        loc.startsWith("/") -> origin(from) + loc
        else -> from.substringBeforeLast('/') + "/" + loc
    }

    private fun origin(url: String): String? = runCatching {
        val u = URL(url)
        val port = if (u.port > 0 && u.port != 80) ":${u.port}" else ""
        "${u.protocol}://${u.host}$port"
    }.getOrNull()

    private val PROBES = listOf(
        "http://connect.rom.miui.com/generate_204",
        "http://www.baidu.com/",
        "http://1.1.1.1/",
        "http://wifi.vivo.com.cn/generate_204"
    )

    /**
     * 只认内网地址当门户：10/8、172.16/12、192.168/16、127/8，或者解析出来落在这些段的域名。
     * 已经能上网时，http://www.baidu.com 会 302 到 https://www.baidu.com，
     * 那不是门户，只是普通跳转——必须挡掉，否则「打开认证页」会打开百度。
     */
    fun isIntranet(url: String): Boolean = runCatching {
        val host = URL(url).host ?: return@runCatching false
        val ip = if (host.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$"))) host
        else runCatching { java.net.InetAddress.getByName(host).hostAddress }.getOrNull() ?: return@runCatching false
        val b = ip.split(".").map { it.toIntOrNull() ?: return@runCatching false }
        if (b.size != 4) return@runCatching false
        (b[0] == 10) ||
                (b[0] == 172 && b[1] in 16..31) ||
                (b[0] == 192 && b[1] == 168) ||
                (b[0] == 127)
    }.getOrDefault(false)

    /** 找出真实门户地址：先看探测请求被 302 到哪里，再退到网关/DNS 上的常见端口 */
    fun discoverPortal(ctx: Context): String? {
        val (net, lp) = wifiLink(ctx) ?: return null
        for (p in PROBES) {
            val (code, loc) = headOn(net, p)
            if (code in 200..399 && !loc.isNullOrBlank()) {
                val url = absolutize(p, loc)
                if (origin(url) != origin(p) && isIntranet(url)) return url
            }
        }
        val cands = LinkedHashSet<String>()
        defaultGateway(lp)?.let { gw ->
            cands.add("http://$gw/")
            cands.add("http://$gw:8080/")
            cands.add("http://$gw:8081/")
            cands.add("http://$gw:8000/")
        }
        lp.dnsServers?.forEach { cands.add("http://${it.hostAddress}/") }
        // 使用者自己填的门户地址直接当候选：劫持探测偶尔拿不到 Location 时兜底
        gateways(ctx).forEach { cands.add("$it/") }
        for (c in cands) {
            val body = httpGet(net, c) ?: continue
            val low = body.lowercase()
            if (low.contains("password") || low.contains("eportal") || low.contains("login")) return c
        }
        return null
    }

    /**
     * 把「门户长什么样」落盘：各探测请求的状态码/Location、跟随后的页面、以及页面源码。
     * 返回写入的文件名（files 目录下），失败返回 null。
     */
    fun dumpPortal(ctx: Context): String? = runCatching {
        val (net, lp) = wifiLink(ctx) ?: return null
        val sb = StringBuilder()
        sb.appendLine("# campus net portal dump  " + java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.CHINA).format(java.util.Date()))
        sb.appendLine("link = " + lp.linkAddresses.joinToString(", ") { it.address.hostAddress + "/" + it.prefixLength })
        sb.appendLine("routes = " + lp.routes.joinToString(", ") { it.toString() })
        sb.appendLine("dns = " + lp.dnsServers.joinToString(", ") { it.hostAddress })
        sb.appendLine("interface = " + lp.interfaceName)

        var portalUrl: String? = null
        for (p in PROBES) {
            val (code, loc) = headOn(net, p)
            sb.appendLine("probe $p -> $code  location=$loc")
            if (portalUrl == null && !loc.isNullOrBlank()) portalUrl = absolutize(p, loc)
        }
        defaultGateway(lp)?.let { gw ->
            for (port in listOf(80, 8080, 8081, 8000)) {
                val u = "http://$gw:$port/"
                val (code, loc) = headOn(net, u)
                sb.appendLine("gw $u -> $code  location=$loc")
                if (portalUrl == null && code in 200..399 && (loc.isNullOrBlank() || loc.contains("portal", true))) portalUrl = u
            }
        }

        sb.appendLine("portal = $portalUrl")
        val html = portalUrl?.let { httpGet(net, it) }
                ?: portalUrl?.let { httpGet(net, origin(it) ?: it) }
        if (html != null) {
            sb.appendLine("htmlLength = ${html.length}")
            sb.appendLine("---- html head ----")
            sb.appendLine(html.take(3000))
            File(ctx.filesDir, "portal_page.html").writeText(html)
        } else {
            sb.appendLine("!! 门户页取不到内容")
        }

        File(ctx.filesDir, "portal_dump.txt").writeText(sb.toString())
        "portal_page.html"
    }.getOrNull()

    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/131.0.0.0 Mobile Safari/537.36"

    /* ---------------- 自动认证 ---------------- */

    private val authInFlight = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var nextAllowedAt = 0L
    @Volatile private var consecutiveFailures = 0

    /** 后台线程调用：已联网就什么都不做，没联网且在教学区校园网就静默重放认证 */
    fun autoAuthOnce(ctx: Context): String? {
        val prefs = IcsStore.prefs(ctx)
        if (!prefs.getBoolean(KEY_AUTO, false)) return null
        val now = System.currentTimeMillis()
        if (now < nextAllowedAt) return null          // 失败退避，避免频繁撞门户
        if (!authInFlight.compareAndSet(false, true)) return null   // 单飞，防并发重放
        try {
            if (probe(ctx).online) {
                consecutiveFailures = 0
                return null
            }
            val gateway = reachableGateway(ctx)
                ?: discoverPortal(ctx)?.let { origin(it) }
                ?: return null   // 不是教学区校园网，直接放过
            val user = prefs.getString(KEY_USER, "") ?: ""
            val pass = com.qzc.campuslife.ui.decodePass(prefs.getString(KEY_PASS, "") ?: "")
            if (user.isBlank() || pass.isBlank()) return null

            val result = login(gateway, user, pass, ctx)
            if (result.ok) {
                consecutiveFailures = 0
                nextAllowedAt = 0L
            } else {
                consecutiveFailures = (consecutiveFailures + 1).coerceAtMost(4)
                nextAllowedAt = System.currentTimeMillis() +
                        (60_000L shl (consecutiveFailures - 1))   // 1 / 2 / 4 / 8 / 16 分钟
                ReminderCenter.notifyNetAuthNeeded(ctx)
            }
            return result.message
        } finally {
            authInFlight.set(false)
        }
    }
}
