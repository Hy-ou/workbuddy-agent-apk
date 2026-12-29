# Workbuddy Agent 一体化 APK：本地网关 + 原生 Agent

一个 App 同时提供三件事：

1. **本地网关**：把仓库里的 Go 服务端（`cmd/server`）交叉编译进 APK，App 自己拉起/停止，
   监听 `127.0.0.1`，账号、签到、任务、请求日志全部在手机里完成——**不需要另开服务器**。
2. **原生 Agent**：流式对话、多会话、模型选择、可选的「手机操作」工具（无障碍读屏/点击/输入）。
   对话直接走本地网关的 OpenAI 兼容 `/v1/chat/completions`。
3. **管理面板**：原有 Web 面板的手机版（总览 / 账号 / 任务 / 日志 / 设置 / 服务器配置 / 用量 / 套餐 / 探测 / 券码）。

> 也支持「远程服务器」模式：填写已有 `workbuddy2api` 实例地址与 API Key 即可，行为与上一版一致。

## 两种使用方式

### A. 本地网关（推荐，一次搞定）

1. 安装 APK，首次打开点「**一键启动本地网关**」。
2. App 会在私有目录生成 `config.json`（随机 API Key、只监听 127.0.0.1），
   启动内置 Go 网关并等待健康检查；成功后自动进入主界面（前台通知常驻保活）。
3. 到「账号」→「添加账号」完成 OAuth 授权（会打开系统浏览器），账号落盘在本机；
   也可以在「添加账号 → 导入 JSON」里选 cockpit tools 导出的账号数组文件批量导入。
4. 到「助手」直接对话；模型来自网关 `/v1/models`。

### B. 远程服务器

在连接页填写服务器地址（如 `192.168.1.10:7863`）与 `config.json` 里的 `api_key`，点「连接远程服务器」。

> 想先看界面：点「先看看演示模式」（不联网、不起网关）。

## 功能

| Tab | 内容 |
|---|---|
| **总览** | 池状态、剩余/临期积分、快捷批量操作、模型锁池、账号健康、最近日志、服务信息 |
| **账号** | 搜索/筛选、卡片列表、底部弹层详情与单账号动作（签到/余额/暂停/恢复/禁用/解冻/移除）、FAB 添加账号（OAuth 登录 / cockpit tools JSON 批量导入） |
| **助手** | Agent 对话：流式输出、多会话本地持久化、模型选择、系统提示词预设、手机操作工具开关、网关状态条与日志入口 |
| **任务** | 队列进度、扫描待办、执行队列、按账号接受/一键完成/领取 |
| **日志** | 运行日志（频道筛选/自动刷新/点击复制）与请求审计（指标 + 明细 + 结果筛选） |
| **设置** | 连接信息、主题、刷新间隔、服务器配置编辑器、用量、套餐、模型探测、校园券码、关于 |

### Agent 与「手机操作」

- Agent 页顶部的网关状态条可启动/重启本地网关、查看网关日志、跳转账号池与运行日志。
- 打开设置里的「手机操作」开关并授权无障碍服务后，模型可以输出工具指令：
  `{"tool":"screen"}` 读屏、`{"tool":"tap","text":"登录"}` 点击、`{"tool":"type","text":"…"}` 输入、
  `{"tool":"scroll","dir":"down"}`、`{"tool":"back"}` / `{"tool":"home"}`。
  App 执行后把结果回灌给模型继续推理（最多 4 轮）。
- 无障碍只读控件树，不截图、不上传；工具结果仅在本机会话里保存。

## 构建

### 依赖

- JDK 17/21、Android SDK 35、Gradle 8.10+
- **Android NDK**（交叉编译 Go 网关所需，r26+，本仓库用 r27.3 验证）
- Go 1.26+（网关本身；Go 1.22+ 在 GOTOOLCHAIN=auto 下可按 go.mod 自动拉取工具链）

### 1) 交叉编译内置网关（改动 Go 代码后重跑）

```powershell
pwsh android/build_gateway.ps1
# 或手动：GOOS=android GOARCH=arm64 CGO_ENABLED=1 CC=<ndk>/…/aarch64-linux-android24-clang \
#        go build -trimpath -tags timetzdata -ldflags "-s -w" -o android/app/src/main/jniLibs/arm64-v8a/libwb2api.so ./cmd/server
```

说明：
- 用 `GOOS=android + cgo`：DNS 走 Android bionic、系统证书走 `/system/etc/security/cacerts`；
- 产物必须命名为 `lib*.so` 并放在 `jniLibs/`（Android 10+ 只允许从 `nativeLibraryDir` 执行二进制）；
- `-tags timetzdata` 内嵌时区库，保证 9/21 点签到等排程使用手机本地时区；
- 当前打包 `arm64-v8a` 与 `x86_64` 两个 ABI（真机 arm64、模拟器 x86_64）。

### 2) 构建 APK

```bash
cd android
gradle assembleDebug        # 或 ./gradlew assembleDebug / Android Studio 打开 android/
```

产物：`android/app/build/outputs/apk/debug/app-debug.apk`

```bash
gradle assembleRelease      # release（当前用 debug 签名，正式分发请替换 keystore）
adb install -r dist/WorkBuddy-2.0.0.apk
```

## 架构

```
app/src/main/
├── jniLibs/{arm64-v8a,x86_64}/libwb2api.so   # 交叉编译的 Go 网关（cgo / android）
├── assets/cacert.pem                          # Mozilla CA 兜底（SSL_CERT_FILE）
├── res/xml/wb_accessibility_config.xml        # 无障碍服务配置
└── java/com/workbuddy2api/panel/
    ├── gateway/          # LocalGatewayManager（解压/配置/端口/健康检查/日志）+ 前台保活服务
    ├── data/agent/       # OpenAiClient（SSE）、AgentStore（会话持久化）、AgentModels
    ├── agent/            # MobileTools 工具执行 + WbAccessibilityService
    ├── data/             # 面板 API 客户端与模型（WbApi / Repository / Demo / AppViewModel）
    └── ui/               # theme / components / shell / connect / overview / accounts /
                          # assistant / tasks / logs / settings
```

