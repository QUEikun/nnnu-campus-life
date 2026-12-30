package com.qzc.campuslife.data

import java.net.URI
import java.util.Locale

internal const val ELECTRICITY_LOGIN_URL = "https://wpp.nnnu.edu.cn/Login/Login"

internal object ElectricityPortalPolicy {
    private const val HOST = "wpp.nnnu.edu.cn"

    private fun httpsUri(url: String?): URI? {
        val uri = runCatching { URI(url ?: return null) }.getOrNull() ?: return null
        return uri.takeIf {
            it.scheme.equals("https", ignoreCase = true) &&
                it.host != null && it.userInfo == null && it.port in listOf(-1, 443)
        }
    }

    fun isSchoolUrl(url: String?): Boolean {
        val host = httpsUri(url)?.host?.lowercase(Locale.ROOT) ?: return false
        return host == "nnnu.edu.cn" || host.endsWith(".nnnu.edu.cn")
    }

    fun isElectricityUrl(url: String?): Boolean =
        httpsUri(url)?.host.equals(HOST, ignoreCase = true)

    fun isLoginUrl(url: String?): Boolean {
        val uri = httpsUri(url) ?: return false
        if (!isSchoolUrl(url)) return false
        val host = uri.host.lowercase(Locale.ROOT)
        val path = uri.path.orEmpty().lowercase(Locale.ROOT)
        return host.startsWith("sso.") || host.startsWith("cas.") ||
            Regex("(^|[/_.-])(login|signin|logon|auth|sso|cas|authenticate)([/_.-]|$)").containsMatchIn(path)
    }

    /** Only persist an observed, simple HTTPS route (no room ID, session query, fragment,
     * or payment/action path). Refresh is always a GET, never a form resubmission. */
    fun safeRefreshUrl(url: String?): String? {
        val uri = httpsUri(url) ?: return null
        if (!isElectricityUrl(url) || isLoginUrl(url)) return null
        if (uri.rawQuery != null || uri.rawFragment != null || uri.rawPath != uri.path) return null
        val path = uri.path.orEmpty()
        if (!Regex("/[A-Za-z/_.-]{0,160}").matches(path)) return null
        if (Regex("pay|recharge|order|submit|confirm|buy|transfer|purchase|logout|exit|delete|update|save|charge|trade|payment", RegexOption.IGNORE_CASE).containsMatchIn(path)) return null
        return uri.toASCIIString()
    }
}

internal enum class ElectricityMetric {
    BALANCE, REMAINING
}

internal data class ElectricityReading(
    val metric: ElectricityMetric,
    val sourceLabel: String,
    val value: String
)

internal data class ElectricitySnapshot(
    val readings: List<ElectricityReading>,
    val observedAt: Long,
    val refreshUrl: String? = null
)

/**
 * Parse only explicit, unit-bearing meter/balance fields that the official portal
 * visibly displays. No inferred calculations, selectors, interface requests, or
 * assumed numeric values. Ambiguous duplicates (e.g. several rooms) are withheld.
 *
 * The live authenticated portal DOM was not accessible from the development
 * environment; this deliberately supports conservative label/number pairs rather
 * than guessing the school's private endpoint or HTML structure.
 */
