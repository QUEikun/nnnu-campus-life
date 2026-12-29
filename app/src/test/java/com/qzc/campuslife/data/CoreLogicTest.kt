package com.qzc.campuslife.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** 纯逻辑回归测试：作息、周次、ics 解析与导出（使用脱敏样例，不含真实课表） */
class CoreLogicTest {

    @Test
    fun bell_expandsSectionRanges() {
        assertEquals(listOf(10, 11, 12), Bell.sectionNumbers("第10-12节"))
        assertEquals(listOf(1, 2), Bell.sectionNumbers("第1-2节"))
        assertEquals(listOf(5), Bell.sectionNumbers("第5节"))
        assertEquals(6, Bell.blockOfLabel("第10-12节")?.no)
    }

    @Test
    fun bell_splitsCrossBlockSpan() {
        assertEquals(
            listOf("第3-4节", "第5节", "第6-7节", "第8-9节"),
            Bell.blockLabelsForSpan("第3-8节")
        )
        assertEquals(Pair(LocalTime.of(8, 30), LocalTime.of(9, 55)), Bell.spanOfLabel("第1-2节"))
    }

    @Test
    fun eduStore_parsesWeeks() {
        assertEquals((1..16).toList(), EduStore.parseWeeks("1-16周"))
        assertEquals(listOf(1, 3, 5, 7), EduStore.parseWeeks("1-8周(单)"))
        assertEquals(listOf(3, 5, 7), EduStore.parseWeeks("3,5,7周"))
        assertEquals(emptyList<Int>(), EduStore.parseWeeks(""))
    }

    @Test
    fun icsParser_readsWeeklyEvents() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            DTSTART:20260907T083000
            DTEND:20260907T095500
            SUMMARY:示例课程
            LOCATION:示例教室
            RRULE:FREQ=WEEKLY;COUNT=2
            END:VEVENT
            END:VCALENDAR
        """.trimIndent()
        val start = LocalDate.of(2026, 9, 7)
        val list = IcsParser.parse(ics, start)
        assertEquals(2, list.size)
        assertEquals("示例课程", list[0].title)
        assertEquals("示例教室", list[0].location)
        assertEquals(LocalTime.of(8, 30), list[0].start)
        assertEquals(start.plusWeeks(1), list[1].date)
    }

    @Test
    fun calendarExport_buildsEscapedIcsWithStableUid() {
        val o = Occurrence(
            title = "示例,课程;一",
            location = "教学楼 A-101",
            date = LocalDate.of(2026, 9, 7),
            start = LocalTime.of(8, 30),
            end = LocalTime.of(9, 55),
            week = 1
        )
        val ics = CalendarExport.buildIcs(listOf(o))
        assertTrue(ics.startsWith("BEGIN:VCALENDAR"))
        assertTrue(ics.contains("SUMMARY:示例\\,课程\\;一"))
        assertTrue(ics.contains("UID:${CalendarExport.uidFor(o)}"))
        assertEquals(CalendarExport.uidFor(o), CalendarExport.uidFor(o.copy(location = "教学楼 A-101")))
    }

    @Test
    fun countdown_formatsMinutesHoursDays() {
        val now = LocalDateTime.of(2026, 12, 26, 10, 0)
        assertEquals("35 分钟后", Countdown.until(now, now.plusMinutes(35)))
        assertEquals("2 小时 10 分后", Countdown.until(now, now.plusHours(2).plusMinutes(10)))
        assertEquals("3 天后", Countdown.until(now, now.plusDays(3)))
        assertEquals("1 天 2 小时后", Countdown.until(now, now.plusDays(1).plusHours(2)))
        assertEquals("已开始", Countdown.until(now, now.minusMinutes(1)))
    }

    @Test
    fun countdown_parsesExamStart() {
        assertEquals(
            LocalDateTime.of(2026, 12, 30, 9, 0),
            Countdown.examStart("2026-12-30 09:00-11:00")
        )
        assertEquals(
            LocalDateTime.of(2027, 1, 5, 14, 30),
            Countdown.examStart("2027/1/5 14:30")
        )
        assertEquals(
            LocalDateTime.of(2027, 1, 5, 9, 0),
            Countdown.examStart("2027年1月5日")
        )
    }
}
