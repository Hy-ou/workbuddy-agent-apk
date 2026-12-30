# Workbuddy Agent 3.19.0

发布日期：2026-12-30

## 核心更新

### 1. 上游 401 / 登录态失效即时识别并引导重新登录
- **问题根因**：内置网关和原生端此前把大量「非 12153 的 HTTP 401」当成普通客户端错误（APISIX HTML 401、`list tasks: upstream client (http 401)`、刷新后仍 401），账号在号池里仍是 `healthy` / `cooling=false`，账号列表看起来一切正常；同时原生任务中心的 401 HTML 只在展开任务时报错，助手遇到上游 401（网关回 503）还会按「可重试 503」静默重试两次，继续拉坏号撞 401。
- **网关侧修复**（内置网关基于 `workbuddy2api-panel 1.17.0-beta.1` 增量修改）：
  - 对话、联网搜索、模型目录（含启动目录预热与企业号目录）、计费/余额、签到、网页会话任务（`doWebJSON`）、小程序口径任务、会话心跳/吊销探测等路径：上游返回 401 时先走单飞按需刷新并重发；**刷新令牌被拒（HTTP 401）、12153、刷新后新令牌仍 401、无 refreshToken** 等不可自愈的情况，立即标记 `auth_invalid=true`、`auth_error` 并进入 `cool_kind=auth` 的短时冷却退出选号（不再显示「可用」，也不再向该号派单；连续 3 次 12153 仍按原逻辑禁用，人工禁用不被误改）。
  - 新增启动即时鉴权巡检：网关启动 3 秒后对所有未禁用账号做一次错峰只读鉴权体检（不受余额刷新间隔与开关影响），同时新增 `POST /panel/api/auth_check` 手动触发后台巡检接口。
  - 原账号重登收敛：`POST /panel/api/accounts/{uid}/relogin` 换入新凭证时清理旧的 `auth_invalid` / `auth_error` / 12153 计数与 auth 冷却（人工禁用仍保留并回传 `still_disabled`），重登成功后沿用原代理绑定。
  - 对客户端的 HTTP 状态保持 503（不误报成网关 API Key 401），但鉴权不可恢复时 `error.code` 为 `account_auth_invalid` 并附明确 `gateway_hint`。
- **原生端同步展示与交互**：
  - `Account` 模型新增 `auth_invalid`、`auth_error`、`session_dead_fails`、`disabled_reason`、`session_revoked`、`proxy_blocked`、`last_liveness` 字段，兼容新版字段与旧远程网关 `reason`/测活 401 文本。
  - 账号卡片与详情页醒目标红「需重新登录」，明确说明「仅点解冻不会换发失效的 refreshToken」，提供一键「重新登录」弹层（调 `accounts/{uid}/relogin`、自动打开浏览器、轮询 `login/poll`、成功后提示代理与余额，若仍被人工禁用则提示 `disabled_reason`）。
  - 账号筛选栏新增「需重登」标签；总览首屏新增鉴权失效红色提醒卡、底部「账号」Tab 显示未重登数量角标；任务页鉴权错误可一键直达对应账号的重登弹窗。
  - App 启动、回前台与连接远程服务器时自动触发后台鉴权巡检，并在数秒内自动重拉账号/总览列表；菜单新增「立即鉴权巡检」「全部测活」「批量绑定代理」。
  - 助手客户端与原生对话：区分网关自身 `invalid_api_key`（提示检查 API Key）与上游账号 `account_auth_invalid` / 12153（提示去「账号」页重新登录），且上游账号 401 **禁止静默重试**，错误气泡下直接给「前往账号页重新登录」按钮。

### 2. 参考本机 workbuddy2api-panel 的原生代理池与按号指定出口 IP
- **原生「代理池」管理页**：入口位于「账号」页右上角地球图标，以及「设置 → 代理池与 IP 分配」。支持：
  - 代理池增删改（名称、每个代理最多绑几个号、设为国内/国际新号默认池、同时纳入现有未绑号）、池内重新均分、查看等代理提醒；
  - 批量粘贴导入 `http://`、`socks5://`、`socks5h://`、`IP:端口:用户:密码`、`用户:密码@IP:端口`，先预览识别/重复行再导入，支持设整批到期时间；一键测试单个 / 全部代理、批量切换 `socks5`/`socks5h`、删除所选或清理不可用代理、导出（带密码）；
  - 展示每个代理的连通状态、延迟、实测出口 IP 与地区、重复出口 / 与服务器同 IP / 24h IP 变化提醒、绑定的账号名；
  - 代理池设置（只许走号的代理、健康检查间隔、出口 IP 查询间隔、故障自动改绑间隔、到期提醒天数、自定义查出口 IP 地址）。
- **按账号 / 批量绑定代理**：
  - 账号详情与账号页「多选 → 绑定代理 IP」支持三种方式：绑到代理池自动分配（固定不变）、单独指定某个具体代理 IP、解绑；
  - 账号卡片实时显示当前代理与出口 IP（如 `127.0.0.1:18888 · 203.0.113.99`），被代理暂停的账号单独提示原因。
- **登录与导入走指定池 IP**：WorkBuddy 浏览器登录与 JSON 导入可选「默认池 / 指定池 / 不绑代理」，授权请求本身即走分到的代理；Trae / Qoder / 小浣熊 / MaaS / 豆包添加与详情页均支持显式选择出站代理。
- **网关代理直连泄露修复**：上游网关的 `proxyTransport` 对 localhost / `NO_PROXY` 目标会绕过账号已绑定的代理直连本机。本次改为号级显式代理一律经代理隧道拨号（不做 `NO_PROXY` / localhost 回落），只有环境变量全局代理保留官方 `NO_PROXY` 语义，避免出口 IP 意外暴露。

