package com.qzc.campuslife.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import java.io.File

/**
 * 付款码 / 收款码。
 *
 * 支付宝有官方 scheme，能直达付款码页。
 * 微信没有公开的「二维码收款」深链——`weixin://widget/pay` 这类野路子在新版本上直接失败，
 * 所以微信这边改成「把收款码图片存在 App 里，点开全屏显示」，一秒打开、离线可用，
 * 对方扫这张图和在微信里调出收款码完全等价。
 */

fun openAlipayPay(ctx: Context) {
    val candidates = listOf(
        "alipayqr://platformapi/startapp?saId=20000056",   // 扫码头（付款码）
        "alipay://platformapi/startapp?appId=20000056"     // 老版本备用
    )
    for (url in candidates) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { ctx.startActivity(intent) }.isSuccess) return
    }
    runCatching {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.eg.android.AlipayGphone"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
    Toast.makeText(ctx, "没找到支付宝，已跳应用商店", Toast.LENGTH_LONG).show()
}

/** 微信「收款码」图片：存在 App 私有目录，不进相册、不外泄 */
object WechatPayCode {
    private const val NAME = "wxpay_code.img"

    fun file(ctx: Context): File = File(ctx.filesDir, NAME)

    fun exists(ctx: Context): Boolean = file(ctx).let { it.exists() && it.length() > 0 }

    /** 把用户选中的图片拷进私有目录（统一存成 img，不依赖后缀） */
    fun save(ctx: Context, uri: Uri): Boolean = runCatching {
        val input = ctx.contentResolver.openInputStream(uri) ?: return false
        input.use { ins ->
            file(ctx).outputStream().use { outs -> ins.copyTo(outs) }
        }
        true
    }.getOrDefault(false)

    fun clear(ctx: Context) {
        runCatching { file(ctx).delete() }
    }
}

/** 只打开微信首页，用于「自己去点收付款」的兜底 */
fun openWechatApp(ctx: Context): Boolean {
    if (launchFirstAvailable(ctx, listOf("com.tencent.mm"))) return true
    Toast.makeText(ctx, "没装微信", Toast.LENGTH_SHORT).show()
    return false
}