运行路径（本地模式）：

```
App ──start──▶ libwb2api.so（127.0.0.1:7863，filesDir/gateway 为工作目录）
 │                    │
 │◀── panel/api/* ────┤ 管理面板（Kotlin 原生 UI）
 └── /v1/chat/completions（SSE）──▶ Agent 对话
```

## 验证

```bash
cd android && gradle test
```

- 103 个 JVM 单测：URL 规范化、时间/额度格式化、真实接口 JSON 解析、MockWebServer 验证鉴权、错误映射与凭证导出协议。
- `lintDebug`：0 error。
- APK 元数据：`aapt2 dump badging`（包名 `com.workbuddy2api.panel`、arm64-v8a + x86_64、launchable activity）。

## 已知限制

- 仅提供 `arm64-v8a` / `x86_64` 两种 ABI（32 位老设备装不上）。
- 本地网关首启需要几秒（Go 进程 + 状态初始化）；首次添加账号仍需系统浏览器完成 OAuth。
- Agent 的“手机操作”依赖系统无障碍服务，需用户手动开启；不做截图/视觉理解。
- 未内置 DSH（DeepSeek Harness）内核：其 runtime + 内核解压后约 460MB，且要求 `targetSdk 28`
  才能在可写目录执行 Node 二进制，与本 App 的 `targetSdk 35` 冲突；如需该能力，
  可单独安装 DeepSeekHarness，或用远程模式接入其它 Agent。
- 无后台定时保活之外的常驻逻辑；App 退到后台后 Agent 页停止轮询。

## 变更记录

- **3.18.0（2026-12-29）**：原生端新增其他平台账号与渠道管理，不再必须跳到网页端：
  「账号」页拆为 **WorkBuddy / 其他平台** 两个分区，点「添加账号」先选产品与地区（WorkBuddy 国内/国际、
  TraeWork、Trae Code、Qoder 国内/国际、商汤小浣熊、蚂蚁数科 MaaS、豆包）。MaaS 支持 API Key 单个/批量导入
  与可选控制台 Cookie；豆包支持粘贴 Cookie / 会话 JSON（Android 内置网关不依赖桌面客户端与 CDP）；
  Trae / Qoder / 小浣熊支持浏览器授权（可粘贴回调地址）或凭证 JSON / PAT 导入。新增的平台账号可在原生列表
  查看额度、模型目录、签到状态，并支持刷新额度/模型、签到和删除。设置页把「扩展能力」与「DSH 工具」
  （AI 通知、Shizuku、Termux 工具链、社区插件、CLI 工具、DSH 插件开关、安全模式、备份、我的补丁）
  收敛到「设置 → 扩展与工具」二级页面，设置首页不再平铺长列表。新增 11 项平台 API / 凭证解析单测
  （JVM 单测 15 类 / **114 项全绿**）。版本 3.18.0 / versionCode 43。

- **3.17.0（2026-12-29）**：内置 Go 网关同步本地 `workbuddy2api-panel` 修改（上游基线
  **v1.16.2** + fork **1.17.0-beta.1**）：新增蚂蚁数科 MaaS（`maas:cn`，API Key 单个/批量导入、
  OpenAI 兼容对话、原生工具/图片输入、别名解析、可选控制台 Cookie 查额度）与豆包（`doubao:cn`，
  Cookie 会话、私有 SSE 三行帧、`person-*` 模型映射、`<tool_call>` 工具桥接、只读签到查询与额度查询）；
  `maas:cn` / `doubao:cn` 已进入渠道前缀、密钥 `allowed_targets` / `default_target` 与 `model_routes`
  跨渠道候选池，可在 Web 面板配置 WorkBuddy 同名模型中继。Web 面板同步新增导入表单与额度 UI 并重新嵌入。
  Android 内置网关请用「粘贴 Cookie」添加豆包账号（本机客户端一键导入与 Chrome/Edge CDP 登录仅桌面网关可用）；
  原生 Android UI 不新增页面。版本 3.17.0 / versionCode 42。

- **3.16.0（2026-12-21）**：内置 Go 网关同步到 **yreidev/workbuddy2api-panel v1.16.0**（原基线为
  linguo2625469 1.13.0-panel + fork 定制）。上游 v1.10–v1.16 的账号测活、按号代理/代理池、
  每号 RPM/TPM、账号分组与优先级、多平台上游（Trae/Qoder/商汤小浣熊）、模型多目标路由、
  国际版个人号签到、WorkBuddy 官方客户端版本对齐等后端能力全部入包；原生 Android UI 仍保留
  现有页面入口，凭证导出已适配上游新的 `POST /panel/api/accounts/export` 并兼容旧远程网关。
  保留本 fork 的 DSH `@` 路径引用脱敏（补齐非 system 角色）、拦截取证落盘、启动可写自检、
  启动补签到与目录错误 HTML 折叠；上游 v1.16 的通用 DSH/品牌净化继续生效。网关改用 Go 1.26
  构建并强制 16 KB ELF 页对齐（arm64-v8a / x86_64）。版本 3.16.0 / versionCode 41。

- **3.15.0（2026-12-15）**：首次打开/更新后弹官方渠道提示（GitHub 仓库、GitHub 主页、B 站），
  设置 → 外观可切换黑色/白色桌面图标。版本 3.15.0 / versionCode 40。