internal object ElectricityReadingParser {
    private data class Label(val text: String, val metric: ElectricityMetric, val needsElectricityContext: Boolean = false)
    private val labels = listOf(
        Label("当前电费余额", ElectricityMetric.BALANCE),
        Label("宿舍电费余额", ElectricityMetric.BALANCE),
        Label("剩余电费", ElectricityMetric.BALANCE),
        Label("电费余额", ElectricityMetric.BALANCE),
        Label("剩余金额", ElectricityMetric.BALANCE, true),
        Label("当前余额", ElectricityMetric.BALANCE, true),
        Label("账户余额", ElectricityMetric.BALANCE, true),
        Label("可用余额", ElectricityMetric.BALANCE, true),
        Label("余额", ElectricityMetric.BALANCE, true),
        Label("当前剩余电量", ElectricityMetric.REMAINING),
        Label("宿舍剩余电量", ElectricityMetric.REMAINING),
        Label("剩余可用电量", ElectricityMetric.REMAINING),
        Label("剩余电量", ElectricityMetric.REMAINING),
        Label("可用电量", ElectricityMetric.REMAINING),
        Label("剩余度数", ElectricityMetric.REMAINING),
        Label("剩余用电量", ElectricityMetric.REMAINING)
    ).sortedByDescending { it.text.length }
    private val labelPattern = Regex("^(" + labels.joinToString("|") { Regex.escape(it.text) } +
        """)\s*(?:[（(]\s*(元|度|千瓦时|kWh|CNY|RMB)\s*[）)])?\s*[:：]?\s*(.*)$""", RegexOption.IGNORE_CASE)
    private val moneyValue = Regex("""^(?:(¥|￥|CNY|RMB)\s*)?([+-]?(?:\d{1,3}(?:,\d{3}){1,2}|\d{1,9})(?:\.\d{1,6})?)\s*(元|CNY|RMB)?$""", RegexOption.IGNORE_CASE)
    private val meterValue = Regex("""^([+-]?(?:\d{1,3}(?:,\d{3}){1,2}|\d{1,9})(?:\.\d{1,6})?)\s*(千瓦时|kWh|度)?$""", RegexOption.IGNORE_CASE)

    fun parse(visibleText: String): List<ElectricityReading> {
        val lines = visibleText.take(80_000).lineSequence()
            .map { it.replace('\u00a0', ' ').replace('\u3000', ' ').trim() }
            .filter { it.isNotBlank() }.take(4_000).toList()
        val context = lines.any { "电费" in it || "电量" in it || "用电" in it }
        val observed = mutableListOf<ElectricityReading>()
        for ((index, line) in lines.withIndex()) {
            if (line.length > 200) continue
            val match = labelPattern.matchEntire(line) ?: continue
            val label = labels.first { it.text == match.groupValues[1] }
            if (label.needsElectricityContext && !context) continue
            val hintedUnit = match.groupValues[2]
            val inlineValue = match.groupValues[3]
            val value = inlineValue.ifBlank { lines.getOrNull(index + 1).orEmpty() }
            val formatted = parseValue(label.metric, value, hintedUnit) ?: continue
            observed += ElectricityReading(label.metric, label.text, formatted)
        }
        // Never pick one room's value from a list of conflicting balances or meters.
        // If different labels report the same amount, the longest (most specific)
        // label is used. Do not silently fill missing fields from old cache.
        return observed.groupBy { it.metric }.mapNotNull { (_, fields) ->
            if (fields.map { it.value }.distinct().size != 1) null
            else fields.maxByOrNull { it.sourceLabel.length }
        }.sortedBy { it.metric.ordinal }
    }

    private fun parseValue(metric: ElectricityMetric, value: String, hintedUnit: String): String? {
        return when (metric) {
            ElectricityMetric.BALANCE -> {
                if (hintedUnit.isNotBlank() && !Regex("元|CNY|RMB", RegexOption.IGNORE_CASE).matches(hintedUnit)) return null
                val m = moneyValue.matchEntire(value.trim()) ?: return null
                if (m.groupValues[1].isBlank() && m.groupValues[3].isBlank() && hintedUnit.isBlank()) return null
                m.groupValues[2] + " 元"
            }
            ElectricityMetric.REMAINING -> {
                if (hintedUnit.isNotBlank() && !Regex("千瓦时|kWh|度", RegexOption.IGNORE_CASE).matches(hintedUnit)) return null
                val m = meterValue.matchEntire(value.trim()) ?: return null
                if (m.groupValues[2].isBlank() && hintedUnit.isBlank()) return null
                m.groupValues[1] + " kWh"
            }
        }
    }
}
