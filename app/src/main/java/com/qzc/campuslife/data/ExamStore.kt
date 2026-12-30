package com.qzc.campuslife.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.DateTimeException
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** 一条校内考试安排 */
data class ExamItem(
    val name: String,
    val time: String,
    val place: String,
    val seat: String
)

internal data class ExamWindow(val start: LocalDateTime, val end: LocalDateTime?)

private val examDate = Regex("""(?<!\d)(\d{4})\s*[-/.年]\s*(\d{1,2})\s*[-/.月]\s*(\d{1,2})日?(?!\d)""")
private val examClock = Regex("""(?<!\d)(\d{1,2})\s*[:：]\s*(\d{2})(?:\s*[:：]\s*(\d{2}))?(?![\d:：])""")
private val rangeMark = Regex("""[-~～—–－至到]""")

/** Dates without a time and incomplete ranges remain visible for manual review. */
internal fun ExamItem.window(): ExamWindow? {
    val dates = examDate.findAll(time).toList()
    val clocks = examClock.findAll(time).toList()
    if (dates.size !in 1..2 || clocks.size !in 1..2 || dates.first().range.last >= clocks.first().range.first) return null
    val beforeClock = time.substring(dates.first().range.last + 1, clocks.first().range.first)
    if (beforeClock.any { it == ':' || it == '：' } || rangeMark.containsMatchIn(beforeClock)) return null
    fun date(m: MatchResult) = LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
    fun clock(m: MatchResult) = LocalTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toIntOrNull() ?: 0)
    return try {
        val start = date(dates.first()).atTime(clock(clocks.first()))
        val afterStart = time.substring(clocks.first().range.last + 1)
        if (clocks.size == 1) {
            if (dates.size == 1 && !rangeMark.containsMatchIn(afterStart)) ExamWindow(start, null) else null
        } else {
            val between = time.substring(clocks.first().range.last + 1, clocks.last().range.first)
            if (!rangeMark.containsMatchIn(between)) return null
            if (dates.size == 2 && dates.last().range.first !in (clocks.first().range.last + 1) until clocks.last().range.first) return null
            val end = date(dates.last()).atTime(clock(clocks.last()))
            if (end > start) ExamWindow(start, end) else null
        }
    } catch (_: DateTimeException) {
        null
    }
}

/** Date-only or incomplete records can be shown on the explicit date without guessing an hour. */
internal fun ExamItem.occursOn(date: LocalDate): Boolean {
    val parsed = window()
    if (parsed != null) {
        val first = parsed.start.toLocalDate()
        val last = parsed.end?.minusNanos(1)?.toLocalDate() ?: first
        return !date.isBefore(first) && !date.isAfter(last)
    }
    return examDate.findAll(time).any { match ->
        runCatching {
            LocalDate.of(match.groupValues[1].toInt(), match.groupValues[2].toInt(), match.groupValues[3].toInt())
        }.getOrNull() == date
    }
}

internal data class ScheduledExam(val item: ExamItem, val window: ExamWindow?) {
    fun inProgress(now: LocalDateTime) = window?.let { it.start <= now && it.end != null && now < it.end } == true
}

internal class ExamSchedule(items: List<ExamItem>, onInvalid: (ExamItem) -> Unit) {
    private val ordered = items.map { item ->
        val window = item.window()
        if (window == null) onInvalid(item)
        ScheduledExam(item, window)
    }.sortedWith(compareBy(nullsLast()) { it.window?.start })

    fun visible(now: LocalDateTime) = ordered.filter { exam ->
        exam.window?.let { (it.end ?: it.start) > now } ?: true
    }

    fun nextBoundary(now: LocalDateTime): LocalDateTime {
        val minute = now.withSecond(0).withNano(0).plusMinutes(1)
        return ordered.asSequence().mapNotNull { it.window }.flatMap { sequenceOf(it.start, it.end) }
            .filterNotNull().filter { it > now && it < minute }.minOrNull() ?: minute
    }
}

internal fun List<ScheduledExam>.homeExam(now: LocalDateTime): ScheduledExam? =
    firstOrNull { it.window?.start?.isAfter(now) == true } ?: firstOrNull { it.inProgress(now) }

internal fun ScheduledExam.countdown(now: LocalDateTime): String {
    if (inProgress(now)) return "进行中"
    val start = window?.start ?: return ""
    return if (Duration.between(now, start) < Duration.ofMinutes(1)) "不足 1 分钟" else Countdown.until(now, start)
}

object ExamStore {
    private const val KEY = "exam_json"
    private const val KEY_UPDATED = "exam_updated_at"

    /** 上次抓取考试安排的时间（毫秒），从未抓取为 0 */
    fun lastUpdated(ctx: Context): Long =
        IcsStore.prefs(ctx).getLong(KEY_UPDATED, 0L)

    fun load(ctx: Context): List<ExamItem> {
        val raw = IcsStore.prefs(ctx).getString(KEY, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ExamItem(o.optString("n"), o.optString("t"), o.optString("p"), o.optString("s"))
            }
        }.getOrDefault(emptyList())
    }

    fun save(ctx: Context, items: List<ExamItem>) {
        val arr = JSONArray()
        items.forEach { e ->
            val o = JSONObject()
            o.put("n", e.name)
            o.put("t", e.time)
            o.put("p", e.place)
            o.put("s", e.seat)
            arr.put(o)
        }
        IcsStore.prefs(ctx).edit()
            .putString(KEY, arr.toString())
            .putLong(KEY_UPDATED, System.currentTimeMillis())
            .apply()
    }

    fun clear(ctx: Context) {
        IcsStore.prefs(ctx).edit().remove(KEY).remove(KEY_UPDATED).apply()
    }
}
