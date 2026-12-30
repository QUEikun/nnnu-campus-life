package com.qzc.campuslife.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.qzc.campuslife.data.EduReadKind
import com.qzc.campuslife.data.ExamItem
import com.qzc.campuslife.data.parseEduExams
import com.qzc.campuslife.data.isConfirmedEmptyExam

/** Uses exactly the same official login, assistance and verified browser session as timetable. */
@Composable
fun EduExamScreen(onDismiss: () -> Unit, modifier: Modifier = Modifier, onImported: (List<ExamItem>) -> Unit) {
    EduPortalScreen(kind = EduReadKind.EXAMS, modifier = modifier, onDismiss = onDismiss) { payload ->
        val exams = parseEduExams(payload)
        require((exams.isNotEmpty() || isConfirmedEmptyExam(payload)) && exams.size == payload.optJSONArray("items")?.length()) {
            "未读到完整的考试安排，保留原考试记录。请在官方网页中查看考试页后重试。"
        }
        onImported(exams)
    }
}

