package com.qzc.campuslife.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SemesterArchiveTest {
    private val first = LocalDate.of(2026, 8, 31)
    private val second = LocalDate.of(2027, 3, 1)
    private val fall = TimetableSnapshot(first, "ICS A", "[{\"t\":\"old\"}]", 11, 21)
    private val spring = TimetableSnapshot(second, "ICS B", "[{\"t\":\"new\"}]", 31, 41)

    @Test
    fun switchRoundTripPreservesRawTimetableDateAndTimestamps() {
        val initial = SemesterArchive.initial(first)
        val created = initial.copy(entries = initial.entries +
            SemesterEntry("spring", "Second semester", second, snapshot = TimetableSnapshot(second)))
        val (switched, blank) = created.switch("spring", fall)
        assertEquals(TimetableSnapshot(second), blank)
        assertEquals(fall, switched.entries.single { it.id == "legacy" }.snapshot)
        assertNull(switched.active().snapshot)
        val persisted = SemesterArchive.decode(switched.encode())
        val (restored, original) = persisted.switch("legacy", spring)
        assertEquals(fall, original)
        assertEquals(spring, restored.entries.single { it.id == "spring" }.snapshot)
        assertEquals("legacy", restored.activeId)
    }

    @Test
    fun changedImportCreatesBackupAndDeduplicatesSameContent() {
        val initial = SemesterArchive.initial(first)
        val backed = initial.backupBeforeReplacement(fall, "Backup", "backup1")
        assertEquals(2, backed.entries.size)
        assertTrue(backed.entries.last().backup)
        assertEquals(fall, backed.entries.last().snapshot)
        val same = backed.backupBeforeReplacement(fall.copy(eduUpdated = 55), "Again", "backup2")
        assertEquals(backed, same)
        val changed = same.backupBeforeReplacement(fall.copy(edu = "new"), "Different", "backup3")
        assertEquals(3, changed.entries.size)
        assertNotNull(changed.entries.last().snapshot)
    }

    @Test
    fun switchingToBackupDoesNotEraseCurrent() {
        val archive = SemesterArchive.initial(first).backupBeforeReplacement(fall, "Backup", "backup")
        val newLive = fall.copy(edu = "replaced")
        val (restored, data) = archive.switch("backup", newLive)
        assertEquals(fall, data)
        assertEquals(newLive, restored.entries.single { it.id == "legacy" }.snapshot)
        val (again, latest) = restored.switch("legacy", data)
        assertEquals(newLive, latest)
        assertEquals(fall, again.entries.single { it.id == "backup" }.snapshot)
    }

    @Test(expected = IllegalArgumentException::class)
    fun corruptArchiveIsNotSilentlyAccepted() {
        SemesterArchive.decode("""{"active":"missing","entries":[{"id":"legacy","title":"Old","start":"2026-08-31"}]}""")
    }

    @Test
    fun semesterTitleUsesAcademicYear() {
        assertEquals("2026-2027 学年 · 第一学期", defaultSemesterTitle(first))
        assertEquals("2026-2027 学年 · 第二学期", defaultSemesterTitle(second))
    }
    @org.junit.Test fun partialStatusTravelsWithSemesterSnapshot() {
        val start = java.time.LocalDate.parse("2026-09-07")
        val initial = SemesterArchive.initial(start)
        val details = org.json.JSONArray(listOf(CourseCaptureIssue("模拟课程", 2, "第3-4节", "", "缺少可识别周次").toJson())).toString()
        val live = TimetableSnapshot(start, edu = "[]", eduCaptureMissing = 4, eduCaptureIssues = details)
        val backed = initial.backupBeforeReplacement(live, "测试", "backup")
        val restored = SemesterArchive.decode(backed.encode())
        org.junit.Assert.assertEquals(4, restored.entries.single { it.id == "backup" }.snapshot?.eduCaptureMissing)
        org.junit.Assert.assertEquals(details, restored.entries.single { it.id == "backup" }.snapshot?.eduCaptureIssues)
    }
}
