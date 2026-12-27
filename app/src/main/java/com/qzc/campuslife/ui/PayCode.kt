package com.qzc.campuslife.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/** Opens Alipay's public payment-code page, with an app-store fallback. */
fun openAlipayPay(ctx: Context) {
    val candidates = listOf(
        "alipayqr://platformapi/startapp?saId=20000056",
        "alipay://platformapi/startapp?appId=20000056"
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
