package com.qzc.campuslife.data

import java.time.LocalDate

/** Local, dated records only; switching dates never opens a login page. */
internal data class HomeDayAgenda(val courses: List<Occurrence>, val exams: List<ExamItem>)

internal fun homeDayAgenda(date: LocalDate, courses: List<Occurrence>, exams: List<ExamItem>): HomeDayAgenda =
    HomeDayAgenda(
        courses.filter { it.date == date }.distinctBy { it.title to it.start }.sortedBy { it.start },
        exams.filter { it.occursOn(date) }.sortedWith(compareBy(nullsLast()) { it.window()?.start })
    )
