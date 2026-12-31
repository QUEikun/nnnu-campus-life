package com.qzc.campuslife.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

/** Active timetable retains legacy keys so home, exported calendar, widgets and alarms stay compatible. */
internal data class TimetableSnapshot(
    val start: LocalDate,
    val ics: String? = null,
    val edu: String? = null,
    val icsUpdated: Long = 0L,
    val eduUpdated: Long = 0L,
    val eduCaptureMissing: Int = -1,
    val eduCaptureIssues: String? = null
) {
    fun sameContent(other: TimetableSnapshot): Boolean =
        start == other.start && ics.orEmpty() == other.ics.orEmpty() &&
            edu.orEmpty() == other.edu.orEmpty() && eduCaptureMissing == other.eduCaptureMissing &&
            eduCaptureIssues.orEmpty() == other.eduCaptureIssues.orEmpty()
}

internal data class SemesterEntry(
    val id: String,
    val title: String,
    val start: LocalDate,
    val backup: Boolean = false,
    val snapshot: TimetableSnapshot? = null
)

internal data class SemesterArchive(val activeId: String, val entries: List<SemesterEntry>) {
    fun active(): SemesterEntry = entries.single { it.id == activeId }

    fun switch(id: String, live: TimetableSnapshot): Pair<SemesterArchive, TimetableSnapshot> {
        if (id == activeId) return this to live
        val next = entries.single { it.id == id }
        val restored = requireNotNull(next.snapshot) { "学期存档不完整，无法切换" }
        val replaced = entries.map {
            when (it.id) {
                activeId -> it.copy(start = live.start, snapshot = live)
                id -> it.copy(start = restored.start, snapshot = null)
                else -> it
            }
        }
        return copy(activeId = id, entries = replaced) to restored
    }

    fun backupBeforeReplacement(live: TimetableSnapshot, label: String, id: String): SemesterArchive {
        // Identical data saved again does not need a duplicate backup.
        if (entries.any { it.backup && it.snapshot?.sameContent(live) == true }) return this
        return copy(entries = entries + SemesterEntry(
            id, "${active().title} · ${label}", live.start, backup = true, snapshot = live
        ))
    }

    fun encode(): String = JSONObject().apply {
        put("active", activeId)
        put("entries", JSONArray().apply {
            entries.forEach { e ->
                put(JSONObject().apply {
                    put("id", e.id)
                    put("title", e.title)
                    put("start", e.start.toString())
                    put("backup", e.backup)
                    e.snapshot?.let { s ->
                        put("snapshot", JSONObject().apply {
                            put("start", s.start.toString())
                            s.ics?.let { put("ics", it) }
                            s.edu?.let { put("edu", it) }
                            put("icsUpdated", s.icsUpdated)
                            put("eduUpdated", s.eduUpdated)
                            put("eduCaptureMissing", s.eduCaptureMissing)
                            s.eduCaptureIssues?.let { put("eduCaptureIssues", it) }
                        })
                    }
                })
            }
        })
    }.toString()

    companion object {
        fun initial(start: LocalDate): SemesterArchive =
            SemesterArchive("legacy", listOf(SemesterEntry("legacy", defaultSemesterTitle(start), start)))

        fun decode(raw: String): SemesterArchive {
            val root = JSONObject(raw)
            val active = root.getString("active")
            val arr = root.getJSONArray("entries")
            val list = (0 until arr.length()).map { i ->
                val item = arr.getJSONObject(i)
                val snapshot = item.optJSONObject("snapshot")?.let { s ->
                    TimetableSnapshot(
                        LocalDate.parse(s.getString("start")),
                        if (s.has("ics")) s.getString("ics") else null,
                        if (s.has("edu")) s.getString("edu") else null,
                        s.optLong("icsUpdated"),
                        s.optLong("eduUpdated"), s.optInt("eduCaptureMissing", -1),
                        if (s.has("eduCaptureIssues")) s.getString("eduCaptureIssues") else null
                    )
                }
                SemesterEntry(item.getString("id"), item.getString("title"),
                    LocalDate.parse(item.getString("start")), item.optBoolean("backup"), snapshot)
            }
            require(list.isNotEmpty() && list.map { it.id }.distinct().size == list.size)
            require(list.count { it.id == active && it.snapshot == null } == 1)
            require(list.all { it.id == active || it.snapshot != null })
            return SemesterArchive(active, list)
        }
    }
}

internal fun defaultSemesterTitle(start: LocalDate): String {
    val fall = start.monthValue >= 8
    val year = if (fall) start.year else start.year - 1
    return "$year-${year + 1} 学年 · ${if (fall) "第一学期" else "第二学期"}"
}

internal object SemesterStore {
    private const val KEY_ARCHIVE = "semester_archive_v1"
    private const val KEY_ICS = "ics_text"
    private const val KEY_EDU = "edu_json"
    private const val KEY_START = "semester_start"
    private const val KEY_ICS_UPDATED = "ics_updated_at"
    private const val KEY_EDU_UPDATED = "edu_updated_at"
    private const val KEY_EDU_MISSING = "edu_capture_missing"
    private const val KEY_EDU_ISSUES = "edu_capture_issues"

    private fun live(ctx: Context): TimetableSnapshot {
        val p = IcsStore.prefs(ctx)
        return TimetableSnapshot(IcsStore.semesterStart(ctx), p.getString(KEY_ICS, null),
            p.getString(KEY_EDU, null), p.getLong(KEY_ICS_UPDATED, 0L),
            p.getLong(KEY_EDU_UPDATED, 0L), p.getInt(KEY_EDU_MISSING, -1), p.getString(KEY_EDU_ISSUES, null))
    }

