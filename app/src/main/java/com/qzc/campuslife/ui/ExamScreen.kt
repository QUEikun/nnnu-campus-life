package com.qzc.campuslife.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.qzc.campuslife.ui.CampusButton as Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import com.qzc.campuslife.ui.CampusOutlinedButton as OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.qzc.campuslife.data.DataHooks
import com.qzc.campuslife.data.ExamItem
import com.qzc.campuslife.data.ExamStore

/**
 * 考试报名入口。报名、缴费都在官方系统里做，这里只负责「说清什么时候报」+「一键送到报名页」。
 * 时间写的是往年规律，具体以学校和报名系统的通知为准。
 */
private data class ExamEntry(
    val name: String,
    val window: String,
    val url: String,
    val action: String = "去报名"
)

private val examEntries = listOf(
    ExamEntry(
        "全国大学英语四六级（CET）",
        "上半年 3 月中下旬报名、6 月考试；下半年 9 月中下旬报名、12 月考试。本校考点的具体时间以教务处通知为准。",
        "https://cet-bm.neea.edu.cn/"
    ),
    ExamEntry(
        "全国计算机等级考试（NCRE）",
        "多数省份 6 月下旬到 7 月初报 9 月场，12 月底到次年 1 月初报 3 月场；广西具体开放时间以报名系统为准。",
        "https://ncre-bm.neea.cn/"
    ),
    ExamEntry(
        "普通话水平测试",
        "广西各测试站不定期开放，报满即止。系统里选「广西」，能看到本校的「南宁师范大学国家语言文字推广基地」测试站。",
        "https://bm.cltt.org/#/index"
    )
)

@Composable
fun ExamScreen(
    autoOpenLogin: Boolean = false,
    bottomInset: androidx.compose.ui.unit.Dp = 0.dp,
    onRefreshExams: (suspend () -> Unit)? = null,
    onLoginFinished: (Boolean) -> Unit = {}
) {
    val ctx = LocalContext.current
    var exams by remember { mutableStateOf(ExamStore.load(ctx)) }
    var showLogin by remember { mutableStateOf(autoOpenLogin) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun refreshExams() {
        if (refreshing) return
        val refresh = onRefreshExams
        if (refresh == null) {
            exams = ExamStore.load(ctx)
            Toast.makeText(ctx, "已刷新本地考试安排", Toast.LENGTH_SHORT).show()
            return
        }
        refreshing = true
        scope.launch {
            try {
                refresh()
                exams = ExamStore.load(ctx)
                onLoginFinished(true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                Toast.makeText(ctx, e.message ?: "教务刷新失败，已保留原考试安排", Toast.LENGTH_LONG).show()
            } finally {
                refreshing = false
            }
        }
    }

    if (showLogin) {
        EduExamScreen(
            modifier = Modifier.padding(bottom = bottomInset),
            onDismiss = { showLogin = false; onLoginFinished(false) },
            onImported = { list ->
                ExamStore.save(ctx, list)
                exams = list
                showLogin = false
                DataHooks.afterExamChanged(ctx)
                onLoginFinished(true)
            }
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 16.dp, bottom = 16.dp + bottomInset),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { LocalExamCard(exams, DataHooks.daysSince(ExamStore.lastUpdated(ctx)),
            refreshing = refreshing, onRefresh = ::refreshExams,
            onLogin = { showLogin = true }, onClear = {
                ExamStore.clear(ctx)
                exams = emptyList()
                DataHooks.afterExamChanged(ctx)
            }) }

        items(examEntries,key = { it.name }) { e ->
            CampusCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(e.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        e.window,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { openExam(ctx, e.url) }) { Text(e.action) }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = { openExam(ctx, "https://www.neea.cn/") },
                modifier = Modifier.fillMaxWidth()
            ) { Text("看中国教育考试网的最新公告") }
        }
        item {
            Text(
                "说明：报名、缴费、准考证都在官方系统里完成，App 只做入口和时间提醒；上面的时间是按往年规律写的，每年可能变，以学校和报名系统的通知为准。",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
            )
        }
    }

}

/** 校内考试安排：抓回来就存本地，之后不联网也能看 */
@Composable
private fun LocalExamCard(
    exams: List<ExamItem>,
    daysSinceSync: Long?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onLogin: () -> Unit,
    onClear: () -> Unit
) {
    val display = rememberExamDisplay(exams)
    val rows = display.rows
    CampusCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("校内考试安排", style = MaterialTheme.typography.titleMedium)
            Text(
                if (exams.isEmpty() && daysSinceSync == null) {
                    "未同步考试安排。首次请登录教务，登录后可直接刷新并离线查看。"
                } else {
                    val fresh = when (daysSinceSync) {
                        null -> "从未同步"
                        0L -> "今天同步"
                        else -> "$daysSinceSync 天前同步"
                    }
                    if (rows.isEmpty()) "近期无考试 · $fresh" else "共 ${rows.size} 场 · $fresh"
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)
            )

            if (rows.isNotEmpty()) {
                rows.forEachIndexed { idx, row ->
                    val e = row.item
                    if (idx > 0) HorizontalDivider(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                    Text(
                        e.name.ifBlank { "（未命名考试）" },
                        style = MaterialTheme.typography.titleSmall
                    )
                    val status = when {
                        row.inProgress(display.now) -> "进行中"
                        row.window == null -> "时间待确认"
                        else -> null
                    }
                    if (status != null) Text(status, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    val line = listOfNotNull(
                        e.time.takeIf { it.isNotBlank() },
                        e.place.takeIf { it.isNotBlank() },
                        e.seat.takeIf { it.isNotBlank() }?.let { "座位 $it" }
                    ).joinToString(" · ")
                    if (line.isNotBlank()) {
                        Text(
                            line,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRefresh, enabled = !refreshing) {
                    Text(if (refreshing) "同步中…" else "刷新考试")
                }
                TextButton(onClick = onLogin, enabled = !refreshing) { Text("教务登录") }
                if (exams.isNotEmpty()) {
                    TextButton(onClick = onClear, enabled = !refreshing) { Text("清空") }
                }
            }
        }
    }
}

private fun openExam(ctx: Context, url: String) {
    val ok = runCatching {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.isSuccess
    if (!ok) {
        runCatching {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("campuslife", url))
        }
        Toast.makeText(ctx, "没有浏览器，链接已复制，粘到别处打开", Toast.LENGTH_LONG).show()
    }
}
