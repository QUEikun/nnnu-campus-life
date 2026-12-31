package com.qzc.campuslife.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import com.qzc.campuslife.ui.CampusButton as Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import com.qzc.campuslife.ui.CampusOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qzc.campuslife.data.Bell
import com.qzc.campuslife.data.CalendarExport
import com.qzc.campuslife.data.DataHooks
import com.qzc.campuslife.data.EduFileParser
import com.qzc.campuslife.data.CourseCaptureIssue
import com.qzc.campuslife.data.EduCourse
import com.qzc.campuslife.data.refreshTimetableInBackground
import com.qzc.campuslife.data.EduStore
import com.qzc.campuslife.data.IcsParser
import com.qzc.campuslife.data.IcsStore
import com.qzc.campuslife.data.Occurrence
import com.qzc.campuslife.data.SemesterStore
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private val dayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
private val dayShort = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/** 课表功能下的两个界面 */
private const val PAGE_GRID = "grid"
private const val PAGE_LOGIN = "login"

/**
 * 课表功能 = 「看课表」+「教务登录」两个界面。
 * 登录用于建立教务会话；刷新保持在当前周，不打开登录页。
 * onRefreshTimetable 可接入后台同步，完成后应已成功保存课表；失败抛出异常。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimetableScreen(
    autoOpenLogin: Boolean = false,
    bottomInset: androidx.compose.ui.unit.Dp = 0.dp,
    onRefreshTimetable: (suspend () -> Unit)? = null,
    onLoginFinished: (Boolean) -> Unit = {}
) {
    val ctx = LocalContext.current
    var semesterStart by remember { mutableStateOf(IcsStore.semesterStart(ctx)) }
    var week by remember { mutableIntStateOf(currentWeekOf(semesterStart)) }
    var showStartDialog by remember { mutableStateOf(false) }
    var showSemesterManager by remember { mutableStateOf(false) }
    var semesterList by remember { mutableStateOf(runCatching { SemesterStore.entries(ctx) }.getOrNull()) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showMore by rememberSaveable { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var supplementing by remember { mutableStateOf(false) }
    var captureMissing by remember { mutableIntStateOf(EduStore.captureMissing(ctx)) }
    var captureIssues by remember { mutableStateOf(EduStore.captureIssues(ctx)) }
    var showCaptureIssues by remember { mutableStateOf(false) }
    var manualEditorOpen by remember { mutableStateOf(false) }
    var manualManagerOpen by remember { mutableStateOf(false) }
    var editingManual by remember { mutableStateOf<EduCourse?>(null) }
    var initialManualDay by remember { mutableIntStateOf(LocalDate.now().dayOfWeek.value) }
    var initialManualSection by remember { mutableStateOf("1-2") }
    val refreshScope = rememberCoroutineScope()
    var page by rememberSaveable { mutableStateOf(if (autoOpenLogin) PAGE_LOGIN else PAGE_GRID) }
    val calPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[android.Manifest.permission.READ_CALENDAR] == true &&
                result[android.Manifest.permission.WRITE_CALENDAR] == true
        if (!granted) {
            ctx.feedback(Touch.Error)
            Toast.makeText(ctx, "需要日历读写权限才能同步到系统日历", Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        val n = runCatching { CalendarExport.exportToCalendar(ctx) }.getOrDefault(-1)
        Toast.makeText(
            ctx,
            when {
                n == -2 -> "课表还是空的，先导入或抓取一次"
                n <= 0 -> "系统日历不可写或没找到可用日历，可改用「导出 .ics」"
                else -> "已同步 $n 节课到系统日历，重导会自动覆盖旧课表"
            },
            Toast.LENGTH_LONG
        ).show()
    }

    fun buildAll(start: LocalDate): List<Occurrence> =
        IcsParser.parse(IcsStore.loadIcs(ctx), start) + EduStore.occurrences(ctx, start)

    var occurrences by remember { mutableStateOf(buildAll(semesterStart)) }

    fun reloadSemester(resetWeek: Boolean = true) {
        semesterStart = IcsStore.semesterStart(ctx)
        occurrences = buildAll(semesterStart)
        semesterList = runCatching { SemesterStore.entries(ctx) }.getOrNull()
        captureMissing = EduStore.captureMissing(ctx)
        captureIssues = EduStore.captureIssues(ctx)
        if (resetWeek) week = currentWeekOf(semesterStart)
        DataHooks.afterTimetableChanged(ctx)
    }

    fun showImportError(error: Throwable) {
        ctx.feedback(Touch.Error)
        Toast.makeText(ctx, error.message ?: "课表保存失败", Toast.LENGTH_LONG).show()
    }

    fun refreshInPlace(supplement: Boolean = false) {
        if (refreshing) return
        refreshing = true
        supplementing = supplement
        refreshScope.launch {
            try {
                if (supplement) refreshTimetableInBackground(ctx, supplement = true) else onRefreshTimetable?.invoke()
                reloadSemester(resetWeek = false)
                ctx.feedback(Touch.Select)
                Toast.makeText(
                    ctx,
                    when {
                        captureMissing > 0 -> "已保存识别课程，仍有 ${captureMissing} 处待补"
                        supplement -> "补抓完成，已合并课程"
                        onRefreshTimetable == null -> "已刷新本地课表"
                        else -> "课表已刷新"
                    },
                    Toast.LENGTH_SHORT
                ).show()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                ctx.feedback(Touch.Error)
                Toast.makeText(ctx, error.message ?: "刷新失败，已保留原课表", Toast.LENGTH_LONG).show()
            } finally {
                refreshing = false
                supplementing = false
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bytes = runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()
        if (bytes == null || bytes.isEmpty()) {
            Toast.makeText(ctx, "读取失败，换个文件试试", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        val name = runCatching {
            ctx.contentResolver.query(uri, null, null, null, null)?.use { cur ->
                val idx = cur.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cur.moveToFirst()) cur.getString(idx) else null
            }
        }.getOrNull()

        val icsText = if (bytes.size < 8_000_000) String(bytes, Charsets.UTF_8) else ""
        if (icsText.contains("BEGIN:VCALENDAR", ignoreCase = true)) {
            runCatching { IcsStore.saveIcs(ctx, icsText) }.onSuccess {
                reloadSemester()
                Toast.makeText(ctx, "已导入 ${occurrences.size} 节课", Toast.LENGTH_SHORT).show()
            }.onFailure(::showImportError)
            return@rememberLauncherForActivityResult
        }

        runCatching { EduFileParser.parse(name, bytes).also { EduStore.save(ctx, it) } }
            .onSuccess { courses ->
                reloadSemester()
                Toast.makeText(ctx, "已导入 ${courses.size} 门课", Toast.LENGTH_SHORT).show()
            }
            .onFailure { e ->
                Toast.makeText(ctx, e.message ?: "导入失败", Toast.LENGTH_LONG).show()
            }
    }

    Column(Modifier.fillMaxSize()) {

        // —— 两个界面的切换条 ——
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PageTab("看课表", page == PAGE_GRID, Modifier.weight(1f)) {
                if (page == PAGE_LOGIN) onLoginFinished(false)
                page = PAGE_GRID
            }
            PageTab(
                "教务登录", page == PAGE_LOGIN, Modifier.weight(1f), enabled = !refreshing
            ) { page = PAGE_LOGIN }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                val current = semesterList?.let { (active, list) -> list.firstOrNull { it.id == active } }
                Text(current?.title ?: "当前学期", style = MaterialTheme.typography.titleSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("第一周周一：$semesterStart",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(
                enabled = !refreshing,
                onClick = {
                    runCatching { SemesterStore.entries(ctx) }.onSuccess {
                        semesterList = it
                        showSemesterManager = true
                    }.onFailure(::showImportError)
                }
            ) { Text("切换学期") }
        }

        if (page == PAGE_LOGIN) {
            EduImportScreen(
                modifier = Modifier.weight(1f).padding(bottom = bottomInset),
                onDismiss = { page = PAGE_GRID; onLoginFinished(false) },
                onImported = { capture ->
                    val merged = EduStore.saveCapture(ctx, capture)
                    reloadSemester(resetWeek = false)
                    page = PAGE_GRID
                    val message = if (capture.missing > 0)
                        "已保存 ${capture.courses.size} 条课程，仍有 ${capture.missing} 处待补；原课表保留"
                    else "已导入 ${merged.size} 条课程，课表与提醒已更新"
                    Toast.makeText(ctx, message, Toast.LENGTH_LONG).show()
                    onLoginFinished(true)
                }
            )
            return@Column
        }

        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {

            WeekRail(current = week.coerceIn(1, 25), onWeekChange = { if (week != it) ctx.feedback(Touch.Select); week = it })

            // 保持刷课表入口在当前页；低频操作移入更多菜单。
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = { refreshInPlace() }, enabled = !refreshing, contentPadding = PaddingValues(horizontal = 10.dp)) {
                    if (refreshing && !supplementing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (refreshing && !supplementing) "刷新中" else "刷新课表")
                }
                OutlinedButton(onClick = { refreshInPlace(supplement = true) }, enabled = !refreshing,
                    contentPadding = PaddingValues(horizontal = 10.dp)) {
                    Text(if (refreshing && supplementing) "补抓中" else "补抓课表", maxLines = 1)
                }
                TextButton(onClick = {
                    editingManual = null
                    initialManualDay = LocalDate.now().dayOfWeek.value
                    initialManualSection = "1-2"
                    manualEditorOpen = true
                }, enabled = !refreshing, contentPadding = PaddingValues(horizontal = 4.dp)) { Text("补课") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { showMore = !showMore }) {
                    Text(if (showMore) "收起 ▲" else "更多 ▼")
                }
            }

            if (captureMissing > 0) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("网页仍有 ${captureMissing} 处待补 · 原课表已保留",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = { showCaptureIssues = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text("查看漏抓")
                    }
                }
            }

            AnimatedVisibility(
                visible = showMore,
                enter = expandVertically(animationSpec = tween(MotionTiming.duration(240))) +
                        fadeIn(tween(MotionTiming.duration(240))),
                exit = shrinkVertically(animationSpec = tween(MotionTiming.duration(180))) +
                        fadeOut(tween(MotionTiming.duration(180)))
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OutlinedButton(onClick = { week = currentWeekOf(semesterStart); showMore = false }) { Text("回到本周") }
                    OutlinedButton(onClick = { showStartDialog = true }, enabled = !refreshing) { Text("改学期起始") }
                    OutlinedButton(onClick = { manualManagerOpen = true }, enabled = !refreshing) { Text("管理补课") }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                        enabled = !refreshing
                    ) { Text("导入文件") }
                    OutlinedButton(onClick = {
                        calPermLauncher.launch(
                            arrayOf(
                                android.Manifest.permission.READ_CALENDAR,
                                android.Manifest.permission.WRITE_CALENDAR
                            )
                        )
                    }, enabled = !refreshing) { Text("同步日历") }
                    OutlinedButton(onClick = {
                        val path = runCatching { CalendarExport.saveIcsToDownloads(ctx) }
                            .getOrDefault("保存失败")
                        Toast.makeText(ctx, "已导出到 $path", Toast.LENGTH_LONG).show()
                    }, enabled = !refreshing) { Text("导出 .ics") }
                    OutlinedButton(
                        onClick = { showClearConfirm = true },
                        enabled = !refreshing && EduStore.load(ctx).isNotEmpty()
                    ) { Text("清空") }
                }
            }

            val weekCourses = occurrences.filter { it.week == week }

            if (weekCourses.isEmpty()) {
                Text("本周暂无课程，点击空格可补录", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp))
            }
            WeekGrid(
                weekCourses = weekCourses,
                monday = semesterStart.plusWeeks((week - 1).toLong()),
                modifier = Modifier.fillMaxSize().padding(top = 4.dp),
                bottomInset = bottomInset,
                onAddCourse = { day, section ->
                    if (!refreshing) {
                        editingManual = null
                        initialManualDay = day
                        initialManualSection = section
                        manualEditorOpen = true
                    }
                }
            )
        }
    }

    if (showCaptureIssues) {
        CaptureIssuesDialog(captureMissing, captureIssues, onDismiss = { showCaptureIssues = false })
    }
    if (manualEditorOpen) {
        ManualCourseEditor(editingManual, initialManualDay, initialManualSection, week,
            onDismiss = { manualEditorOpen = false },
            onSave = { course ->
                runCatching { EduStore.saveManual(ctx, course, editingManual) }.onSuccess {
                    reloadSemester(resetWeek = false)
                    manualEditorOpen = false
                    Toast.makeText(ctx, "手动课程已保存", Toast.LENGTH_SHORT).show()
                }.onFailure(::showImportError)
            })
    }
    if (manualManagerOpen) {
        val manualRows = EduStore.load(ctx).filter { it.manual }
        AlertDialog(onDismissRequest = { manualManagerOpen = false },
            title = { Text("管理手动补课") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (manualRows.isEmpty()) Text("还没有手动补录的课程")
                    manualRows.forEach { course ->
                        Column {
                            Text(course.title, style = MaterialTheme.typography.titleSmall)
                            Text("${dayNames[course.day - 1]} · ${course.section} · 第 ${course.weeks.joinToString(",")} 周",
                                style = MaterialTheme.typography.bodySmall)
                            Row {
                                TextButton(onClick = {
                                    editingManual = course
                                    initialManualDay = course.day
                                    initialManualSection = course.section.removePrefix("第").removeSuffix("节")
                                    manualManagerOpen = false
                                    manualEditorOpen = true
                                }) { Text("编辑") }
                                TextButton(onClick = {
                                    runCatching { EduStore.removeManual(ctx, course) }.onSuccess {
                                        reloadSemester(resetWeek = false)
                                        manualManagerOpen = false
                                    }.onFailure(::showImportError)
                                }) { Text("删除") }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { manualManagerOpen = false }) { Text("完成") } })
    }

    val semesters = semesterList
    if (showSemesterManager && semesters != null) {
        SemesterManagerDialog(
            activeId = semesters.first,
            entries = semesters.second,
            onDismiss = { showSemesterManager = false },
            onChanged = { reloadSemester() }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空已存课表？") },
            text = { Text("只清空当前学期的教务课表，ICS 数据及账号密码保留。清空前会自动备份，其他学期不受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    runCatching { EduStore.clear(ctx) }.onSuccess {
                        reloadSemester(resetWeek = false)
                        showClearConfirm = false
                        Toast.makeText(ctx, "教务课表已清空，备份已保留", Toast.LENGTH_SHORT).show()
                    }.onFailure(::showImportError)
                }) { Text("清空") }
            },
            dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("取消") } }
        )
    }

    if (showStartDialog) {
        SemesterDialog(
            initial = semesterStart,
            onDismiss = { showStartDialog = false },
            onConfirm = { date ->
                runCatching { IcsStore.saveSemesterStart(ctx, date) }.onSuccess {
                    reloadSemester()
                    showStartDialog = false
                }.onFailure(::showImportError)
            }
        )
    }
}

@Composable
private fun CaptureIssuesDialog(missing: Int, issues: List<CourseCaptureIssue>, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("漏抓课程明细 · $missing 处") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("以下是最近一次最完整的网页读取中未能识别的项目，实际课程请以教务网页为准。",
                    style = MaterialTheme.typography.bodySmall)
                issues.forEachIndexed { index, issue ->
                    Text("${index + 1}. ${issue.title.ifBlank { "课程名未识别" }}", fontWeight = FontWeight.SemiBold)
                    Text(listOf(dayNames.getOrNull(issue.day - 1) ?: "星期未知",
                        issue.section.ifBlank { "节次未知" }, issue.weeks.takeIf { it.isNotBlank() }?.let { "周次 $it" } ?: "周次未知").joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall)
                    Text(issue.reason, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                }
                val unknown = (missing - issues.size).coerceAtLeast(0)
                if (unknown > 0) Text("还有 $unknown 处未保存明细，请重新刷新或补抓课表。", style = MaterialTheme.typography.bodySmall)
            }
        }, confirmButton = { TextButton(onClick = onDismiss) { Text("知道了") } })
}

@Composable
private fun ManualCourseEditor(
    existing: EduCourse?, initialDay: Int, initialSection: String, currentWeek: Int,
    onDismiss: () -> Unit, onSave: (EduCourse) -> Unit
) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var place by remember { mutableStateOf(existing?.place.orEmpty()) }
    var day by remember { mutableIntStateOf(initialDay.coerceIn(1, 7)) }
    var section by remember { mutableStateOf(initialSection) }
    var weeks by remember { mutableStateOf(existing?.weeks?.joinToString(",") ?: currentWeek.coerceIn(1, 25).toString()) }
    var openDay by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "补录课程" else "编辑补录课程") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("课程名称") }, singleLine = true)
                OutlinedTextField(place, { place = it }, label = { Text("教室（可选）") }, singleLine = true)
                Box {
                    OutlinedButton(onClick = { openDay = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(dayNames[day - 1] + " ▼")
                    }
                    DropdownMenu(expanded = openDay, onDismissRequest = { openDay = false }) {
                        dayNames.forEachIndexed { i, value ->
                            DropdownMenuItem(text = { Text(value) }, onClick = { day = i + 1; openDay = false })
                        }
                    }
                }
                OutlinedTextField(section, { section = it }, label = { Text("节次（如 3-4）") }, singleLine = true)
                OutlinedTextField(weeks, { weeks = it }, label = { Text("周次（如 1-16 或 1,3,5）") }, singleLine = true)
                Text("手动课程会随当前学期保存，教务刷新不会清除。", style = MaterialTheme.typography.bodySmall)
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = {
            runCatching {
                require(title.isNotBlank()) { "请输入课程名称" }
                val m = Regex("^(?:第)?(\\d{1,2})(?:[-~至](\\d{1,2}))?节?$").matchEntire(section.trim())
                    ?: error("请填写正确节次，例如 3-4")
                val lo = m.groupValues[1].toInt()
                val hi = m.groupValues[2].toIntOrNull() ?: lo
                require(lo in 1..13 && hi in lo..13) { "节次应在 1～13 之间" }
                require(weeks.isNotBlank() && weeks.all { it.isDigit() || it in "-~至，,、周单双第()（） " }) { "请填写有效周次" }
                require(Regex("\\d+").findAll(weeks).all { (it.value.toIntOrNull() ?: 0) in 1..30 }) { "周次应在 1～30 之间" }
                val parsed = EduStore.parseWeeks(weeks)
                require(parsed.isNotEmpty()) { "请输入有效周次" }
                val label = if (lo == hi) "第${lo}节" else "第${lo}-${hi}节"
                EduCourse(title.trim(), place.trim(), day, label, parsed, manual = true)
            }.onSuccess(onSave).onFailure { error = it.message ?: "请检查填写内容" }
        }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable
private fun PageTab(
    text: String, selected: Boolean, modifier: Modifier = Modifier,
    enabled: Boolean = true, onClick: () -> Unit
) {
    val ctx = LocalContext.current
    val pick = { ctx.feedback(Touch.Select); onClick() }
    if (selected) {
        Button(onClick = pick, modifier = modifier, enabled = enabled) { Text(text) }
    } else {
        OutlinedButton(onClick = pick, modifier = modifier, enabled = enabled) { Text(text) }
    }
}

/**
 * 周方格表。行 = 大节（1-2 / 3-4 / 5 / 6-7 / 8-9 / 10-12），列 = 周一到周日，
 * 左侧时间来自学校作息表（Bell），不是估算。
 */
