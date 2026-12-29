package com.qzc.campuslife.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** 手动记下的取件码（只存本机，不抓取菜鸟/拼多多的动态身份码） */
data class ParcelMemo(
    val id: Int,
    val code: String,
    val cabinet: String,
    val expiresOn: String,
    val note: String
)

object ParcelMemoStore {
    private const val KEY = "parcel_memos"

    fun load(ctx: Context): List<ParcelMemo> = runCatching {
        val raw = IcsStore.prefs(ctx).getString(KEY, "") ?: ""
        if (raw.isBlank()) return emptyList()
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ParcelMemo(
                id = o.optInt("id"),
                code = o.optString("c"),
                cabinet = o.optString("b"),
                expiresOn = o.optString("e"),
                note = o.optString("n")
            )
        }
    }.getOrDefault(emptyList())

    private fun save(ctx: Context, items: List<ParcelMemo>) {
        val arr = JSONArray()
        items.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("c", m.code)
                    put("b", m.cabinet)
                    put("e", m.expiresOn)
                    put("n", m.note)
                }
            )
        }
        IcsStore.prefs(ctx).edit().putString(KEY, arr.toString()).apply()
        ReminderCenter.reschedule(ctx)
    }

    fun add(ctx: Context, code: String, cabinet: String, expiresOn: String, note: String): ParcelMemo {
        val id = (System.currentTimeMillis() % 1_000_000_000).toInt()
        val memo = ParcelMemo(id, code.trim(), cabinet.trim(), expiresOn.trim(), note.trim())
        save(ctx, load(ctx) + memo)
        return memo
    }

    fun remove(ctx: Context, id: Int) {
        save(ctx, load(ctx).filter { it.id != id })
    }

    /** 到期当天上午 10 点提醒一次；由 ReminderCenter.reschedule 统一调用（用户自己抄记的备忘，独立生效） */
    internal fun scheduleReminders(ctx: Context) {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        load(ctx).forEach { m ->
            val day = runCatching { LocalDate.parse(m.expiresOn) }.getOrNull() ?: return@forEach
            val at = day.atTime(LocalTime.of(10, 0)).atZone(zone).toInstant().toEpochMilli()
            if (at <= now) return@forEach
            val id = ("p" + m.id + m.expiresOn).hashCode() and 0x7fffffff
            ReminderCenter.schedule(
                ctx, id.coerceAtLeast(1), at, ReminderCenter.TYPE_PARCEL,
                "取件码快到期",
                listOfNotNull(
                    m.code.ifBlank { null }?.let { "取件码 $it" },
                    m.cabinet.ifBlank { null },
                    "今天到期"
                ).joinToString(" · ")
            )
        }
    }
}