    private fun archive(ctx: Context, snapshot: TimetableSnapshot): SemesterArchive {
        val raw = IcsStore.prefs(ctx).getString(KEY_ARCHIVE, null)
        if (raw == null) return SemesterArchive.initial(snapshot.start)
        // Never discard an unreadable archive.
        return try {
            SemesterArchive.decode(raw)
        } catch (e: Exception) {
            throw IllegalStateException("学期存档读取失败，原数据已保留，请勿覆盖导入", e)
        }
    }

    @Synchronized
    fun entries(ctx: Context): Pair<String, List<SemesterEntry>> {
        val snapshot = live(ctx)
        val a = archive(ctx, snapshot)
        return a.activeId to a.entries.map {
            if (it.id == a.activeId) it.copy(start = snapshot.start, snapshot = null)
            else it.copy(snapshot = null)
        }
    }

    private fun SharedPreferences.Editor.writeLive(snapshot: TimetableSnapshot): SharedPreferences.Editor {
        putString(KEY_START, snapshot.start.toString())
        if (snapshot.ics == null) remove(KEY_ICS) else putString(KEY_ICS, snapshot.ics)
        if (snapshot.edu == null) remove(KEY_EDU) else putString(KEY_EDU, snapshot.edu)
        if (snapshot.icsUpdated <= 0L) remove(KEY_ICS_UPDATED) else putLong(KEY_ICS_UPDATED, snapshot.icsUpdated)
        if (snapshot.eduUpdated <= 0L) remove(KEY_EDU_UPDATED) else putLong(KEY_EDU_UPDATED, snapshot.eduUpdated)
        if (snapshot.eduCaptureMissing < 0) remove(KEY_EDU_MISSING) else putInt(KEY_EDU_MISSING, snapshot.eduCaptureMissing)
        if (snapshot.eduCaptureIssues == null) remove(KEY_EDU_ISSUES) else putString(KEY_EDU_ISSUES, snapshot.eduCaptureIssues)
        return this
    }

    private fun save(ctx: Context, a: SemesterArchive, snapshot: TimetableSnapshot) {
        check(IcsStore.prefs(ctx).edit().putString(KEY_ARCHIVE, a.encode()).writeLive(snapshot).commit()) {
            "学期保存失败，请检查本机存储空间"
        }
    }

    @Synchronized
    fun switchTo(ctx: Context, id: String) {
        val snapshot = live(ctx)
        val a = archive(ctx, snapshot)
        if (a.activeId == id) return
        val (next, restored) = a.switch(id, snapshot)
        save(ctx, next, restored)
    }

    @Synchronized
    fun create(ctx: Context, name: String, start: LocalDate) {
        require(start.dayOfWeek.value == 1) { "学期第一周开始日期应为周一" }
        val snapshot = live(ctx)
        val a = archive(ctx, snapshot)
        val id = UUID.randomUUID().toString()
        val fresh = SemesterEntry(id, name.trim().ifBlank { defaultSemesterTitle(start) }.take(80), start,
            snapshot = TimetableSnapshot(start))
        val (next, restored) = a.copy(entries = a.entries + fresh).switch(id, snapshot)
        save(ctx, next, restored)
    }

    @Synchronized
    fun rename(ctx: Context, id: String, name: String) {
        require(name.isNotBlank()) { "请输入学期名称" }
        val snapshot = live(ctx)
        val a = archive(ctx, snapshot)
        require(a.entries.any { it.id == id })
        save(ctx, a.copy(entries = a.entries.map {
            if (it.id == id) it.copy(title = name.trim().take(80)) else it
        }), snapshot)
    }

    @Synchronized
    fun changeStart(ctx: Context, date: LocalDate) {
        val snapshot = live(ctx)
        val a = archive(ctx, snapshot)
        val next = a.copy(entries = a.entries.map { if (it.id == a.activeId) it.copy(start = date) else it })
        save(ctx, next, snapshot.copy(start = date))
    }

    @Synchronized
    fun replaceImport(ctx: Context, ics: String? = null, edu: String? = null, eduMissing: Int = -1, eduIssues: String? = null) {
        require((ics != null) xor (edu != null))
        val snapshot = live(ctx)
        var a = archive(ctx, snapshot)
        val overwritten = if (ics != null) !snapshot.ics.isNullOrBlank() && snapshot.ics != ics
            else !snapshot.edu.isNullOrBlank() && snapshot.edu != "[]" && snapshot.edu != edu
        if (overwritten) {
            val stamp = java.time.LocalDateTime.now().format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
            a = a.backupBeforeReplacement(snapshot, "导入前备份 $stamp", UUID.randomUUID().toString())
        }
        val now = System.currentTimeMillis()
        val next = if (ics != null) snapshot.copy(ics = ics, icsUpdated = now)
            else snapshot.copy(edu = edu, eduUpdated = now, eduCaptureMissing = eduMissing, eduCaptureIssues = eduIssues)
        save(ctx, a, next)
    }

    @Synchronized
    fun clearEdu(ctx: Context) {
        val snapshot = live(ctx)
        var a = archive(ctx, snapshot)
        if (!snapshot.edu.isNullOrBlank() && snapshot.edu != "[]") {
            val stamp = java.time.LocalDateTime.now().format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
            a = a.backupBeforeReplacement(snapshot, "清空前备份 $stamp", UUID.randomUUID().toString())
        }
        save(ctx, a, snapshot.copy(edu = null, eduUpdated = 0L, eduCaptureMissing = -1, eduCaptureIssues = null))
    }
}
