# AI 交接文档 · nnnu校园生活（CampusLife）

> 写给下一个接手改代码的 AI（或人）。把这份读完，再看 `README.md`（对外介绍）和 `设计说明.md`（每个版本为什么这么改的历史台账）。
> 目标：让你在不动手试错的前提下知道**代码在哪、状态存在哪、哪些坑已经踩过、改一处要连带改哪几处**。

当前版本：**v0.46**（`versionCode = 46`，`versionName = "0.46"`），构建与 JVM 单测通过、真机验证通过。

---

## 1. 一句话定位

一个人的 Android 校园聚合 App：**单 Activity + 一个 `when(route)` 路由 + SharedPreferences 当数据库 + 零后端**。
包名 `com.qzc.campuslife`，Kotlin + Jetpack Compose（Material 3），minSdk 26 / targetSdk 35 / compileSdk 35，AGP 8.7.3、Kotlin 2.0.21、Gradle 8.9。

功能：课表（周方格）、校内考试、校园网认证、取件码、热水澡（云闪付小程序）、微信/支付宝付款码、6 个桌面小部件、长按桌面图标直达、可选的应用锁；v0.43 新增本地提醒、课表导出系统日历/.ics、同步时间戳与一键刷新、取件码本机备忘、校历与速查、Keystore 凭据加密；v0.44 新增「两个都刷新」串行刷新、Hero 大卡直达课表与倒计时、多选提醒时间列表（默认全关）；v0.45 新增课表「更多」折叠与周数选择、提醒卡片展开与一键取消、应用锁默认关、重进刷新、语录与动效、自适应图标三层；v0.46 把刷新弹窗三选项收成一列、周数选择换成 iOS 时钟式滚轮。

---

## 2. 快速上手

### 构建（Windows，本机已验证的写法）

```powershell
$env:JAVA_HOME="C:\Users\que\jdk21"; $env:Path="$env:JAVA_HOME\bin;$env:Path"
& "C:\Users\que\gradle-8.9\bin\gradle.bat" -p "<工程根>" :app:assembleDebug --console=plain
# 产物：app\build\outputs\apk\debug\app-debug.apk
```

- 工程里有 `gradlew`，但国内网络访问不到 `services.gradle.org`；重新生成 wrapper 必须加 `--no-validate-url`。
- `local.properties`（`sdk.dir`）不入库，clone 下来要自己建或让 Studio 生成。
- 改了代码**必须同时升 `app/build.gradle.kts` 的 `versionCode`**，否则覆盖安装会被系统判为降级而失败。

### 装机 + 看效果（真机，唯一可信的验证方式）

```powershell
$adb="C:\Users\que\AppData\Local\Android\Sdk\platform-tools\adb.exe"
& $adb devices
& $adb shell am force-stop com.qzc.campuslife
& $adb install -r app\build\outputs\apk\debug\app-debug.apk
& $adb shell am start -n com.qzc.campuslife/.MainActivity
& $adb shell screencap -p /sdcard/s.png; & $adb pull /sdcard/s.png .\s.png
```

- 真机：Redmi 25060RK16C（`MNAASOZ5PR9TNNBY`），1280×2772 / density 520，HyperOS。
- **不要用 MuMu / 模拟器验证**（用户明确禁止；`emulator-5554` 就是 MuMu）。模拟器里无障碍、快捷方式、WebView 行为都和真机不一致。
- 装完首次启动前有锁屏的话，`am start` 可能被丢弃（`mCurrentFocus` 还在 launcher），再调一次 `am start` 即可。

### 定位控件坐标（别眼估）

```powershell
& $adb shell uiautomator dump /sdcard/ui.xml
& $adb pull /sdcard/ui.xml .\ui.xml
# 然后从 ui.xml 里按 text="..." 找 bounds="[l,t][r,b]"，中心点 = ((l+r)/2, (t+b)/2)
```

Compose 的 `Text` / `OutlinedTextField` / 按钮都会出现在 dump 里。**布局滚动或键盘弹出后坐标会变，每次点之前重新 dump。**

