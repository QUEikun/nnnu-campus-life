package com.qzc.campuslife.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.qzc.campuslife.ui.CampusButton as Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import com.qzc.campuslife.ui.CampusOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.qzc.campuslife.data.IcsStore

/**
 * 热水澡：不少学校的热水是「云闪付里的小程序」。
 *
 * 坑：`upwallet://native/webview?url=<分享页>` 云闪付只当普通入口，停在首页进不去小程序。
 * 真正能落地的是：
 *   upwallet://applet?encryptAppId=..&toLink=..&partnerId=..&scenarioId=1006
 * 预置南宁师范大学公共小程序分享配置；使用者可主动选用或手动替换。
 * 本地账户、密码及用户自己配置的其他参数仍只存本机。
 */

private const val K_SHARE = "hw_share_url"
private const val K_APPID = "hw_appid"
private const val K_PARTNER = "hw_partner"
private const val K_TOLINK = "hw_tolink"
private const val K_SCEN = "hw_scenario"
private const val DEFAULT_SCEN = "1006"

data class HotWaterCfg(
    val appId: String,
    val partnerId: String,
    val toLink: String,
    val scenario: String,
    val shareUrl: String
)

/** 南宁师大公共热水服务入口（不含个人登录信息）。 */
internal val NNNU_HOT_WATER_DEFAULT = HotWaterCfg(
    appId = "6bee7eb3322d006e",
    partnerId = "1a654df4cc4a41dc94eb5c495748dfb7",
    toLink = "https://nnsf.zjhone.com/h5/index.html",
    scenario = "1006",
    shareUrl = "https://base.cup.com.cn/s/wl/WebAPP/helpAgree/page/appletShare/xL3s1I?params=eyJlbmNyeXB0QXBwSWQiOiI2YmVlN2ViMzMyMmQwMDZlIiwidG9MaW5rIjoiaHR0cHMlM0ElMkYlMkZubnNmLnpqaG9uZS5jb20lMkZoNSUyRmluZGV4Lmh0bWwiLCJwYXJ0bmVySWQiOiIxYTY1NGRmNGNjNGE0MWRjOTRlYjVjNDk1NzQ4ZGZiNyJ9"
)

fun hotWaterCfg(ctx: Context): HotWaterCfg {
    val p = IcsStore.prefs(ctx)
    return HotWaterCfg(
        appId = p.getString(K_APPID, "").orEmpty().trim(),
        partnerId = p.getString(K_PARTNER, "").orEmpty().trim(),
        toLink = p.getString(K_TOLINK, "").orEmpty().trim(),
        scenario = p.getString(K_SCEN, "").orEmpty().trim().ifBlank { DEFAULT_SCEN },
        shareUrl = p.getString(K_SHARE, "").orEmpty().trim()
    )
}

/** 三项齐全才算配好了（只有分享页也能用，但会多一跳） */
fun hotWaterReady(ctx: Context): Boolean {
    val c = hotWaterCfg(ctx)
    return c.appId.isNotBlank() && c.partnerId.isNotBlank() && c.toLink.isNotBlank()
}

/**
 * 云闪付「小程序分享页」的链接长这样：
 *   https://…/appletShare/xxxx?params=<base64 的 JSON>
 * JSON 里是 encryptAppId / toLink / partnerId（toLink 还被 URL 编码过一层）。
 */
fun parseHotWaterShare(shareUrl: String): HotWaterCfg? = runCatching {
    val raw = Uri.parse(shareUrl.trim()).getQueryParameter("params") ?: return@runCatching null
    val json = String(Base64.decode(raw, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))
    fun field(k: String) =
        Regex("\"" + k + "\"\\s*:\\s*\"([^\"]*)\"").find(json)?.groupValues?.get(1)
    val appid = field("encryptAppId") ?: return@runCatching null
    val partner = field("partnerId") ?: return@runCatching null
    val toLink = Uri.decode(field("toLink") ?: return@runCatching null)
    HotWaterCfg(appid, partner, toLink, DEFAULT_SCEN, shareUrl.trim())
}.getOrNull()

fun saveHotWaterCfg(ctx: Context, cfg: HotWaterCfg) {
    IcsStore.prefs(ctx).edit()
        .putString(K_SHARE, cfg.shareUrl)
        .putString(K_APPID, cfg.appId)
        .putString(K_PARTNER, cfg.partnerId)
        .putString(K_TOLINK, cfg.toLink)
        .putString(K_SCEN, cfg.scenario.ifBlank { DEFAULT_SCEN })
        .apply()
}

