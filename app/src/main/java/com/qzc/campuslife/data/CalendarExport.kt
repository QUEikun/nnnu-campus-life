package com.qzc.campuslife.data

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.CalendarContract
import android.provider.MediaStore
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.TimeZone

/**
 * 课表导出：写入系统日历或标准 .ics 文件（v0.43 起）。
 * 所有事件带稳定 UID（campuslife-...），重新导出时会先删掉本 App 写过的旧事件，不会重复堆积。
 * 仍然零后端：日历是系统自带的，数据只留在手机上。
 */
object CalendarExport {
    private const val UID_PREFIX = "campuslife-"
    private val UTC_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")

    fun allOccurrences(ctx: Context): List<Occurrence> {
        val start = IcsStore.semesterStart(ctx)
        return (IcsParser.parse(IcsStore.loadIcs(ctx), start) + EduStore.occurrences(ctx, start))
            .distinctBy { listOf(it.title, it.date, it.start, it.location) }
            .sortedWith(compareBy({ it.date }, { it.start }))
    }

    internal fun uidFor(o: Occurrence): String {
        val raw = "${o.title}|${o.date}|${o.start}|${o.location}"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return UID_PREFIX + digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    /** 拼标准 RFC5545 文本；时间用系统时区折算成 UTC，导入日历后显示仍是本地时间 */
    fun buildIcs(items: List<Occurrence>): String = buildString {
        appendLine("BEGIN:VCALENDAR")
        appendLine("VERSION:2.0")
        appendLine("PRODID:-//nnnu-campus-life//Timetable//ZH")
        appendLine("CALSCALE:GREGORIAN")
        appendLine("X-WR-CALNAME:校园课表")
        val stamp = UTC_FMT.format(Instant.now().atZone(ZoneId.of("UTC")))
        items.forEach { o ->
            val z = ZoneId.systemDefault()
            val utc = ZoneId.of("UTC")
            val start = UTC_FMT.format(o.date.atTime(o.start).atZone(z).toInstant().atZone(utc))
            val end = UTC_FMT.format(o.date.atTime(o.end).atZone(z).toInstant().atZone(utc))
            appendLine("BEGIN:VEVENT")
            appendLine("UID:${uidFor(o)}")
            appendLine("DTSTAMP:$stamp")
            appendLine("DTSTART:$start")
            appendLine("DTEND:$end")
            appendLine("SUMMARY:${esc(o.title)}")
            if (o.location.isNotBlank()) appendLine("LOCATION:${esc(o.location)}")
            appendLine("DESCRIPTION:由 nnnu校园生活 导出")
            appendLine("END:VEVENT")
        }
        appendLine("END:VCALENDAR")
    }

    private fun esc(s: String): String = s
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .replace("\n", "\\n")

    /** 写入系统日历，返回写入条数；-1 = 没有可写日历，-2 = 课表为空；先清掉自己之前写的事件 */
    fun exportToCalendar(ctx: Context): Int {
        val items = allOccurrences(ctx)
        if (items.isEmpty()) return -2
        val cr = ctx.contentResolver
        val calUri = CalendarContract.Calendars.CONTENT_URI
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.ACCOUNT_TYPE
        )
        var calendarId = -1L
        runCatching {
            cr.query(calUri, projection, null, null, null)?.use { c ->
                val idIdx = c.getColumnIndex(CalendarContract.Calendars._ID)
                val accessIdx = c.getColumnIndex(CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL)
                val typeIdx = c.getColumnIndex(CalendarContract.Calendars.ACCOUNT_TYPE)
                var writable = -1L
                var first = -1L
                while (c.moveToNext()) {
                    val id = c.getLong(idIdx)
                    if (first < 0) first = id
                    if (c.getString(typeIdx).isNullOrEmpty()) {
                        calendarId = id
                        break
                    }
                    if (writable < 0 && c.getInt(accessIdx) >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR) {
                        writable = id
                    }
                }
                if (calendarId < 0) calendarId = if (writable >= 0) writable else first
            }
        }
        if (calendarId < 0) return -1

        // 只删带本 App UID 前缀的事件，不动用户自己的日程
        runCatching {
            cr.delete(
                CalendarContract.Events.CONTENT_URI,
                "${CalendarContract.Events.CALENDAR_ID}=? AND uid LIKE ?",
                arrayOf(calendarId.toString(), "$UID_PREFIX%")
            )
        }

        val zone = TimeZone.getDefault().id
        var count = 0
        items.forEach { o ->
            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, calendarId)
                put("uid", uidFor(o))
                put(CalendarContract.Events.TITLE, o.title)
                put(CalendarContract.Events.EVENT_LOCATION, o.location)
                put(CalendarContract.Events.DESCRIPTION, "由 nnnu校园生活 导入，重导会覆盖")
                put(CalendarContract.Events.DTSTART, o.date.atTime(o.start).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
                put(CalendarContract.Events.DTEND, o.date.atTime(o.end).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
                put(CalendarContract.Events.EVENT_TIMEZONE, zone)
                put(CalendarContract.Events.ALL_DAY, 0)
            }
            if (runCatching { cr.insert(CalendarContract.Events.CONTENT_URI, values) }.getOrNull() != null) count++
        }
        return count
    }

    /** 保存 .ics 到「下载」目录，返回文件名或路径 */
    fun saveIcsToDownloads(ctx: Context): String {
        val text = buildIcs(allOccurrences(ctx))
        val name = "nnnu课表.ics"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "text/calendar")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return "保存失败"
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            ctx.contentResolver.update(uri, values, null, null)
            return "下载/$name"
        }
        @Suppress("DEPRECATION")
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val file = java.io.File(dir, name)
        file.writeText(text, Charsets.UTF_8)
        return file.absolutePath
    }
}