### 看 App 内部状态（debug 包可用 `run-as`）

```powershell
& $adb shell "run-as com.qzc.campuslife cat shared_prefs/campus.xml"
& $adb shell "run-as com.qzc.campuslife grep -o 'hw_[a-z_]*' shared_prefs/campus.xml"
```

写 prefs 也走这条路（`Get-Content x.xml -Raw | & $adb shell "run-as com.qzc.campuslife sh -c 'cat > shared_prefs/campus.xml'"`）。
注意两点：① 写之前先 `am force-stop`，否则活着的进程会用它内存里的旧 map 把你写的内容盖回去；② 写之前先 `cp` 一份备份，写坏了课表就没了。

### 校验 APK 是新的

```powershell
& "C:\Users\que\AppData\Local\Android\Sdk\build-tools\36.0.0\aapt2.exe" dump badging app-debug.apk | Select-String "versionCode|application-label"
Get-FileHash app-debug.apk -Algorithm MD5
```

---

## 3. 硬约束（不要做的事）

1. **不许把某所学校的真实参数写进代码或文档**：门户 IP、校园 WiFi 名、统一身份认证密码、学号、云闪付小程序的 `encryptAppId`/`partnerId`/`toLink`/分享链接。仓库是公开的，这些东西一律走「使用者本地配置 + 占位符」。见第 12 节。
2. **不要为了"能跑"加回硬编码兜底**（例如 `?: "http://192.168.x.x"`）——那正是 v0.41 / v0.42 专门删掉的东西。
3. **不要用模拟器验证**；不要声称"应该能用"——用户只认截图/`dumpsys`/HTTP 状态码这类证据。
4. **不要动长按快捷方式的静态 `shortcuts.xml`**：静态项和动态项同 id 会抛 `IllegalArgumentException: Manifest shortcut ID=xxx may not be manipulated via APIs`。已删除，只保留运行时 `setDynamicShortcuts`。
5. **不要用 `resolveActivity` / `getLaunchIntentForPackage` 当跳转门禁**（Android 11+ 包可见性会误报）；直接 `startActivity` 包 try/catch，失败换下一条候选。

---

## 4. 目录与文件职责

```
app/src/main/java/com/qzc/campuslife/
├── MainActivity.kt          313  Activity 本体：主题、Brand 配色、应用锁 LockGate、
│                                动态快捷方式 pushShortcuts + 渐变圆底 emoji 图标、网络监听 registerNetWatch、
│                                refreshTick 回前台刷新、ensureLockDefault 一次性关应用锁
├── data/                    纯 Kotlin 逻辑，不依赖 Compose
│   ├── BellSchedule.kt       // 作息表：13 小节 / 7 大节，节次标签 ↔ 时间换算（区间展开）
│   ├── CampusNetAuth.kt      // 校园网：probe / discoverPortal / login / autoAuthOnce（去抖/单飞/退避）
│   ├── EduCourses.kt         // 课表模型 EduCourse、转 Occurrence、EduStore（edu_json + 同步时间戳）
│   ├── EduFileParser.kt      // 教务导出文件（HTML/xls 表格）→ EduCourse
│   ├── ExamStore.kt          // ExamItem 与 exam_json 读写 + 同步时间戳
│   ├── IcsParser.kt          // IcsStore.prefs(ctx)（全 App 唯一的 SharedPreferences 入口，name = "campus"）
│   ├── SecretBox.kt          // Android Keystore AES-GCM 凭据加密 + 旧异或格式迁移
│   ├── WebScripts.kt         // 6 段注入 JS 常量集中存放（MOBILE_CSS/DETECT/CAS_AUTOFILL/GRAB/GRAB_EXAM/PORTAL_FILL）
│   ├── ReminderCenter.kt     // 本地通知与闹钟调度 + 多选提醒时间 + cancelEverything 一键取消 + 两个 Receiver
│   ├── Countdown.kt          // 距下一节课 / 距考试的口语化倒计时（纯 JVM）
│   ├── CalendarExport.kt     // 课表写入系统日历 / 标准 .ics（稳定 UID）
│   ├── ParcelMemoStore.kt    // 手动取件码备忘与到期提醒
│   └── DataHooks.kt          // 数据变更后的提醒重排 + 小部件刷新
├── ui/
│   ├── CampusApp.kt          // 路由转场、Hero 情境卡与倒计时、刷新联动、可展开提醒卡、鸡汤语录、自定义常用、取件码与备忘
│   ├── Motion.kt             // appearIn / pressScale / pressScaleCombined / heroGradient 动效工具
│   ├── WheelPicker.kt        // 仿 iOS 时钟的滚轮选择器（吸附/高亮/渐隐）
│   ├── EduImportScreen.kt    // 教务 WebView 登录（三态）+ CAS 自动填表 + 抓课表（JS 在 WebScripts）
│   ├── EduExamScreen.kt      // 同一套登录壳抓考试
│   ├── TimetableScreen.kt    // 周方格课表、教学周滚轮弹窗、「更多」折叠（导入/同步日历/导出 .ics）
│   ├── ExamScreen.kt         // 考试入口列表（校内考试 + 等级考试）
│   ├── NetAuthScreen.kt      // 校园网页面：状态卡、一键认证、认证页 WebView
│   ├── HotWaterScreen.kt     // 云闪付热水小程序：hw_* 配置读写、分享链接解析
│   ├── CampusInfoScreen.kt   // 教学周 / 常用网址 / 本机速查
│   └── PayCode.kt            // 支付宝付款码深链、微信付款码资源
└── widget/Widgets.kt         // 6 个独立小部件 Provider + PendingIntent 路由
```

