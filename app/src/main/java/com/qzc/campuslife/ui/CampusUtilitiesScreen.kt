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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Campus addresses verified against NNNU's 2026 undergraduate admissions charter.
 * Nearby building names and routes are deliberately provided by the map provider,
 * rather than stored as unverified campus coordinates. */
private data class CampusLocation(val name: String, val address: String)

private val schoolCampuses = listOf(
    CampusLocation("明秀校区", "广西南宁市西乡塘区明秀东路175号"),
    CampusLocation("长堽校区", "广西南宁市兴宁区长堽路27-1号"),
    CampusLocation("五合校区", "广西南宁市青秀区合兴路3号"),
    CampusLocation("武鸣校区", "广西南宁市武鸣区新宁路508号"),
    CampusLocation("建政校区", "广西南宁市青秀区建政路37号")
)

private const val SCHOOL_CAMPUS_SOURCE = "https://zs.nnnu.edu.cn/info/1057/1291.htm"

/**
 * Documented AMap URI search API. This sends only the user-selected public campus
 * and search term when they tap a search button. No location permission or API key.
 */
private fun campusMapUri(campus: CampusLocation, query: String = ""): Uri {
    val keyword = listOf("南宁师范大学", campus.name, query.trim()).filter { it.isNotBlank() }.joinToString(" ")
    return Uri.Builder()
        .scheme("https")
        .authority("uri.amap.com")
        .path("search")
        .appendQueryParameter("keyword", keyword)
        .appendQueryParameter("city", "南宁")
        .appendQueryParameter("view", "map")
        .appendQueryParameter("callnative", "1")
        .build()
}

private fun openUtilityUri(context: Context, uri: Uri) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: android.content.ActivityNotFoundException) {
        Toast.makeText(context, "没有可打开此链接的应用", Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        Toast.makeText(context, "无法打开此链接", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun CampusMapScreen() {
    val context = LocalContext.current
    var campusName by rememberSaveable { mutableStateOf(schoolCampuses[0].name) }
    var query by rememberSaveable { mutableStateOf("") }
    val campus = schoolCampuses.firstOrNull { it.name == campusName } ?: schoolCampuses[0]
    val colors = MaterialTheme.colorScheme

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 16.dp)
    ) {
        item {
            CampusCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("校园位置", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text("选择所在校区，再查询教学楼、食堂、图书馆等地点。", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    Text("五个校区地址来自学校公开的招生章程。校内具体建筑位置由外部地图提供，校内道路请以实际指示为准。", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    TextButton(onClick = { openUtilityUri(context, Uri.parse(SCHOOL_CAMPUS_SOURCE)) }) { Text("查看学校地址来源") }
                }
            }
        }

        item {
            CampusCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("选择校区", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Column(Modifier.selectableGroup().fillMaxWidth()) {
                        schoolCampuses.forEachIndexed { index, location ->
                            if (index > 0) HorizontalDivider(color = colors.surfaceVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .selectable(
                                        selected = location.name == campusName,
                                        onClick = { campusName = location.name },
                                        role = Role.RadioButton
                                    ).padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = location.name == campusName, onClick = null)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(location.name, style = MaterialTheme.typography.titleSmall)
                                    Text(location.address, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    CampusButton(onClick = { openUtilityUri(context, campusMapUri(campus)) }, modifier = Modifier.fillMaxWidth()) {
                        Text("在地图中查看${campus.name}")
                    }
                }
            }
        }

        item {
            CampusCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("校内地点查找", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("搜索范围：南宁师范大学 ${campus.name}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("教学楼", "食堂", "图书馆").forEach { place ->
                            CampusOutlinedButton(
                                onClick = { openUtilityUri(context, campusMapUri(campus, place)) },
                                modifier = Modifier.weight(1f),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) { Text(place) }
                        }
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it.take(80) },
                        label = { Text("搜索其他地点") },
                        placeholder = { Text("例如：体育馆、某教学楼") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    CampusButton(
                        onClick = { openUtilityUri(context, campusMapUri(campus, query)) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = query.isNotBlank()
                    ) { Text("使用高德地图搜索") }
                    Text("搜索将在高德地图或浏览器中打开。本功能不申请定位权限。", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * Reserved campus service entry. No school electricity service URL or balance is
 * assumed. Integrate the verified public mini-program/website link here once supplied.
 */
@Composable
fun DormElectricityScreen() {
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 16.dp)
    ) {
        item {
            CampusCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("宿舍电费", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Text("待接入", style = MaterialTheme.typography.labelLarge, color = colors.primary)
                    Text("学校电费服务入口尚未配置。待确认官方小程序或网页链接后开放查询。", style = MaterialTheme.typography.bodyLarge)
                    HorizontalDivider(color = colors.surfaceVariant)
                    Text("剩余电量", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    Text("暂不可查询", style = MaterialTheme.typography.titleLarge, color = colors.onSurfaceVariant)
                    CampusButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                        Text("暂未开放")
                    }
                    Text("目前不会发送宿舍、账号或缴费信息，也不会展示模拟电量。", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}
