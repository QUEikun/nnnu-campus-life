package com.qzc.campuslife.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** 一条校内考试安排 */
data class ExamItem(
    val name: String,
    val time: String,
    val place: String,
    val seat: String
)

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