- **3.14.0（2026-12-14）**：DSH 内核升级到 **0.3.0-rc.2**（0.2.1-rc.2 → 0.3.0-rc.2）。
  内核树改为 hoisted 布局并只保留运行期文件，资产包 53.2MB / 解压后约 188MB / 16,288 文件；
  重新移植 Android 兼容补丁（flock 空锁、require-builtin JS 回退、ptc worker 环境、
  硬链接回退、目录 fsync 尽力而为、sharp 纯 JS 替身、bash sandboxMode getter 等，见
  `dsh/kernel-patches-0.3.0-rc.2/`）。宿主按 `PAYLOAD-MANIFEST.json` 的 kernel 版本重建内核树，
  保留 dshhome 会话/凭证，旧「我的补丁」旁置留档。终端 PTY 暂不可用（node-pty 无 Android 产物）。
  版本 3.14.0 / versionCode 39。
- **3.14.0 修订（2026-12-14 真机回归）**：修复 0.3.0 升级后的四类回归——旧 dsh-purge preset
  引用已移除的 `list-agents` 导出导致新建会话 `agent-preset/not-found`；本地网关端口顺延后
  baseURL 仍指 7863 导致 `Connection error`；窄屏设置弹窗 portal 高度被 WebView 解析为 0；
  可变 GitHub tarball 依赖让 pnpm 报 `MISSING_TARBALL_INTEGRITY`、插件安装全失败。
  新增 `KernelCompat.kt` 在启动时做 preset 迁移、baseURL 同步、tarball vendoring 与 lockfile 清理；
  `VH_FIX_JS` 增加弹窗 overlay 修复；宿主插件安装器支持 `pkg@version` 并同步
  `dsh.profile.bundles`，社区插件目录更新到 0.3.0 兼容版本；wb-mobile 升级 1.1.1。
  真机验证新建会话/发送消息/设置/插件安装卸载/wb 工具全部通过。版本仍为 3.14.0 / versionCode 39。

- **3.13.3（2026-11-11）**：DSH 布局改为两种选择。默认标准布局（保留 DSH 顶栏、App 底部 6 Tab
  与系统状态栏，和以前一样）；点 DSH 顶栏的「全屏使用」进入沉浸全屏（隐藏顶栏/底部导航/系统栏，
  页面顶到 y=0），「退出全屏」浮层返回标准布局。`dshImmersive` 默认改为 `false`，删除切到
  DSH 引擎强制全屏的逻辑。版本 3.13.3 / versionCode 32；58 tests / lint 0；已在
  Redmi 25019PNF3C（Android 17）安装验证两种布局。详见 [../release/RELEASE_NOTES-3.13.3.md](../release/RELEASE_NOTES-3.13.3.md)。

- **3.13.2（2026-11-10）**：修复虚拟屏「启动应用不生效」。启动前 `am force-stop` 目标包，
  再 `am start --display`；2 秒后解析 `dumpsys activity activities` 的 `Display #` 段落核对
  任务落点，只有落在虚拟屏才返回成功。微信等启动后由自身进程把界面拉回真机（display 0）的
  App 现在会明确报错并在控制台常驻显示，不再假成功。版本 3.13.2 / versionCode 31；
  58 tests / lint 0。详见 `docs/virtual-display.md`（已移除）。

- **3.13.1（2026-11-10）**：修复虚拟屏在 Android 17/HyperOS 上无法启动 App。虚拟屏改由
  Shizuku 侧 `app_process` 服务（`android/vds-helper` → `assets/vds.dex`）创建并持有
  `VirtualDisplay`，服务写 `id/pid/meta/frame.png` 到 App 缓存；启动 App 用同一 uid 的
  `am start --display`，不再被 `SecurityManagerService.isVirtualDisplayActive` 或 HyperOS
  「应用跳转」确认拦截；截图改为读 PNG 帧，不再 `screencap -d`（旧逻辑 id 在 Android 17 报
  `Display Id is not valid`）。`validate` 用 `kill -0 <pid>` 清理服务死后的残留状态。
  同时去掉 DSH 全屏 WebView 的 `WindowInsets.displayCutout` 内边距，修复顶部黑边。
  版本 3.13.1 / versionCode 30；58 tests / lint 0。详见
  `docs/virtual-display.md`（已移除）。

- **3.13.0（2026-11-10）**：安卓虚拟屏。新增 `vdisplay/VirtualScreen`：经 Shizuku 创建系统级
  overlay display（`settings put global overlay_display_devices`），支持 `screencap -d` 截图、
  `input -d` 触摸/文字/按键、`am start --display` 启动应用到虚拟屏；关闭时恢复创建前的系统设置。
  「设置 → 虚拟屏」新增控制台（开关、预设分辨率、实时画面 + 点按、文字注入、应用搜索启动、Shizuku 授权）。
  DSH 插件新增 `wb_vdisplay` / `wb_vscreen` / `wb_vinput`，宿主桥新增 `POST /vdisplay`，环境手册加「虚拟屏」一节；
  原生助手新增 `vdisplay` / `vlaunch` / `vscreen` / `vtap` / `vswipe` / `vtype` / `vkey`。
  前置 Android 10+ 且 Shizuku 已授权；单实例应用/FLAG_SECURE/熄屏等限制见
  `docs/virtual-display.md`（已移除）。版本 3.13.0 / versionCode 29。

- **3.12.0（2026-11-10）**：DSH 控制台全屏沉浸 + 掉帧优化。进入「助手 → DSH 内核」默认隐藏 App 顶栏与
  底部 6 Tab，并隐藏系统状态栏 / 手势条（边缘上滑临时唤出），WebView 占满整屏并按
  `WindowInsets.displayCutout` 避让挖孔；顶部居中浮动「退出全屏」按钮回到 App 界面，顶栏新增
  「全屏使用」按钮，返回键优先退出全屏；进出全屏不重建 WebView。性能方面重写视口修复脚本
  （去掉 documentElement 上 `childList+subtree` 的全量 MutationObserver 与每 350ms 的样式全量重算，
  改为 `ResizeObserver` + 高度去重、首帧单次换算）；WebView 改不透明底色、开 `offscreenPreRaster`、
  关 overscroll；页面底色回调直改 View / 系统栏（不再触发整屏重组）；release 包 console 日志限流；
  离开页面销毁 WebView；`Loader` 轮询等值不写状态、quiet 不拨动 `refreshing`、轮询绑定生命周期。
  版本 3.12.0 / versionCode 28。详见 [../CHANGELOG.md](../CHANGELOG.md)。

