<p align="center">
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk">
    <img src="assets/brand/logo.png" width="116" height="116" alt="Workbuddy Agent" />
  </a>
</p>

<h1 align="center">Workbuddy Agent</h1>

<h3 align="center">把 Go 网关、账号池面板与 Agent 内核塞进一个 APK</h3>

<p align="center">
  <sub>One APK that bundles an OpenAI-compatible Go gateway, a native account-pool panel and the DSH agent kernel.<br/>
  No PC, no Docker, no server — install it, and the phone <i>is</i> the backend.</sub>
</p>

<p align="center">
  内置 Go 网关 · 账号池调度 · OpenAI 兼容 SSE · 原生助手 · DSH 内核 · 虚拟屏 · Shizuku 特权通道 · 插件市场 · 崩溃取证
</p>

<p align="center">
  <b>简体中文</b> · <a href="README.en.md">English</a>
</p>

<p align="center">
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk/releases/latest"><b>⬇️ 下载安装包</b></a> ·
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk/issues"><b>🐞 问题反馈</b></a> ·
  <a href="CHANGELOG.md"><b>📜 更新日志</b></a> ·
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk/releases"><b>🗂 全部版本</b></a>
</p>

<p align="center">
  <sub>
    <a href="android/README.md">🧱 应用说明</a> ·
    <a href="android/AGENT_SPEC.md">🧠 Agent 设计</a> ·
    <a href="android/DESIGN_SPEC.md">🎨 UI 设计</a> ·
    <a href="THIRD_PARTY.md">📦 第三方组件</a> ·
    <a href="LICENSE">⚖️ MIT 许可</a>
  </sub>
</p>

<!-- ─────────────────────────────  徽标：核心  ───────────────────────────── -->
<p align="center">
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk/releases/latest">
    <img alt="Release" src="https://img.shields.io/github/v/release/Hy-ou/workbuddy-agent-apk?style=for-the-badge&label=RELEASE&labelColor=1E1B4B&color=6366F1&logo=android&logoColor=white" />
  </a>
  <img alt="Platform" src="https://img.shields.io/badge/PLATFORM-Android%208.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
  <img alt="APK size" src="https://img.shields.io/badge/APK-102.8%20MiB-0EA5E9?style=for-the-badge&logo=androidstudio&logoColor=white" />
  <img alt="License" src="https://img.shields.io/badge/LICENSE-MIT-22C55E?style=for-the-badge&logo=opensourceinitiative&logoColor=white" />
</p>

<p align="center">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white" />
  <img alt="Compose" src="https://img.shields.io/badge/Jetpack%20Compose-BOM%202024.10.01-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" />
  <img alt="Go" src="https://img.shields.io/badge/Go-1.22%20%2B%20cgo-00ADD8?style=flat-square&logo=go&logoColor=white" />
  <img alt="Node runtime" src="https://img.shields.io/badge/Node.js-%E5%86%85%E7%BD%AE%E8%BF%90%E8%A1%8C%E6%97%B6-5FA04E?style=flat-square&logo=nodedotjs&logoColor=white" />
  <img alt="DSH" src="https://img.shields.io/badge/DSH%20Kernel-0.2.1--rc.2-8B5CF6?style=flat-square" />
  <img alt="Gradle" src="https://img.shields.io/badge/Gradle-8.10.2-02303A?style=flat-square&logo=gradle&logoColor=white" />
</p>

<p align="center">
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk/stargazers">
    <img alt="Stars" src="https://img.shields.io/github/stars/Hy-ou/workbuddy-agent-apk?style=flat&logo=github&label=Stars&color=F59E0B" />
  </a>
  <img alt="Downloads" src="https://img.shields.io/github/downloads/Hy-ou/workbuddy-agent-apk/total?style=flat&logo=github&label=Downloads&color=22C55E" />
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk/commits/main">
    <img alt="Last commit" src="https://img.shields.io/github/last-commit/Hy-ou/workbuddy-agent-apk?style=flat&logo=git&label=Last%20Commit&color=64748B" />
  </a>
</p>

<p align="center">
  <img src="assets/screenshots/overview.jpg" width="42%" alt="总览：账号池状态、剩余积分、快捷操作与账号健康" />
  &nbsp;&nbsp;
  <img src="assets/screenshots/dsh-session.jpg" width="42%" alt="DSH 内核控制台：一次 12 步的工具调用会话" />