资源侧：`res/layout/widget_*.xml`（6 套 RemoteViews 布局）、`res/xml/widget_*.xml`（各自 AppWidgetProviderInfo）、`res/drawable/wg_*`（小部件专用形状/图标）、`mipmap-anydpi-v26/ic_launcher*.xml`（adaptive icon 三层：background / foreground / monochrome 指向 `drawable/ic_launcher_*` 矢量图）、`mipmap-*/ic_launcher*.png`（旧版位图，仅作兜底）。

---

## 5. 运行时骨架

```
MainActivity.onCreate
  ├─ quickAction = intent.getStringExtra("do")        ← 快捷方式/小部件带进来的动作
  ├─ pushShortcuts()                                  ← 每次启动/回来都重推一遍
  ├─ registerNetWatch()                               ← 网络变化时后台试自动认证
  ├─ onResume / onNewIntent: refreshTick++             ← 回前台或重新打开就重读数据
  └─ setContent { CampusTheme { CampusApp(quickAction, refreshTick, onQuickActionConsumed) } }

CampusApp(quickAction, refreshTick)
  ├─ 整窗渐变背景 appBackgroundBrush()（含状态栏/导航条区域）
  ├─ windowInsetsPadding(WindowInsets.safeDrawing)    ← 内容让开刘海和手势条
  ├─ LaunchedEffect(refreshTick) { CampusWidgets.refreshAll / ReminderCenter.reschedule }
  ├─ LockGate(lock_enabled) { ... }                   ← 默认 false：先过系统锁屏密码（可选）
  ├─ LaunchedEffect(quickAction) { when(act) { ... } } ← "hot"/"alipay"/"parcel"/"timetable"/"exam"/"netauth"
  └─ when (route) {
        "home"     -> HomeScreen(...)
        "parcel"   -> FeaturePage("快递取件码") { ParcelScreen(...) }
        "timetable"-> FeaturePage("课表") { TimetableScreen() }
        "exam"     -> FeaturePage("考试报名") { ExamScreen() }
        "netauth"  -> FeaturePage("校园网") { NetAuthScreen() }
        "info"     -> FeaturePage("校历与速查") { CampusInfoScreen() }
        "timetable_login" -> FeaturePage("课表") { TimetableScreen(autoOpenLogin = true) }
        "exam_login"      -> FeaturePage("考试报名") { ExamScreen(autoOpenLogin = true) }
        "hotconf"  -> FeaturePage("热水小程序") { HotWaterConfigScreen() }
        "wxpay"    -> FeaturePage("微信收款码") { WechatPayScreen() }
     }
```

