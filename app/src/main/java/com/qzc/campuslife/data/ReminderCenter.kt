package com.qzc.campuslife.data

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.qzc.campuslife.MainActivity
import com.qzc.campuslife.widget.CampusWidgets
import org.json.JSONArray
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * 本地提醒中心（v0.43 起）：课前提醒、考试 D-3 / D-1、取件码到期、校园网未认证。
 *
 * 全部数据来自本机 prefs，不联网、不上传。课表或学期起始日一变就 [reschedule] 重排；
 * 开机 / 跨天 / 改时间 / 升级后由 [BootReceiver] 重排并刷新桌面小部件。
 */
object ReminderCenter {
    const val CHANNEL_ID = "campuslife_reminders"

    const val KEY_CLASS = "remind_class"
    const val KEY_EXAM = "remind_exam"
    const val KEY_NET = "remind_net"
    /** v0.44 起：提醒时间做成多选列表，默认全部关闭 */
    const val KEY_BEFORE_MINS = "remind_before_mins"
    const val KEY_EXAM_DAYS = "remind_exam_days"
    val CLASS_LEAD_MINS = listOf(5, 10, 15, 20, 30)
    val EXAM_LEAD_DAYS = listOf(3L, 1L, 0L)
    private const val KEY_V44_DEFAULTS = "remind_defaults_v44"
    private const val KEY_ALARM_IDS = "remind_alarm_ids"
    private const val KEY_NET_NOTIFY_AT = "remind_net_notify_at"