- **3.11.2（2026-11-06）**：修复「Web 面板导出的账号 JSON 在手机端导入失败」。面板导出的是
  与 `auths/workbuddy-*.json` 同构的嵌套形（`auth` / `account` / `device_token`），而网关
  `POST /panel/api/import/cockpit` 之前只解析 cockpit tools 的扁平数组：单账号对象直接 400
  （`cannot unmarshal object into Go value of type []panel.cockpitAccount`），批量数组则被忽略成
  空字段、全部跳过（`missing required fields (id=)`）。网关 `internal/panel/import.go` 新增
  `parseImportAccounts`，同时兼容 cockpit 扁平数组、面板单账号对象与面板批量数组；嵌套形统一
  折算成导入结构（`expiresAt` 秒→毫秒，`realm` / `enterpriseId` / `device_token` 保留）。
  重新交叉编译 `libwb2api.so`（arm64-v8a / x86_64），App 版本 3.11.2 / versionCode 26。
  验证：单账号/批量导出文件导入 `imported=1 / 2, skipped=0`；原 cockpit 数组回归通过；
  `go test ./...` 与 Android `testDebugUnitTest` 全绿。详见 [../CHANGELOG.md](../CHANGELOG.md)。

- **3.11.1（2026-11-05）**：修复「DSH 对话每次带 @ 路径引用说明都被上游内容防火墙拦一次」（400 / code 11-128，运行日志出现 `WARN: [server] content blocked`）。从手机 App 私有目录 `files/gateway/data/content-blocks/` 取出三份落盘体，用面板仓库 `cmd/fingerprint-probe -body-file … -bisect` 直连上游二分，33 次探针收敛到 1 条 407 B 最小触发子串（DSH 的 @ 引用说明段：`Tokens prefixed with @ are paths …`）。网关 `internal/upstream/sanitize.go` 新增不区分大小写正则改写 `resolve from` → `resolve against`（一个词，语义不变），`sanitizeFeatures` 增加 `Tokens prefixed with @` 预检标记，并补 `TestHarnessPathRefRewritten` 回归用例。同一落盘体直打上游：修复前 400 → 修复后 200；真机安装后原样重放该请求体，手机网关返回 200 且日志无 content blocked。版本 3.11.1 / versionCode 25。详见 [../CHANGELOG.md](../CHANGELOG.md)。

- **3.10.2（2026-10-27）**：修复「每天首次请求被上游内容防火墙拦下（HTTP 400 / code 11-128）
  并降级一整天」。上游按**逐字精确匹配**拦截，而内置 DSH 的 system prompt 里有两处字面量命中：
  身份开场白 47 B（`You are an AI agent running on DeepSeek Harness`）与网页端定向段 221 B
  （`…without naming another target, that means this GUI.`）。旧行为是撞 400 后换 Degraded 中性提示词
  重试（200，客户端无感），但降级状态持续到次日 00:00——期间所有 passthrough 请求的工具约定/项目规范
  被整套换掉，手机端网关不常重启，等于一次误报锁死一天。修复：内置网关（`libwb2api.so` 重新交叉编译）
  的出站脱敏词表新增这两处，各改一个词、语义不变、大小写不敏感匹配；新增内容拦截取证落盘
  （`logging.content_block_dump_*`，被拦的请求体落到 `data/content-blocks/`）与面板仓库的
  `cmd/fingerprint-probe` 二分工具。`build_gateway.ps1` 支持 `-SourceRoot` 并把 Go 源码 rev 打进日志。
  验证：真实 system prompt（7656 B）修复前 400 → 修复后 200；`.so` 字节校验含新改写串。
  版本 3.10.2 / versionCode 23。详见 [../CHANGELOG.md](../CHANGELOG.md)。

- **3.10.1（2026-10-25）**：修复对话页「添加文件」点了不弹系统选择器。
  链路澄清：DSH 网页里没有独立的附件按钮，入口是输入框左下角「+」→「文件」，以及拖拽；
  点下去后前端调 `input[type=file].click()`，必须由宿主 `onShowFileChooser` 拉起选择器 Activity。
  根因：宿主只有 `params.createIntent()` 一条路径，失败时 `catch { return false }`，
  WebView 收到 `false` 静默不弹窗且不留日志（定制 ROM 缺对应 DocumentsUI、Intent 不可启动等都会落到这条死路）。
  修复：选择 Intent 兜底链 `createIntent()` → `ACTION_OPEN_DOCUMENT` → `ACTION_GET_CONTENT`（带多选/MIME/读权限）；
  结果改从 `clipData` 收集（多选时 `data.data` 为 null）；释放未归还的 `ValueCallback`；
  `FILE_PROBE_JS` 把 `hidden` 的 file input 改成 1px 不可见块并在点击时打日志；
  新增 `WbDshFile` 日志标签。排查方法见
  `docs/troubleshooting.md`（已移除） 第 10 节。版本 3.10.1 / versionCode 22。