- 路由就是 `rememberSaveable { mutableStateOf("home") }` 一个字符串，`BackHandler` 把非 home 的返回收成回首页。
- **新增一个功能页 = 在 `when(route)` 加一个分支 + 在 `allFeatures` 加一条**（见第 11 节）。
- 功能页统一用 `FeaturePage(title, onBack) { ... }` 包一层：圆形返回键 + 标题 + 渐变背景。

---

## 6. 本地存储（SharedPreferences `campus`）

`IcsStore.prefs(ctx)` 是唯一入口。键表：

| 键 | 类型 | 谁写 | 含义 |
| --- | --- | --- | --- |
| `semester_start` | String `yyyy-MM-dd` | 课表页 SemesterDialog | 学期第 1 周周一，周次全靠它算（错了整张表错一周） |
| `edu_login_mode` | String `cas`/`jw`/`wx` | 教务页 | 上次用的登录方式 |
| `edu_user` / `edu_pass` | String | 教务页 | 教务账号；密码 XOR+Base64（盐 `campuslife-2026`，`encodePass`/`decodePass`） |
| `edu_json` | String(JSON array) | `EduStore.save` | 课表：`{t,p,d,s,w:[周次]}` |
| `edu_updated_at` / `exam_updated_at` / `ics_updated_at` | Long | 各 Store | 上次同步时间（毫秒），首页与课表页显示新鲜度 |
| `exam_json` | String(JSON array) | `ExamStore` | 校内考试 |
| `net_user` / `net_pass` | String | 校园网页 | 校园网账号（密码同样编码） |
| `net_auto` | Boolean | 校园网页 | 是否允许后台自动认证 |
| `net_gateways` | String | 校园网页 | 使用者自填认证网关，可空；英文/中文逗号/空格/换行分隔，只收 `http(s)://` |
| `home_quick` | String `a,b,c` | 首页自定义 | 常用卡的 route 顺序 |
| `home_hidden` | String `a,b` | 首页自定义 | 「一点就走」里被收起来的 route |
| `lock_enabled` | Boolean | 首页 | 应用锁开关（v0.45 起默认 false） |
| `lock_default_v45` | Boolean | `MainActivity` | 一次性迁移标记，避免覆盖用户后续选择 |
| `hw_share_url` | String | 热水配置页 | 云闪付小程序分享链接 |
| `hw_appid` / `hw_partner` / `hw_tolink` / `hw_scenario` | String | 热水配置页 | 从分享链接解析出来的三项（+ scenarioId，默认 1006） |
| `remind_class` / `remind_exam` / `remind_net` | Boolean | 首页提醒卡 | 本地提醒总开关（v0.44 起默认 false；`ensureDefaults` 一次性迁移并清空旧闹钟） |
| `remind_before_mins` | String(JSON array) | 首页提醒卡 | 课前提示时间多选列表（5/10/15/20/30 分钟，默认 `[]`） |
| `remind_exam_days` | String(JSON array) | 首页提醒卡 | 考试提示时间多选列表（3/1/0 天，默认 `[]`） |
| `remind_defaults_v44` | Boolean | `ReminderCenter` | 一次性迁移标记，避免覆盖用户后续选择 |
| `remind_alarm_ids` | String(JSON array) | `ReminderCenter` | 已排闹钟 requestCode，重排时先全部取消 |
| `remind_net_notify_at` | Long | `ReminderCenter` | 校园网通知限频时间戳（30 分钟） |
| `parcel_memos` | String(JSON array) | `ParcelMemoStore` | 手动抄记的取件码/柜号/到期日 |
| `info_notes` | String(JSON array) | `CampusInfoScreen` | 本机速查备忘 |
| `semester_weeks` | Int | `CampusInfoScreen` | 学期总周数（默认 20，仅用于教学周进度） |

