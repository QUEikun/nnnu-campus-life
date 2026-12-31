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
    val weeks: List<Int>,
    val manual: Boolean = false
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

/** One official result, including truthful count of unrecognized cells. */
internal data class CourseCaptureIssue(val title: String, val day: Int, val section: String,
    val weeks: String, val reason: String) {
    fun toJson() = JSONObject().put("t", title).put("d", day).put("s", section)
        .put("wt", weeks).put("reason", reason)
    companion object {
        fun fromJson(o: JSONObject) = CourseCaptureIssue(o.optString("t").take(160),
            o.optInt("d", 0).takeIf { it in 1..7 } ?: 0, o.optString("s").take(100),
            o.optString("wt").take(100), o.optString("reason").take(100).ifBlank { "课程字段未完整识别" })
        fun decode(raw: String?): List<CourseCaptureIssue> = runCatching {
            val a = JSONArray(raw ?: "[]")
            (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::fromJson) }
        }.getOrDefault(emptyList())
    }
}

internal data class CourseCapture(val courses: List<EduCourse>, val missing: Int,
    val issues: List<CourseCaptureIssue> = emptyList())

/** Merge by actual weekly occurrence; newly read data wins over matching cached official data.
 * Manual rows are kept independently so a future refresh or deletion never destroys them. */
internal fun mergeCapturedCourses(existing: List<EduCourse>, incoming: List<EduCourse>, preserveCached: Boolean): List<EduCourse> {
    val manual = existing.filter { it.manual }
    val byWeek = linkedMapOf<List<Any>, EduCourse>()
    val source = (if (preserveCached) existing.filterNot { it.manual } else emptyList()) + incoming.filterNot { it.manual }
    source.forEach { course ->
        course.weeks.distinct().forEach { week ->
            val key = listOf(course.title.trim(), course.day, course.section, week)
            byWeek[key] = course.copy(weeks = listOf(week), manual = false)
        }
    }
    val grouped = byWeek.values.groupBy { it.copy(weeks = emptyList()) }
        .map { (base, rows) -> base.copy(weeks = rows.flatMap { it.weeks }.distinct().sorted()) }
    return (grouped + manual).distinct()
}

object EduStore {
    private const val KEY = "edu_json"
    private const val KEY_UPDATED = "edu_updated_at"
    private const val KEY_MISSING = "edu_capture_missing"
    private const val KEY_ISSUES = "edu_capture_issues"

    fun save(ctx: Context, courses: List<EduCourse>) = synchronized(SemesterStore) {
        // Explicit file imports replace official rows, but never erase manually entered classes.
        saveRows(ctx, mergeCapturedCourses(load(ctx), courses, false), -1)
    }

    internal fun saveCapture(ctx: Context, capture: CourseCapture): List<EduCourse> = synchronized(SemesterStore) {
        require(capture.courses.isNotEmpty() && capture.missing >= 0)
        val combined = mergeCapturedCourses(load(ctx), capture.courses, capture.missing > 0)
        saveRows(ctx, combined, capture.missing, capture.issues)
        combined
    }

    fun saveManual(ctx: Context, course: EduCourse, previous: EduCourse? = null) = synchronized(SemesterStore) {
        require(course.manual && course.title.isNotBlank() && course.day in 1..7 && course.weeks.isNotEmpty())
        val rows = load(ctx).filterNot { previous != null && it == previous && it.manual }
        saveRows(ctx, (rows + course).distinct(), captureMissing(ctx), captureIssues(ctx))
    }

    fun removeManual(ctx: Context, course: EduCourse) = synchronized(SemesterStore) {
        require(course.manual)
        saveRows(ctx, load(ctx).filterNot { it == course && it.manual }, captureMissing(ctx), captureIssues(ctx))
    }

    fun captureMissing(ctx: Context): Int = IcsStore.prefs(ctx).getInt(KEY_MISSING, -1)

    internal fun captureIssues(ctx: Context): List<CourseCaptureIssue> =
        CourseCaptureIssue.decode(IcsStore.prefs(ctx).getString(KEY_ISSUES, null))

    private fun saveRows(ctx: Context, courses: List<EduCourse>, missing: Int,
                         issues: List<CourseCaptureIssue> = emptyList()) {
        val arr = JSONArray()
        courses.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("t", c.title)
                    put("p", c.place)
                    put("d", c.day)
                    put("s", c.section)
                    put("w", JSONArray(c.weeks))
                    if (c.manual) put("m", true)
                }
            )
        }
        SemesterStore.replaceImport(ctx, edu = arr.toString(), eduMissing = missing,
            eduIssues = if (issues.isEmpty()) null else JSONArray(issues.map { it.toJson() }).toString())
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
                    weeks = weeks,
                    manual = o.optBoolean("m", false)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun clear(ctx: Context) {
        SemesterStore.clearEdu(ctx)
    }

    /**
     * 展开成一条条具体课。旧版存的「第5-6节 / 第7-8节」这种两两成对的节次，
     * 映射到真实大节后会互相重叠（6-7 节会被算两遍），这里按 课名+地点+日期+大节+周次 去重。
     */
    fun occurrences(ctx: Context, semesterStart: LocalDate): List<Occurrence> =
        load(ctx).sortedByDescending { it.manual }.flatMap { it.toOccurrences(semesterStart) }
            .distinctBy { listOf(it.title.trim(), it.date, it.sectionLabel, it.week) }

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
