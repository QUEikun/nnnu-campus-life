package com.qzc.campuslife.data

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class EduWebReaderTest {
    @Test fun serverTermIsMatchedToSelectedSemester() {
        assertEquals(true, eduTermMatches("2026-2027-1", LocalDate.parse("2026-09-07")))
        assertEquals(false, eduTermMatches("2026-2027-2", LocalDate.parse("2026-09-07")))
        assertEquals(true, eduTermMatches("2026-2027学年第二学期", LocalDate.parse("2027-03-01")))
        assertNull(eduTermMatches("未知", LocalDate.parse("2026-09-07")))
    }
    @Test fun parseCourseRejectsIncompleteRows() {
        val json = JSONObject("""{"items":[{"t":"高等数学","p":"A302","d":3,"s":"第3-4节","wt":"1-16"},{"t":"无效","p":"","d":0,"s":"第1节","wt":"1-2"},{"t":"无周次","d":1,"s":"第1节","wt":""}]}""")
        val items = parseEduCourses(json)
        assertEquals(1, items.size)
        assertEquals(16, items.single().weeks.size)
        assertEquals(3, items.single().day)
    }
    @Test fun emptyExamMustBeExplicitlyConfirmed() {
        assertTrue(isConfirmedEmptyExam(JSONObject("""{"type":"grabbed","items":[],"emptyConfirmed":true}""")))
        assertFalse(isConfirmedEmptyExam(JSONObject("""{"type":"grabbed","items":[]}""")))
        assertFalse(isConfirmedEmptyExam(JSONObject("""{"type":"unparsed","items":[],"emptyConfirmed":true}""")))
        assertFalse(isConfirmedEmptyExam(JSONObject("""{"type":"grabbed","emptyConfirmed":true}""")))
    }
    @Test fun parseExamRequiresNameAndTimeOrPlace() {
        val items = parseEduExams(JSONObject("""{"items":[{"n":"高等数学","t":"2026-12-30 14:00","p":"A302","s":"3"},{"n":"占位项目","t":"","p":""}]}"""))
        assertEquals(1, items.size)
        assertEquals("A302", items.single().place)
    }
}
