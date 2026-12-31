package com.qzc.campuslife.ui

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.SharedPreferences
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.qzc.campuslife.R
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.qzc.campuslife.data.EduStore
import com.qzc.campuslife.data.IcsParser
import com.qzc.campuslife.data.IcsStore
import com.qzc.campuslife.data.ReminderCenter
import com.qzc.campuslife.data.StudyTask
import com.qzc.campuslife.data.StudyTaskStore
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val taskDate = DateTimeFormatter.ofPattern("M月d日 HH:mm")
private val reminderLabels = listOf(null to "不提醒", 0 to "截止时提醒", 60 to "提前1小时", 1440 to "提前1天")

@Composable
internal fun rememberStudyTasks(): List<StudyTask> {
    val ctx = LocalContext.current
    var tasks by remember(ctx) { mutableStateOf(StudyTaskStore.load(ctx)) }
    DisposableEffect(ctx) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == StudyTaskStore.KEY) tasks = StudyTaskStore.load(ctx)
        }
        val prefs = StudyTaskStore.prefs(ctx)
        prefs.registerOnSharedPreferenceChangeListener(listener)
        tasks = StudyTaskStore.load(ctx)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return tasks
}

private fun deadlineLabel(task: StudyTask): String = when {
    task.deadline == null -> "未设截止日期"
    !task.completed && task.deadline.isBefore(LocalDateTime.now()) ->
        "已逾期 · ${task.deadline.format(taskDate)}"
    else -> "${task.deadline.format(taskDate)} 截止"
}