    const val TYPE_CLASS = "class"
    const val TYPE_EXAM = "exam"
    const val TYPE_PARCEL = "parcel"
    const val TYPE_NET = "netauth"
    const val TYPE_STUDY = "study_tasks"

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val existing = nm.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID, "校园提醒", NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "课前、考试、取件码到期与校园网未认证提醒"
                enableVibration(true)
            }
        )
    }

    fun hasPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

    fun canScheduleExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun stableId(vararg parts: Any): Int =
        (parts.joinToString("|").hashCode() and 0x7fffffff).coerceAtLeast(1)

    private fun alarmPending(
        ctx: Context, id: Int, type: String, title: String, body: String
    ): PendingIntent = PendingIntent.getBroadcast(
        ctx, id,
        Intent(ctx, ReminderReceiver::class.java)
            .putExtra("id", id)
            .putExtra("type", type)
            .putExtra("title", title)
            .putExtra("body", body),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun tapPending(ctx: Context, type: String): PendingIntent {
        val route = when (type) {
            TYPE_EXAM -> "exam"
            TYPE_NET -> "netauth"
            TYPE_PARCEL -> "parcel"
            TYPE_STUDY -> "study_tasks"
            else -> "timetable"
        }
        return PendingIntent.getActivity(
            ctx, if (type == TYPE_STUDY) 8 else 7,
            Intent(ctx, MainActivity::class.java)
                .putExtra("do", route)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** 首次升到 v0.44 时把提醒默认关掉并清空旧闹钟，之后不再覆盖用户选择 */
    fun ensureDefaults(ctx: Context) {
        val prefs = IcsStore.prefs(ctx)
        if (prefs.getBoolean(KEY_V44_DEFAULTS, false)) return
        prefs.edit()
            .putBoolean(KEY_V44_DEFAULTS, true)
            .putBoolean(KEY_CLASS, false)
            .putBoolean(KEY_EXAM, false)
            .putBoolean(KEY_NET, false)
            .putString(KEY_BEFORE_MINS, "[]")
            .putString(KEY_EXAM_DAYS, "[]")
            .remove("remind_before_min")
            .apply()
        cancelAll(ctx)
    }

    fun selectedMins(ctx: Context): List<Int> = runCatching {
        val arr = JSONArray(IcsStore.prefs(ctx).getString(KEY_BEFORE_MINS, "[]") ?: "[]")
        (0 until arr.length()).map { arr.getInt(it) }.filter { it in CLASS_LEAD_MINS }.distinct().sorted()
    }.getOrDefault(emptyList())

    fun selectedExamDays(ctx: Context): List<Long> = runCatching {
        val arr = JSONArray(IcsStore.prefs(ctx).getString(KEY_EXAM_DAYS, "[]") ?: "[]")
        (0 until arr.length()).map { arr.getLong(it) }.filter { it in EXAM_LEAD_DAYS }.distinct().sortedDescending()
    }.getOrDefault(emptyList())

    private fun saveNumbers(ctx: Context, key: String, nums: List<Number>) {
        val arr = JSONArray()
        nums.distinct().forEach { arr.put(it) }
        IcsStore.prefs(ctx).edit().putString(key, arr.toString()).apply()
    }

    fun toggleMin(ctx: Context, min: Int) {
        val cur = selectedMins(ctx).toMutableSet()
        if (!cur.add(min)) cur.remove(min)
        saveNumbers(ctx, KEY_BEFORE_MINS, cur.sorted())
        reschedule(ctx)
    }

    fun toggleExamDay(ctx: Context, days: Long) {
        val cur = selectedExamDays(ctx).toMutableSet()
        if (!cur.add(days)) cur.remove(days)
        saveNumbers(ctx, KEY_EXAM_DAYS, cur.sortedDescending())
        reschedule(ctx)
    }

    private fun loadIds(ctx: Context): List<Int> = runCatching {
        val raw = IcsStore.prefs(ctx).getString(KEY_ALARM_IDS, "") ?: ""
        val arr = JSONArray(raw)
        (0 until arr.length()).map { arr.getInt(it) }
    }.getOrDefault(emptyList())

    private fun saveIds(ctx: Context, ids: List<Int>) {
        val arr = JSONArray()
        ids.distinct().forEach { arr.put(it) }
        IcsStore.prefs(ctx).edit().putString(KEY_ALARM_IDS, arr.toString()).apply()
    }

    fun schedule(
        ctx: Context, id: Int, atMillis: Long, type: String, title: String, body: String
    ) {
        if (atMillis <= System.currentTimeMillis()) return
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = alarmPending(ctx, id, type, title, body)
        if (canScheduleExact(ctx)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        }
        saveIds(ctx, loadIds(ctx) + id)
    }

    fun cancelAll(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        loadIds(ctx).forEach { id -> am.cancel(alarmPending(ctx, id, "", "", "")) }
        saveIds(ctx, emptyList())
    }

    /** 一键取消：撤掉全部已排闹钟、关掉三类开关、清空提示时间；返回撤掉的闹钟数 */
    fun cancelEverything(ctx: Context): Int {
        val count = loadIds(ctx).size
        cancelAll(ctx)
        IcsStore.prefs(ctx).edit()
            .putBoolean(KEY_CLASS, false)
            .putBoolean(KEY_EXAM, false)
            .putBoolean(KEY_NET, false)
            .putString(KEY_BEFORE_MINS, "[]")
            .putString(KEY_EXAM_DAYS, "[]")
            .apply()
        StudyTaskStore.disableReminders(ctx)
        return count
    }

    /** 重排全部提醒：课表 / 考试 / 取件码备忘 */
    fun reschedule(ctx: Context) {
        runCatching {
            cancelAll(ctx)
            if (!hasPermission(ctx)) return
            val prefs = IcsStore.prefs(ctx)
            val now = System.currentTimeMillis()
            val today = LocalDate.now()
            val zone = ZoneId.systemDefault()

            if (prefs.getBoolean(KEY_CLASS, false)) {
                val befores = selectedMins(ctx)
                if (befores.isNotEmpty()) {
                    val start = IcsStore.semesterStart(ctx)
                    val all = IcsParser.parse(IcsStore.loadIcs(ctx), start) + EduStore.occurrences(ctx, start)
                    all.filter { it.date in today..today.plusDays(14) }
                        .forEach { c ->
                            val place = c.location.ifBlank { "地点见课表" }
                            for (before in befores) {
                                val at = c.date.atTime(c.start).minusMinutes(before.toLong())
                                    .atZone(zone).toInstant().toEpochMilli()
                                if (at <= now) continue
                                val id = stableId("c", c.date, c.title, c.start, before)
                                schedule(
                                    ctx, id, at, TYPE_CLASS, "上课提醒",
                                    "提前 $before 分钟 · ${"%02d:%02d".format(c.start.hour, c.start.minute)} ${c.title} · $place"
                                )
                            }
                        }
                }
            }

            if (prefs.getBoolean(KEY_EXAM, false)) {
                val daysList = selectedExamDays(ctx)
                ExamStore.load(ctx).forEach { e ->
                    val d = Countdown.examStart(e.time)?.toLocalDate() ?: return@forEach
                    for (daysBefore in daysList) {
                        val at = d.minusDays(daysBefore).atTime(LocalTime.of(9, 0))
                            .atZone(zone).toInstant().toEpochMilli()
                        if (at <= now) continue
                        val id = stableId("e", d, e.name, daysBefore)
                        val place = e.place.ifBlank { "地点见教务" }
                        val whenText = if (daysBefore == 0L) "今天考" else "$daysBefore 天后"
                        schedule(
                            ctx, id, at, TYPE_EXAM, "考试提醒",
                            "${e.name} · $whenText · $place"
                        )
                    }
                }
            }

            ParcelMemoStore.scheduleReminders(ctx)
            StudyTaskStore.scheduleReminders(ctx)
        }
    }

    fun showNotification(ctx: Context, id: Int, type: String, title: String, body: String) {
        runCatching {
            ensureChannel(ctx)
            val n = Notification.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setContentIntent(tapPending(ctx, type))
                .setAutoCancel(true)
                .build()
            ctx.getSystemService(NotificationManager::class.java).notify(id, n)
        }
    }

    /** 自动认证失败时的兜底通知；30 分钟内最多一次，避免刷屏 */
    fun notifyNetAuthNeeded(ctx: Context) {
        val prefs = IcsStore.prefs(ctx)
        if (!prefs.getBoolean(KEY_NET, false) || !hasPermission(ctx)) return
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_NET_NOTIFY_AT, 0L) < 30 * 60_000L) return
        prefs.edit().putLong(KEY_NET_NOTIFY_AT, now).apply()
        showNotification(
            ctx, 900001, TYPE_NET, "校园网还没认证",
            "已连上教学区 Wi-Fi 但还没能上外网，点一下去认证"
        )
    }
}

/** 闹钟到点：发一条本地通知 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", 1)
        val type = intent.getStringExtra("type") ?: ReminderCenter.TYPE_CLASS
        val title = intent.getStringExtra("title") ?: "校园提醒"
        val body = intent.getStringExtra("body") ?: ""
        if (type == ReminderCenter.TYPE_STUDY && !StudyTaskStore.isCurrentAlarm(context, id)) return
        ReminderCenter.showNotification(context, id, type, title, body)
    }
}

/** 开机 / 跨天 / 校时 / 应用升级后重排提醒并刷新课表、考试小部件 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_DATE_CHANGED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return
        runCatching {
            ReminderCenter.reschedule(context)
            CampusWidgets.refreshAll(context)
        }
    }
}
