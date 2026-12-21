# 枝江日程（AsoulSchedule）

非官方的 A-SOUL 日程表安卓应用。打开应用即从 **asoul.love（枝江站）** 抓取当周日程，仅前台请求一次，**无任何后台常驻、无定时任务、无推送**。

- 应用 ID：`io.github.asoulschedule`
- 版本：1.9（versionCode 13）
- 最低系统：Android 8.0（API 26）；目标系统：Android 16（API 36）
- 签名证书指纹（SHA-256）：`B7:B5:08:C5:11:67:29:39:79:30:46:4E:34:C5:F9:D9:44:FA:24:FE:04:64:20:18:C3:82:E2:71:41:D3:28:74`

## 功能

- **当周日程**：打开即抓取本周（周一至周日，北京时间）；下拉刷新；工具栏 ‹ 切换上一周、菜单中「下一周 / 回到本周」。
- **滚动拼接未来日程**：查看本周或未来周时自动向后抓取最多 3 周，把所有未来日程按天拼成一条列表（遇到第一个空周即停止）；往期周仍单周展示。
- **按天分组列表**：表头「12月19日 ＋今天徽标 ＋ 右侧 N 场」；精简行 = 时间 ｜ 成员色条（多人多色分段） ｜ 标题 + 「类型 · 简介」副行；最近一场未开始日程以红色「下一场 · 还有 X 小时 Y 分」倒计时标示。
- **已结束日程折叠**：只折叠「今天之前」的已结束日程（收进列表末尾的「已结束（N）」分组，点组头展开/收起）；**今天已开始的日程不折叠**，仍留在主列表按时间排列；查看往期周（视图内无今天）时直接平铺展开。
- **直播状态监听**：仅前台、每 60 秒轮询一次，且**只查询当日有日程的成员**的 B 站直播间（`get_status_info_by_uids` 批量接口，无需登录态）；有人推流时**其主播的**日程卡片标题右侧显示「直播中」徽标（点击跳直播间；联动节目按主播判定，嘉宾开播不点亮）；轮播/回放（live_status=2）不算推流；失败静默保留上次状态。退到后台即停止轮询，无常驻。
- **筛选**：成员多选（贝拉/嘉然/乃琳/心宜/思诺，带站点应援色圆点）+ 类型单选（全部/节目/日常/突击/2D/联动）。
- **已取消日程**：置灰 + 删除线 + 「已取消」徽标。
- **点击直跳直播间**：单击日程卡片唤起手机上的 bilibili 客户端并直达对应直播间（深链 `bilibili://live/<房间号>`，房间号按主持/参演成员映射）；未安装客户端时回退网页版；已取消日程单击仍开详情面板。**长按卡片**打开详情面板（底部弹窗）：完整时间（北京时间）、类型、成员、简介、数据来源；B 站预约来源可直接跳转动态。
- **直播回放**：回放入口在详情面板（底部弹窗）中列出全部回放，点击跳转 bilibili。
- **浅色/深色外观**：菜单「外观」可选 跟随系统 / 浅色（白底）/ 深色，选择持久化、切换即时生效；两套配色均由 Material3 DayNight 主题属性驱动（浅色=白底深字、深色=深底浅字），无硬编码白字，对比度由成对主题属性保证；品牌色底上的文字统一用白字（`on_brand`，垫品牌粉 ≈4.9:1，含「今天」徽标与直播横幅）。
- **缓存**：每周原始 JSON 落盘（`filesDir/week_<周一>.json`）；再次打开/切周时先展示缓存（顶部提示「离线缓存 · 更新于 …」），网络成功后自动替换；断网时 Snackbar 提示。
- **Material 3 风格**：DayNight 深色模式、Android 12+ 动态取色（Material You）、edge-to-edge 状态栏/导航栏适配、全中文界面。

## 安装

1. 将 `枝江日程_v1.9.apk` 传到手机并点击安装（需允许「安装未知应用」）。
2. 需要网络权限（仅 INTERNET，无其他权限）。

## 数据来源与接口说明

站点：`https://asoul.love`（枝江站，Astro 构建）。实测可用接口：

```
GET https://asoul.love/api/calendar-week?week=<周一日期 YYYY-MM-DD>&timeZone=Asia%2FShanghai
```

- `week` 参数**必须是周一**，否则返回 HTTP 400；支持一次带多个 `week=` 参数合并返回多周。
- 返回扁平 JSON 数组，主要字段：

