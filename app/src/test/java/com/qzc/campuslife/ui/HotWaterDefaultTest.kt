package com.qzc.campuslife.ui

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64

class HotWaterDefaultTest {
    @Test fun publicPresetMatchesShareLink() {
        val cfg = NNNU_HOT_WATER_DEFAULT
        val share = URI(cfg.shareUrl)
        assertEquals("https", share.scheme)
        assertEquals("base.cup.com.cn", share.host)
        val encoded = share.rawQuery.split('&').first { it.startsWith("params=") }.substringAfter('=')
        val data = JSONObject(String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8))
        // A public mini-program route, not a user session or credential.
        assertEquals(setOf("encryptAppId", "toLink", "partnerId"), data.keySet())
        assertEquals(cfg.appId, data.getString("encryptAppId"))
        assertEquals(cfg.partnerId, data.getString("partnerId"))
        assertEquals(cfg.toLink, URLDecoder.decode(data.getString("toLink"), "UTF-8"))
        assertEquals("1006", cfg.scenario)
        assertTrue(URI(cfg.toLink).scheme == "https" && URI(cfg.toLink).rawQuery == null)
    }
}
