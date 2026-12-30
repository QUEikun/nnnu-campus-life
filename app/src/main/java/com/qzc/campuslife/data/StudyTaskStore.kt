package com.qzc.campuslife.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

/** A local task belongs to the student rather than to an imported timetable snapshot. */
data class StudyTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val course: String = "",
    val deadline: LocalDateTime? = null,
    val completed: Boolean = false,
    val remindMinutes: Int? = null
) {
    fun reminderAt(zone: ZoneId = ZoneId.systemDefault()): Long? =
        deadline?.takeIf { !completed && remindMinutes != null }
            ?.minusMinutes(remindMinutes!!.toLong())?.atZone(zone)?.toInstant()?.toEpochMilli()

    fun alarmId(): Int = ("study|$id|$deadline|$remindMinutes".hashCode() and 0x7fffffff).coerceAtLeast(1)
}

object StudyTaskStore {
    internal const val KEY = "tasks"
    val REMINDER_MINUTES = listOf(0, 60, 1440)
    internal fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("campus_study_tasks_v1", Context.MODE_PRIVATE)

    internal fun encode(items: List<StudyTask>): String = JSONArray().apply {
        items.forEach { t -> put(JSONObject().apply {
            put("id", t.id)
            put("title", t.title)
            put("course", t.course)
            put("deadline", t.deadline?.toString() ?: "")
            put("completed", t.completed)
            put("remindMinutes", t.remindMinutes ?: -1)
        }) }
    }.toString()

    internal fun decode(raw: String): List<StudyTask> = runCatching {
        val items = JSONArray(raw)
        (0 until items.length()).mapNotNull { i ->
            val o = items.optJSONObject(i) ?: return@mapNotNull null
            val title = o.optString("title").trim()
            val id = o.optString("id").trim()
            if (id.isEmpty() || title.isEmpty()) return@mapNotNull null
            val deadline = runCatching { LocalDateTime.parse(o.optString("deadline")) }.getOrNull()
            val reminder = o.optInt("remindMinutes", -1).takeIf { deadline != null && it in REMINDER_MINUTES }
            StudyTask(id, title, o.optString("course"), deadline, o.optBoolean("completed"), reminder)
        }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    fun load(ctx: Context): List<StudyTask> = decode(prefs(ctx).getString(KEY, "[]") ?: "[]")

    fun ordered(items: List<StudyTask>): List<StudyTask> = items.sortedWith(
        compareBy<StudyTask> { it.completed }.thenBy { it.deadline == null }.thenBy { it.deadline }
    )

    @Synchronized
    fun upsert(ctx: Context, task: StudyTask) {
        val title = task.title.trim()
        if (title.isEmpty()) return
        val normalized = task.copy(
            title = title, course = task.course.trim(),
            remindMinutes = task.remindMinutes?.takeIf { task.deadline != null && it in REMINDER_MINUTES }
        )
        val items = load(ctx)
        save(ctx, if (items.any { it.id == task.id }) items.map { if (it.id == task.id) normalized else it }
            else items + normalized)
    }

    @Synchronized
    fun setCompleted(ctx: Context, id: String, completed: Boolean) {
        save(ctx, load(ctx).map { if (it.id == id) it.copy(completed = completed) else it })
    }

    @Synchronized
    fun remove(ctx: Context, id: String) {
        save(ctx, load(ctx).filter { it.id != id })
    }

    private fun save(ctx: Context, items: List<StudyTask>) {
        prefs(ctx).edit().putString(KEY, encode(items)).apply()
        ReminderCenter.reschedule(ctx)
    }

    /** Also used by the existing global reminder cancellation action. */
    internal fun disableReminders(ctx: Context) {
        val items = load(ctx).map { it.copy(remindMinutes = null) }
        prefs(ctx).edit().putString(KEY, encode(items)).apply()
    }

    internal fun scheduleReminders(ctx: Context) {
        val now = System.currentTimeMillis()
        load(ctx).forEach { t ->
            val at = t.reminderAt() ?: return@forEach
            if (at <= now) return@forEach
            val detail = listOfNotNull(
                t.course.takeIf { it.isNotBlank() },
                t.deadline?.let { "截止 ${it.toLocalDate()} ${it.toLocalTime()}" }
            ).joinToString(" · ")
            ReminderCenter.schedule(ctx, t.alarmId(), at, ReminderCenter.TYPE_STUDY,
                "待办提醒：${t.title}", detail)
        }
    }

    /** Ignore an alarm delivered late after its task was completed, removed or edited. */
    internal fun isCurrentAlarm(ctx: Context, id: Int): Boolean =
        load(ctx).any { it.reminderAt() != null && it.alarmId() == id }
}
