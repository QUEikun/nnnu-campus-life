package com.qzc.campuslife.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import com.qzc.campuslife.MainActivity
import com.qzc.campuslife.R
import com.qzc.campuslife.data.EduStore
import com.qzc.campuslife.data.ExamStore
import com.qzc.campuslife.data.IcsStore
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/* ---------------- 公共：跳转与刷新 ---------------- */

private fun pendingAction(ctx: Context, action: String, code: Int): PendingIntent {
    val i = Intent(ctx, MainActivity::class.java)
        .putExtra("do", action)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return PendingIntent.getActivity(
        ctx, code, i,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

private fun pendingUrl(url: String, ctx: Context, code: Int): PendingIntent {
    val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return PendingIntent.getActivity(
        ctx, code, i,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

/** 数据变了（导入了课表 / 查了考试）之后，把相关小部件一起刷新一遍 */
object CampusWidgets {
    fun refreshAll(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        listOf(
            HotWaterWidgetProvider::class.java,
            ParcelWidgetProvider::class.java,
            AlipayWidgetProvider::class.java,
            TimetableWidgetProvider::class.java,
            ExamWidgetProvider::class.java
        ).forEach { cls ->
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, cls))
            if (ids != null && ids.isNotEmpty()) {
                when {
                    cls == TimetableWidgetProvider::class.java -> TimetableWidgetProvider().onUpdate(ctx, mgr, ids)
                    cls == ExamWidgetProvider::class.java -> ExamWidgetProvider().onUpdate(ctx, mgr, ids)
                }
            }
        }
    }
}

/* ---------------- 1. 热水澡：暖橙渐变 4×1 ---------------- */

class HotWaterWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_hot)
            v.setOnClickPendingIntent(R.id.hot_root, pendingAction(ctx, "hot", 11))
            mgr.updateAppWidget(id, v)
        }
    }
}

/* ---------------- 2. 取件码：白底双入口 4×2 ---------------- */

class ParcelWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_parcel)
            v.setOnClickPendingIntent(R.id.parcel_root, pendingAction(ctx, "parcel", 21))
            v.setOnClickPendingIntent(R.id.pc_cainiao, pendingAction(ctx, "parcel:菜鸟", 22))
            v.setOnClickPendingIntent(R.id.pc_pdd, pendingAction(ctx, "parcel:拼多多", 25))
            mgr.updateAppWidget(id, v)
        }
    }
}

/* ---------------- 3/4. 付款码：蓝 / 绿满卡 2×2 ---------------- */

abstract class PayWidgetBase(
    private val layoutId: Int,
    private val rootId: Int,
    private val scheme: String,
    private val requestCode: Int,
    /** Non-null routes into an app screen instead of launching an external payment URL. */
    private val action: String? = null
) : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        for (id in ids) {
            val v = RemoteViews(ctx.packageName, layoutId)
            val pi = if (action != null) {
                pendingAction(ctx, action, requestCode)
            } else {
                pendingUrl(scheme, ctx, requestCode)
            }
            v.setOnClickPendingIntent(rootId, pi)
            mgr.updateAppWidget(id, v)
        }
    }
}

class AlipayWidgetProvider : PayWidgetBase(
    R.layout.widget_alipay, R.id.alipay_root,
    "alipayqr://platformapi/startapp?saId=20000056", 31
)

/* ---------------- 5. 课表：靛蓝渐变，今天几节课 4×2 ---------------- */

class TimetableWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val start = IcsStore.semesterStart(ctx)
        val today = LocalDate.now()
        val week = (ChronoUnit.DAYS.between(start, today) / 7).toInt() + 1
        val dayName = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
            .getOrNull(today.dayOfWeek.value - 1) ?: "今天"

        val todayCourses = runCatching {
            EduStore.occurrences(ctx, start)
                .filter { it.date == today }
                .sortedBy { it.start }
        }.getOrDefault(emptyList())

        for (id in ids) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_timetable)
            v.setOnClickPendingIntent(R.id.timetable_root, pendingAction(ctx, "timetable", 51))
            v.setTextViewText(R.id.tt_day, "今天 · $dayName")
            v.setTextViewText(R.id.tt_week, if (week >= 1) "第 $week 周" else "假期")

            val lineIds = intArrayOf(R.id.tt_l1, R.id.tt_l2, R.id.tt_l3)
            lineIds.forEach { v.setViewVisibility(it, View.GONE) }

            if (todayCourses.isEmpty()) {
                v.setViewVisibility(R.id.tt_empty, View.VISIBLE)
                v.setTextViewText(
                    R.id.tt_empty,
                    if (week < 1 || week > 30) "假期里，没有课" else "今天没课，休息一下"
                )
            } else {
                v.setViewVisibility(R.id.tt_empty, View.GONE)
                todayCourses.take(3).forEachIndexed { i, c ->
                    // 时间来自学校作息表（Bell），EduCourse.toOccurrences 已按第 N 节换算
                    val hm = "%02d:%02d".format(c.start.hour, c.start.minute)
                    val text = "$hm ${c.title} · ${c.location}".trim()
                    v.setViewVisibility(lineIds[i], View.VISIBLE)
                    v.setTextViewText(lineIds[i], text)
                }
                if (todayCourses.size > 3) {
                    v.setTextViewText(lineIds[2], "+${todayCourses.size - 2} 节，点开看全部")
                    v.setViewVisibility(lineIds[2], View.VISIBLE)
                }
            }
            mgr.updateAppWidget(id, v)
        }
    }
}

/* ---------------- 6. 考试：白底红条，最近一场 4×2 ---------------- */

class ExamWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val today = LocalDate.now()
        val exams = runCatching { ExamStore.load(ctx) }.getOrDefault(emptyList())
        val next = exams.filter { parseDate(it.time) != null && !parseDate(it.time)!!.isBefore(today) }
            .minByOrNull { parseDate(it.time)!! }
            ?: exams.lastOrNull()

        for (id in ids) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_exam)
            v.setOnClickPendingIntent(R.id.exam_root, pendingAction(ctx, "exam", 61))

            if (next == null) {
                v.setTextViewText(R.id.ex_name, "还没查考试安排")
                v.setTextViewText(R.id.ex_time, "点开 App 登录教务查一次")
                v.setTextViewText(R.id.ex_place, "")
                v.setTextViewText(R.id.ex_days, "去查")
            } else {
                v.setTextViewText(R.id.ex_name, next.name)
                v.setTextViewText(R.id.ex_time, prettyTime(next.time))
                v.setTextViewText(
                    R.id.ex_place,
                    listOfNotNull(
                        next.place.takeIf { it.isNotBlank() },
                        next.seat.takeIf { it.isNotBlank() }?.let { "座位 $it" }
                    ).joinToString(" · ")
                )
                val d = parseDate(next.time)
                val days = if (d == null) null else ChronoUnit.DAYS.between(today, d)
                v.setTextViewText(
                    R.id.ex_days,
                    when {
                        days == null -> "待定"
                        days > 1 -> "还有 $days 天"
                        days == 1L -> "明天"
                        days == 0L -> "就是今天"
                        else -> "已考完"
                    }
                )
            }
            mgr.updateAppWidget(id, v)
        }
    }

    private fun parseDate(time: String): LocalDate? =
        runCatching { LocalDate.parse(time.trim().take(10)) }.getOrNull()

    /** 2026-12-28 09:00~11:00 → 12-28 09:00~11:00 */
    private fun prettyTime(time: String): String {
        val t = time.trim()
        return if (t.length > 10) t.substring(5) else t
    }
}
