package com.qzc.campuslife.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qzc.campuslife.data.Bell
import com.qzc.campuslife.data.EduFileParser
import com.qzc.campuslife.data.EduStore
import com.qzc.campuslife.data.IcsParser
import com.qzc.campuslife.data.IcsStore
import com.qzc.campuslife.data.Occurrence
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private val dayNames = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
private val dayShort = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/** 课表功能下的两个界面 */
private const val PAGE_GRID = "grid"
private const val PAGE_LOGIN = "login"

/**
 * 课表功能 = 「看课表」+「教务登录」两个界面。
 * 平时停在课表页；要抓课表就去登录页，登录成功自动回来并刷新。
 */
@Composable
fun TimetableScreen() {
    val ctx = LocalContext.current
    var semesterStart by remember { mutableStateOf(IcsStore.semesterStart(ctx)) }
    var week by remember { mutableIntStateOf(currentWeekOf(semesterStart)) }
    var showStartDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf(PAGE_GRID) }

    fun buildAll(start: LocalDate): List<Occurrence> =
        IcsParser.parse(IcsStore.loadIcs(ctx), start) + EduStore.occurrences(ctx, start)

    var occurrences by remember { mutableStateOf(buildAll(semesterStart)) }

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
            IcsStore.saveIcs(ctx, icsText)
            occurrences = buildAll(semesterStart)
            Toast.makeText(ctx, "已导入 ${occurrences.size} 节课", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }

        runCatching { EduFileParser.parse(name, bytes) }
            .onSuccess { courses ->
                EduStore.save(ctx, courses)
                occurrences = buildAll(semesterStart)
                week = currentWeekOf(semesterStart)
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
            PageTab("看课表", page == PAGE_GRID, Modifier.weight(1f)) { page = PAGE_GRID }
            PageTab(
                "教务登录", page == PAGE_LOGIN, Modifier.weight(1f)
            ) { page = PAGE_LOGIN }
        }

        if (page == PAGE_LOGIN) {
            EduImportScreen(
                modifier = Modifier.weight(1f),
                onDismiss = { page = PAGE_GRID },
                onImported = { courses ->
                    EduStore.save(ctx, courses)
                    occurrences = buildAll(semesterStart)
                    week = currentWeekOf(semesterStart)
                    page = PAGE_GRID
                    Toast.makeText(ctx, "已导入 ${courses.size} 门课，课表已更新", Toast.LENGTH_SHORT).show()
                }
            )
            return@Column
        }

        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Text(
                "学期第 1 周周一：$semesterStart",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = { if (week > 1) week-- }) { Text("上一周") }
                Text("第 $week 周", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { week++ }) { Text("下一周") }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { week = currentWeekOf(semesterStart) }) { Text("回到本周") }
                OutlinedButton(onClick = { showStartDialog = true }) { Text("改学期起始") }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) { Text("导入文件") }
            }

            val eduCount = EduStore.load(ctx).size
            val loginUser = IcsStore.prefs(ctx).getString(KEY_USER, "") ?: ""
            val weekCourses = occurrences.filter { it.week == week }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (eduCount == 0 && IcsStore.loadIcs(ctx).isBlank()) {
                        "还没课表数据：去「教务登录」抓一次，或用「导入文件」导入教务导出的表格"
                    } else {
                        "教务账号 ${loginUser.ifBlank { "未保存" }} · 已存 $eduCount 门课 · 本周 ${weekCourses.size} 节"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f).padding(top = 6.dp, bottom = 4.dp)
                )
                if (eduCount > 0) {
                    TextButton(onClick = { showClearConfirm = true }) {
                        Text("清空", fontSize = 12.sp)
                    }
                }
            }

            if (weekCourses.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(top = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("这一周没有课")
                    Text(
                        "去上面的「教务登录」页抓一次，或者回到「看课表」点「导入文件」",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            } else {
                WeekGrid(
                    weekCourses = weekCourses,
                    monday = semesterStart.plusWeeks((week - 1).toLong()),
                    modifier = Modifier.fillMaxSize().padding(top = 4.dp)
                )
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("清空已存课表？") },
            text = { Text("只删本机存的课表数据，账号密码保留。清完可以去「教务登录」重抓一次。") },
            confirmButton = {
                TextButton(onClick = {
                    EduStore.clear(ctx)
                    occurrences = buildAll(semesterStart)
                    showClearConfirm = false
                    Toast.makeText(ctx, "课表已清空", Toast.LENGTH_SHORT).show()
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
                semesterStart = date
                IcsStore.saveSemesterStart(ctx, date)
                occurrences = buildAll(date)
                week = currentWeekOf(date)
                showStartDialog = false
            }
        )
    }
}

@Composable
private fun PageTab(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (selected) {
        Button(onClick = onClick, modifier = modifier) { Text(text) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) { Text(text) }
    }
}

/**
 * 周方格表。行 = 大节（1-2 / 3-4 / 5 / 6-7 / 8-9 / 10-12），列 = 周一到周日，
 * 左侧时间来自学校作息表（Bell），不是估算。
 */
@Composable
private fun WeekGrid(weekCourses: List<Occurrence>, monday: LocalDate, modifier: Modifier = Modifier) {
    var picked by remember { mutableStateOf<Pair<Int, Int?>?>(null) }

    val withBlock = weekCourses.map { it to Bell.blockOfLabel(it.sectionLabel)?.no }
    val hasUnknown = withBlock.any { it.second == null }
    // 大节始终按作息表的 6 个大节铺满（1-2/3-4/5/6-7/8-9/10-12），
    // 不然某周只有一两门课时表格只剩一条，看着像「没课表」
    val rowKeys: List<Int?> = Bell.blocks().map { it.no } +
            if (hasUnknown) listOf(null) else emptyList()

    val byCell = weekCourses.groupBy { it.date.dayOfWeek.value to Bell.blockOfLabel(it.sectionLabel)?.no }
    val today = LocalDate.now()

    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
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

        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            items(rowKeys) { key ->
                val block = key?.let { Bell.blocks().getOrNull(it - 1) }
                Row(Modifier.fillMaxWidth().height(64.dp)) {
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
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (list.isEmpty()) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.primaryContainer
                                )
                                .clickable(enabled = list.isNotEmpty()) { picked = d to key }
                                .padding(2.dp)
                        ) {
                            Column {
                                list.take(1).forEach { c ->
                                    Text(
                                        c.title,
                                        fontSize = 9.sp,
                                        lineHeight = 11.sp,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                if (list.size > 1) {
                                    Text(
                                        "+${list.size - 1}",
                                        fontSize = 8.sp,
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
private fun SemesterDialog(initial: LocalDate, onDismiss: () -> Unit, onConfirm: (LocalDate) -> Unit) {
    var text by remember { mutableStateOf(initial.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("学期第 1 周的周一") },
        text = {
            Column {
                Text("格式：2026-09-07", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val d = runCatching { LocalDate.parse(text.trim()) }.getOrNull()
                if (d != null) onConfirm(d)
            }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

private fun currentWeekOf(start: LocalDate): Int {
    val days = ChronoUnit.DAYS.between(start, LocalDate.now())
    return (days / 7).toInt() + 1
}
