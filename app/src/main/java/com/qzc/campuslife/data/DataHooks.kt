package com.qzc.campuslife.data

import android.content.Context
import com.qzc.campuslife.widget.CampusWidgets
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** 课表/考试数据变化后的统一收尾：重排提醒 + 刷新桌面小部件 */
object DataHooks {
    fun afterTimetableChanged(ctx: Context) {
        ReminderCenter.reschedule(ctx)
        CampusWidgets.refreshAll(ctx)
    }

    fun afterExamChanged(ctx: Context) {
        ReminderCenter.reschedule(ctx)
        CampusWidgets.refreshAll(ctx)
    }

    /** 距离上次同步过了几天；ts<=0 表示从未同步 */
    fun daysSince(ts: Long): Long? {
        if (ts <= 0L) return null
        val day = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()
        return ChronoUnit.DAYS.between(day, LocalDate.now()).coerceAtLeast(0)
    }
}
