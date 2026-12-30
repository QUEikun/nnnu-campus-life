package com.qzc.campuslife.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.qzc.campuslife.data.SemesterEntry
import com.qzc.campuslife.data.SemesterStore
import com.qzc.campuslife.data.defaultSemesterTitle
import java.time.LocalDate

/**
 * Picker switches the active timetable app-wide instead of merging terms.
 * Creating a term starts with a blank schedule; all previous records stay local.
 */
@Composable
internal fun SemesterManagerDialog(
    activeId: String,
    entries: List<SemesterEntry>,
    onDismiss: () -> Unit,
    onChanged: () -> Unit
) {
    val ctx = LocalContext.current
    var editing by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    val current = entries.firstOrNull { it.id == activeId }
    fun complete(action: () -> Unit) {
        runCatching(action).onSuccess {
            ctx.feedback(Touch.Select)
            onChanged()
            onDismiss()
        }.onFailure {
            ctx.feedback(Touch.Error)
            Toast.makeText(ctx, it.message ?: "学期操作失败", Toast.LENGTH_LONG).show()
        }
    }

    if (creating) {
        val guess = (current?.start ?: LocalDate.now()).plusMonths(6)
        val monday = guess.minusDays((guess.dayOfWeek.value - 1).toLong())
        SemesterCreateDialog(
            initial = monday,
            onDismiss = { creating = false },
            onConfirm = { title, date ->
                complete { SemesterStore.create(ctx, title, date) }
            }
        )
        return
    }
    if (editing && current != null) {
        var name by remember(current.id) { mutableStateOf(current.title) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("修改当前学期名称") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text("学期名称") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { complete { SemesterStore.rename(ctx, activeId, name) } },
                    enabled = name.isNotBlank()
                ) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("取消") } }
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("切换学期") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("选择要使用的课表。首页、提醒和桌面小组件也会随学期更新。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState())
                ) {
                    entries.sortedWith(compareBy<SemesterEntry> { it.backup }.thenByDescending { it.start })
                        .forEach { semester ->
                            val selected = semester.id == activeId
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    if (selected) onDismiss()
                                    else complete { SemesterStore.switchTo(ctx, semester.id) }
                                }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = selected, onClick = null)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(semester.title, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "第一周：${semester.start}" +
                                            if (selected) " · 当前" else if (semester.backup) " · 自动备份" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                }
                Text("新建学期后再导入新课表。覆盖导入会保留上一份数据的自动备份。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { editing = true }, enabled = current != null) { Text("修改当前学期名称") }
            }
        },
        confirmButton = { TextButton(onClick = { creating = true }) { Text("新建学期") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Composable
private fun SemesterCreateDialog(
    initial: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (String, LocalDate) -> Unit
) {
    var dateText by remember { mutableStateOf(initial.toString()) }
    var name by remember { mutableStateOf("") }
    val parsed = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
    val monday = parsed != null && parsed.dayOfWeek.value == 1
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建学期") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("当前学期会完整保留，新学期先创建空课表。",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it.take(10) },
                    label = { Text("第一周周一（YYYY-MM-DD）") },
                    singleLine = true,
                    isError = !monday,
                    supportingText = { if (!monday) Text("请输入有效的周一日期") }
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    label = { Text("学期名称（选填）") },
                    placeholder = { if (parsed != null) Text(defaultSemesterTitle(parsed)) },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (parsed != null && monday) onConfirm(name, parsed) },
                enabled = monday
            ) { Text("创建并切换") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