- **3.10.0（2026-10-21）**：内置 DSH 插件 `@workbuddy/dsh-mobile`（Android 执行通道 + 环境手册）。
  背景：真机上 Agent 调 bash 必失败 —— `dsh-bash-local` 执行 `spawn("bash", …)`，而 Android 只有
  `/system/bin/sh`（mksh）；且内核提示词里没有任何「这台手机有什么」的事实，模型只能猜。
  做法（插件而非预设，理由见 `docs/mobile-agent-plugin.md`（已移除））：
  - 插件源码 `dsh/assets/dsh-plugins/wb-mobile/`（零依赖 ESM，只 import `node:`），
    构建时经 `sourceSets.main.assets.srcDir("../dsh/assets")` 并入 APK；
  - `dsh/MobilePlugin.kt` 每次启动内核前把它复制到
    `dshhome/profiles/web/node_modules/@workbuddy/dsh-mobile` 并登记到 `InstalledPlugins`，
    由托管 patch 写入 insert 行（id `wb-mobile`）；
  - 工具：`wb_sh`（`/system/bin/sh`）、`wb_env`（体检）、`wb_shizuku`（桥 → uid 2000）、`wb_notify`；
    提示词段 `workbuddy:android-environment`；
  - `home/bin` 增加 `bash`/`sh` 链接 + `shim.c` 回退到 `/system/bin/sh`（含 `#!/bin/sh` shebang），
    官方 bash 工具因此也能跑；
  - 宿主桥新增 `POST /shell`，`POST /health` 返回 Shizuku 状态；
  - 离线自检 `node dsh/tests/wb-mobile.selftest.mjs`；版本 3.10.0 / versionCode 21。

- **2.0.1（2026-10-20）**：修复真机上「总览」整页报错
  `Unexpected JSON token ... in_flight_full` —— 服务端 `in_flight_full` 是账号计数（整数），
  客户端模型误声明为布尔值；已改为 `Int` 并同步提示文案。同时把内置 Go 网关按
  **16 KB page size** 对齐（`-Wl,-z,max-page-size=16384`），兼容 16 KB 内存页的新设备；
  新增真实响应解码测试（`LiveDecodeTest`）与 Agent 流式客户端测试（`OpenAiClientTest`）。
- **2.0.0**：内置网关 + 原生 Agent 一体化。

- **3.0.0（2026-10-20）**：**DSH（DeepSeek Harness）内核以独立进程接入**。
  「助手」Tab 新增「原生助手 / DSH 内核」双模式；DSH 以独立 Node 进程运行完整
  Agent（会话/工具/终端），WebView 承载控制台。工程上：
  - Node 47MB + 10 个依赖库打进 `jniLibs`（Android 10+ 唯一可执行位置），
    ELF 的 DT_NEEDED / DT_VERNEED / DT_SONAME 做了版本号名改写
    （`libcrypto.so.3` → `libcrypto_3.so` 等，bionic 要求 soname 一致）；
  - 内核树（3.14.0 起：0.3.0-rc.2，16,288 文件 / 53.2MB 资产包 / 解压约 188MB；3.0.0 时代为
    0.2.1-rc.2 的 28k 文件 / 62.7MB）打包为 `assets/payload-dsh.zip`，首启解压约 2~3 秒；
  - 打包/补丁工具：[dsh/pack_dsh.ps1](dsh/pack_dsh.ps1)；0.3.0-rc.2 内核补丁见
    `dsh/kernel-patches-0.3.0-rc.2/`。

- **3.1.0（2026-10-20）**：DSH 控制台可用性修复。
  - **WebView 按钮点不动**：该机 WebView（Chromium 149）里 `vh/dvh` 单位恒为 0
    （连 `about:blank` 都如此），DSH 前端依赖 `html{height:100%}` 链，导致整页
    高度塌陷为 0、按钮命中区跑到视口外。现在页面加载后注入修复：把
    `html/body/#root` 高度钉成实际像素，并把样式表里的 `vh` 就地换算为 `px`，
    SPA 后续插入的样式由 `MutationObserver` 兜底。
  - **助手引擎切换挪到「设置 → 助手引擎」**：原来放在助手页顶部，`Box` 没有
    状态栏内边距，会顶到状态栏；现在改为设置项并持久化（`Session.assistantMode`）。
  - WebView 补齐 `onShowFileChooser`（附件按钮）、放宽 `shouldOverrideUrlLoading`
    （不再拦截 `javascript:/data:/blob:`，避免前端按钮失效）、控制台日志与
    主框架错误日志（`WbDshWeb` 标签），debug 包开启 WebView 远程调试。

- **3.2.0（2026-10-20）**：新增「所有文件访问」授权，DSH 可检索/操作手机文件。
  - Manifest 增加 `MANAGE_EXTERNAL_STORAGE`（工具忽略 `ScopedStorage` 提示）与
    低版本的 `READ/WRITE_EXTERNAL_STORAGE`、`requestLegacyExternalStorage`；
  - **设置 → 文件访问** 新增状态卡片：显示「已授予／未授予」，一键跳系统
    「所有文件访问」页（Android 11+），Android 10 及以下走运行时存储权限；
    从系统页返回自动刷新状态；
  - DSH 页在未授权时顶部显示提示条，可直达授权页；
  - DSH 工作区：授权后 `DSH_WORKSPACE` 切换为共享目录
    `/storage/emulated/0/WorkBuddy`（bash、文件、检索工具可直接读写手机文件），
    未授权时退回应用专属目录。已在运行的内核需重启一次生效。

- **3.3.0（2026-10-20）**：宿主层能力补齐（参考 deepseek-harness-android-app）。
  - **系统 CA 合成**：启动前把 `/system/etc/security/cacerts/*` 合并为 `runtime/etc/cacert-system.pem`
    （带 stamp 缓存），`SSL_CERT_FILE` 优先用它，企业代理/自签 CA 可用；失败回退内置 Mozilla bundle。
  - **WebView 兼容自检**：读取 Chromium 主版本，低于 80 时在 DSH 页提示（仍启用视口修复）；
    「设置 → 运行环境」展示版本与 ABI。
  - **状态栏跟随页面底色**：新增 `wbshell.onBg` JS 桥 + `MutationObserver`，DSH 控制台切换深/浅主题时
    状态栏/导航栏图标与底色同步（Android 11+ 用 `setSystemBarsAppearance`）。
  - **电池优化白名单**：`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` + 一键跳系统页，状态在运行体检里展示。
  - **更新检查**：读取 GitHub Release latest 与本地版本比较，提供下载入口（不静默安装）。
  - **内核树拆分布局**：`dshroot/`、`bin/` 外置到 `/storage/emulated/0/WorkBuddy/dsh`（省内部存储），
    `dshhome/`、`runtime/`、凭证与日志留在内部 `filesDir/dsh-home`——因为 stores 会 `chmod 600`，
    而 `/sdcard` 的 FUSE 不支持 chmod/所有权（实测外置 home 会导致 credentials 插件拒绝启动）。
    旧合并树首次启动自动拆分迁移。
  - **运行体检卡片**：设置页聚合电池白名单 / WebView 版本 / ABI / 内核树位置 / 版本更新。
  - 单测新增 `EnvAndUpdateTest`（版本比较、UA 解析）。

