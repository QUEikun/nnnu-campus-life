package com.qzc.campuslife.data

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class StudyTaskStoreTest {
    @Test fun roundTripAndOrder() {
        val deadline = LocalDateTime.of(2027, 1, 3, 17, 0)
        val late = StudyTask(id = "a", title = "数学作业", course = "高数", deadline = deadline, remindMinutes = 60)
        val early = StudyTask(id = "b", title = "英语", deadline = deadline.minusDays(1))
        val completed = StudyTask(id = "c", title = "完成", completed = true, deadline = deadline.minusDays(5))
        val noDate = StudyTask(id = "d", title = "选题")
        val items = listOf(late, completed, noDate, early)
        assertEquals(items, StudyTaskStore.decode(StudyTaskStore.encode(items)))
        assertEquals(listOf(early, late, noDate, completed), StudyTaskStore.ordered(items))
    }

    @Test fun reminderUsesDeadlineAndIgnoresCompleted() {
        val whenDue = LocalDateTime.of(2027, 1, 3, 17, 0)
        val zone = ZoneId.of("Asia/Shanghai")
        val task = StudyTask(id = "task", title = "作业", deadline = whenDue, remindMinutes = 60)
        assertEquals(whenDue.minusHours(1).atZone(zone).toInstant().toEpochMilli(), task.reminderAt(zone))
        assertNull(task.copy(completed = true).reminderAt(zone))
        assertNull(task.copy(remindMinutes = null).reminderAt(zone))
        assertNotEquals(task.alarmId(), task.copy(deadline = whenDue.plusHours(1)).alarmId())
    }

    @Test fun invalidRecordsDoNotBecomeTasksOrReminders() {
        val raw = """[{"id":"","title":"bad"},{"id":"a","title":"good","deadline":"bad","remindMinutes":60},{"id":"a","title":"dup"}]"""
        val tasks = StudyTaskStore.decode(raw)
        assertEquals(1, tasks.size)
        assertEquals("good", tasks.single().title)
        assertNull(tasks.single().deadline)
        assertNull(tasks.single().remindMinutes)
    }
}
