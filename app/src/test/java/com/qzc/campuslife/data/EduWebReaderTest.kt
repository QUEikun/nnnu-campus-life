package com.qzc.campuslife.data

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class EduWebReaderTest {
    @Test fun legacyHttpRequiresExplicitOptInAndExactOrigin() {
        assertTrue(isEduOrigin(EDU_OFFICIAL_URL))
        assertFalse(isEduOrigin(EDU_COMPAT_HTTP_URL))
        assertTrue(isEduOrigin(EDU_COMPAT_HTTP_URL, true))
        assertEquals("http://jw.nnnu.edu.cn", eduOrigin("http://jw.nnnu.edu.cn:80/jsxsd/", true))
        assertFalse(isEduOrigin("http://jw.nnnu.edu.cn:8080/jsxsd/", true))
        assertFalse(isEduOrigin("http://jw.nnnu.edu.cn.evil.example/jsxsd/", true))
        assertFalse(isEduOrigin("http://evil.example@jw.nnnu.edu.cn/jsxsd/", true))
        assertFalse(isEduOrigin("https://jw.nnnu.edu.cn:444/jsxsd/", true))
    }

    @Test fun browserPolicyAllowsOnlyExplicitOfficialHttp() {
        assertTrue(isEduBrowserUrl("https://auth.nnnu.edu.cn/login"))
        assertTrue(isEduBrowserUrl("https://open.work.weixin.qq.com/wwopen/sso/qrConnect"))
        assertFalse(isEduBrowserUrl(EDU_COMPAT_HTTP_SSO_URL))
        assertTrue(isEduBrowserUrl(EDU_COMPAT_HTTP_SSO_URL, true))
        assertFalse(isEduBrowserUrl("http://auth.nnnu.edu.cn/anything", true))
        assertFalse(isEduBrowserUrl("http://evil.example/", true))
        assertFalse(isEduBrowserUrl("https://nnnu.edu.cn.evil.example/", true))
    }

    @Test fun defaultEntryNeverAutomaticallyDowngrades() {
        assertEquals(EDU_OFFICIAL_URL, eduEntryUrl(false))
        assertEquals(EDU_OFFICIAL_SSO_URL, eduEntryUrl(false, true))
        assertEquals(EDU_COMPAT_HTTP_URL, eduEntryUrl(true))
        assertEquals(EDU_COMPAT_HTTP_SSO_URL, eduEntryUrl(true, true))
    }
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