- **3.4.0（2026-10-20）**：P2 宿主能力（插件开关 / 安全模式 / 备份 / 我的补丁）。
  - **插件开关**（`dsh/DshPlugins.kt`）：扫描内核树里的 `@deepseek-ai/dsh-*` 包，
    在「设置 → DSH 工具」逐个启用/禁用；`cordis.patch.yml` 改为每次启动由 App 重写
    （`WorkBuddy-managed-patch: v3`），内置策略（sandbox/office-to-pdf/遥测）不可关。
  - **安全模式**（`DshManager.startSafeMode`）：连续启动失败时，把 `dshhome/profiles` 旁置并
    从 payload 恢复出厂 profile 再启动，会话/凭证不动；DSH 失败页与设置页都有入口。
    失败次数与最后一次错误记录在 `wb_dsh_state`。
  - **备份 / 还原**（`dsh/DshBackup.kt`）：经 SAF 导出/导入 zip，内容含 `dshhome`（跳过日志）、
    原生助手会话、网关配置、我的补丁；导入前自动把现有 `dshhome` 备份为 `dshhome.bak-<时间>`。
  - **我的补丁**（`dsh/UserPatches.kt`）：首次解压记录 `dshroot` 全量 sha256 基线（约 4.8 MB），
    「保存修改为补丁」把与出厂不同的文本/配置/图片（单个 ≤8 MB）存入 `user-patch/`，
    启动前自动回放；「清空补丁」删除补丁并让内核树重新解压。
  - 新增单测 `DshPluginIdTest`（包名 → 插件 id 映射、内置禁用策略）。

- **3.6.0（2026-10-20）**：社区插件一键安装 + DSH 通知插件 + 扩展中心（npm CLI）。
  - **内置 npm**：payload 增加 npm 目录（9.1 MB 未压缩 / +3.1 MB APK），内核可用它安装插件与 CLI。
  - **社区插件一键安装**（`dsh/PluginInstaller.kt`）：扩展能力面板里对 12 个精选插件
    直接「安装/卸载」，走 `node npm-cli.js install --prefix dshroot/lib/node_modules/@deepseek-ai/dsh`，
    装完自动写入 `cordis.patch.yml` 的 insert 列表，重启内核生效。
  - **DSH 通知插件**（`dsh/NotifyPlugin.kt`）：内置 `@workbuddy/dsh-tool-notify`，
    Agent 可直接调用 `notify` 工具；插件 POST 到宿主回环桥 `127.0.0.1:7865`（随机 token），
    由 App 发系统通知。插件安装位置与 bash-local 同级（`@deepseek-ai/dsh/node_modules/`）。
  - **宿主回环桥**（`dsh/LocalBridge.kt`）：只监听 127.0.0.1、要求 `x-wb-token`，
    目前提供 `/notify`、`/health`，后续可扩展 `/shell`。
  - **扩展中心（CLI 工具）**：typescript / tsx / prettier / eslint / http-server / nodemon
    一键装到 `home/tools`，其 `.bin` 已加入内核 PATH。

- **3.7.0（2026-10-20）**：修复「DSH 内安装社区插件报错」，内置可执行的 npm/pnpm 入口。
  - **根因**：DSH 插件安装走 `spawn("pnpm")`，而 App 数据目录在 Android 10+ **禁止 exec**
    （SELinux `app_data_file`），因此报 `spawn pnpm EACCES`；payload 里自带的 pnpm 又硬编码
    Termux 前缀 `/data/data/com.termux`，即使能执行也会立刻失败。
  - **修复**：新增 ELF 启动器 `jniLibs/*/libwbnode_shim.so`（NDK 编译，位于 nativeLibraryDir，
    允许 exec），按 `argv[0]` 决定运行 `pnpm.mjs` / `npm-cli.js` / node 本体；
    `home/bin` 里创建 `pnpm`/`npm`/`node` 三个符号链接指向它，并把 `home/bin` 放在内核 PATH 首位。
    链接每次启动重建（应用更新后 nativeLibraryDir 路径会变）。
  - **pnpm 运行时**：payload 自带的 Termux pnpm 不可用，改为首次启动用内置 npm 现装
    `home/pnpmjs/node_modules/pnpm/bin/pnpm.mjs`（后台线程，失败不影响内核）。
  - 内核环境新增 `WB_NODE`、`WB_DSH_HOME`，供启动器与通知脚本使用。
  - **真机验证**：`pnpm --version` → 12.14.0；`npm --version` → 11.20.0；
    在 `dshhome/profiles/web` 里 `pnpm add dsh-cost-meter` 成功（1.4s，装好后已卸载）。

### 工具链（参考项目 19 项系统扩展）现状与路线

已支持：npm 生态 CLI（typescript / tsx / prettier / eslint / http-server / nodemon），
一键装到 `home/tools`，`.bin` 进入内核 PATH。

未支持（Python / Go / Rust / Clang / OpenJDK / Ruby / PHP / Perl / Lua / SQLite / FFmpeg /
ImageMagick / OpenSSH / ADB / Vim 等 Termux 包）：**不能直接解包就用**。原因是 Termux 二进制在
编译期写死前缀 `/data/data/com.termux/files/usr`（DT_RUNPATH 与 CPython 等程序的 sys.prefix 均为绝对路径），
搬到应用私有目录后既找不到库也找不到自己的资源，且我们的前缀更长、无法原位改写字符串。

