package com.qzc.campuslife.data

import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class ExamScheduleTest {
    private fun exam(time: String, name: String = time) = ExamItem(name, time, "", "")
    private val now = LocalDateTime.parse("2026-12-28T10:00:00")
    private fun schedule(vararg items: ExamItem) = ExamSchedule(items.toList()) { fail(it.time) }

    @Test fun startEndAndMissingEndAreExclusiveAtTheRightBoundaries() {
        val active = exam("2026年12月28日（周一）10：00 ～ 11：30")
        val next = exam("2026/12/28 13:00")
        val list = schedule(next, exam("2026-12-28 8:00-10:00"), active, exam("2026.12.28 10:00"), exam("2026-12-27 15:00"))
        assertEquals(listOf(active, next), list.visible(now).map { it.item })
        assertEquals(next, list.visible(now).homeExam(now)?.item)
        assertTrue(list.visible(now).first().inProgress(now))
        assertEquals("进行中", schedule(active).visible(now).homeExam(now)?.countdown(now))
        assertEquals(listOf(next), list.visible(now.plusMinutes(90)).map { it.item })
        assertTrue(list.visible(now.plusHours(3)).isEmpty())
    }

    @Test fun unknownTimesStayInInputOrderAndNeverBecomeTheCountdown() {
        val bad = listOf("2026-02-30 14:00", "2026/12/28", "2026.12.28 09:89", "时间待定",
            "2026-12-28 09:30-待定", "2026-12-28 8:0-11:30", "2026-12-28 17:00-09:00").map { exam(it) }
        val logged = mutableListOf<ExamItem>()
        val first = exam("2026.12.28 16:30", "A")
        val same = first.copy(name = "B")
        val later = exam("2027-01-02 11:00")
        val list = ExamSchedule(bad + listOf(later, first, same), logged::add)
        assertEquals(bad, logged)
        assertEquals(listOf(first, same, later) + bad, list.visible(now).map { it.item })
        assertNull(ExamSchedule(bad) {}.visible(now).homeExam(now))
    }

    @Test fun subMinuteAndExplicitOvernightRange() {
        val imminent = exam("2026/12/28 10:00:30")
        val overnight = exam("2026-12-27 23:50 至 2026-12-28 10:01")
        val list = schedule(imminent, overnight)
        assertEquals(now.plusSeconds(30), list.nextBoundary(now))
        assertEquals("不足 1 分钟", list.visible(now).homeExam(now)?.countdown(now))
        assertEquals(overnight, list.visible(now.plusSeconds(30)).homeExam(now.plusSeconds(30))?.item)
        assertTrue(list.visible(now.plusMinutes(1)).isEmpty())
    }
}