约定：**新增状态一律加在这里，不引入数据库、不引入 DataStore、不加后端**。JSON 就用 `org.json`，不引 Gson/Moshi；密码经 `SecretBox`（Keystore AES-GCM，`v2:` 前缀）后再入库。

---

## 7. 各功能实现要点

### 7.1 课表（周方格）

- 数据两段：`EduCourse(title, place, day, section="第1-2节", weeks)` → `toOccurrences(semesterStart)` 展开成每一节课的具体日期时间。
- 节次 ↔ 时间靠 `Bell`：13 小节、7 大节（1-2 / 3-4 / 5 / 6-7 / 8-9 / 10-12 / 13）。**第 13 节（21:40–22:20）是按 12 节顺延推的，未与学校真实作息核对**。
- 抓取：`EduImportScreen` 里 WebView 打开教务系统，注入 `GRAB_JS` 把页面扒成 JSON，`EduStore.parseExtracted` 解析。三类页面：
  - 教务直登（账号密码已存，只输 4 位验证码）；
  - 统一身份认证（锐捷新版 CAS，`sso.*`）——全自动填表 + 提交，见 7.2；
  - 企业微信（只作兜底出口）。
- 解析要点：该校 WebView `innerText` **没有换行**，必须把 `innerHTML` 的 `<br>` 换回 `\n`；强智的课程格子走「详情驱动」解析（点格子看详情拿全部字段），不要靠列宽猜。
- 已知验收基线：84 门课、第 16 周 17 节。

### 7.2 统一身份认证（CAS）为什么这么做

- 页面 `html,body{height:100%}` 在 MIUI WebView 里会算成 0 高度 → 整页白屏（只有校徽）。**解法：注入 style 钉死 `html,body{height:<innerHeight>px!important}`**，不需要换 UA、不需要桌面模式。
- 填表必须用**原生 value setter + `dispatch input` 事件**（Angular 不认直接改 `.value`），按钮的 `disabled` 类消失后再 `btn.click()`。
- 成功后 CAS 自己 302 回教务系统，中间会过 `Logon.do?method=logout`、`sso/logout` 两跳，**那是握手不是失败**；判定标准是「落到非 `sso.jsp` 的教务页」。
- 课表页和考试页共用同一份 `CAS_AUTOFILL_JS`（在 `EduImportScreen.kt`）。

### 7.3 校园网认证

- `probe(ctx)`：通过 `ConnectivityManager.allNetworks` 找 `TRANSPORT_WIFI` 的 `Network`，用 `Network.openConnection()` 把探测**绑死在 Wi-Fi 上**（手机开着 5G 时否则永远"能上网"）。判定 `online = onWifi && httpsOk`，https 探 `https://www.baidu.com/` 200..399（选 HTTPS 是因为被门户劫持时必然证书错，不会被假 200 骗）。
- `discoverPortal(ctx)`：请求 `http://connect.rom.miui.com/generate_204`，不跟随跳转，取 `Location` → 绝对化 → **只认内网地址**（`isIntranet`：10/172.16-31/192.168/127）。不这么限就会在已认证时把 `baidu` 的 http→302→https 当成门户，打开认证页变成百度。
- `login()`：先试 Dr.COM `/eportal/portal/login`（native 接口在部分学校会返回「Radius认证失败」，因为缺 MAC 等参数），再试 ePortal 表单，最后通用 `<form>` 自动填。
- 实际能稳的路径：`NetAuthScreen` 内嵌门户 WebView + `PORTAL_FILL_JS` 填表点登录（有一次页面闪烁）。**native 参数至今没补齐**（抓包 `files/portal_submit.txt` 一直没产出）。
- 所有"认证/打开认证页"按钮都必须**先 probe**：已联网就直接告诉用户「现在能上外网，不用再认证」，别打开公网页面空跑。

### 7.4 热水澡（云闪付小程序）