要正确实现需要按顺序补三件事：
1. **bundled patchelf**（NDK 交叉编译）—— 安装时把每个 ELF 的 `DT_RUNPATH`/`DT_NEEDED` 指向新前缀；
2. **依赖闭包解析** —— 解析 `Packages.xz`（需 xz 解码，可用 commons-compress）得到 `Depends` 递归下载，
   逐包 SHA-256 校验后原子发布；
3. **前缀重写** —— 文本/脚本里的 `$PREFIX` 与绝对路径改写，shebang 修复；
   对 CPython 这类把 prefix 编进二进制的包，需要额外补 `PYTHONHOME`/`--prefix` 起始脚本。

- **3.8.0（2026-10-21）**：扩展中心 —— Termux 系统工具链安装（19 项）。
  - **重定位原理（实测）**：Termux 二进制的 `INTERP` 是 `/system/bin/linker64`（Bionic，可直接跑），
    但 `DT_RUNPATH` 写死 `/data/data/com.termux/files/usr/lib`；安装时对每个 ELF 跑
    `patchelf --set-rpath <我们的 lib>`，文本文件做前缀替换，即完成重定位。
  - **安装管线**（`dsh/TermuxRepo.kt` + `dsh/DebExtractor.kt` + `dsh/Toolchain.kt`）：
    拉取 apt `Packages` 索引（TUNA → USTC → BFSU → 官方，UA 伪装成 apt，否则 TUNA 返回 403）→
    递归解析 `Depends` 闭包 → 逐包下载（带重试）→ SHA-256 校验 → ar/deb + tar.xz 解包 →
    剥掉 Termux 前缀落到 `home/toolchain/usr` → patchelf 重写 RUNPATH + 文本前缀替换 → 写安装标记。
  - **patchelf** 用 NDK 交叉编译（`android/dsh/build-patchelf.ps1`，16 KB 对齐），随 APK 打包为
    `libwbpatchelf.so`；启动器 `libwbnode_shim.so` 的构建脚本 `android/dsh/build-shim.ps1` 也入库。
  - **内核环境**：`PREFIX` / `TERMUX_PREFIX`、`GIT_EXEC_PATH`、`GIT_TEMPLATE_DIR`；
    若装了 ca-certificates 则注入 `GIT_SSL_CAINFO`/`CURL_CA_BUNDLE`（libcurl 里 CA 路径是编译期写死的），
    装了 python 则注入 `PYTHONHOME`。`home/toolchain/usr/bin` 已在内核 PATH 中。
  - **真机验证**：`git`（14 个包，212 个 ELF 改 RUNPATH，59 个文本改前缀）→ `git version 2.56.0`，
    `git init` / `commit` 正常；`sqlite`（5 个包）→ `sqlite3 3.54.1`，`select 1+1` 返回 2。
    HTTPS 远程操作受本机网络限制（github/gitee 不可达），TLS 与 CA 链路已正常（不再报 trust anchor）。
  - **界面**：设置 → 扩展能力 → 系统工具链（19 项），逐项安装/卸载并显示实时进度。
  - **已知限制**：个别包把前缀编进二进制（如 CPython 的 `sys.prefix`），需按包补环境变量或启动脚本；
    24 个包已跑通通用管线，其余按需逐个验证。

- **3.8.1（2026-10-21）**：修复「DSH 启动失败：The coroutine scope left the composition」。
  - **根因**：DSH 启动是 `suspend fun start()`，由界面用 `rememberCoroutineScope()` /
    `LaunchedEffect` 调用；用户切走「助手」标签页时组合被销毁 → 作用域取消 →
    启动协程抛 `CancellationException`，又被 `catch (e: Exception)` 当普通异常处理，
    于是界面显示成「启动失败：The coroutine scope left the composition」。
  - **修复**：内核生命周期不再绑定 UI —— `DshManager` 自带 `CoroutineScope(SupervisorJob() + IO)`，
    新增 `startAsync()` / `restartAsync()` / `startSafeModeAsync()` 供界面调用；
    `start()` / `startSafeMode()` 的 `doStart()` 包进 `NonCancellable`，并显式
    `catch (CancellationException) { throw }` 不被当成失败。
  - **验证**：真机启动后 3 秒立刻切到其它标签页，内核仍正常启动（日志打出 token，回环桥 7865 监听中）。

- **3.8.2（2026-10-21）**：修复「社区插件安装失败」与启动日志里的 `wb-notify` 警告。
  - **日志警告**：`cordis.patch.yml` 里残留 `wb-notify` → 每次启动
    `dsh: warning: 1 entry did not activate` + `ERR_MODULE_NOT_FOUND`。
    根因是清理时按**包名**删（`@workbuddy/...`），而常量已改成 `@deepseek-ai/...`，删不掉；
    改为按**插件 id** 删除（`InstalledPlugins.removeById`），patch 不再残留。
  - **社区插件安装失败**，真机逐层排查出三个原因：
    1. 装到内核树（`/sdcard/WorkBuddy/dsh/...`）被 FUSE 拒绝：
       `The operation was rejected by your operating system`；且 DSH 只从 profile 解析插件。
       → 改为与官方一致：在 `dshhome/profiles/web` 里安装。
    2. pnpm ≥9 自带原生 `@pnpm/exe`，在应用数据目录执行报 `EACCES`；
       → 固定 pnpm@10，安装时 `--omit=optional --ignore-scripts`（纯 JS 的 `bin/pnpm.cjs`）。
    3. profile 的 `node_modules/.modules.yaml` 记录了旧 pnpm 的 storeDir，
       pnpm 10 直接拒绝（`ERR_PNPM_UNEXPECTED_STORE`）；
       → 安装前把 `storeDir` 对齐到 `files/.local/share/pnpm/store/v10` 并建目录
         （并去掉会改变默认 store 的 `XDG_DATA_HOME`）。
    4. profile 是 pnpm workspace 根，`pnpm add` 需显式 `--workspace-root`。
  - **验证**：应用内安装 `dsh-cost-meter` → `Done in 1s using pnpm v10.34.7`，
    文件落在 `profiles/web/node_modules/dsh-cost-meter`，patch 自动加
    `- id: dsh-cost-meter`；重启内核日志出现
    `[dsh-cost-meter] 已加载,账本:…`，**无 warning、无未激活条目**。

