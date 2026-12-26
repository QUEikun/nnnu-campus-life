package com.qzc.campuslife.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/** 从教务网页抓下来的原始课程（未展开周次） */
data class EduCourse(
    val title: String,
    val place: String,
    val day: Int,          // 1=周一 … 7=周日
    val section: String,   // 「第1-2节」
    val weeks: List<Int>
) {
    fun toOccurrences(semesterStart: LocalDate): List<Occurrence> {
        // 时间一律按学校作息表换算（第1节 08:30 起 … 第12节 21:30 止），不再按 8:00 每节 45 分钟瞎推。
        // 跨大节的课（如「第3-8节」的军事理论）按真实大节拆成多条：3-4 / 5 / 6-7。
        val labels = Bell.blockLabelsForSpan(section)
        val spans = labels.mapNotNull { lab -> Bell.spanOfLabel(lab)?.let { lab to it } }
        if (spans.isEmpty()) {
            val first = Regex("\\d+").find(section)?.value?.toIntOrNull() ?: 1
            val start = LocalTime.of(8, 30).plusMinutes(45L * (first - 1))
            return weeks.map { w ->
                Occurrence(
                    title = title,
                    location = place,
                    date = semesterStart.plusWeeks((w - 1).toLong()).plusDays((day - 1).toLong()),
                    start = start,
                    end = start.plusMinutes(90),
                    week = w,
                    sectionLabel = section
                )
            }
        }
        return weeks.flatMap { w ->
            val date = semesterStart.plusWeeks((w - 1).toLong()).plusDays((day - 1).toLong())
            spans.map { (lab, span) ->
                Occurrence(
                    title = title,
                    location = place,
                    date = date,
                    start = span.first,
                    end = span.second,
                    week = w,
                    sectionLabel = lab
                )
            }
        }
    }
}

object EduStore {
    private const val KEY = "edu_json"
    private const val KEY_UPDATED = "edu_updated_at"

    fun save(ctx: Context, courses: List<EduCourse>) {
        val arr = JSONArray()
        courses.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("t", c.title)
                    put("p", c.place)
                    put("d", c.day)
                    put("s", c.section)
                    put("w", JSONArray(c.weeks))
                }
            )
        }
        IcsStore.prefs(ctx).edit()
            .putString(KEY, arr.toString())
            .putLong(KEY_UPDATED, System.currentTimeMillis())
            .apply()
    }

    /** 上次导入/抓取课表的时间（毫秒），从未导入为 0 */
    fun lastUpdated(ctx: Context): Long =
        IcsStore.prefs(ctx).getLong(KEY_UPDATED, 0L)

    fun load(ctx: Context): List<EduCourse> {
        val raw = IcsStore.prefs(ctx).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val weeks = mutableListOf<Int>()
                val w = o.optJSONArray("w") ?: JSONArray()
                for (j in 0 until w.length()) weeks += w.getInt(j)
                EduCourse(
                    title = o.optString("t"),
                    place = o.optString("p"),
                    day = o.optInt("d", 1),
                    section = o.optString("s"),
                    weeks = weeks
                )
            }
        }.getOrDefault(emptyList())
    }

    fun clear(ctx: Context) {
        IcsStore.prefs(ctx).edit().remove(KEY).remove(KEY_UPDATED).apply()
    }

    /**
     * 展开成一条条具体课。旧版存的「第5-6节 / 第7-8节」这种两两成对的节次，
     * 映射到真实大节后会互相重叠（6-7 节会被算两遍），这里按 课名+地点+日期+大节+周次 去重。
     */
    fun occurrences(ctx: Context, semesterStart: LocalDate): List<Occurrence> =
        load(ctx).flatMap { it.toOccurrences(semesterStart) }
            .distinctBy { listOf(it.title, it.location, it.date, it.sectionLabel, it.week) }

    /** 解析抓取结果：[{t,p,d,s,w:[1,2,3]}] */
    fun parseExtracted(json: String): List<EduCourse> {
        val arr = JSONArray(json)
        val out = mutableListOf<EduCourse>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val title = o.optString("t").trim()
            if (title.isBlank()) continue
            val weeks = mutableListOf<Int>()
            val w = o.optJSONArray("w") ?: JSONArray()
            for (j in 0 until w.length()) weeks += w.getInt(j)
            if (weeks.isEmpty()) continue
            out += EduCourse(
                title = title,
                place = o.optString("p").trim(),
                day = o.optInt("d", 1).coerceIn(1, 7),
                section = o.optString("s").ifBlank { "第?节" },
                weeks = weeks.distinct().sorted()
            )
        }
        return out
    }

    /** 「1-16周」「1-8周(单)」「3,5,7周」「第1-16周」→ 具体周次 */
    fun parseWeeks(text: String): List<Int> {
        if (text.isBlank()) return emptyList()
        val odd = text.contains("单")
        val even = text.contains("双")
        val nums = mutableSetOf<Int>()

        val rangeRegex = Regex("(\\d+)\\s*[-~至]\\s*(\\d+)")
        var rest = text
        rangeRegex.findAll(text).forEach { m ->
            val a = m.groupValues[1].toIntOrNull() ?: return@forEach
            val b = m.groupValues[2].toIntOrNull() ?: return@forEach
            if (a in 1..30 && b in a..30) for (i in a..b) nums += i
            rest = rest.replace(m.value, " ")
        }
        Regex("(\\d+)").findAll(rest).forEach { m ->
            val n = m.groupValues[1].toIntOrNull() ?: return@forEach
            if (n in 1..30) nums += n
        }

        var list = nums.toList().sorted()
        if (odd && !even) list = list.filter { it % 2 == 1 }
        if (even && !odd) list = list.filter { it % 2 == 0 }
        return list
    }
}
