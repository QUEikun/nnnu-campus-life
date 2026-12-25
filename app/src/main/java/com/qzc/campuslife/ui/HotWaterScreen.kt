package com.qzc.campuslife.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/**
 * 热水澡：学校的热水是「云闪付里的小程序」。
 *
 * 坑：以前用的是 `upwallet://native/webview?url=<分享页>`，云闪付只把它当普通入口，
 * 结果只停在云闪付首页，进不去小程序。
 * 从分享页的 JS（shareRutineHelp.js）里扒出真正的落地 scheme 是：
 *   upwallet://applet?encryptAppId=..&toLink=..&partnerId=..&scenarioId=1006
 * 真机实测这条一进去就是「热水」小程序的首页（附近设备 / 充电中心 / 附近设备扫码）。
 * 下面的 appid / partnerId 是按某一所学校的水务服务抓的，换学校要自己从分享页 JS 里重新扒。
 */
fun openHotWater(ctx: Context) {
    val applet = "upwallet://applet" +
            "?encryptAppId=6bee7eb3322d006e" +
            "&toLink=" + Uri.encode("https://nnsf.zhone.com/h5/index.html") +
            "&partnerId=1a654df4cc4a41dc94eb5c495748dfb7" +
            "&scenarioId=1006"

    // 先直接进小程序；不行再退回 https 分享页（分享页上有「APP内打开」，能拉进小程序）
    val candidates = listOf(applet, HOT_WATER_URL)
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
    // 兜底：把分享页丢进剪贴板，用户自己去云闪付粘贴打开
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("热水小程序", HOT_WATER_URL))
    Toast.makeText(ctx, "没找到云闪付，链接已复制，去云闪付粘贴打开", Toast.LENGTH_LONG).show()
}