### 3. 取消每次拉取上游项目的公告提示
- 内置网关 `panel.announcements` 与 `panel.update_check` 默认值改为 `false`；新生成的本地 `config.json` 显式写入 `false`，已安装用户的旧本地配置启动时自动迁移为 `false`，App 连接内置网关时也会兜底确保关闭（不再向 GitHub / jsDelivr 定时拉取上游公告与上游更新日志）。
- Web 内嵌管理面板（`/panel/`）：不再后台轮询公告、不再自动弹「本次更新 / 更新日志 / 官方公告」弹窗（版本与更新信息仍可手动在侧栏「版本信息」查看）。
- 原生 App 不提供上游公告弹窗（首次安装/更新时的「认准官方下载渠道」防骗页仍保留，属本 APK 自有防倒卖提示，只在本版本首次启动出现一次）。

## 验证

- **Android JVM 单测**：**19 个测试类 / 133 项全部通过**（新增 `AccountAuthTest` 9 项鉴权判定与筛选测试、`ProxiesApiTest` 9 项代理池/重登/巡检 API 契约测试、`OpenAiClientTest` 上游 401 与 API Key 错误区分测试）；`:app:lintRelease` **0 error**。
- **Go 网关测试与交叉编译**：
  - `internal/pool`、`internal/server`、`internal/scheduler`、`internal/upstream/upstreamtest` 整包 `go test` 通过；`cmd/server` 配置默认值测试（`TestPanelAnnouncements`、`TestPanelUpdateCheck`、`TestAppVersionMatchesChangelog` 等）通过；`upstream` / `panel` 本次新增与定向鉴权用例全部 PASS（其余未改动的 Windows 只读权限位 / 文件占用 / 时序类旧失败与本次无关）。
  - `build_gateway.ps1` 交叉编译 `arm64-v8a` / `x86_64` 两个 `libwb2api.so`（NDK 27.3 + Go 1.26 + cgo），已核对 APK 内打包二进制与 `jniLibs` 的 SHA-256 完全一致。
- **Web 内嵌面板**：`tsc -b`、`eslint --max-warnings 0`、`vitest run`（31 个文件 / 274 项全绿）与 `vite build` 全部通过，产物已 `go:embed` 进网关。
- **签名与对齐**：`Workbuddy-Agent-3.19.0.apk` 与 `Workbuddy-Agent-3.19.0-debug.apk` 均通过 APK v2 签名校验，签名证书与 3.16.0–3.18.0 完全一致（可直接覆盖安装保留账号数据）；`zipalign -c -P 16 4` 16KB 页对齐校验均通过。
- **真机验证**（Android 16 / arm64-v8a 设备）：
  - 全新安装并启动内置网关（`libwb2api.so`）正常监听；本地生成的 `config.json` 中 `announcements=false`、`update_check=false` 生效。
  - 通过本地模拟上游注入 1 个健康号、1 个 APISIX HTML 401 号、1 个 12153 吊销号，打开 App 后无需手动点刷新，总览顶部出现「2 个账号登录态已失效（上游 401），需重新登录」红卡、底部「账号」Tab 出现角标 2、账号列表两个坏号红标「需重新登录」并显示独立「重新登录」按钮，好号保持绿标「可用」，网关侧两坏号 `auth_invalid=true`、`cool_kind=auth` 并冷却退出选号（可用 1/3）。
  - 点「重新登录」→「开始浏览器授权」走通 `POST /panel/api/accounts/{uid}/relogin`（网关日志 `发起 OAuth 重新登录 uid=... realm=global`）并拉起浏览器、进入授权轮询。
  - 原生界面新建代理池 `PoolA`、预览导入 HTTP 代理、绑定账号后卡片显示代理与出口 IP；发真实对话请求经代理 CONNECT 隧道发出（验证修复前会绕过代理直连，修复后 100% 经绑定代理出口）。

## 兼容与说明

- 连接远程服务器时，若远端旧网关不支持 `POST /panel/api/auth_check`、`GET /panel/api/proxies` 或 `accounts/{uid}/relogin`，App 会自动降级（巡检静默跳过、代理选择器提示未启用、重登回落 `login/start`），不影响既有账号浏览功能；**完整体验建议使用本 APK 内置网关或同步升级远程服务端**。
- 本次只修改代码与构建本地产物，未做 git commit / push；电脑本机正在后台运行的 `D:\Projects\workbuddy2api-panel\wb2api.exe` 进程未被重启或替换。

## 许可与署名

本项目自研部分仍为 MIT；内置网关基于 [yreidev/workbuddy2api-panel](https://github.com/yreidev/workbuddy2api-panel) v1.16.2 并含本地 fork 修改（版本号 `1.17.0-beta.1`），该衍生部分按 **AGPL-3.0-only** 提供。许可全文与 NOTICE 见仓库 `third_party/workbuddy2api-panel/` 与 APK 内 `assets/third_party/workbuddy2api-panel/`；豆包协议参考 [XDTrees/dsh-xdpool](https://github.com/XDTrees/dsh-xdpool)（MIT），致谢见 `PROVIDERS-NOTICE`。

## 校验值

```
FF16DBF5DFABE6D6D4A1E11A613B26052951A87681137221C0D87C7B6C455129  Workbuddy-Agent-3.19.0.apk
AC1F14AAE810E13D94F271FFC49BA6F0172F889F9CA197BBBA2F42E875AA6861  Workbuddy-Agent-3.19.0-debug.apk
```

- `Workbuddy-Agent-3.19.0.apk`：123,665,276 字节（117.9 MiB）
- `Workbuddy-Agent-3.19.0-debug.apk`：137,556,373 字节（131.2 MiB）