- 正确落地是 `upwallet://applet?encryptAppId=…&toLink=…&partnerId=…&scenarioId=1006`；`upwallet://native/webview?url=…` 只会停在云闪付首页。
- 参数**不写在代码里**：`hw_*` 从 prefs 读；首次点「热水澡」→ `hotconf` 配置页 → 粘云闪付「分享小程序」链接 → `parseHotWaterShare` 解 `params=`（Base64 URL_SAFE）拿 JSON 里的 `encryptAppId`/`partnerId`/`toLink`（`toLink` 还要再 `Uri.decode` 一层）。
- 三项不全时不弹小程序，只 toast 提示去配置页。实测成功落点：`com.unionpay/.liteapp.app.UPLiteAppActivity1`。

### 7.5 取件码 / 付款码

- `parcelEntries` 描述各家（菜鸟/丰巢/拼多多/京东）：首选 App 深链 → 支付宝小程序 → 微信（复制名字）→ 网页，逐级降级；`openParcel` / `openMiniFlow` / `launchFirstAvailable` 是这套降级的实现。
- 微信付款码做不到一步出码（微信没有公开深链），只能拉起微信。

### 7.6 桌面小部件 / 长按快捷方式

- 6 个独立 Provider（热水/取件码/支付宝/微信/课表/考试），每个都有自己的 `widget_*.xml` 布局；点击统一走 `pendingAction(ctx, action, code)` → `ACTION_VIEW` + `MainActivity` + `extra "do"`。
- `pushShortcuts()`：`ShortcutManagerCompat.setDynamicShortcuts` **整体提交**（不是逐条 add），数量取 `getMaxShortcutCountPerActivity()`（本机 5，MIUI 只展示 4），顺序优先 `home_quick` 里用户选的；`isRateLimitingActive()` 时直接跳过。图标是 `emojiIcon(emoji)` 现场画的紫色渐变圆角底 + 白细边 + emoji 位图（108dp×density，HashMap 缓存）。
- `onCreate` / `onNewIntent` / `onResume` 都要重推，否则改完常用顺序后长按菜单不变。

### 7.7 应用锁

`LockGate(enabled)` 用 `KeyguardManager.createConfirmDeviceCredentialIntent`，回前台（`LifecycleEventObserver` ON_START）重新验证；`lock_enabled` 默认 false 直接放行，`ensureLockDefault()` 首次升 v0.45 时把旧值关掉（之后不覆盖）。

---

## 8. 界面规范

- 品牌色：浅色 `#5B4BE0`（`BrandLight`）、深色另有一套（`BrandDark`），都在 `MainActivity.kt`。
- **整窗连续渐变**：背景画在最外层（连状态栏区域一起），内容再 `windowInsetsPadding(WindowInsets.safeDrawing)`。不要给顶部单独铺一块不同色的 header，否则状态栏下面会出现一道"大摆边"色差。
- 首页顶部 26dp 渐隐遮罩，滚动手感用。
- 常用卡拖动排序：`QuickEditDialog` 里用 `DragHandle` + `detectDragGestures`，`rowPx = 40.dp.toPx()`，拖动时 `zIndex(1f)` + `graphicsLayer{translationY}`，`to = (from + dragDy/rowPx).roundToInt()` 算落点。**用户明确要拖动把手，不要改回 ↑↓ 按钮。**
- 文案全中文、口语化，标题短。
- 动效：`ui/Motion.kt` 提供 `appearIn`（列表错峰淡入上浮）、`pressScale`/`pressScaleCombined`（按压缩放，关掉默认水波纹）、`heroGradient`（7 秒呼吸渐变）；`CampusApp` 用 `AnimatedContent` 做切页转场、语录用 `AnimatedContent` 淡入淡出、提醒卡与「更多」用 `AnimatedVisibility` 展开、StatChip 用 `animateContentSize`。
- Hero 卡（v0.44）整块可点直达 `timetable`；显示距下一节课、距考试还有多久（`Countdown.until` + `Countdown.examStart`）、校园网状态、课表新鲜度；右上角「↻ 刷新」弹选择框进 `timetable_login` / `exam_login` / 「两个都刷新」。「两个都刷新」靠 `CampusApp.pendingRefresh` 串行：`TimetableScreen` / `ExamScreen` 的 `onLoginFinished(true)` 触发下一段，取消/返回会清掉 `pendingRefresh`；提醒设置与「应用锁」并列在首页底部卡片里。
- 课表/考试/学期起始/取件码备忘变更后统一走 `DataHooks.afterTimetableChanged` / `afterExamChanged` 重排提醒并刷新小部件，别漏调用；开机/跨天由 `BootReceiver` 兜底。