| 字段 | 说明 |
| --- | --- |
| `id` | 形如 `20261214-1100-eileen` |
| `title` / `description` | 标题 / 简介 |
| `type` | 节目 / 日常 / 突击 / 2D / 联动 |
| `format` | live 等 |
| `startTime` | UTC ISO-8601（如 `2026-12-14T03:00:00.000Z` = 北京 11:00） |
| `host` / `performers[]` | 主持 / 参演成员 id |
| `status` | `published` / `cancelled` |
| `source` / `sourceId` | 来源（`reservation`/`asoul_official`/`zhijiang`）；reservation 时 sourceId 为 B 站动态 id |
| `recordings[]` | `{id: BV号, title, pubdate, memberId, eventId, …}` |

- 成员 id 与站点用色：`bella`=贝拉 `#DB7D74`、`diana`=嘉然 `#E799B0`、`eileen`=乃琳 `#576690`、`fiona`=心宜 `#C93773`、`gladys`=思诺 `#7252C0`。
- 回放链接：`https://www.bilibili.com/video/<BV号>`；预约来源动态：`https://t.bilibili.com/<sourceId>`。
- 注意：站点首页对脚本 UA 有 Cloudflare 拦截，但上述 API 路径带常规浏览器 UA 可正常返回（应用即采用此方式）。若未来接口变动，只需调整 `data/ScheduleApi.kt` 与 `data/Models.kt`。

## 构建

工具链（本机路径）：

- Gradle 9.9.4：`Z:\AI-WorkStation\toolchains\gradle\gradle-9.9.4\bin\gradle.bat`
- JDK 17：`C:\Program Files\Zulu\zulu-17`（AGP 9.5.3 内置 Kotlin，工程不再单独应用 Kotlin 插件）
- Android SDK：`Z:\AI-WorkStation\toolchains\android-sdk`（compileSdk 36）
- 依赖仓库：google() + 阿里云镜像（本机无法解析 Maven Central 官方域）

```powershell
$env:JAVA_HOME='C:\Program Files\Zulu\zulu-17'
$env:ANDROID_HOME='Z:\AI-WorkStation\toolchains\android-sdk'
$env:GRADLE_USER_HOME='Z:\AI-WorkStation\toolchains\gradle'
cd AsoulSchedule
& 'Z:\AI-WorkStation\toolchains\gradle\gradle-9.9.4\bin\gradle.bat' :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
```

仓库自带 Gradle Wrapper，任意机器上也可用 `.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease` 构建（首次运行自动下载 9.9.4 发行版）。

- 单元测试 11 个（周一切换/跨年标签 + 真实接口 fixture 解析 + 直播状态解析），全部通过。
- release 签名：`keystore/asoul-schedule.jks`（alias `asoulschedule`，口令 `asoulSchedule2026!`，凭据存于本机 `keystore.properties`，该文件与 keystore 请勿外传；如需重新分发 APK 而不出示口令，可直接使用 debug 构建或告知新口令）。
- 产物：`app/build/outputs/apk/release/app-release.apk`（约 4.7 MB）、`app/build/outputs/apk/debug/app-debug.apk`。

## 工程结构

```
app/src/main/java/io/github/asoulschedule/
├── ScheduleApp.kt          # Application：Material You 动态取色
├── MainActivity.kt         # 唯一界面：加载/缓存/筛选/详情/跳转
├── data/
│   ├── Models.kt           # Member（含直播间号/uid）/Recording/CalendarEvent + EventParser
│   ├── Weeks.kt            # 周一起点计算与中文周/日标签
│   ├── ScheduleApi.kt      # HTTP 抓取 + 磁盘缓存 + 进程内存缓存
│   └── LiveApi.kt          # B站直播房间状态批量接口（轮询用）
└── ui/
    ├── ScheduleAdapter.kt  # 按天分组列表（表头 + 事件卡片）
    └── UiColors.kt         # 成员应援色映射
```

技术要点：原生 View + Material Components 3（无 Compose）；零第三方运行时依赖（HttpURLConnection + 内置 org.json + ExecutorService）；`minSdk 26` 直接使用 `java.time`，无需 desugar。

## 免责声明

本应用为非官方粉丝作品，与乐华娱乐、字节跳动/A-SOUL 官方及 asoul.love 站点均无关联。日程与回放数据均来自公开接口，版权归原权利所有；应用仅供学习交流使用，请勿用于商业用途。若来源站点要求下架或调整，请联系维护者处理。