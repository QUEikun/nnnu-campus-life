package com.qzc.campuslife.ui

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class CampusGreetingTest {
    @Test fun newYearWishesCoverYearBoundary() {
        assertEquals("新年快乐", campusGreeting(LocalDateTime.of(2026, 12, 31, 9, 0)))
        assertEquals("新年快乐", campusGreeting(LocalDateTime.of(2027, 1, 1, 0, 0)))
        assertEquals("新年快乐", campusGreeting(LocalDateTime.of(2027, 1, 3, 23, 59)))
    }

    @Test fun ordinaryDaysKeepTimeBasedGreetings() {
        assertEquals("早上好", campusGreeting(LocalDateTime.of(2027, 1, 4, 9, 0)))
        assertEquals("晚上好", campusGreeting(LocalDateTime.of(2026, 12, 30, 19, 0)))
    }
}