---

## 9. 已知坑 / 死路（别再试一遍）

| 坑 | 结论 |
| --- | --- |
| MuMu 模拟器（`emulator-5554`） | 用户禁止用于验证；`force-stop` 后无障碍授权还会被回收 |
| MIUI 真机 `adb logcat -d` | 读不到本项目日志 → 调试信息写独立 prefs，再 `run-as cat` |
| 静态 `shortcuts.xml` + 动态同 id | 直接抛异常，静态已删 |
| `resolveActivity` 判断能否跳转 | Android 11+ 包可见性下会误报，直接 try/catch startActivity |
| `services.gradle.org` | 本机网络不可达，wrapper 生成要 `--no-validate-url` |
| 课表 WebView 的 `innerText` | 无换行，必须用 `innerHTML` 的 `<br>` 还原 |
| CAS 页白屏 | 不是 UA 问题，是 `height:100%` 算成 0，注入 style 钉死高度 |
| 直接改 `input.value` 填 CAS 表单 | Angular 不认，必须原生 setter + dispatch input |
| 校园网"已认证"误报 | 探测必须绑 Wi-Fi Network + 门户判定只认内网地址 |
| `versionCode` 不升 | 覆盖安装判降级失败 |

---

## 10. 加一个功能：改动清单

以「加一个「图书馆座位」入口」为例，按顺序改这些地方：

1. `ui/CampusApp.kt`
   - `allFeatures` 加一条 `HomeEntry("library", "图书馆座位", "副标题", "🪑", 主色, 亮色)`；
   - `when(route)` 加 `"library" -> FeaturePage("图书馆座位", { route = "home" }) { LibraryScreen() }`；
   - 若入口需要直接拉起外部 App，在 `HomeScreen` 的 `open` lambda 里加分支（参考 `"alipay"`）。
2. 新文件 `ui/LibraryScreen.kt`（函数式 Composable，不引 ViewModel）。
3. 需要持久化的状态：在 `data/` 下用 `IcsStore.prefs(ctx)` 读写，键名加到第 6 节表格。
4. 想让长按桌面图标也能直达：`MainActivity.pushShortcuts()` 里的 `all` 列表加 `Triple("library", "图书馆座位", "🪑")`，且 `CampusApp` 的 `LaunchedEffect(quickAction)` 加分支。
5. 想要小部件：照 `widget/Widgets.kt` 里任一 Provider 复制一套（Provider + `res/xml/widget_x.xml` + `res/layout/widget_x.xml` + Manifest `<receiver>`）。
6. 文档：`README.md` 功能列表 / 版本流水加一行；`设计说明.md` 追加一节（为什么、怎么改、怎么验）。
7. 版本号 `versionCode` +1、`versionName` 顺延；构建 → 真机装 → 截图验证。

---

## 11. 隐私与开源约定

仓库是 **public**。以下内容一律不许出现在代码、注释、README、设计说明、提交信息里：

- 校园网门户 IP / 备用门户 IP / 内网网段具体值 → 用 `<门户IP>` / `<备用门户IP>` / `10.x.x.x`
- 校园 WiFi 名 → `<校园WiFi名>`
- 统一身份认证 / 教务密码 → `<统一身份认证密码>`
- 学号 → `26********`
- 本机内网 IP → `10.0.x.x`
- 云闪付小程序参数与分享链接 → 只存使用者本机 prefs（`hw_*`）

自检命令（应当 0 命中真实值）：

