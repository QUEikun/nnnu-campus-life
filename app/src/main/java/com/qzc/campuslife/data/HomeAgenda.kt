package com.qzc.campuslife.data

import java.time.LocalDate
import java.time.LocalDateTime

/** Local, dated records only; switching dates never opens a login page. */
internal data class HomeDayAgenda(val courses: List<Occurrence>, val exams: List<ExamItem>)

internal fun homeDayAgenda(date: LocalDate, courses: List<Occurrence>, exams: List<ExamItem>): HomeDayAgenda =
    HomeDayAgenda(
        courses.filter { it.date == date }.distinctBy { it.title to it.start }.sortedBy { it.start },
        exams.filter { it.occursOn(date) }.sortedWith(compareBy(nullsLast()) { it.window()?.start })
    )

/** Select only a real not-yet-started course, even across dates or unordered input. */
internal fun nextHomeCourse(courses: List<Occurrence>, now: LocalDateTime): Occurrence? =
    courses.asSequence().filter { it.date.atTime(it.start).isAfter(now) }
        .minWithOrNull(compareBy<Occurrence> { it.date }.thenBy { it.start })
/** Only a confirmed, not-yet-started exam is eligible for the next-exam preview.
 * Unparseable records stay in the full exam list; a running or completed exam is never called next.
 */
internal fun nextUpcomingHomeExam(exams: List<ScheduledExam>, now: LocalDateTime): ScheduledExam? =
    exams.asSequence().filter { it.window?.start?.isAfter(now) == true }
        .minByOrNull { requireNotNull(it.window).start }
