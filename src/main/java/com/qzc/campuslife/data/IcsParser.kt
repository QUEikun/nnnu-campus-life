package com.qzc.campuslife.data

import android.content.Context
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** 一门课在某一周的一次上课 */
data class Occurrence(
    val title: String,
    val location: String,
    val date: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
    val week: Int,
    /** 教务导入的课显示「第1-2节」，ics 导入的为空、直接显示时间 */
    val sectionLabel: String = ""
)

object IcsStore {
    private const val PREF = "campus"
    private const val KEY_ICS = "ics_text"
    private const val KEY_START = "semester_start"
    private const val KEY_ICS_UPDATED = "ics_updated_at"

    fun prefs(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun loadIcs(ctx: Context): String = prefs(ctx).getString(KEY_ICS, "") ?: ""

    fun saveIcs(ctx: Context, text: String) {
        prefs(ctx).edit()
            .putString(KEY_ICS, text)
            .putLong(KEY_ICS_UPDATED, System.currentTimeMillis())
            .apply()
    }

    fun lastIcsUpdated(ctx: Context): Long = prefs(ctx).getLong(KEY_ICS_UPDATED, 0L)

    /** 学期第 1 周的周一，默认取当年 9 月 1 日所在周的周一 */
    fun semesterStart(ctx: Context): LocalDate {
        val saved = prefs(ctx).getString(KEY_START, null)
        if (!saved.isNullOrBlank()) {
            val parsed = runCatching { LocalDate.parse(saved) }.getOrNull()
            if (parsed != null) return parsed
        }
        var d = LocalDate.now().withMonth(9).withDayOfMonth(1)
        while (d.dayOfWeek.value != 1) d = d.minusDays(1)
        return d
    }

    fun saveSemesterStart(ctx: Context, date: LocalDate) {
        prefs(ctx).edit().putString(KEY_START, date.toString()).apply()
    }
}

/**
 * 极简 iCalendar 解析器：只关心上课需要的字段
 * DTSTART / DTEND / SUMMARY / LOCATION / RRULE(FREQ=WEEKLY;COUNT|UNTIL)
 */
object IcsParser {

    private val dateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")

    fun parse(text: String, semesterStart: LocalDate): List<Occurrence> {
        if (text.isBlank()) return emptyList()
        val lines = unfold(text)
        val result = mutableListOf<Occurrence>()
        var i = 0
        while (i < lines.size) {
            if (lines[i].equals("BEGIN:VEVENT", ignoreCase = true)) {
                val props = mutableMapOf<String, String>()
                i++
                while (i < lines.size && !lines[i].equals("END:VEVENT", ignoreCase = true)) {
                    val line = lines[i]
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val key = line.substring(0, colon).substringBefore(';').uppercase()
                        props[key] = line.substring(colon + 1)
                    }
                    i++
                }
                eventToOccurrences(props, semesterStart)?.let { result.addAll(it) }
            }
            i++
        }
        return result.sortedWith(compareBy({ it.date }, { it.start }))
    }

    /** RFC5545 的折行：以空格或制表符开头的行接到上一行 */
    private fun unfold(text: String): List<String> {
        val out = mutableListOf<String>()
        text.replace("\r\n", "\n").replace('\r', '\n').split('\n').forEach { raw ->
            if (raw.isNotEmpty() && (raw[0] == ' ' || raw[0] == '\t') && out.isNotEmpty()) {
                out[out.size - 1] = out.last() + raw.substring(1)
            } else if (raw.isNotBlank()) {
                out += raw.trimEnd()
            }
        }
        return out
    }

    private fun eventToOccurrences(p: Map<String, String>, semesterStart: LocalDate): List<Occurrence>? {
        val startRaw = p["DTSTART"] ?: return null
        val endRaw = p["DTEND"] ?: startRaw
        val startPair = parseDateTime(startRaw) ?: return null
        val endTime = parseDateTime(endRaw)?.second ?: startPair.second.plusHours(1)

        val title = (p["SUMMARY"] ?: "未命名课程").replace("\\,", ",").replace("\\n", " ").trim()
        val location = (p["LOCATION"] ?: "").replace("\\,", ",").trim()

        val rrule = p["RRULE"].orEmpty()
        var count = 1
        var until: LocalDate? = null
        if (rrule.contains("FREQ=WEEKLY", ignoreCase = true)) {
            rrule.split(';').forEach { part ->
                val kv = part.split('=')
                if (kv.size == 2) {
                    when (kv[0].uppercase()) {
                        "COUNT" -> count = kv[1].toIntOrNull() ?: 1
                        "UNTIL" -> until = parseDateTime(kv[1])?.first
                    }
                }
            }
            if (count <= 1 && until == null) count = 20 // 没写结束条件，按 20 周处理
        }

        val list = mutableListOf<Occurrence>()
        var date = startPair.first
        var n = 0
        while (n < count && n < 60) {
            val limit = until
            if (limit != null && date.isAfter(limit)) break
            val week = (ChronoUnit.DAYS.between(semesterStart, date) / 7).toInt() + 1
            list += Occurrence(title, location, date, startPair.second, endTime, week)
            date = date.plusWeeks(1)
            n++
        }
        return list
    }

    /** 支持 20260901T080000 / 20260901T080000Z / TZID=...:20260901T080000 / 20260901 */
    private fun parseDateTime(raw: String): Pair<LocalDate, LocalTime>? {
        val value = raw.substringAfterLast(':').trim().removeSuffix("Z").replace("-", "")
        return runCatching {
            val digits = value.filter { it.isDigit() }
            when {
                digits.length >= 13 -> LocalDate.parse(digits.substring(0, 8), dateFmt) to
                        LocalTime.of(
                            digits.substring(8, 10).toInt(),
                            digits.substring(10, 12).toInt(),
                            if (digits.length >= 14) digits.substring(12, 14).toInt() else 0
                        )
                digits.length == 8 -> LocalDate.parse(digits, dateFmt) to LocalTime.of(8, 0)
                else -> null
            }
        }.getOrNull()
    }
}
