package com.qzc.campuslife.data

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class HomeAgendaTest {
    private val dec = LocalDate.of(2026, 12, 31)
    private val jan = dec.plusDays(1)
    private val a = Occurrence("A", "1", dec, LocalTime.of(8,0), LocalTime.of(9,0), 18)
    private val b = a.copy(title = "B", date = jan, start = LocalTime.of(10,0), end = LocalTime.of(11,0))
    @Test fun filtersAndDeduplicatesCoursesAcrossYear() {
        assertEquals(listOf(a), homeDayAgenda(dec, listOf(b,a,a), emptyList()).courses)
        assertEquals(listOf(b), homeDayAgenda(jan, listOf(a,b), emptyList()).courses)
        assertTrue(homeDayAgenda(jan.plusDays(1), listOf(a,b), emptyList()).courses.isEmpty())
    }
    @Test fun matchesDatedExamsWithoutInventingTimeOrIncludingOtherDays() {
        val dated = ExamItem("A", "2026-12-31", "", "")
        val future = ExamItem("B", "2027-01-01 09:00-11:00", "", "")
        val spanning = ExamItem("C", "2026-12-31 23:00-2027-01-01 01:00", "", "")
        val unknown = ExamItem("D", "待定", "", "")
        val midnight = ExamItem("E", "2026-12-31 23:00-2027-01-01 00:00", "", "")
        val exams = listOf(dated, future, spanning, unknown, midnight)
        assertEquals(setOf(dated, spanning, midnight), homeDayAgenda(dec, emptyList(), exams).exams.toSet())
        assertEquals(setOf(future, spanning), homeDayAgenda(jan, emptyList(), exams).exams.toSet())
        assertTrue(homeDayAgenda(jan.plusDays(1), emptyList(), exams).exams.isEmpty())
    }
    @Test fun selectsUpcomingCourseAcrossDatesAndExcludesAlreadyStarted() {
        assertEquals(a, nextHomeCourse(listOf(b, a), dec.atTime(7, 45)))
        assertEquals(b, nextHomeCourse(listOf(b, a), dec.atTime(8, 0)))
        assertNull(nextHomeCourse(listOf(a, b), jan.atTime(10, 0)))
    }
}