```powershell
git grep -I -n -E "6bee7eb|1a654df4|zjhone|que1024A|2615090237|192\.168\.|210\.36\." -- . ':(exclude)apk'
```

`.gitignore` 排除 `.gradle/`、`build/`、`.kotlin/`、`local.properties`、`.idea/`、`*.jks`、`*.zip`，但对 `apk/*.apk` 开了例外（仓库里放最新一版成品包，历史版本只在 Releases）。

---

## 12. 产物与发布

- 本地包：`app/build/outputs/apk/debug/app-debug.apk`；入库副本 `apk/nnnu-campus-life-v<版本>.apk`。
- 发版流程（GitHub，账号 `QUEikun`（2026-12-26 由 `dujtrdyrdsfh` 改名，旧仓库链接会自动重定向），仓库 `nnnu-campus-life`，地址 https://github.com/QUEikun/nnnu-campus-life）：
  1. 构建 → 复制到 `apk/nnnu-campus-life-v<版本>.apk`，删旧包；
  2. `git commit` + `git push origin main`；
  3. `POST /repos/.../releases`（`tag_name` = `v<版本>`，`target_commitish=main`），再把同一个 apk 传到 `upload_url?...&name=...`；
  4. 校验：Release 直链 `HEAD` 应为 200 且字节数等于本地 APK。
- 认证：`git credential-manager github login`（浏览器授权），token 用 `"protocol=https`nhost=github.com`n`n" | git credential fill` 现取，**不要打印、不要落盘**。
- 本机代理下的坑：`git push` 会报 `schannel: CRYPT_E_NO_REVOCATION_CHECK` 或 `CONNECT tunnel failed 502`；已验证的替代路径是拿现取的 token 走 REST Git Data API（`git/blobs` → `git/trees` 带 `base_tree` → `git/commits` → `PATCH git/refs/heads/main`，删除文件在 tree 里给 `sha: null`），Release 与 APK 附件也走 REST。校验下载直链用 `curl --noproxy '*' -I -L`，本机代理对 `release-assets.githubusercontent.com` 会 502，但直连 302→200 且 `Content-Length` 等于本地 APK。

---

## 13. 未完成 / 待办

- 第 13 节作息（21:40–22:20）是按 12 节顺延推的，没跟学校真实作息核对。
- 校园网 native 登录仍报「Radius认证失败」，要抓 `files/portal_submit.txt` 才能补齐参数、去掉内嵌页闪烁。
- 「一点就走」整段折叠功能提过但没做（当前只能逐项隐藏）。
- 热水配置只在「首页点热水澡 / 长按快捷方式 / 小部件」时拦截到配置页；其它入口若新增记得同样加 `hotWaterReady` 判断。
- v0.43 已完成：WebView 调试按 `BuildConfig.DEBUG` 收紧、公网域名强制 HTTPS、凭据 Keystore 加密、自动认证去抖/单飞/退避、本地提醒、课表导出日历、同步新鲜度、单测、仓库不再放 APK。
- v0.44 已完成：两个都刷新、Hero 卡片点击直达课表与两处倒计时、提醒提示时间多选列表且默认全关（含一次性关闭旧提醒）。
- v0.45 已完成：课表「更多」折叠与第 N 周选择列表、提醒卡片点击展开 + 一键取消全部、应用锁默认关闭、重进刷新、鸡汤语录与全套动效、自适应图标三层与快捷方式渐变底。
- v0.46 已完成：刷新弹窗三项竖排同一列；教学周改为滚轮选择器（新增 `ui/WheelPicker.kt`，LazyColumn + contentPadding + 停止后吸附，含中间高亮条与上下渐隐）。

---

## 14. 文档索引

| 文件 | 用途 |
| --- | --- |
| `README.md` | 对外介绍：功能、装 APK、构建、已知边界、版本流水 |
| `设计说明.md` | 逐版本台账：每个 bug 的根因、改法、验证结论（改代码前先查这里有没有相关坑） |
| 本文件 `AI-HANDOFF.md` | 给接手者的操作手册 |