/** Compact task summary below the four common-service tiles, with a separate quick-add action. */
@Composable
fun StudyTasksHome(onClick: () -> Unit, modifier: Modifier = Modifier, onAdd: () -> Unit = onClick, tasks: List<StudyTask> = rememberStudyTasks()) {
    val active = remember(tasks) { StudyTaskStore.ordered(tasks.filterNot { it.completed }) }
    val next = active.firstOrNull()
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(15.dp)
    val surface = lerp(colors.surface, colors.primary, .045f)
    val glass = LocalGlobalGlassEnabled.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(
            Modifier.weight(1f).heightIn(min = 62.dp)
                .then(if (glass) Modifier.globalGlassMaterial(shape) else Modifier.clip(shape)
                    .background(Brush.linearGradient(listOf(colors.surface, surface)))
                    .border(0.8.dp, colors.primary.copy(alpha = .18f), shape))
                .pressScale(onClick).padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Icon(painterResource(R.drawable.campus_study), contentDescription = null,
                tint = colors.primary, modifier = Modifier.size(25.dp))
            Column(Modifier.weight(1f)) {
                Text("作业与待办", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val summary = if (next == null) "暂无待办" else "%d 项未完成 · %s".format(active.size, next.title)
                Text(summary, style = MaterialTheme.typography.labelSmall,
                    color = if (next?.deadline?.isBefore(LocalDateTime.now()) == true) colors.error else colors.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("›", color = colors.primary, style = MaterialTheme.typography.titleMedium)
        }
        Box(
            Modifier.size(50.dp).then(if (glass) Modifier.globalGlassMaterial(CircleShape, emphasis = true)
                else Modifier.clip(CircleShape).background(colors.primaryContainer))
                .semantics { contentDescription = "添加作业或待办" }
                .pressScale(onAdd),
            contentAlignment = Alignment.Center
        ) {
            Text("+", style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Medium, color = colors.onPrimaryContainer)
        }
    }
}

@Composable
fun StudyTasksScreen(initialAdd: Boolean = false) {
    val ctx = LocalContext.current
    val tasks = rememberStudyTasks()
    var filter by remember { mutableStateOf(0) }
    var showEditor by remember { mutableStateOf(initialAdd) }
    var editing by remember { mutableStateOf<StudyTask?>(null) }
    var deleting by remember { mutableStateOf<StudyTask?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) ReminderCenter.reschedule(ctx)
    }
    val visible = StudyTaskStore.ordered(tasks).filter { task ->
        when (filter) { 1 -> !task.completed; 2 -> task.completed; else -> true }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            CampusCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("待完成 ${tasks.count { !it.completed }}", style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold)
                            Text("已完成 ${tasks.count { it.completed }} 项", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        CampusButton(onClick = { editing = null; showEditor = true }) { Text("+ 添加") }
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("全部", "待完成", "已完成").forEachIndexed { i, text ->
                    FilterChip(selected = filter == i, onClick = { filter = i }, label = { Text(text) })
                }
            }
        }
        if (visible.isEmpty()) item {
            CampusCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (filter == 2) "暂无已完成事项" else "还没有待办事项",
                        style = MaterialTheme.typography.titleMedium)
                    if (filter != 2) Text("添加作业或待办，设置截止日期和提醒。", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(visible, key = { it.id }) { task ->
            CampusCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Checkbox(checked = task.completed, onCheckedChange = {
                            StudyTaskStore.setCompleted(ctx, task.id, it)
                        })
                        Column(Modifier.weight(1f).padding(top = 8.dp)) {
                            Text(task.title, style = MaterialTheme.typography.titleMedium,
                                textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None)
                            if (task.course.isNotBlank()) Text(task.course,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            Text(deadlineLabel(task), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp),
                                color = if (!task.completed && task.deadline?.isBefore(LocalDateTime.now()) == true)
                                    MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                            task.remindMinutes?.takeIf { !task.completed }?.let { minutes ->
                                Text(reminderLabels.firstOrNull { it.first == minutes }?.second ?: "",
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { editing = task; showEditor = true }) { Text("编辑") }
                        TextButton(onClick = { deleting = task }) { Text("删除", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
        if (tasks.any { !it.completed && it.remindMinutes != null } && !ReminderCenter.hasPermission(ctx)) item {
            TextButton(onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }) { Text("通知权限未开启 · 开启后才能接收提醒") }
        }
    }
    if (showEditor) StudyTaskEditor(editing, onDismiss = { showEditor = false }, onSave = { task ->
        StudyTaskStore.upsert(ctx, task)
        showEditor = false
        if (!task.completed && task.remindMinutes != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !ReminderCenter.hasPermission(ctx)) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    })
    deleting?.let { task ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("删除待办？") },
            text = { Text("将删除「${task.title}」及其提醒。") },
            confirmButton = { TextButton(onClick = {
                StudyTaskStore.remove(ctx, task.id); deleting = null
            }) { Text("删除", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } })
    }
}

@Composable
private fun StudyTaskEditor(existing: StudyTask?, onDismiss: () -> Unit, onSave: (StudyTask) -> Unit) {
    val ctx = LocalContext.current
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var course by remember(existing) { mutableStateOf(existing?.course.orEmpty()) }
    var date by remember(existing) { mutableStateOf(existing?.deadline?.toLocalDate()) }
    var time by remember(existing) { mutableStateOf(existing?.deadline?.toLocalTime() ?: LocalTime.of(23, 59)) }
    var reminder by remember(existing) { mutableStateOf(existing?.remindMinutes) }
    var openCourses by remember { mutableStateOf(false) }
    val courses = remember(ctx) {
        runCatching {
            (EduStore.load(ctx).map { it.title } +
                IcsParser.parse(IcsStore.loadIcs(ctx), IcsStore.semesterStart(ctx)).map { it.title })
                .filter { it.isNotBlank() }.distinct().sorted()
        }.getOrDefault(emptyList())
    }
    val deadline = date?.atTime(time)
    val reminderInPast = reminder?.let { deadline?.minusMinutes(it.toLong())?.isBefore(LocalDateTime.now()) } == true
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "添加作业或待办" else "编辑待办") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it.take(200) }, label = { Text("待办名称") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = course, onValueChange = { course = it.take(100) },
                    label = { Text("关联课程（选填）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (courses.isNotEmpty()) Box {
                    TextButton(onClick = { openCourses = true }) { Text("从已导入课表选择课程") }
                    DropdownMenu(expanded = openCourses, onDismissRequest = { openCourses = false }) {
                        courses.forEach { name -> DropdownMenuItem(text = { Text(name) }, onClick = {
                            course = name; openCourses = false
                        }) }
                    }
                }
                Text("截止日期", style = MaterialTheme.typography.labelLarge)
                CampusOutlinedButton(onClick = {
                    val initial = date ?: LocalDate.now()
                    DatePickerDialog(ctx, { _, y, m, d -> date = LocalDate.of(y, m + 1, d) },
                        initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(date?.toString() ?: "设置日期")
                }
                if (date != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CampusOutlinedButton(onClick = {
                            TimePickerDialog(ctx, { _, h, m -> time = LocalTime.of(h, m) },
                                time.hour, time.minute, true).show()
                        }, modifier = Modifier.weight(1f)) { Text(time.toString()) }
                        TextButton(onClick = { date = null; reminder = null }) { Text("清除日期") }
                    }
                    Text("提醒", style = MaterialTheme.typography.labelLarge)
                    reminderLabels.forEach { (minutes, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = reminder == minutes, onClick = { reminder = minutes })
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (reminderInPast) Text("提醒时间已过，保存后不会补发旧通知。",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { TextButton(enabled = title.isNotBlank(), onClick = {
            val task = existing ?: StudyTask(title = title)
            onSave(task.copy(title = title.trim(), course = course.trim(), deadline = deadline,
                remindMinutes = reminder.takeIf { deadline != null }))
        }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}
