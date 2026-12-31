package com.qzc.campuslife.data

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class EduWebReaderTest {
    @Test fun educationOriginRejectsHttpAndLookalikes() {
        assertTrue(isEduOrigin(EDU_OFFICIAL_URL))
        assertFalse(isEduOrigin("http://jw.nnnu.edu.cn/jsxsd/"))
        assertFalse(isEduOrigin("http://jw.nnnu.edu.cn:80/jsxsd/"))
        assertTrue(isEduOrigin(EDU_COMPAT_TRADITIONAL_URL, true))
        assertFalse(isEduOrigin("http://jw.nnnu.edu.cn.evil.example/", true))
        assertFalse(isEduOrigin("http://jw.nnnu.edu.cn:8080/", true))
        assertFalse(isEduOrigin("http://evil.example@jw.nnnu.edu.cn/", true))
        assertFalse(isEduOrigin("https://jw.nnnu.edu.cn.evil.example/jsxsd/"))
        assertFalse(isEduOrigin("https://evil.example@jw.nnnu.edu.cn/jsxsd/"))
        assertFalse(isEduOrigin("https://jw.nnnu.edu.cn:444/jsxsd/"))
    }

    @Test fun browserPolicyOnlyAllowsOfficialHttps() {
        assertTrue(isEduBrowserUrl("https://sso.nnnu.edu.cn/login"))
        assertTrue(isEduBrowserUrl("https://open.work.weixin.qq.com/wwopen/sso/qrConnect"))
        assertFalse(isEduBrowserUrl("http://jw.nnnu.edu.cn/sso.jsp"))
        assertTrue(isEduBrowserUrl("http://jw.nnnu.edu.cn/sso.jsp", true))
        assertFalse(isEduBrowserUrl("http://sso.nnnu.edu.cn/login", true))
        assertFalse(isEduBrowserUrl("http://jw.nnnu.edu.cn.evil.example/", true))
        assertFalse(isEduBrowserUrl("http://sso.nnnu.edu.cn/login"))
        assertFalse(isEduBrowserUrl("https://evil.example/"))
        assertFalse(isEduBrowserUrl("https://nnnu.edu.cn.evil.example/"))
        assertFalse(isEduBrowserUrl("https://evil.example@jw.nnnu.edu.cn/"))
        assertFalse(isEduBrowserUrl("https://sso.nnnu.edu.cn:8443/login"))
    }

    @Test fun allOfficialEntryCandidatesAreHttps() {
        assertEquals(listOf(EDU_OFFICIAL_URL, EDU_OFFICIAL_SSO_URL), eduEntryCandidates(false))
        assertEquals(listOf(EDU_OFFICIAL_SSO_URL, EDU_OFFICIAL_SELECTION_URL), eduEntryCandidates(true))
        assertTrue(eduEntryCandidates(true).all { isEduBrowserUrl(it) })
        assertTrue(eduEntryCandidates(false).all { isEduBrowserUrl(it) })
        assertEquals("https", java.net.URI(EDU_OFFICIAL_VPN_URL).scheme)
        assertEquals("atrust.nnnu.edu.cn", java.net.URI(EDU_OFFICIAL_VPN_URL).host)
    }

    @Test fun defaultCompatCredentialsUseHttpsAndOnlyOfficialLegacyCallback() {
        val u = java.net.URI(EDU_COMPAT_LOGIN_URL)
        assertEquals("https", u.scheme)
        assertEquals("sso.nnnu.edu.cn", u.host)
        assertEquals("service=http://jw.nnnu.edu.cn/sso.jsp", u.query)
        assertTrue(isEduBrowserUrl(EDU_COMPAT_LOGIN_URL))
        assertFalse(isEduOrigin(EDU_COMPAT_LOGIN_URL))
    }

    @Test fun compatibilityStartsThroughOfficialServiceNotHardcodedCas() {
        assertEquals("http://jw.nnnu.edu.cn/sso.jsp", eduCompatEntry(false))
        assertEquals("http://jw.nnnu.edu.cn/jsxsd/sso.jsp", eduCompatEntry(true))
        assertTrue(listOf(eduCompatEntry(false), eduCompatEntry(true)).all { isEduBrowserUrl(it, true) })
        assertTrue(isEduSsoCallback("http://jw.nnnu.edu.cn/sso.jsp?ticket=example"))
        assertTrue(isEduSsoCallback("http://jw.nnnu.edu.cn/jsxsd/sso.jsp;jsxsd=example?ticket=example"))
        assertFalse(isEduSsoCallback(eduCompatEntry(false)))
        assertFalse(isEduSsoCallback("https://evil.example/sso.jsp?ticket=example"))
        assertFalse(isEduSsoCallback("http://jw.nnnu.edu.cn/other?ticket=example"))
        assertTrue(isEduIdentityLogin(EDU_COMPAT_LOGIN_URL))
        assertFalse(isEduIdentityLogin("http://sso.nnnu.edu.cn/login"))
        assertFalse(isEduIdentityLogin("https://evil.example/login"))
    }

    @Test fun assistedFillOnlyUsesOfficialSchoolLoginAndRegisteredCallback() {
        assertTrue(canAssistEduLogin(EDU_COMPAT_LOGIN_URL))
        assertTrue(canAssistEduLogin("https://sso.nnnu.edu.cn/login?service=http%3A%2F%2Fjw.nnnu.edu.cn%2Fjsxsd%2Fsso.jsp%3Bjsxsd%3Dexample"))
        assertTrue(canAssistEduLogin(EDU_OFFICIAL_URL))
        assertFalse(canAssistEduLogin(EDU_COMPAT_TRADITIONAL_URL))
        assertFalse(canAssistEduLogin("https://sso.nnnu.edu.cn/login?service=https%3A%2F%2Fevil.example%2F"))
        assertFalse(canAssistEduLogin("https://sso.nnnu.edu.cn/login?service=http%3A%2F%2Fjw.nnnu.edu.cn%2Fother"))
        assertFalse(canAssistEduLogin("https://sso.nnnu.edu.cn/login"))
        assertFalse(canAssistEduLogin("https://sso.nnnu.edu.cn/login?service=http%3A%2F%2Fjw.nnnu.edu.cn%2Fsso.jsp&service=https%3A%2F%2Fevil.example"))
    }

    @Test fun backgroundRefreshUsesOfficialQueryEndpoint() {
        assertEquals("/jsxsd/xskb/xskb_list.do", eduQueryPath(EduReadKind.COURSES))
        assertEquals("/jsxsd/xsks/xsksap_query", eduQueryPath(EduReadKind.EXAMS))
        assertTrue(eduQueryPath(EduReadKind.COURSES).startsWith("/jsxsd/"))
        assertTrue(eduQueryPath(EduReadKind.EXAMS).startsWith("/jsxsd/"))
    }

    @Test fun fallbackOnlyForInitialFailedEntryAndOnlyOnce() {
        assertTrue(canTryEduFallback(EDU_OFFICIAL_URL, EDU_OFFICIAL_URL, false))
        assertTrue(canTryEduFallback(EDU_OFFICIAL_SSO_URL, EDU_OFFICIAL_SSO_URL, false))
        assertFalse(canTryEduFallback(EDU_OFFICIAL_URL, EDU_OFFICIAL_URL, true))
        assertFalse(canTryEduFallback(EDU_OFFICIAL_SSO_URL, EDU_OFFICIAL_URL, false))
        assertFalse(canTryEduFallback(EDU_OFFICIAL_SSO_URL+"?ticket=example", EDU_OFFICIAL_SSO_URL, false))
    }
    @Test fun partiallyParsedCoursesRemainUsableWithoutLosingCachedOrManualRows() {
        val valid = EduCourse("模拟数学", "A101", 1, "第1-2节", listOf(1,2))
        val cachedOther = EduCourse("模拟英语", "B101", 2, "第3-4节", listOf(1))
        val manual = EduCourse("手动课程", "C101", 3, "第5节", listOf(1), manual = true)
        val changed = valid.copy(place = "A102", weeks = listOf(2,3))
        val result = mergeCapturedCourses(listOf(valid, cachedOther, manual), listOf(changed), true)
        assertTrue(result.contains(cachedOther))
        assertTrue(result.contains(manual))
        assertTrue(result.contains(valid.copy(weeks = listOf(1))))
        assertTrue(result.contains(changed))
        assertEquals(4, result.size)
    }

    @Test fun completeCaptureReplacesOldOfficialRowsButPreservesManualRows() {
        val old = EduCourse("旧课", "A", 1, "第1-2节", listOf(1))
        val manual = old.copy(title = "手动补课", manual = true)
        val fresh = old.copy(title = "新课", weeks = listOf(1,2))
        assertEquals(listOf(fresh, manual), mergeCapturedCourses(listOf(old, manual), listOf(fresh), false))
    }

    @Test fun partialPayloadSavesValidRowsAndCountsMissingWithoutInventingCourses() {
        val payload = JSONObject("""{"type":"grabbed","term":"2026-2027-1","stat":{"skipped":2},"items":[{"t":"模拟课程","p":"A101","d":1,"s":"第1-2节","wt":"1-3"},{"t":"坏行","d":0,"s":"第1节","wt":"1"}]}""")
        val result = parseCourseCapture(payload, LocalDate.parse("2026-09-07"), LocalDate.parse("2026-12-31"))
        assertEquals(1,result.courses.size)
        assertEquals(3,result.missing)
        assertEquals(listOf(1,2,3),result.courses.single().weeks)
    }

    @Test fun partialCaptureIncludesSpecificIssueAndInvalidRowWithoutCountingDuplicates() {
        val payload = JSONObject("""{"term":"2026-2027-1","stat":{"skipped":1,"issues":[{"t":"模拟英语","d":2,"s":"第3-4节","reason":"缺少可识别周次"}]},"items":[{"t":"数学","d":1,"s":"第1-2节","wt":"1-3"},{"t":"数学","d":1,"s":"第1-2节","wt":"1-3"},{"t":"体育","d":5,"s":"第99节","wt":"1"}]}""")
        val result = parseCourseCapture(payload, LocalDate.parse("2026-09-07"), LocalDate.parse("2026-12-31"))
        assertEquals(1, result.courses.size)
        assertEquals(2, result.missing)
        assertEquals(listOf("模拟英语", "体育"), result.issues.map { it.title })
        assertEquals(2, result.issues.first().day)
        assertEquals("第3-4节", result.issues.first().section)
        assertEquals("缺少可识别周次", result.issues.first().reason)
        assertEquals("节次格式异常", result.issues.last().reason)
        assertEquals(result.issues, CourseCaptureIssue.decode(org.json.JSONArray(result.issues.map { it.toJson() }).toString()))
    }

    @Test fun partialCaptureNeverCrossesSemester() {
        val payload = JSONObject("""{"term":"2026-2027-2","stat":{"skipped":1},"items":[{"t":"模拟课程","d":1,"s":"第1节","wt":"1"}]}""")
        assertThrows(IllegalArgumentException::class.java) {
            parseCourseCapture(payload, LocalDate.parse("2026-09-07"), LocalDate.parse("2026-12-31"))
        }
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
