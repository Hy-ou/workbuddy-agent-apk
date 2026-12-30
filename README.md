<p align="center">
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk">
    <img src="assets/brand/logo.png" width="108" alt="Workbuddy Agent" />
  </a>
</p>

<h1 align="center">Workbuddy Agent</h1>

<p align="center">
  <b>把 WorkBuddy 账号反代成 OpenAI 兼容 API，给其他 Agent 用。</b>
</p>

<p align="center">
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk/releases/latest">下载 APK</a> ·
  <a href="#快速开始">快速开始</a> ·
  <a href="CHANGELOG.md">更新日志</a> ·
  <a href="README.en.md">English</a>
</p>

<p align="center">
  <a href="https://github.com/Hy-ou/workbuddy-agent-apk/releases/latest">
    <img alt="Release" src="https://img.shields.io/github/v/release/Hy-ou/workbuddy-agent-apk?style=for-the-badge&label=RELEASE&labelColor=1E1B4B&color=6366F1&logo=android&logoColor=white" />
  </a>
  <img alt="Platform" src="https://img.shields.io/badge/PLATFORM-Android%207.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" />
  <img alt="APK size" src="https://img.shields.io/badge/APK-116.9%20MiB-0EA5E9?style=for-the-badge&logo=androidstudio&logoColor=white" />
  <img alt="License" src="https://img.shields.io/badge/LICENSE-MIT%20%2B%20AGPL--3.0-22C55E?style=for-the-badge&logo=opensourceinitiative&logoColor=white" />
</p>

<p align="center">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white" />
  <img alt="Compose" src="https://img.shields.io/badge/Jetpack%20Compose-BOM%202024.10.01-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" />
  <img alt="Go" src="https://img.shields.io/badge/Go-1.26%20%2B%20cgo-00ADD8?style=flat-square&logo=go&logoColor=white" />
  <img alt="Node runtime" src="https://img.shields.io/badge/Node.js-%E5%86%85%E7%BD%AE%E8%BF%90%E8%A1%8C%E6%97%B6-5FA04E?style=flat-square&logo=nodedotjs&logoColor=white" />
  <img alt="DSH" src="https://img.shields.io/badge/DSH%20Kernel-0.3.0--rc.2-8B5CF6?style=flat-square" />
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

