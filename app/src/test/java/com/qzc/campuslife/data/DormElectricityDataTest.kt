package com.qzc.campuslife.data

import org.junit.Assert.*
import org.junit.Test

class DormElectricityDataTest {
    @Test fun readsExplicitFieldsAndUnits() {
        val result = ElectricityReadingParser.parse("宿舍电费\n电费余额：￥12.35\n剩余电量（度）\n26.8\n充值金额：100元")
        assertEquals(listOf(
            ElectricityReading(ElectricityMetric.BALANCE, "电费余额", "12.35 元"),
            ElectricityReading(ElectricityMetric.REMAINING, "剩余电量", "26.8 kWh")
        ), result)
    }

    @Test fun rejectsUnitsWithoutLabelsOrAmbiguousValues() {
        assertTrue(ElectricityReadingParser.parse("充值金额：100元\n余额：18 元\n登录账号\n密码").isEmpty())
        assertTrue(ElectricityReadingParser.parse("电费余额：12元\n电费余额：19元\n剩余电量：4").isEmpty())
        assertTrue(ElectricityReadingParser.parse("电费余额：12 kWh\n剩余电量：8 元").isEmpty())
    }

    @Test fun partialReadingIsNotInvented() {
        val result = ElectricityReadingParser.parse("当前剩余电量：3.50千瓦时\n电费余额：--")
        assertEquals(listOf(ElectricityReading(ElectricityMetric.REMAINING, "当前剩余电量", "3.50 kWh")), result)
    }

    @Test fun rejectsUntrustedHostsAndPaymentOrSessionUrls() {
        assertTrue(ElectricityPortalPolicy.isSchoolUrl(ELECTRICITY_LOGIN_URL))
        assertTrue(ElectricityPortalPolicy.isLoginUrl(ELECTRICITY_LOGIN_URL))
        assertTrue(ElectricityPortalPolicy.isLoginUrl("https://sso.nnnu.edu.cn/cas/login"))
        assertFalse(ElectricityPortalPolicy.isSchoolUrl("https://wpp.nnnu.edu.cn.evil.example/"))
        assertFalse(ElectricityPortalPolicy.isSchoolUrl("http://wpp.nnnu.edu.cn/"))
        assertFalse(ElectricityPortalPolicy.isSchoolUrl("https://user@wpp.nnnu.edu.cn/"))
        assertNull(ElectricityPortalPolicy.safeRefreshUrl(ELECTRICITY_LOGIN_URL))
        assertNull(ElectricityPortalPolicy.safeRefreshUrl("https://wpp.nnnu.edu.cn/Balance?token=secret"))
        assertNull(ElectricityPortalPolicy.safeRefreshUrl("https://wpp.nnnu.edu.cn/Payment/Confirm"))
        assertEquals("https://wpp.nnnu.edu.cn/Balance/Index", ElectricityPortalPolicy.safeRefreshUrl("https://wpp.nnnu.edu.cn/Balance/Index"))
    }
}