</p>

> **这是开源免费软件。** 本项目以 MIT 许可发布，作者不收费、也未授权任何第三方代售。
> 如果你是**付费**拿到的（「激活码」「永久会员」「代购打包」都算），请立即联系卖家退款——
> 唯一发布地址是 [github.com/Hy-ou/workbuddy-agent-apk/releases](https://github.com/Hy-ou/workbuddy-agent-apk/releases)。

| 目录 | | | |
|:--|:--|:--|:--|
| [这是什么](#这是什么) | [核心能力](#核心能力) | [界面预览](#界面预览) | [快速开始](#快速开始) |
| [技术栈](#技术栈) | [架构与运行时](#架构与运行时) | [目录结构](#目录结构) | [权限说明](#权限说明) |
| [使用要点](#使用要点) | [测试与质量](#测试与质量) | [版本演进](#版本演进) | [已知限制](#已知限制) |
| [下载与发布](#下载与发布) | [参与贡献](#参与贡献) | [致谢与许可](#致谢与许可) | [⬆ 回到顶部](#workbuddy-agent) |

---

## 这是什么

[workbuddy2api-panel](https://github.com/linguo2625469/workbuddy2api-panel) 的 Go 网关 + 原生 Android 面板 +
[DeepSeek Harness（DSH）](https://github.com/deepseek-ai/deepseek-harness) 内核，被打包成**一个能在手机上独立运行的 APK**：

- **不需要电脑**：网关跑在手机里，`127.0.0.1:7863`，随机 `sk-` 密钥，外部不可见；
- **不需要 Docker**：Go 服务端交叉编译成 `libwb2api.so`，由 App 当子进程托管；
- **不需要服务器**：账号池、签到、任务、日志、审计全部落在本机；也支持连接已有的远程实例；
- **自带 Agent**：原生助手（轻量 SSE）与 DSH 内核（完整控制台：会话 / 工具 / 终端 / 浏览器）二选一。

```mermaid
flowchart LR
  subgraph P["一台手机 · com.workbuddy2api.panel"]
    direction TB
    UI["管理面板 Compose<br/>6 个一级 Tab + 6 个二级页"]
    GW["内置 Go 网关<br/>127.0.0.1:7863"]
    AG["原生助手<br/>SSE 流式直连"]
    DK["DSH 内核<br/>Node 进程 :8300+"]
    VD["虚拟屏 / 无障碍<br/>Shizuku 特权通道"]
  end
  UP[("上游账号池")]
  UI -->|"/panel/api/*"| GW
  UI -->|"/v1/*"| GW
  GW -->|"OpenAI 兼容"| UP
  AG -->|"/v1/chat/completions"| GW
  AG -->|"wb_vdisplay / 无障碍"| VD
  DK -->|"wb_* 工具"| VD
  DK -.->|"WebView 承载控制台"| UI
```

<details>
<summary><b>纯文本架构图（终端 / 纯文本阅读器）</b></summary>

```text
[手机 · com.workbuddy2api.panel]
├─ 管理面板（Compose × 6 Tab）
│   ├─▶ 内置 Go 网关 libwb2api.so ── /panel/api/* · /v1/* ──▶ 上游账号池
│   └─▶ 原生助手（SSE）── /v1/chat/completions ──▶ 内置 Go 网关
├─ DSH 内核（独立 Node 进程 127.0.0.1:8300+）
│   └─ WebView 承载完整控制台：会话 / 工具 / 终端 / 浏览器 / 16,288 文件内核树
└─ 虚拟屏 · 无障碍 · Shizuku 特权通道
    └─ 读屏 · 点击 · 输入 · 滚动 · 后台虚拟屏（不影响真机）
```

</details>

---

## 核心能力

| 模块 | 一句话 | 关键实现 |
|---|---|---|
| 🛰️ 内置网关 | OpenAI 兼容 API、账号池调度、签到/余额/旅行/活动/保活、请求审计 | Go + cgo 交叉编译为 `libwb2api.so`，前台服务保活 + 崩溃自愈 |
| 🎛️ 管理面板 | 6 个一级 Tab + 6 个二级页，按手机手势与密度重排 | Jetpack Compose + Material 3，深/浅色双主题 |
| 💬 原生助手 | 流式对话、多会话、模型选择、手机操作工具 | SSE 客户端 + 无障碍服务（最多 4 轮工具调用） |
| 🧠 DSH 内核 | 完整 DeepSeek Harness 控制台：会话、工具、终端、浏览器 | 独立 Node 进程 + jniLibs + WebView，一次性 token 换取 cookie |
| 🖥️ 虚拟屏 | Agent 在后台显示里操作 App，真机照常使用 | Shizuku 侧 `app_process` 持有 off-screen VirtualDisplay |
| 🧩 扩展中心 | npm 包、社区插件、Termux 工具链一键安装 | `patchelf` + 前缀替换，插件源码随 APK 落地 |
| 🛡️ 稳定性工程 | 键盘避让、渲染进程死亡接管、内核单实例、崩溃取证 | IME 三条通道互斥、`onRenderProcessGone` 返回 `true` |

### 网关（内置 Go 服务）

- 完整移植 workbuddy2api 的 Go 网关，交叉编译为 Android 可执行文件，由 App 以子进程方式托管。
- 监听 `127.0.0.1:7863`，随机生成并持久化 `sk-` API Key，只对本机可见。
- 兼容 OpenAI 协议：`/v1/models`、`/v1/chat/completions`（流式 SSE）。
- 前台服务保活 + 崩溃自愈 + 端口占用改写 + 日志轮转（8 MB，保留尾 512 KB）。
- 支持**接管已有网关**：检测到旧实例 `/healthz` 返回 `workbuddy2api` 时直接复用，避免重复启动。

### 管理面板（Jetpack Compose）

- **6 个一级 Tab**：总览 / 账号 / 助手 / 任务 / 日志 / 设置。
- **总览**：账号池可用率、并发与在途、积分汇总、快捷操作（签到 / 余额 / 旅行 / 活动 / 保活）、按风险排序的账号健康。
- **账号**：搜索与状态筛选、卡片详情、单账号动作（签到 / 余额 / 暂停 / 恢复 / 禁用 / 解冻 / 移除）；
  「添加账号」支持浏览器 OAuth 登录，以及与 Web 端一致的 **cockpit tools JSON 批量导入**
  （系统文件选择器选文件，成功 / 跳过 / 错误逐条回显）。
- **任务**：队列进度、扫描待办、按账号接受、一键完成、领取。
- **日志**：运行日志（频道筛选 / 自动刷新 / 点击复制）与请求审计（指标 + 明细 + 结果筛选）。
- **设置**：连接、外观、刷新间隔、文件访问、运行体检、扩展能力、虚拟屏、DSH 工具、助手引擎、服务器二级页、关于。
- **二级页**：服务器配置、用量统计、积分套餐、模型探测、校园券码、虚拟屏控制台。

### 原生助手

- 走网关的 OpenAI 兼容接口，SSE 流式输出，支持多会话、模型选择、系统提示词预设。
- 内置无障碍工具调用（`screen / tap / type / scroll / back / home`），最多 4 轮，用于真实的手机自动化。
- 无障碍只读控件树，不截图、不上传；工具结果仅保存在本机会话里，JSON 持久化，重启不丢。

### DSH 内核（独立进程）

- 内置 Node 运行时（47 MB）与 10 个依赖库，打成 `jniLibs`（Android 10+ 唯一可执行位置）。
- 内核树（**16,288 个文件**，解压后约 188 MB）压缩为 53.2 MB 资产包，首启解压约 2~3 秒。
- 以独立进程运行 `dsh web`，解析一次性 token URL，用 WebView 承载完整控制台。
- 「设置 → 助手引擎」可在**原生助手 / DSH 内核**之间切换，选择持久化。
- 「设置 → 文件访问」申请 `MANAGE_EXTERNAL_STORAGE`，授权后工作区切到 `/storage/emulated/0/WorkBuddy`。
- **内置移动端插件** `@workbuddy/dsh-mobile`：给内核补上真正能跑的执行通道
  （`wb_sh` = `/system/bin/sh`、`wb_shizuku` = Shizuku uid 2000、`wb_env` 体检、`wb_notify` 通知），
  并把「这台手机有什么」写成 system prompt 里的环境手册，避免 Agent 反复调用不存在的 `bash`。
- **两种布局**：默认标准布局（保留 DSH 顶栏、底部 6 Tab 与系统状态栏）；点顶栏「全屏使用」进入沉浸全屏
  （隐藏顶栏 / 底部导航 / 系统栏，页面顶到 y=0），顶部居中浮动「退出全屏」按钮避让挖孔，返回键优先退出全屏。
- **工程化兜底**：内核单实例收敛、插件开关、安全模式、备份 / 还原、我的补丁、WebView 渲染进程死亡重建、crashpad 转储取证。

### 虚拟屏（Agent 后台操作，不影响真机）

- 由 **Shizuku 侧的 `app_process` 服务**创建并持有一块 off-screen VirtualDisplay（shell/root 是 display owner），
  Agent 把 App 启动到这块屏上操作，真机屏幕照常使用，两边互不干扰。
- 「设置 → 虚拟屏」提供控制台：开启 / 关闭、三种预设分辨率、实时画面（1.5 s 自动刷新，可关）、
  点画面远程点按、文字 / 返回 / 桌面注入、应用搜索与一键启动。
- DSH 工具：`wb_vdisplay`（status/start/stop/apps/launch）、`wb_vscreen`（截图）、`wb_vinput`（tap/swipe/key/text）；
  原生助手提供同名能力。
- 启动会先结束该 App 在真机上的实例，再在虚拟屏重新打开，并在 2 秒后核对任务实际落点；
  微信等拒绝副屏的 App 会明确报错，不再假成功。
- 前置：Android 8+ 且 Shizuku 已授权（创建 / 截图 / 启动 / 输入都走它）。

### 扩展与工具链

| 能力 | 说明 |
|---|---|
| npm 包管理 | 内置 npm，扩展中心可直接安装 / 卸载社区插件 |
| 社区插件清单 | 随版本更新的插件目录，一键安装到 `dshhome` |
| Termux 工具链 | 19 项系统工具重定位安装（`patchelf` + 前缀替换），补齐 `git` / `python` 等 |
| 启动器 shim | `home/bin` 固定 PATH 首位，`node` / `npm` / `pnpm` / 工具链 / `bash` 兜底到 mksh |
| AI 通知 | `wb_notify` 工具 + 通知通道，Agent 可主动推送任务结果 |

---

## 界面预览

<p align="center">
  <img src="assets/screenshots/accounts.jpg" width="31%" alt="账号：搜索、状态筛选与额度卡片" />
  &nbsp;
  <img src="assets/screenshots/assistant.jpg" width="31%" alt="原生助手：流式对话与会话列表" />
  &nbsp;
  <img src="assets/screenshots/tasks.jpg" width="31%" alt="任务：队列进度与待办扫描" />
</p>

<p align="center">
  <img src="assets/screenshots/logs.jpg" width="31%" alt="日志：运行日志与请求审计" />
  &nbsp;
  <img src="assets/screenshots/settings.jpg" width="31%" alt="设置：连接、文件访问、运行体检与扩展能力" />
  &nbsp;
  <img src="assets/screenshots/settings-files.jpg" width="31%" alt="设置二级页：文件访问与扩展能力" />
</p>

| 页面 | 看点 |
|---|---|
| 总览 | 账号池可用率、剩余积分、快捷操作（全部签到 / 刷新余额 / 全部旅行 / 全部活动 / 全部保活）、账号健康与最近日志 |
| 账号 | 状态筛选与搜索、额度进度、请求 / Token / 延迟指标，底部弹层详情与单账号动作 |
| 助手 | 流式输出、多会话、模型切换；顶部常驻本地网关状态条 |
| DSH 内核 | 独立 Node 进程承载完整控制台：一次 12 步工具调用、213K token 上下文、对话 / 轨迹切换 |
| 任务 | 队列进度、扫描待办、按账号接受与一键完成 |
| 日志 | 运行日志频道筛选、请求审计指标与结果筛选 |
| 设置 | 连接、外观、刷新、文件访问、运行体检、扩展能力、虚拟屏、DSH 工具、助手引擎 |

> 截图取自真机运行，账号标识与额度已脱敏（`NULL` / `90985b0b`）；具体样式与数值以实际版本为准。

---

## 快速开始

### 直接安装

```bash
# 从 Release 页面下载对应 APK 后安装
adb install -r Workbuddy-Agent-3.15.0.apk
```

首次启动后：自动拉起内置网关（`127.0.0.1:7863`），在「账号」页登录添加账号
（也可在「添加账号 → 导入 JSON」中选 cockpit tools 导出的账号数组，或本面板「导出 / 批量导出」的凭证 JSON），
即可使用；「助手」页默认为原生对话，可在「设置 → 助手引擎」切换为 DSH 内核。

### 从源码构建

#### 前置条件

| 依赖 | 版本 | 说明 |
|---|---|---|
| JDK | 17+ | Gradle / AGP 要求 |
| Android SDK | Platform 35 + Build-Tools 35 | `ANDROID_HOME` 指向 SDK |
| Android NDK | r27（27.3.x） | 交叉编译 Go 二进制（cgo） |
| Go | 1.22+ | 构建内置网关 |
| PowerShell | 7+ | 构建脚本（Windows 已验证） |

> 仓库不包含大体积二进制（`libwb2api.so`、`libdshnode.so`、`payload-dsh.zip`），需按下面步骤生成。

#### 构建步骤

```powershell
# 1) 交叉编译 Go 网关 → app/src/main/jniLibs/{arm64-v8a,x86_64}/libwb2api.so
#    需要 workbuddy2api-panel 的 Go 源码：默认取工作区同级仓库（..\workbuddy2api-panel），
#    也可用 -SourceRoot <panel 仓库根> 显式指定；脚本会把源码 rev 打进日志便于溯源。
#    注意：上游 main 已移除 DSH 指纹脱敏逻辑（sanitizeHarnessRewrites）；
#    本项目构建用的是本地已打补丁的 panel 仓库，直接用上游源码会重新出现 content blocked WARN。
pwsh android/build_gateway.ps1

# 2) 打包 DSH 运行时：改写 ELF 依赖名 → jniLibs；内核树 → assets/payload-dsh.zip
#    首次会自动下载官方 payload（154 MB）
pwsh android/dsh/pack_dsh.ps1

# 2.1) 当前 0.3.0-rc.2 内核：用官方桌面端 0.3.0-rc.2 的 dsh/node_modules 重新生成 payload
#      （自动应用 android/dsh/kernel-patches-0.3.0-rc.2 的 Android 补丁并裁剪）
pwsh android/dsh/pack_kernel.ps1 -KernelNodeModules <解压后的 dsh/node_modules 路径>

# 3) 构建 APK（release 用 debug 签名，可直接安装）
cd android
./gradlew testDebugUnitTest lintDebug assembleRelease
```

产物：`android/app/build/outputs/apk/release/app-release.apk`（约 103 MiB）。

#### 体积构成

| 组成 | 体积 |
|---|---|
| Node 运行时 + 依赖库（jniLibs） | 约 90 MB 未压缩（APK 内约 40 MB） |
| DSH 内核树（`assets/payload-dsh.zip`） | 53.2 MB |
| 其余（Kotlin / Compose / 资源） | 约 5 MB |

首次启动会把内核树解压到 `files/dsh`（约 188 MB 内部存储），后续启动直接复用。

---

## 技术栈

| 项 | 版本 |
|---|---|
| 应用包名 | `com.workbuddy2api.panel` |
| 应用版本 | **3.15.0**（versionCode 40） |
| minSdk / targetSdk / compileSdk | 24 / 35 / 35 |
| ABI | `arm64-v8a`、`x86_64` |
| Kotlin | 2.0.21 |
| AGP / Gradle | 8.7.3 / 8.10.2 |
| Compose | BOM 2024.10.01（Material3 1.3.1） |
| 协程 / 序列化 | 1.9.0 / 1.7.3 |
| OkHttp / DataStore | 4.12 / 1.1.1 |
| DSH 内核 | 0.3.0-rc.2（Node 26.4.0 运行时来自官方 Android payload） |
| 内置网关 | workbuddy2api（Go，cgo，`-tags timetzdata`） |

---

## 架构与运行时

| 组件 | 进程 / 载体 | 地址 | 说明 |
|---|---|---|---|
| 管理面板 | App 主进程（Compose） | — | 直连本机网关 |
| 内置网关 | `libwb2api.so` 子进程 | `127.0.0.1:7863` | 由 `LocalGatewayManager` 拉起，`GatewayService` 保活 |
| 原生助手 | App 主进程 | `127.0.0.1:7863/v1` | SSE 直连网关，无障碍服务提供手机操作 |
| DSH 内核 | `libdshnode.so` 子进程 | `127.0.0.1:8300+` | 由 `DshManager` 拉起，端口冲突自动顺延 |
| DSH 控制台 | WebView | 一次性 token URL | token 只加载一次，之后走 cookie |
| 虚拟屏服务 | Shizuku 侧 `app_process` | — | 持有 off-screen VirtualDisplay，独立于 App 生命周期 |

网关工作目录：`files/gateway/`（`config.json`、认证缓存、`data/`、`gateway.log`、`cacert.pem`）。
DSH 目录：`files/dsh/`（内核树、`dshhome`、`dsh-web.log`、`dsh-node.pid`）。

---

## 目录结构

```text
workbuddy-agent-apk/
├── README.md                     ← 本文档（English: README.en.md）
├── CHANGELOG.md                  ← 版本开发记录
├── THIRD_PARTY.md                ← 第三方组件与许可
├── assets/
│   ├── brand/logo.png            ← 品牌图标（与应用图标同源）
│   └── screenshots/              ← 界面预览图
└── android/
    ├── build_gateway.ps1         ← Go 网关交叉编译脚本
    ├── README.md                 ← 应用级详细说明
    ├── AGENT_SPEC.md             ← 助手 / Agent 设计稿
    ├── DESIGN_SPEC.md            ← UI 设计稿
    ├── dsh/pack_dsh.ps1          ← 旧 0.2.1 内核/运行时打包脚本（含 ELF 补丁器）
    ├── dsh/pack_kernel.ps1       ← 0.3.0-rc.2 内核 payload 打包（裁剪 + Android 补丁）
    ├── dsh/kernel-patches-0.3.0-rc.2/ ← 内核 Android 补丁 overlay
    ├── dsh/shim.c                ← home/bin 启动器（node/npm/pnpm/工具链/bash）
    ├── dsh/assets/dsh-plugins/   ← 随 APK 落地的 DSH 插件源码（wb-mobile）
    ├── dsh/tests/                ← 插件离线自检（node …selftest.mjs）
    └── app/src/
        ├── main/java/com/workbuddy2api/panel/
        │   ├── MainActivity.kt           ← 入口（edge-to-edge、通知权限、调试用 tab/mode extra）
        │   ├── WbApplication.kt
        │   ├── gateway/                  ← 内置网关管理 + 前台服务
        │   ├── data/                     ← 数据层（DataStore、仓库、原生助手 SSE 客户端）
        │   ├── agent/                    ← 无障碍服务与手机工具
        │   ├── dsh/                      ← DSH 进程、插件、备份、补丁、工具链、通知
        │   ├── vdisplay/                 ← 虚拟屏（Shizuku 侧服务 + PNG 帧）
        │   ├── util/                     ← 格式化、URL 等工具
        │   └── ui/
        │       ├── theme/ components/ state/
        │       ├── shell/                ← 底部导航 + 路由 + IME 状态
        │       ├── overview/ accounts/ tasks/ logs/ connect/
        │       ├── settings/             ← 设置页与二级页（配置/用量/套餐/探测/券码）
        │       ├── assistant/            ← 原生助手界面
        │       ├── dsh/                  ← DSH 控制台（WebView）
        │       └── vdisplay/             ← 虚拟屏控制台
        ├── main/res/                     ← 主题、图标、无障碍配置
        └── test/                         ← 76 个单元测试 + 真机 live fixture
```

---

## 权限说明

| 权限 | 用途 |
|---|---|
| `INTERNET` / `ACCESS_NETWORK_STATE` | 访问网关与上游 |
| `FOREGROUND_SERVICE`(+`SPECIAL_USE`) / `WAKE_LOCK` | 网关前台保活（specialUse 无 6 小时配额；wakelock 挡锁屏 CPU 休眠） |
| `POST_NOTIFICATIONS` | 网关 / 内核运行通知 |
| `MANAGE_EXTERNAL_STORAGE` | 让 DSH 检索、读写手机文件（设置页申请） |
| `READ/WRITE_EXTERNAL_STORAGE`（maxSdk 32/29） | Android 10 及以下的等价能力 |
| 无障碍服务（可选） | 原生助手的 `screen / tap / type / scroll …` 工具 |
| Shizuku 授权（可选） | 虚拟屏创建 / 截图 / 启动 / 输入、特权通道 `wb_shizuku` |

> `MANAGE_EXTERNAL_STORAGE` 在 Google Play 上架需单独申报；侧载安装不受影响。

---

## 使用要点

### 连接方式

- **本机模式（默认）**：App 自己拉起网关，API Key 保存在 `files/gateway/config.json`。
- **远程模式**：「设置 → 连接」填服务器地址与 Key，可连接局域网 / 公网上的 workbuddy2api 实例。

### 让 DSH 用上本地网关

1. 「设置 → 文件访问」授予「所有文件访问」；
2. 「助手 → DSH 内核」启动内核，进入控制台；
3. 控制台右上角 ⓘ 可查看并复制 **Base URL**（`http://127.0.0.1:7863/v1`）与 **API Key**；
4. 在 DSH 控制台 → 设置 → 模型 → 添加提供方（OpenAI 兼容），模型 ID 填 `cn:*` / `global:*`。

### 虚拟屏

1. 安装并启动 [Shizuku](https://shizuku.rikka.app/)，在「设置 → 扩展能力」授权；
2. 打开「设置 → 虚拟屏 → 虚拟屏控制台」，选分辨率后点「开启虚拟屏」；
3. 画面区可实时预览并点按；也可以直接对 DSH 说「用虚拟屏帮我操作 XX App」；
4. 用完点「关闭虚拟屏」会结束 shell/root 侧服务（不改系统设置）；服务独立于 App，App 退出后虚拟屏仍在。

### 调试入口（debug 包）

```bash
# 直达任意 Tab（0..5）
adb shell am start -n com.workbuddy2api.panel/.MainActivity --ei tab 2 --es mode dsh

# 键盘避让诊断（3.13.5+）
adb logcat -s WbIme
```

---

## 测试与质量

```bash
cd android
./gradlew testDebugUnitTest lintDebug
```

| 项 | 结果 |
|---|---|
| 单元测试 | 76 个 `@Test` / 13 个测试类：JSON 解码（含真机 live fixture）、URL 处理、格式化、网关 API、SSE 客户端（MockWebServer）、Loader 刷新语义、IME 补位、内核单实例 |
| 静态检查 | `lintDebug` 0 error（存量少量 warning） |
| 真机验证 | Android 10（键盘 / IME 类问题）、Android 17（虚拟屏类问题）复现并验证 |
| 发布校验 | `tools/publish-release.ps1` 计算 SHA-256 → `gh release create/upload` |

---

## 版本演进

完整变更见 [CHANGELOG.md](CHANGELOG.md)，逐版说明见 [`release/`](release)。

| 版本 | 内容 |
|---|---|
| 2.0.0 | 从 Web 面板改造为 Android 应用：Compose 移动端 UI、内置网关、原生助手 |
| 3.0.0 | 以独立 Node 进程接入 DSH 内核（jniLibs + ELF 补丁 + 资产包 + WebView） |
| 3.2.0 | 申请「所有文件访问」，DSH 工作区落到共享存储 |
| 3.3.0 | 宿主层增强：系统 CA、WebView 自检、状态栏跟随、电池白名单、更新检查、内核树拆分外置、运行体检 |
| 3.5.0 | AI 通知、Shizuku 特权通道、扩展能力面板（工具链状态 + 社区插件清单） |
| 3.6.0 | 内置 npm、社区插件一键安装、DSH 通知工具、扩展中心（npm CLI） |
| 3.8.0 | 扩展中心：Termux 系统工具链（19 项）重定位安装（`patchelf` + 前缀替换） |
| 3.9.3 | 修复 `spawn pnpm EACCES`（PATH 首位固定 `home/bin`） |
| 3.10.0 | 内置 DSH 插件 `@workbuddy/dsh-mobile`：`wb_sh` / `wb_env` / `wb_shizuku` / `wb_notify` + Android 环境手册 |
| 3.12.0 | DSH 控制台全屏沉浸；WebView 与轮询层掉帧优化 |
| 3.13.0 | 安卓虚拟屏首版：后台显示里启动 / 操作 App，控制台预览与点按、DSH / 原生助手工具 |
| 3.13.1 | 虚拟屏改用 Shizuku 侧 `app_process` 服务（修复 Android 17 无法在自建虚拟屏启动其他 App、截图 ID 错误） |
| 3.13.2 | 修复虚拟屏「启动应用不生效」：force-stop 后重建任务、核对任务落点；拒绝副屏的 App 明确报错 |
| 3.13.3 | DSH 两种布局：默认标准（顶栏 / 底部导航 / 系统栏），点顶栏全屏按钮进入沉浸全屏 |
| 3.13.4 | 软键盘两套 API 分支修复、WebView 渲染进程死亡接管（`onRenderProcessGone`）、崩溃取证、凭证导出 |
| 3.13.5 | 沉浸全屏 + 软键盘组合修复（API < 30 手动补位 + `WbIme` 诊断日志） |
| 3.13.6 | 键盘双重避让修正（改比 content view）；内核单实例收敛，杜绝重复拉起写坏会话历史 |
| 3.13.7 | 首次启动「开源免费 · 请勿付费购买」提示；issue #5 / #6 复查 |
| **3.13.8** | 刷新无反馈三层修复：Loader 丢请求、指示器一帧未绘、下拉误用静默刷新 |

---

## 已知限制

- **体积**：APK 约 103 MiB，首启解压后占用约 188 MB 内部存储（DSH 内核树）。
- **架构**：Node 运行时仅 `arm64-v8a`；`x86_64` 设备只能使用原生助手与网关。
- **WebView**：部分机型（如测试机的 Chromium 149）`vh/dvh` 解析为 0，已在页面加载后注入修复。
- **DSH 官方 payload**：内置 `restructure` 包缺 ESM 源文件，已在补丁中禁用 `office-to-pdf` 插件。
- **虚拟屏**：单实例应用、`FLAG_SECURE` 黑屏、服务生命周期等限制见 `vdisplay/VirtualScreen.kt` 类注释。
- **上架**：`MANAGE_EXTERNAL_STORAGE` 与内置 Node 运行时不适合直接上架 Google Play。

---

## 下载与发布

APK 体积约 103 / 114 MiB（超出 GitHub 单文件 100 MB 限制），因此**不入库**，
作为 [GitHub Releases](https://github.com/Hy-ou/workbuddy-agent-apk/releases) 附件发布；仓库里只保留校验值与发布说明。

| 附件 | 大小 | 说明 |
|---|---|---|
| `Workbuddy-Agent-3.15.0.apk` | 102.9 MiB | 正式包，`adb install -r` 即可 |
| `Workbuddy-Agent-3.15.0-debug.apk` | 114.3 MiB | 调试包（`run-as`、WebView 远程调试） |
| `SHA256SUMS` | — | 校验值 |

```bash
# 下载（二选一）
gh release download -R Hy-ou/workbuddy-agent-apk -p "*.apk"
# 或浏览器打开 https://github.com/Hy-ou/workbuddy-agent-apk/releases/latest

sha256sum -c SHA256SUMS
adb install -r Workbuddy-Agent-3.15.0.apk
```

发布新版本的流程见 [release/README.md](release/README.md)，上传脚本为
[tools/publish-release.ps1](tools/publish-release.ps1)（校验 SHA-256 → `gh release create/upload`）。

---

## 参与贡献

- **报问题**：附上机型、Android 版本、App 版本、复现步骤，以及相关日志（如 `adb logcat -s WbIme`）；
- **提 PR**：先在 issue 里对齐方案，提交前跑通 `./gradlew testDebugUnitTest lintDebug`；
- **改文档**：`README.md` 与 `README.en.md` 需要同步修改，避免中英版本漂移；
- **不接受**：加入付费 / 激活码 / 闭源分发逻辑，或替换本项目的开源许可。

---

## 致谢与许可

- 网关与面板原型：[Sliverkiss/workbuddy2api](https://github.com/Sliverkiss/workbuddy2api)、
  [linguo2625469/workbuddy2api-panel](https://github.com/linguo2625469/workbuddy2api-panel)（MIT）。
- Agent 内核：[deepseek-ai/deepseek-harness](https://github.com/deepseek-ai/deepseek-harness)（MIT）。
- Android 集成参考：[woaiys3/deepseek-harness-android-app](https://github.com/woaiys3/deepseek-harness-android-app)
  （MIT，本项目复用其打包思路与 Android 兼容补丁）。
- Node.js / OpenSSL / ICU 等运行时组件遵循各自许可，详见 [THIRD_PARTY.md](THIRD_PARTY.md)。

本项目代码以 MIT 许可发布，见 [LICENSE](LICENSE)。

<p align="center">
  <sub>如果这个项目帮你省下了一台服务器，欢迎点一个 ⭐ 或提交一个 issue。</sub>
</p>