fun openHotWater(ctx: Context) {
    val c = hotWaterCfg(ctx)
    val applet = if (c.appId.isNotBlank() && c.partnerId.isNotBlank() && c.toLink.isNotBlank()) {
        "upwallet://applet" +
                "?encryptAppId=" + c.appId +
                "&toLink=" + Uri.encode(c.toLink) +
                "&partnerId=" + c.partnerId +
                "&scenarioId=" + c.scenario
    } else null

    val candidates = listOfNotNull(applet, c.shareUrl.takeIf { it.isNotBlank() })
    if (candidates.isEmpty()) {
        Toast.makeText(ctx, "请在「热水澡」设置中使用默认配置或手动配置链接", Toast.LENGTH_LONG)
            .show()
        return
    }

    // 先直接进小程序；不行再退回分享页（分享页上有「APP内打开」，能拉进小程序）
    for ((idx, url) in candidates.withIndex()) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // 不做 resolveActivity 预判：Android 11+ 包可见性下它会误报，直接起、失败了再换下一条
        if (runCatching { ctx.startActivity(intent) }.isSuccess) {
            if (idx == 0) {
                Toast.makeText(ctx, "已进入云闪付「热水」小程序，点「附近设备」扫码用水", Toast.LENGTH_SHORT).show()
            }
            return
        }
    }
    // 兜底：把链接丢进剪贴板，用户自己去云闪付粘贴打开
    val copy = candidates.last()
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("热水小程序", copy))
    Toast.makeText(ctx, "没找到云闪付，链接已复制，去云闪付粘贴打开", Toast.LENGTH_LONG).show()
}

/* ---------------- 配置页 ---------------- */

@Composable
fun HotWaterConfigScreen(onBack: () -> Unit = {}) {
    val ctx = LocalContext.current
    val saved = remember { hotWaterCfg(ctx) }
    var share by remember { mutableStateOf(saved.shareUrl) }
    var appid by remember { mutableStateOf(saved.appId) }
    var partner by remember { mutableStateOf(saved.partnerId) }
    var toLink by remember { mutableStateOf(saved.toLink) }
    var scen by remember { mutableStateOf(saved.scenario) }
    var tip by remember { mutableStateOf("") }

    fun parse() {
        val parsed = parseHotWaterShare(share)
        if (parsed == null) {
            ctx.feedback(Touch.Error)
            tip = "没解析出来：要粘云闪付「分享小程序」里带 params=… 的那条链接"
        } else {
            appid = parsed.appId
            partner = parsed.partnerId
            toLink = parsed.toLink
            scen = parsed.scenario
            ctx.feedback(Touch.Success)
            tip = "解析成功，点「保存」"
        }
    }

    fun applyDefault() {
        val cfg = NNNU_HOT_WATER_DEFAULT
        share = cfg.shareUrl
        appid = cfg.appId
        partner = cfg.partnerId
        toLink = cfg.toLink
        scen = cfg.scenario
        saveHotWaterCfg(ctx, cfg)
        ctx.feedback(Touch.Success)
        tip = "已保存南宁师范大学默认配置"
    }

    fun persist(): Boolean {
        if (appid.isBlank() || partner.isBlank() || toLink.isBlank()) {
            ctx.feedback(Touch.Error)
            tip = "encryptAppId / partnerId / toLink 三项都要有，先用上面的链接解析一下"
            return false
        }
        saveHotWaterCfg(ctx, HotWaterCfg(appid.trim(), partner.trim(), toLink.trim(), scen.trim().ifBlank { DEFAULT_SCEN }, share.trim()))
        ctx.feedback(Touch.Success)
        tip = "已保存到本机"
        return true
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("热水小程序参数", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            "南宁师范大学的同学可直接使用默认配置。其他学校可手动配置自己的小程序链接，配置只保存在本机。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Button(onClick = { applyDefault() }, modifier = Modifier.fillMaxWidth()) {
            Text("使用默认（南宁师大）")
        }
        Text("手动配置", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text("云闪付 → 热水小程序 → 分享 → 复制链接",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        OutlinedTextField(
            value = share,
            onValueChange = { share = it; tip = "" },
            label = { Text("云闪付分享链接（含 params=…）") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            maxLines = 4
        )
        OutlinedButton(onClick = { parse() }, modifier = Modifier.fillMaxWidth()) {
            Text("从链接解析")
        }

        CampusCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("也可以手填三项", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = appid, onValueChange = { appid = it },
                    label = { Text("encryptAppId") }, modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                OutlinedTextField(
                    value = partner, onValueChange = { partner = it },
                    label = { Text("partnerId") }, modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                OutlinedTextField(
                    value = toLink, onValueChange = { toLink = it },
                    label = { Text("toLink（小程序落地页）") }, modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                OutlinedTextField(
                    value = scen, onValueChange = { scen = it },
                    label = { Text("scenarioId（一般 1006）") }, modifier = Modifier.fillMaxWidth(), singleLine = true
                )
            }
        }

        if (tip.isNotBlank()) {
            Text(tip, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { onBack() }, modifier = Modifier.weight(1f)) { Text("返回") }
            Button(
                onClick = { if (persist()) openHotWater(ctx) },
                modifier = Modifier.weight(1f)
            ) { Text("保存并试一下") }
        }
        Button(onClick = { persist() }, modifier = Modifier.fillMaxWidth()) { Text("保存") }
        Spacer(Modifier.height(24.dp))
    }
}