> 项目以 MIT 许可开源，免费使用。唯一发布地址是 [GitHub Releases](https://github.com/Hy-ou/workbuddy-agent-apk/releases)。如果你是花钱买的，请直接找卖家退款。

## 它是干什么的

WorkBuddy 的账号和额度平时只能在官方客户端里用。这个 App 把账号池放在手机本地，再通过内置的 Go 网关反代成 OpenAI 兼容接口：

1. 在 App 里登录或导入 WorkBuddy 账号，组成账号池。
2. 网关提供 `/v1/models` 和 `/v1/chat/completions`，支持 SSE 流式输出。
3. 其他支持 OpenAI 兼容接口的 Agent 或客户端，填上本机 Base URL 和 API Key 就能用。

不需要电脑、Docker 或自己的服务器。账号、配置、日志和请求记录都留在手机上，网关默认只监听 `127.0.0.1`。

App 里还带了一个原生助手和一个 DSH 内核控制台，方便直接测试账号池和接口，也能用来做手机自动化。只想拿来做反代的话，可以不用它们。

<p align="center">
  <img src="assets/screenshots/overview.jpg" width="45%" alt="总览：账号池、余额和最近日志" />
  &nbsp;&nbsp;
  <img src="assets/screenshots/dsh-session.jpg" width="45%" alt="DSH 控制台" />
</p>

## 主要功能

- **OpenAI 兼容接口**：`GET /v1/models`、`POST /v1/chat/completions`，支持流式输出。
- **账号池**：多账号登录/导入、自动调度、失败冷却和重试；支持签到、刷新余额、旅行、活动、保活。
  原生端除 WorkBuddy 外，还可直接添加**蚂蚁数科 MaaS、豆包、Trae（Work / Code）、Qoder、商汤小浣熊**账号，
  查看额度与模型、刷新额度、签到和删除，无需跳转网页面板。
- **面板与记录**：账号状态、积分套餐、任务队列、运行日志、请求审计和用量统计。
- **内置 Agent**：原生助手和 DSH 内核都走本地网关，方便直接测模型。
- **远程模式**：也可以连接已有的 `workbuddy2api` 服务。
- **按需开启**：无障碍手机操作、Shizuku、虚拟屏、DSH 插件和 Termux 工具链（集中在「设置 → 扩展与工具」二级页面）。

## 赞助信息

<p align="center">
  <a href="https://www.ipwo.net/?ref=githubagentapk" target="_blank">
    <img src="assets/sponsor/ipwo-banner.jpg" alt="IPWO 住宅代理" width="100%" />
  </a>
</p>

面向 AI 开发者和跨境用户，IPWO 提供动态住宅代理、静态住宅代理及不限量住宅代理，覆盖 195+地区住宅代理资源，支持 HTTP(S) 和 SOCKS5，适用于海外 AI 服务访问、API 连接和多地区网络测试。动态代理支持2GB免费测试，静态代理低至9.9元/月/条。折扣码：0202

<a href="https://www.ipwo.net/?ref=githubagentapk" target="_blank">点我访问官网</a>

## 快速开始

### 1. 安装

从 [Releases](https://github.com/Hy-ou/workbuddy-agent-apk/releases/latest) 下载 `Workbuddy-Agent-*.apk`，同页有 `SHA256SUMS`。也可以直接：

```bash
adb install -r Workbuddy-Agent-*.apk
```

需要 Android 7.0+（API 24）。debug 包多用于看日志和调试。

### 2. 添加账号

打开 App，进入「账号」页，点右下角「添加账号」，先选择「产品与地区」：

- **WorkBuddy 国内 / 国际**：浏览器授权登录，或「导入 JSON」导入 cockpit tools 导出的账号数组 / 之前导出的凭证 JSON。
- **蚂蚁数科 MaaS**：粘贴 API Key（`sk-...`，支持每行一个批量导入）；可选填控制台 Cookie 查询额度。
- **豆包**：粘贴 Cookie（`sessionid=...; sid_tt=...; uid_tt=...`）或会话 JSON；本机客户端一键导入与 Chrome 扫码登录仅桌面网关可用。
- **TraeWork / Trae Code / Qoder / 商汤小浣熊**：浏览器授权（可粘贴回调地址）或粘贴凭证 JSON / Qoder PAT。

添加后在「账号 → 其他平台」查看、刷新额度与模型目录、签到或删除；新账号无需再到网页端操作。

网关会随 App 自动启动。默认监听 `http://127.0.0.1:7863`，端口被占用时会顺延，实际端口以 App 显示为准。

### 3. 接入其他 Agent

在支持 OpenAI 兼容接口的 Agent/客户端里，模型提供方选 OpenAI-Compatible 或自定义接口，填：

```text
Base URL: http://127.0.0.1:7863/v1    # 实际端口以 App 显示为准
API Key:  sk-...                      # DSH 页右上角信息按钮可复制
Model:    从 GET /v1/models 返回的列表里选
```

API Key 也可以在「设置 → 服务器 → 服务器配置」的 `api_key` 里找到。

- 同一台手机上的 Agent，直接用上面的本机地址。
- 电脑上的 Agent：先执行 `adb forward tcp:7863 tcp:<手机实际端口>`，然后填 `http://127.0.0.1:7863/v1`。
- 内置助手和 DSH 控制台已经接好本地网关，不用重复配置。

网关只监听本机回环地址，局域网设备默认访问不到。需要跨设备使用时，用 `adb forward` 或自己配一层转发。

## 构建

需要 JDK 17+、Android SDK 35、Android NDK、Go 1.26+ 和 PowerShell 7。构建 Go 网关前，准备好 `workbuddy2api-panel` 的 Go 源码（放在仓库同级目录，或用 `-SourceRoot` 指定）。完整说明见 [android/README.md](android/README.md)。

```powershell
pwsh android/build_gateway.ps1
pwsh android/dsh/pack_dsh.ps1
pwsh android/dsh/pack_kernel.ps1 -KernelNodeModules <解压后的 dsh/node_modules 路径>

cd android
./gradlew testDebugUnitTest assembleRelease
```

产物在 `android/app/build/outputs/apk/release/app-release.apk`。

## 已知限制

- 正式包约 117 MiB（debug 约 130 MiB），首次启动 DSH 会解压约 188 MB 文件。
- DSH 内核只有 `arm64-v8a`；`x86_64` 设备可以用网关和原生助手。
- 当前 release 包使用 debug 签名，正式分发前请换成自己的 keystore。
- 网关默认只监听 `127.0.0.1`；虚拟屏依赖 Shizuku 和系统版本，部分 App 不支持在副屏启动。

## 更多

- [应用说明](android/README.md)：构建、权限、架构和调试入口
- [更新日志](CHANGELOG.md)
- [第三方组件与许可](THIRD_PARTY.md)
- 报问题时请附上机型、Android 版本、App 版本和复现步骤。

## 致谢

内置网关与管理面板基于 [yreidev/workbuddy2api-panel](https://github.com/yreidev/workbuddy2api-panel) v1.16.2 并包含本项目的本地修改（1.17.0-beta.1：蚂蚁数科 MaaS、豆包接入与跨渠道模型映射中继）；更早的原型来自 [Sliverkiss/workbuddy2api](https://github.com/Sliverkiss/workbuddy2api) 和 [linguo2625469/workbuddy2api-panel](https://github.com/linguo2625469/workbuddy2api-panel)。豆包协议接入参考了 [XDTrees/dsh-xdpool](https://github.com/XDTrees/dsh-xdpool)（MIT）。Agent 内核来自 [deepseek-ai/deepseek-harness](https://github.com/deepseek-ai/deepseek-harness)，Android 集成参考了 [woaiys3/deepseek-harness-android-app](https://github.com/woaiys3/deepseek-harness-android-app)。本项目自研部分以 MIT 许可发布（见 [LICENSE](LICENSE)）；内置的 workbuddy2api-panel 衍生部分按 **AGPL-3.0-only** 提供，许可与署名见 [third_party/workbuddy2api-panel/NOTICE](third_party/workbuddy2api-panel/NOTICE) 和 [THIRD_PARTY.md](THIRD_PARTY.md)。