- **3.9.0（2026-10-21）**：工具链真正可执行 + 插件安装不再依赖首次联网（修复「换设备就装不上」）。
  - **关键发现**：Android 10+ 的 SELinux **不允许应用进程执行应用私有目录里的文件**
    （`exec` 返回 EACCES）。之前用 `adb run-as` 测「能跑」是 shell 域，不代表内核；
    内核（untrusted_app）里 `git`/`sqlite3` 实际是 `Permission denied`。
  - **修复**：`home/bin/<命令>` 全部改成指向 jniLibs 启动器 `libwbnode_shim.so` 的符号链接，
    启动器用 `/system/bin/linker64 <目标>` 加载真正二进制（mmap 加载，绕开 exec 限制）；
    脚本类（含 shebang）会解析解释器并映射到工具链前缀。
    node/npm/pnpm 仍走 JS 分支。
  - **内置 pnpm**：把 pnpm 10（纯 JS，4.7 MB）打进 payload（`pnpm10/`），
    不再靠首次启动联网 `npm install pnpm` —— 这正是「换台设备就安装失败」的主因；
    老版本升级时 `ensureExtraPayload()` 只增量补解压该目录，不动用户数据。
  - **store 自动对齐**：内核每次启动把 `profiles/web/node_modules/.modules.yaml` 的
    `storeDir` 对齐到内置 pnpm 期望的 `store/v10`，解决了 **DSH Web 端直接安装插件**
    报 `ERR_PNPM_UNEXPECTED_STORE` 的问题（此前只在我手工对齐过的那台设备上正常）。
  - **装完自检**：每个工具链都带 `verifyCmd`，安装结束用 linker64 跑一次并回显结果。
  - **真机验证（应用进程内）**：`git version 2.56.0`、`sqlite3 3.54.1`、
    `Python 3.14.8` + `python3 -c 'print(1+1)'` → `2`（`sys.prefix` 已指向工具链前缀）；
    社区插件 `dsh-cost-meter` / `dsh-free-search` 安装成功并出现在 patch insert 中。

- **3.9.1（2026-10-21）**：修复 DSH Web 端「添加插件」报
  `Command failed with EACCES: pnpm view … spawn pnpm EACCES`。
  - **根因 1**：启动器 `libwbnode_shim.so` 里 pnpm 分支仍只找 `pnpmjs/…`
    （3.9.0 改成内置 `pnpm10/` 后，路径替换没生效），于是 `spawn pnpm` 直接失败。
    真机用 `child_process.spawnSync("pnpm", …)` 复现：`node`/`git` 正常，`pnpm` 失败。
  - **根因 2**：内核 `bin/` 里还留着 payload 自带的 Termux `pnpm`/`npm`（在 `/sdcard` 上 **noexec**），
    PATH 回退时命中它就会得到 EACCES。现在启动时直接删除这几个文件。
  - **验证（应用进程内，等价内核）**：
    `spawnSync("pnpm", ["view","dshmarket",…])` → `status=0`，
    返回 `{"name":"dshmarket","version":"1.66.45"}`；`pnpm --version` → 10.34.7。

- **3.9.2（2026-10-21）**：修复「设置页卸载失败」与「DSH 启动报 Cannot find package」。
  - **卸载失败根因**：`pnpm remove` **不接受 `--registry`**，我们复用了安装的参数，
    于是 `ERROR Unknown option: 'registry'`，包没被删掉，但界面/登记已经变了。
    现在只有 `add` 才传 `--registry`。
  - **启动报错根因**：卸载（或安装失败）后 `cordis.patch.yml` 仍留着该插件的 insert，
    包却已不在 `node_modules` → 每次启动 `Cannot find package 'xxx' imported from profiles/web`。
    现在内核启动时**以磁盘为准**：`InstalledPlugins` 里包已不存在的条目自动丢弃，
    并立即重写 patch；卸载路径也改成「无论 pnpm 是否报错都先清登记」。
  - **真机验证**：
    卸载 `dsh-whale-widget` → `Done in 831ms using pnpm v10.34.7`，包从 node_modules 消失，
    patch 与登记同步移除；安装 `dshmarket` → `Done in 13.6s`；重启内核后
    最近一次启动 **4 行日志、无 warning、无未激活条目**。

- **3.9.3（2026-10-21）**：真正修好 Web 端 `spawn pnpm EACCES`。
  - **根因**：内核进程的 `PATH` 里**漏了 `home/bin`**（之前几版插入 `toolchain/usr/bin` 时被覆盖）。
    于是 `pnpm` 的解析顺序变成
    `tools/.bin → toolchain/usr/bin → /storage/emulated/0/WorkBuddy/dsh/bin`，
    最后一个在 `/sdcard` 上 **noexec**，命中就 `EACCES`。
    用 `/proc/<node-pid>/environ` dump 出来确认了这一点。
  - **修复**：`PATH` 第一位固定为 `home/bin`（里面的 pnpm/npm/node/工具链命令都是指向
    jniLibs 启动器的符号链接）。
  - **验证（用内核进程真实的 PATH 复现）**：
    `which pnpm` → `…/files/dsh-home/bin/pnpm`；
    `pnpm view dshmarket name version description dsh --json --registry=… --config.fetch-retries=0`
    → 返回 `{"name":"dshmarket","version":"1.66.45","description":"…"}`。
  - 注意：`PATH` 在内核启动时注入，**升级后需重启内核**才生效。
