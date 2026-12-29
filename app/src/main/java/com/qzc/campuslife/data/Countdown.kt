package com.qzc.campuslife.data

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.regex.Pattern

/** 距下一节课 / 距考试的口语化倒计时，纯 JVM 逻辑便于单测。 */
object Countdown {
    private val DATE = Pattern.compile("(\\d{4})[-/年.](\\d{1,2})[-/月.](\\d{1,2})")
    private val TIME = Pattern.compile("(\\d{1,2}):(\\d{2})")

    /** 从教务抓取的原始考试时间串里取开考时刻；取不到具体时刻按当天 09:00 */
    fun examStart(time: String): LocalDateTime? {
        val dm = DATE.matcher(time)
        if (!dm.find()) return null
        val date = LocalDate.of(dm.group(1).toInt(), dm.group(2).toInt(), dm.group(3).toInt())
        val tm = TIME.matcher(time)
        if (!tm.find()) return date.atTime(9, 0)
        val hour = tm.group(1).toInt().coerceIn(0, 23)
        val minute = tm.group(2).toInt().coerceIn(0, 59)
        return date.atTime(hour, minute)
    }

    /** 「35 分钟后」/「2 小时 10 分后」/「3 天 2 小时后」；已到点返回「已开始」 */
    fun until(from: LocalDateTime, to: LocalDateTime): String {
        val mins = Duration.between(from, to).toMinutes()
        if (mins <= 0) return "已开始"
        val days = mins / (24 * 60)
        val hours = (mins % (24 * 60)) / 60
        val remMin = mins % 60
        return when {
            days > 0 -> if (hours > 0) "$days 天 $hours 小时后" else "$days 天后"
            hours > 0 -> if (remMin > 0) "$hours 小时 $remMin 分后" else "$hours 小时后"
            else -> "$mins 分钟后"
        }
    }
}
