package com.qzc.campuslife.ui

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.qzc.campuslife.data.ExamItem
import com.qzc.campuslife.data.ExamSchedule
import com.qzc.campuslife.data.ScheduledExam
import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.delay

internal data class ExamDisplay(val now: LocalDateTime, val rows: List<ScheduledExam>)

@Composable
internal fun rememberExamDisplay(items: List<ExamItem>): ExamDisplay {
    val schedule = remember(items) {
        ExamSchedule(items) { Log.w("ExamSchedule", "无法解析考试时间，保留原记录：${it.time}") }
    }
    val owner = LocalLifecycleOwner.current
    val now by produceState(LocalDateTime.now(), schedule, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val current = LocalDateTime.now()
                value = current
                delay(Duration.between(current, schedule.nextBoundary(current)).toMillis() + 1)
            }
        }
    }
    return remember(schedule, now) { ExamDisplay(now, schedule.visible(now)) }
}
