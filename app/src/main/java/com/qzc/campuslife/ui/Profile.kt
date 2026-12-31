package com.qzc.campuslife.ui

import android.app.NotificationManager
import android.content.Intent
import android.content.SharedPreferences
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.qzc.campuslife.BuildConfig
import com.qzc.campuslife.data.CampusNetAuth
import com.qzc.campuslife.data.IcsStore
import com.qzc.campuslife.data.clearEduSessionCookies
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun avatarId(prefs: SharedPreferences): String? {
    var id by remember { mutableStateOf(prefs.getString(AVATAR_KEY,null)) }
    DisposableEffect(prefs) {
        val listener=SharedPreferences.OnSharedPreferenceChangeListener { p,k -> if(k==AVATAR_KEY) id=p.getString(k,null) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        id=prefs.getString(AVATAR_KEY,null)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return id
}

@Composable
internal fun profileName(prefs: SharedPreferences): String {
    var name by remember(prefs) { mutableStateOf(displayName(prefs.getString(PROFILE_NAME_KEY, null))) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == PROFILE_NAME_KEY) name = displayName(p.getString(PROFILE_NAME_KEY, null))
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        name = displayName(prefs.getString(PROFILE_NAME_KEY, null))
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return name
}

@Composable
private fun SettingRow(title:String, detail:String, onClick:()->Unit) {
    Row(Modifier.fillMaxWidth().pressScale(onClick).heightIn(min=52.dp).padding(horizontal=16.dp,vertical=9.dp),
        verticalAlignment=Alignment.CenterVertically) {
        if(title=="设置图像") {
            androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(com.qzc.campuslife.R.drawable.profile_picture),
                null,Modifier.padding(end=12.dp).size(21.dp),tint=MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.weight(1f)) {
            Text(title,style=MaterialTheme.typography.titleSmall)
            if(detail.isNotBlank()) Text(detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("›",color=MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun Group(title:String,content:@Composable ColumnScope.()->Unit) {
    Column(verticalArrangement=Arrangement.spacedBy(7.dp)) {
        Text(title,Modifier.padding(start=6.dp),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
        CampusCard(Modifier.fillMaxWidth(),content)
    }
}

/** One accessibility switch target for both the row and its visible thumb. */
@Composable
private fun AppearanceSwitchRow(
    title: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier.fillMaxWidth().toggleable(
            value = checked,
            role = Role.Switch,
            onValueChange = onCheckedChange
        ).heightIn(min = 62.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
internal fun ProfileScreen(locked:Boolean,onLock:(Boolean)->Unit,refreshTick:Int,bottomInset:Dp=0.dp,scrollState:LazyListState=rememberLazyListState(),onOpen:(String)->Unit) {
    val ctx=LocalContext.current
    val prefs=remember { IcsStore.prefs(ctx) }
    val id=avatarId(prefs)
    val nickname = profileName(prefs)
    var nicknameDraft by rememberSaveable { mutableStateOf("") }
    val palette = LocalCampusPalette.current
    val globalGlass = LocalGlobalGlassEnabled.current
    val dockGlass = LocalDockGlassEnabled.current
    val smoothMode = rememberSmoothModeEnabled()
    val scope=rememberCoroutineScope()
    var enabled by remember { mutableStateOf(prefs.getBoolean(TOUCH_ENABLED,true)) }
    var level by remember { mutableIntStateOf(prefs.getInt(TOUCH_LEVEL,1).coerceIn(0,2)) }
    var account by remember(refreshTick) { mutableStateOf(decodeEduAccount(prefs.getString(KEY_USER,"").orEmpty())) }
    var dialog by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun editNickname() {
        nicknameDraft = prefs.getString(PROFILE_NAME_KEY, "").orEmpty()
        dialog = "昵称"
    }
    fun updateAvatar(job:()->Unit) {
        if(busy) return
        busy=true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { job() }
                ctx.feedback(Touch.Success)
            } catch(e: java.util.concurrent.CancellationException) { throw e }
            catch(e: Exception) {
                ctx.feedback(Touch.Error)
                Toast.makeText(ctx,"图像处理失败，请重试或选择其他图片",Toast.LENGTH_SHORT).show()
            } finally { busy=false }
        }
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if(uri!=null) updateAvatar { saveAvatar(ctx,uri) }
    }
    val notifyOn=remember(refreshTick) { ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled() }
    LazyColumn(state=scrollState,contentPadding=PaddingValues(start=16.dp,top=16.dp,end=16.dp,bottom=16.dp+bottomInset),verticalArrangement=Arrangement.spacedBy(15.dp)) {
        item("personal") {
            Row(Modifier.fillMaxWidth().campusSurface(primary=true).pressScale({ editNickname() }).padding(20.dp),verticalAlignment=Alignment.CenterVertically) {
                Avatar(id,Modifier.size(64.dp),nickname)
                Column(Modifier.weight(1f).padding(start=16.dp)) {
                    Text(nickname,style=MaterialTheme.typography.headlineSmall,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text("点击修改昵称 · 仅保存在本机",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item("smooth_mode") {
            AppearanceSwitchRow(
                title = "流畅模式",
                detail = if (smoothMode) "玻璃效果已关闭，保留胶囊移动与高刷新率" else "开启时关闭两种玻璃，关闭模式后不会自动恢复",
                checked = smoothMode,
                onCheckedChange = {
                    setSmoothMode(prefs, it)
                    ctx.feedback(Touch.Select)
                },
                modifier = Modifier.campusSurface()
            )
        }
        item("image") { Group("个人信息") {
            SettingRow("自定义昵称",nickname) { editNickname() }
            SettingRow("设置图像",if(busy) "正在处理图像…" else "从系统相册选择并居中裁剪") {
                if(!busy) picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            if(id!=null) SettingRow("清除头像","恢复称呼首字") { if(!busy) dialog="头像" }
        } }
        item("account") { Group("账号与登录") {
            SettingRow("教务登录",if(account.isBlank()) "本机尚未保存账号" else "已保存账号 · 尾号 "+account.takeLast(3)) { onOpen("timetable_login") }
            SettingRow("退出本机登录","清除已保存的教务凭据和教务网页会话") { dialog="账号" }
        } }
        item("reminders") { Group("提醒与触感") {
            SettingRow("系统通知",if(notifyOn) "已允许" else "已关闭") {
                ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,ctx.packageName))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                Text("操作震动",Modifier.weight(1f)); Switch(enabled,onCheckedChange={
                    enabled=it; prefs.edit().putBoolean(TOUCH_ENABLED,it).apply(); ctx.feedback(Touch.Select)
                })
            }
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                listOf("弱","中","强").forEachIndexed { i,label ->
                    FilterChip(level==i,{
                        level=i; prefs.edit().putInt(TOUCH_LEVEL,i).apply(); ctx.feedback(Touch.Select)
                    },{Text(label)},enabled=enabled)
                }
            }
        } }
        item("preview_feedback") {
            Group("触感测试") {
                SettingRow("试震", "按当前档位播放一次短震") {
                    when {
                        !enabled -> Toast.makeText(ctx, "请先打开操作震动", Toast.LENGTH_SHORT).show()
                        Settings.System.getInt(ctx.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 0 ->
                            Toast.makeText(ctx, "请在系统设置中打开触感反馈", Toast.LENGTH_SHORT).show()
                        else -> ctx.feedback(Touch.Preview)
                    }
                }
            }
        }
        item("reminder_options") { ReminderSettingsCard() }
        item("services") { Group("校园服务") {
            val auto=prefs.getBoolean(CampusNetAuth.KEY_AUTO,false)
            SettingRow("校园网设置",if(auto) "自动认证已开启" else "账号、自动认证与网关") { onOpen("netauth") }
            SettingRow("热水澡设置",if(hotWaterReady(ctx)) "已配置热水小程序" else "配置热水小程序") { onOpen("hotconf") }
        } }
        item("device") { Group("通用") {
            AppearanceSwitchRow(
                title = "全局液态玻璃",
                detail = "独立控制页面与卡片材质，不改变 Dock 设置",
                checked = globalGlass,
                onCheckedChange = {
                    setGlobalGlassEnabled(prefs, it)
                    ctx.feedback(Touch.Select)
                }
            )
            AppearanceSwitchRow(
                title = "Dock 栏液态玻璃",
                detail = "关闭后保留悬浮胶囊与移动动效，不再折射、模糊",
                checked = dockGlass,
                onCheckedChange = {
                    setDockGlassEnabled(prefs, it)
                    ctx.feedback(Touch.Select)
                }
            )
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                Text("应用锁",Modifier.weight(1f)); Switch(locked,onCheckedChange={ctx.feedback(Touch.Select);onLock(it)})
            }
            SettingRow("主题", palette.title) { dialog="主题" }
            SettingRow("关于","nnnu校园生活 · v"+BuildConfig.VERSION_NAME) { dialog="关于" }
            SettingRow("本机缓存","查看缓存管理说明") { dialog="缓存" }
            SettingRow("恢复外观与触感默认设置","默认头像、开启震动、中档强度") { if(!busy) dialog="默认设置" }
        } }
    }
    if (dialog == "昵称") {
        AlertDialog(
            onDismissRequest = { dialog = "" },
            title = { Text("自定义昵称") },
            text = {
                OutlinedTextField(
                    value = nicknameDraft,
                    onValueChange = { value ->
                        val clean = value.filterNot { it.isISOControl() }
                        if (clean.codePointCount(0, clean.length) <= PROFILE_NAME_LIMIT) nicknameDraft = clean
                    },
                    label = { Text("昵称") }, placeholder = { Text("同学") },
                    supportingText = { Text("最多 ${PROFILE_NAME_LIMIT} 个字符，留空恢复默认") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val value = nicknameDraft.trim()
                    val editor = prefs.edit()
                    if (value.isEmpty()) editor.remove(PROFILE_NAME_KEY) else editor.putString(PROFILE_NAME_KEY, value)
                    editor.apply()
                    ctx.feedback(Touch.Success)
                    dialog = ""
                }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("取消") } }
        )
    } else if (dialog == "主题") {
        CampusThemePicker { dialog = "" }
    } else if(dialog.isNotEmpty()) AlertDialog(onDismissRequest={ dialog="" },title={Text(when(dialog) {
        "头像"->"清除头像？";"账号"->"退出本机登录？";"默认设置"->"恢复外观与触感默认设置？";else->dialog
    })},text={Text(when(dialog) {
        "头像"->"删除本机头像文件，首页和个人页将显示称呼首字。"
        "账号"->"将清除本机保存的教务账号、密码和教务网页会话，不影响宿舍电费等其他服务。若学校统一认证仍登录，需在官方网页注销。"
        "默认设置"->"删除自选头像，恢复开启震动与中档强度。"
        "缓存"->"头像可在「清除头像」中删除。课表和考试安排可在各自的页面管理。"
        else->"nnnu校园生活  v"+BuildConfig.VERSION_NAME+"\n开发人员  人智院数据qzc"
    })}, confirmButton={TextButton(onClick={
        when(dialog) {
            "头像" -> updateAvatar { clearAvatar(ctx) }
            "默认设置" -> {
                prefs.edit().remove(TOUCH_ENABLED).remove(TOUCH_LEVEL).apply();enabled=true;level=1
                updateAvatar { clearAvatar(ctx) }
            }
            "账号" -> {
                clearEduSessionCookies(ctx)
                prefs.edit().remove(KEY_USER).remove(KEY_PASS).apply()
                account=""
                ctx.feedback(Touch.Success)
            }
        }
        dialog=""
    }) { Text("确定") }},dismissButton={TextButton(onClick={dialog=""}) { Text("关闭") }})
}