@Composable
private fun WeekGrid(weekCourses: List<Occurrence>, monday: LocalDate, modifier: Modifier = Modifier,
    bottomInset: androidx.compose.ui.unit.Dp = 0.dp, onAddCourse: (Int, String) -> Unit = { _, _ -> }) {
    var picked by remember { mutableStateOf<Pair<Int, Int?>?>(null) }

    val withBlock = weekCourses.map { it to Bell.blockOfLabel(it.sectionLabel)?.no }
    val hasUnknown = withBlock.any { it.second == null }
    // 大节始终按作息表的 6 个大节铺满（1-2/3-4/5/6-7/8-9/10-12），
    // 不然某周只有一两门课时表格只剩一条，看着像「没课表」
    val rowKeys: List<Int?> = Bell.blocks().map { it.no } +
            if (hasUnknown) listOf(null) else emptyList()

    val byCell = weekCourses.groupBy { it.date.dayOfWeek.value to Bell.blockOfLabel(it.sectionLabel)?.no }
    val today = LocalDate.now()

    Column(modifier.campusSurface()) {
        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(vertical = 6.dp)) {
            Box(Modifier.width(42.dp))
            for (d in 1..7) {
                val date = monday.plusDays((d - 1).toLong())
                val isToday = date == today
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        dayShort[d - 1],
                        fontSize = 11.sp,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                        color = if (isToday) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "${date.monthValue}/${date.dayOfMonth}",
                        fontSize = 9.sp,
                        color = if (isToday) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = bottomInset)) {
            items(rowKeys) { key ->
                val block = key?.let { Bell.blocks().getOrNull(it - 1) }
                val count = (1..7).maxOf { d -> byCell[d to key].orEmpty().size }.coerceAtLeast(1)
                Row(Modifier.fillMaxWidth().height((64 * count).dp)) {
                    Box(Modifier.width(42.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                block?.span ?: "其他",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                            if (block != null) {
                                Text(
                                    block.startText,
                                    fontSize = 8.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    for (d in 1..7) {
                        val list = byCell[d to key].orEmpty().sortedBy { it.start }
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(1.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    if (list.isEmpty()) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.primaryContainer
                                )
                                .clickable(enabled = list.isNotEmpty() || block != null) {
                                    if (list.isNotEmpty()) picked = d to key
                                    else block?.let { onAddCourse(d, it.span) }
                                }
                                .padding(2.dp)
                        ) {
                            Column {
                                list.forEachIndexed { index, c ->
                                    if (index > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                                    Text(
                                        c.title,
                                        fontSize = 9.sp,
                                        lineHeight = 11.sp,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            }
        }
    }

    val p = picked
    if (p != null) {
        val list = byCell[p.first to p.second].orEmpty().sortedBy { it.start }
        val block = p.second?.let { Bell.blocks().getOrNull(it - 1) }
        AlertDialog(
            onDismissRequest = { picked = null },
            title = {
                Text(
                    dayNames[p.first - 1] + " · " +
                            (block?.let { "${it.name} ${it.span}节" } ?: "其他")
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    list.forEach { c ->
                        Column {
                            Text(c.title, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                listOfNotNull(
                                    c.location.takeIf { it.isNotBlank() },
                                    timeText(c),
                                    "第${c.week}周"
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    block?.let {
                        Text(
                            "作息：${it.startText}–${it.endText}（${it.sections.joinToString(",") { n -> "第${n}节" }}）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picked = null }) { Text("知道了") } }
        )
    }
}

/** 08:30–09:10 */
private fun timeText(c: Occurrence): String =
    "%02d:%02d–%02d:%02d".format(
        c.start.hour, c.start.minute, c.end.hour, c.end.minute
    )

@Composable
private fun WeekRail(current: Int, onWeekChange: (Int) -> Unit) {
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = { onWeekChange(if (current == 1) 25 else current - 1) },
            modifier = Modifier.width(88.dp).height(52.dp),
            shape = RoundedCornerShape(percent = 50),
            contentPadding = PaddingValues(horizontal = 6.dp)
        ) { Text("上一周", fontSize = 14.sp, maxLines = 1) }
        OutlinedButton(
            onClick = { pickerOpen = true },
            modifier = Modifier.weight(1f).height(52.dp)
        ) {
            AnimatedContent(
                targetState = current,
                transitionSpec = {
                    (fadeIn(tween(MotionTiming.duration(170))) +
                            slideInVertically(tween(MotionTiming.duration(190))) { it / 3 }) togetherWith
                            fadeOut(tween(MotionTiming.duration(130)))
                },
                label = "weekNumber"
            ) { week ->
                Text("第 $week 周", fontWeight = FontWeight.SemiBold)
            }
        }
        OutlinedButton(
            onClick = { onWeekChange(if (current == 25) 1 else current + 1) },
            modifier = Modifier.width(88.dp).height(52.dp),
            shape = RoundedCornerShape(percent = 50),
            contentPadding = PaddingValues(horizontal = 6.dp)
        ) { Text("下一周", fontSize = 14.sp, maxLines = 1) }
    }
    if (pickerOpen) {
        WeekPickerDialog(
            initialWeek = current,
            onDismiss = { pickerOpen = false },
            onConfirm = { selected ->
                onWeekChange(selected)
                pickerOpen = false
            }
        )
    }
}

@Composable
private fun WeekPickerDialog(
    initialWeek: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val ctx = LocalContext.current
    var selectedWeek by remember(initialWeek) { mutableIntStateOf(initialWeek) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择教学周") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "上下滚动，停在中间选择周次",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                WeekWheelPicker(selectedWeek) { if (selectedWeek != it) ctx.feedback(Touch.Select); selectedWeek = it }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(selectedWeek) }) { Text("确定") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun WeekWheelPicker(current: Int, onWeekChange: (Int) -> Unit) {
    val initialCenter = remember(current) { nearestVirtualWeekIndex(current, 1_000_000_000) }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = initialCenter - 2)
    val centerIndex by remember(state) {
        derivedStateOf {
            val layout = state.layoutInfo
            val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
            layout.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - center) }?.index
                ?: (state.firstVisibleItemIndex + 2)
        }
    }
    val snapFling = rememberSnapFlingBehavior(
        lazyListState = state,
        snapPosition = SnapPosition.Center
    )
    LaunchedEffect(current) {
        val targetCenter = nearestVirtualWeekIndex(current, centerIndex)
        val targetFirst = (targetCenter - 2).coerceAtLeast(0)
        if (targetCenter != centerIndex) {
            if (MotionTiming.animationsEnabled()) state.animateScrollToItem(targetFirst)
            else state.scrollToItem(targetFirst)
        }
    }
    LaunchedEffect(state, current) {
        var wasScrolling = false
        snapshotFlow { state.isScrollInProgress to centerIndex }
            .distinctUntilChanged()
            .collect { (scrolling, index) ->
                if (scrolling) {
                    wasScrolling = true
                } else if (wasScrolling) {
                    wasScrolling = false
                    val selectedWeek = index.mod(25) + 1
                    if (selectedWeek != current) onWeekChange(selectedWeek)
                }
            }
    }
    LazyColumn(
        state = state,
        flingBehavior = snapFling,
        modifier = Modifier.fillMaxWidth().height(220.dp).padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        items(Int.MAX_VALUE) { index ->
            val week = index.mod(25) + 1
            val distance = abs(index - centerIndex)
            val selected = distance == 0
            val alpha = when (distance) { 0 -> 1f; 1 -> 0.72f; else -> 0.42f }
            val scale by animateFloatAsState(
                targetValue = when (distance) { 0 -> 1.08f; 1 -> 0.96f; else -> 0.88f },
                animationSpec = if (MotionTiming.animationsEnabled())
                    spring(dampingRatio = 0.7f, stiffness = 360f)
                else tween(0),
                label = "weekWheelScale"
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clickable { onWeekChange(week) }
                    .graphicsLayer { this.alpha = alpha; scaleX = scale; scaleY = scale },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "第 $week 周",
                    style = if (selected) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                }
            }
    }
}

private fun nearestVirtualWeekIndex(week: Int, anchor: Int): Int {
    val offset = week.coerceIn(1, 25) - 1
    val lower = anchor - Math.floorMod(anchor - offset, 25)
    val upper = lower + 25
    return if (anchor - lower <= upper - anchor) lower else upper
}
@Composable
private fun SemesterDialog(initial: LocalDate, onDismiss: () -> Unit, onConfirm: (LocalDate) -> Unit) {
    var text by remember { mutableStateOf(initial.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("学期第 1 周的周一") },
        text = {
            Column {
                Text("格式：2026-09-07（必须是周一）", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val d = runCatching { LocalDate.parse(text.trim()) }.getOrNull()
                if (d != null && d.dayOfWeek.value == 1) onConfirm(d)
            }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

private fun currentWeekOf(start: LocalDate): Int {
    val days = ChronoUnit.DAYS.between(start, LocalDate.now())
    return if (days in 0L..174L) (days / 7).toInt() + 1 else 1
}


