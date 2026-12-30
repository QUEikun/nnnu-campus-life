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
import androidx.compose.material3.AlertDialog
import com.qzc.campuslife.ui.CampusButton as Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.qzc.campuslife.ui.CampusOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.qzc.campuslife.data.IcsStore
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private data class InfoNote(val id: Int, val title: String, val body: String)

private object InfoNotes {
    private const val KEY = "info_notes"

    fun load(ctx: Context): List<InfoNote> = runCatching {
        val raw = IcsStore.prefs(ctx).getString(KEY, "") ?: ""
        if (raw.isBlank()) return emptyList()
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            InfoNote(o.optInt("id"), o.optString("t"), o.optString("b"))
        }
    }.getOrDefault(emptyList())

    fun save(ctx: Context, items: List<InfoNote>) {
        val arr = JSONArray()
        items.forEach { n ->
            arr.put(JSONObject().apply { put("id", n.id); put("t", n.title); put("b", n.body) })
        }
        IcsStore.prefs(ctx).edit().putString(KEY, arr.toString()).apply()
    }
}

/** 公开常用网址（与 README / 考试页一致，不含任何校内内网地址） */
private val quickLinks = listOf(
    "教务系统" to "https://jw.nnnu.edu.cn/jsxsd/",
    "统一身份认证" to "https://sso.nnnu.edu.cn/",
    "中国教育考试网" to "https://www.neea.cn/",
    "四六级报名" to "https://cet-bm.neea.edu.cn/",
    "计算机等级考试" to "https://ncre-bm.neea.cn/",
    "普通话报名" to "https://bm.cltt.org/#/index"
)

/** 校历教学周 + 常用网址 + 本机速查备忘（v0.43 起，纯本地） */
@Composable
fun CampusInfoScreen() {
    val ctx = LocalContext.current
    val prefs = remember { IcsStore.prefs(ctx) }
    var semesterWeeks by remember { mutableIntStateOf(prefs.getInt("semester_weeks", 20)) }
    var notes by remember { mutableStateOf(InfoNotes.load(ctx)) }
    var showAdd by remember { mutableStateOf(false) }
    var editWeeks by remember { mutableStateOf(false) }

    val start = IcsStore.semesterStart(ctx)
    val today = LocalDate.now()
    val week = (ChronoUnit.DAYS.between(start, today) / 7).toInt() + 1
    val progress = (week.coerceAtLeast(0).toFloat() / semesterWeeks.coerceAtLeast(1)).coerceIn(0f, 1f)

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            CampusCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("教学周", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "本学期第 ${week.coerceAtLeast(1)} / $semesterWeeks 周",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
                    )
                    Text(
                        "第 1 周周一：$start · 学期起始日可在「课表 → 改学期起始」调整",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                        OutlinedButton(onClick = { editWeeks = true }) { Text("改学期周数") }
                        if (week > semesterWeeks) {
                            Text(
                                "已超出设定周数，可能是假期",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 10.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            CampusCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("常用网址", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    quickLinks.forEach { (name, url) ->
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            TextButton(onClick = { openLink(ctx, url) }) { Text("打开") }
                        }
                    }
                }
            }
        }

        item {
            CampusCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("本机速查", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "自己记点常用的：图书馆开放时间、校医院电话、办公室位置……只存手机本地。",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
                    )
                    Button(onClick = { showAdd = true }) { Text("记一条") }
                    notes.forEach { n ->
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                        Row {
                            Column(Modifier.weight(1f)) {
                                Text(n.title, style = MaterialTheme.typography.titleSmall)
                                Text(n.body, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))
                            }
                            TextButton(onClick = {
                                InfoNotes.save(ctx, notes.filter { it.id != n.id })
                                notes = InfoNotes.load(ctx)
                            }) { Text("删") }
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        var t by remember { mutableStateOf("") }
        var b by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("记一条速查") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = t, onValueChange = { t = it }, label = { Text("标题") }, singleLine = true)
                    OutlinedTextField(value = b, onValueChange = { b = it }, label = { Text("内容") }, minLines = 2)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (t.isBlank() && b.isBlank()) return@TextButton
                    InfoNotes.save(ctx, notes + InfoNote((System.currentTimeMillis() % 1_000_000_000).toInt(), t.trim(), b.trim()))
                    notes = InfoNotes.load(ctx)
                    showAdd = false
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("取消") } }
        )
    }

    if (editWeeks) {
        var text by remember { mutableStateOf(semesterWeeks.toString()) }
        AlertDialog(
            onDismissRequest = { editWeeks = false },
            title = { Text("本学期共几周") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val n = text.trim().toIntOrNull()
                    if (n != null && n in 1..30) {
                        prefs.edit().putInt("semester_weeks", n).apply()
                        semesterWeeks = n
                    }
                    editWeeks = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { editWeeks = false }) { Text("取消") } }
        )
    }
}

private fun openLink(ctx: Context, url: String) {
    val ok = runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
    if (!ok) Toast.makeText(ctx, "没有浏览器能打开这个链接", Toast.LENGTH_SHORT).show()
}
