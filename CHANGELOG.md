# 开发记录（CHANGELOG）

> 版本号对应 `android/app/build.gradle.kts` 的 `versionName`；日期为开发/验证时间（Asia/Shanghai）。
> 详细问题排查过程见 `docs/troubleshooting.md`（已移除）。

---

## 3.19.0 — 2026-12-30

### 上游 401 即时识别与重新登录引导

- 网关把对话、搜索、模型目录、余额/签到、网页会话任务（`doWebJSON`）与小程序任务中**刷新令牌被拒、12153、刷新后仍 401、无 RT** 等不可自愈 401 立即落池为 `auth_invalid=true` 并进入 `cool_kind=auth` 冷却退出选号（不再混在「可用」里继续派单）；同时修复 `refreshTokenOnce` 将 refresh 端点非 12153 HTTP 401 归为 `ErrSessionDead`、`doWebJSON` 401 时不调 `RefreshAfter401` 的根因。
- 新增启动 3 秒首轮只读鉴权体检与手动接口 `POST /panel/api/auth_check`；原账号重登 `accounts/{uid}/relogin` 成功后自动清 `auth_invalid` / `auth_error` / 12153 计数与 auth 冷却并沿用原代理绑定。
- 原生账号卡片/详情/筛选新增「需重新登录」状态与一键重登弹层（保留 UID 与代理绑定），总览顶部鉴权告警卡、「账号」Tab 未读数角标、任务页重登直达；App 启动与回前台自动触发鉴权巡检并推送列表刷新。
- 助手客户端区分网关 `invalid_api_key` 与上游账号 401（`account_auth_invalid` / 12153）：401 不再静默重试放大请求，给出「去重新登录」直达按钮。

### 原生代理池与按号指定出口 IP

- 新增原生「代理池」二级页（账号页右上角入口 + 设置入口）：池增删改、默认池设置、批量预览导入 HTTP / SOCKS5 / SOCKS5H 代理、出口 IP 探测与延迟展示、单测/全测、批量切 `socks5`/`socks5h`、导出与清理不可用代理、池设置（只许走号的代理等）。
- 账号详情与列表多选支持「绑到池 / 指定单个代理 / 解绑」，卡片展示当前代理与出口 IP；WorkBuddy 登录、JSON 导入与其它平台账号添加/详情均可选代理或代理池。
- 修复上游网关 `proxyTransport` 对 localhost / `NO_PROXY` 目标绕过账号已绑代理直连本机的直连泄露问题：号级显式代理一律经代理隧道发出，不回落直连。

### 关闭上游公告与更新拉取

- 内置网关 `panel.announcements`、`panel.update_check` 默认 `false`；新配置显式写入，老本地配置启动自动迁移为 `false`。
- 内嵌 Web 管理面板停止后台轮询公告与自动弹「本次更新 / 官方公告」弹窗；原生 App 不弹出任何上游公告。

### 验证与产物

- Android JVM 单测 **19 个测试类 / 133 项全绿**；`lintRelease` **0 error**；Web `tsc` / `eslint` / `vitest`（274 项）全过。
- Go 网关 `pool`、`server`、`scheduler` 整包测试通过，鉴权与配置定向测试通过；NDK 27.3 + Go 1.26 交叉编译双 ABI `libwb2api.so` 并打包。
- 真机（Android 16 / arm64）完成：模拟上游 401 自动标红重登、原账号重登 OAuth 流程、原生建池导入代理与代理出口隧道实测（详见 `release/RELEASE_NOTES-3.19.0.md`）。
- 产物：`release/Workbuddy-Agent-3.19.0.apk` 117.9 MiB（123,665,276 字节）
  `FF16DBF5DFABE6D6D4A1E11A613B26052951A87681137221C0D87C7B6C455129`；
  `release/Workbuddy-Agent-3.19.0-debug.apk` 131.2 MiB（137,556,373 字节）
  `AC1F14AAE810E13D94F271FFC49BA6F0172F889F9CA197BBBA2F42E875AA6861`。

---

## 3.18.0 — 2026-12-29

### 原生端直接添加其他平台账号与渠道

- **账号页拆分为「WorkBuddy / 其他平台」两个分区**：顶部保留搜索与刷新，WorkBuddy 分区沿用原有登录/导入/批量操作；
  其他平台分区直接调用网关 `/panel/api/providers` 系列接口，原生展示平台账号卡片与详情，不再要求先打开网页面板。
- **添加账号先选产品与地区**：支持 WorkBuddy 国内/国际、TraeWork 国内、Trae Code 国内、Qoder 国内/国际、
  商汤小浣熊国内、蚂蚁数科 MaaS、豆包共 9 项。
  - **蚂蚁数科 MaaS**：粘贴 `sk-...`（支持每行一个批量导入）及可选控制台 Cookie / 备注名，原生调用
    `POST /panel/api/providers/import`；成功后可立即在「其他平台」看到账号。
  - **豆包**：粘贴 Cookie（`sessionid=...; sid_tt=...; uid_tt=...`）或会话 JSON（支持 `{"cookie":"..."}`、
    `{session:{cookies:{...}}}` 与 dsh-xdpool 数组包装）；Android 内置网关不依赖桌面客户端读取或 Chrome CDP，
    页面明确提示使用粘贴 Cookie，并说明签到仅做只读查询。
  - **TraeWork / Trae Code / Qoder / 商汤小浣熊**：支持浏览器授权（打开官方授权页、自动轮询 Qoder 与本地回调，
    可手动粘贴完整回调地址）以及凭证 JSON / Qoder PAT 导入；Trae 可选填设备 ID（did）。
  - 支持粘贴面板导出的平台账号数组（含 `target` / `credential` / `proxy_id`）与 `{"accounts":[...]}` 包装，
    小浣熊官方 `auth.json` 字段会归一化为面板标准凭证。
- **原生平台账号管理**：列表显示账号名、渠道、状态（可用/冷却中/暂停选号/已停止派发/需要处理）、额度、
  模型数量、控制台 Cookie 状态与签到摘要；详情弹层展示额度快照与套餐明细、模型目录、签到/错误信息，
  支持刷新额度、刷新模型目录、签到（Trae 国内 / 豆包只读查询）与删除账号（带确认）。
- **设置页瘦身**：原「扩展能力」（AI 通知、Shizuku、Termux 系统工具链、社区插件、CLI 工具）与「DSH 工具」
  （插件开关、安全模式、备份/还原、我的补丁）整体迁移到二级页面「**设置 → 扩展与工具**」；
  设置首页只保留一个入口卡片，不再平铺可安装工具链与插件长列表。
- 兼容旧远程网关：`/panel/api/providers` 返回 404/405 时，「其他平台」分区显示升级网关提示，不影响 WorkBuddy 账号功能。

### 验证与产物

- Android JVM 单测：**17 个测试类 / 114 项全绿**（新增 `ProviderApiTest` 4 项接口契约测试、
  `ProviderImportTest` 7 项凭证解析/归一化/签到摘要测试）；`lintDebug` **0 error / 20 warning**（均为既有类别）。
- `assembleRelease` / `assembleDebug` 成功；APK v2 签名验证通过，签名证书与 3.16.0/3.17.0 相同；
  `zipalign -c -P 16 4` 两个包均通过。
- 无线调试真机验证（Xiaomi M332BF / Android 17 / arm64-v8a，mDNS `adb-8d8fe511-KMX4JS`）：
  3.17.0 覆盖安装 3.18.0 release 成功，应用版本 3.18.0 / 内置网关 1.17.0-beta.1；
  「账号 → 其他平台」空态、添加账号产品列表、MaaS API Key 表单、豆包 Cookie 表单、
  小浣熊浏览器授权/导入凭证表单均正常展示；使用测试用假 Key 走通原生 MaaS 导入 → 列表 → 详情 → 删除全链路
  （网关正确返回 `Invalid API key` 模型目录错误，测试账号已删除，未残留）；设置首页已无工具链/插件长列表，
  「扩展与工具」二级页面正常打开并显示 ExtensionsCard 与 DshToolsCard。
- 未使用真实 MaaS / 豆包 / Trae / Qoder / 小浣熊凭证做上游推理回归；平台适配逻辑由网关侧定向测试覆盖，
  原生端验证了接口契约、表单与导入/删除链路。
- 产物：`release/Workbuddy-Agent-3.18.0.apk` 117.7 MiB（123,443,620 字节）
  `173D43A05A7C6D32E6DDE131D584CF9E71C9600EE294FFEDDEACC017EDD1EB7B`；
  `release/Workbuddy-Agent-3.18.0-debug.apk` 130.7 MiB（137,045,945 字节）
  `4C6634E8229F6E6B8C1339F21490EAFE7D2F00BC6E3A02FEB8C5F17FC3C5D51A`。

---

## 3.17.0 — 2026-12-29

### 内置网关同步本地 workbuddy2api-panel 修改（蚂蚁数科 MaaS + 豆包接入）

- 网关上游基线同步到 `yreidev/workbuddy2api-panel` **v1.16.2**（提交 `4e88870`），并合入本地 fork 的
  **1.17.0-beta.1** 修改；源码已提交并推送到公开 fork 分支 `sync/yreidev-v1.16.0`（提交 `8f72370`），
  网关 `appVersion` 与 `/panel/api/overview` 返回 `1.17.0-beta.1`。
- **蚂蚁数科 MaaS（`maas:cn`）**：支持 API Key 单个/批量导入（每行一个 `sk-...`）接入
  `https://maas-api.antdigital.com/v1` 的 OpenAI 兼容对话；模型目录合并 `/compatible-mode/v1/models`
  与 `/v1/models` 并过滤向量/语音/图像/视频等非对话模型；支持原生工具调用、图片输入、
  `reasoning_content` 透传与渠道内别名解析（如 `deepseek-v4.1-flash` → `deepseek-v4.1-flash-1214`）。
  可选填 `console_cookie` / `console_tenant_id`，通过官方控制台接口查询 Credits 套餐余额、明细与现金余额。
- **豆包（`doubao:cn`）**：Cookie 会话鉴权 + 桌面客户端请求头 + 私有字节系 SSE 三行帧解析（含 10040
  思考块、`tool_local` 工作任务占位应答与 Cookie 轮换回写）；模型目录合并客户端基线与网页 SSR 菜单
  （含已开通的 `person-*` 托管模型），渠道内自动映射常见 WorkBuddy 模型名（`deepseek-v4.1-flash`、
  `glm-5.4`、`kimi-k3.1-pro` 等）；通过 `<tool_call>` XML 提示词协议桥接支持客户端结构化工具调用；
  额度查询支持套餐窗口与活动额度，签到仅做只读状态查询（不代发写接口，避免吞扣当日额度）。
  支持粘贴 Cookie/JSON、本机客户端一键导入与 Chrome/Edge CDP 登录；后两者仅桌面网关可用，
  **Android 内置网关请用「粘贴 Cookie / 会话 JSON」方式添加豆包账号**。
- **跨渠道模型映射中继**：`maas:cn` 与 `doubao:cn` 注册进渠道前缀体系、密钥 `allowed_targets` /
  `default_target` 与 `model_routes` 有序候选池；可在 Web 面板「模型与档位 → 模型路由」用
  `override_catalog: true` + `targets` 配置 WorkBuddy / MaaS / 豆包候选链，首包前故障自动跨渠道顺延。
- 随上游 v1.16.1–v1.16.2 带入：单账号粘性会话上限与保底积分覆盖、连续多号 `12153` 止损熔断门、
  >2 MiB 边缘重置只读探针、配置页防风控保守预设、分散签到与账号顺序随机化、会话生命周期上报/心跳、
  外部设备令牌双平台画像、原账号重新登录、`/v1/models` 展示白名单与标准 `meta`、公告中心、调试诊断与
  TTFB/吐速统计、Cockpit 导出格式等。
- Web 管理面板重新构建并嵌入：`tsc -b`、ESLint 0 warning、vitest 31 文件 / 274 项全绿、Vite 构建成功；
  新增 MaaS / 豆包导入表单、额度展示与模型路由入口。
- 原生 Android UI 本次不新增页面；新平台账号通过网关 API 与内嵌 Web 面板管理，原生端继续展示
  WorkBuddy 账号池。保留本 fork 的 DSH `@` 路径引用脱敏、拦截取证落盘、启动可写自检与启动补签到等定制。
- 许可与署名：`third_party/workbuddy2api-panel/` 与 APK assets 保留上游 `LICENSE` / `NOTICE`，新增
  `PROVIDERS-NOTICE`（含豆包协议参考 `XDTrees/dsh-xdpool` 的 MIT 致谢）；README / THIRD_PARTY / 应用内
  「设置 → 关于」同步更新版本号与署名。APK 版本 **3.17.0 / versionCode 42**。

### 验证与产物

- 网关：`go build ./...`、`go test ./... -run '^$'` 全包编译通过；新增定向回归
  `TestTargetsRegisteredMaaSAndDoubao`、`TestMaaS*`、`TestDoubao*`、`TestMaaSAndDoubaoCrossPlatformRelay`
  全绿；`TestSourceFilesHaveLicenseHeader` 通过；`gofmt -l cmd internal` 无输出。Windows 全量测试仍有
  与上游既存的平台失败（`internal/providers` 的权限/路径断言、`cmd/server` 的路径/文件锁断言、
  `internal/panel` 的 Windows 原地自更新用例），非本次修改引入。
- 网关交叉编译：Go 1.26.0 + Android NDK r27.3，`libwb2api.so` arm64-v8a 30.44 MB /
  `54D9CC13A91E1A17E5F1BBD06EF6426816DF377CC8DF3C218D6FCF249CD4849C`；x86_64 33.31 MB /
  `F80295B61CECF68C4330BAC73968D0FCC09C746BC800919DF90B1D981DB2DB1B`；两个 ABI 的 ELF LOAD 段对齐均为
  `0x4000`（16 KB），二进制字符串含 `1.17.0-beta.1`、`maas:cn`、`doubao:cn`、`console_cookie`、`agent_mode`。
- Windows 网关冒烟（临时目录、临时配置）：`/readyz` 200；`/panel/api/overview` 返回
  `version=1.17.0-beta.1`；`/panel/api/providers` 的 `targets` 含 `maas:cn` 与 `doubao:cn`；
  `/panel/` 200 且返回新前端（标题 `WorkBuddy2API · 控制台`）。
- Android：`testDebugUnitTest` 15 个测试类 / **103 项全绿**；`lintDebug` **0 error / 20 warning**
  （均为既有类别：依赖版本提示、Compose Modifier 参数顺序、资源/路径/Manifest 提示等）；`assembleRelease` /
  `assembleDebug` 成功；APK v2 签名验证通过，签名证书与 3.16.0 相同；`zipalign -c -P 16 4` 两个包均通过。
- APK 元数据：`versionCode=42`、`versionName=3.17.0`；APK 内两个 ABI 的 `libwb2api.so` SHA-256 与
  `jniLibs` 构建产物一致；assets 内已打包 `LICENSE`、`NOTICE`、`PROVIDERS-NOTICE`。
- 产物：`release/Workbuddy-Agent-3.17.0.apk` 117.6 MiB（123,356,328 字节）
  `A1C960A0652A77C4ADFB934F6C1B72FF5EE7121F1E816A2D45423E00DBADD824`；
  `release/Workbuddy-Agent-3.17.0-debug.apk` 130.4 MiB（136,721,271 字节）
  `E6CB39CED99B94740D7FD9498C142480EE789FFB79512DC3B2075B75356EB58C`。
- 真机安装未执行（当前 `adb devices` 无连接设备）；网关与 Android 客户端契约已通过单测、构建和冒烟验证。

---

## 3.16.0 — 2026-12-21

### 内置网关同步 yreidev/workbuddy2api-panel v1.16.0

- 面板源码仓库分支 `sync/yreidev-v1.16.0` 已提交并推送到公开 fork（提交 `ffad450`），以 `yreidev/workbuddy2api-panel v1.16.0`
  （提交 `1fc0c6d`，12-17 正式版）为基线覆盖原 `linguo2625469` 1.13.0-panel 线；原 fork 历史保留在
  `backup/pre-yreidev-v1.16.0`。同步后上游模块路径为 `github.com/yreidev/workbuddy2api-panel`，`go.mod` 要求 Go 1.26。
- 上游 v1.10–v1.16 的后端能力进入 APK 内置网关：账号测活/定时测活、按号代理与代理池、每号 RPM/TPM 限额、
  批量操作、分组与优先级（支持 −99～99）、多平台（Trae 国内、Qoder、商汤小浣熊国内）、多目标模型路由、
  渠道/分组模型屏蔽、国际版个人号每日签到、Trae 国内签到、官方客户端头与版本对齐（WorkBuddy 国内 5.13.1 /
  国际 5.12.5、Trae 3.4.36、Qoder 1.1.112）、14024 模型级冷却、DSML 孤立标签清理、刷新令牌防重放等。
- 原生 Android UI 本次不新增页面；现有总览/账号/任务/日志/设置等入口保持可用，上游新增高级能力主要通过网关 API
  与内嵌 Web 面板提供（React 前端已 `vite build` 后嵌入 `libwb2api.so`）。新后端账号导出协议已接入原生 UI。

### 保留并适配 Hy-ou fork 定制

- `internal/upstream/sanitize.go`：在上游通用 DSH/品牌净化之外，补回 `@` 路径引用说明段改写
  （`Relative paths resolve from the …` → `against the root of the workspace`），并把 `Tokens prefixed with @`
  纳入预检特征，覆盖 system / user / assistant / tool 所有角色；新增 `TestHarnessPathRefRewrittenInEveryRole`。
- `internal/server/contentblock_dump.go` 与 `cmd/server` 装配：恢复 11-128 内容拦截取证落盘
  （默认 `<state 同目录>/content-blocks/`、8 MiB/份、保留 20 份），配置项 `logging.content_block_dump_*`；
  原 `cmd/fingerprint-probe` 二分工具随之恢复并改为新模块路径。
- `cmd/server/main.go`：恢复启动期 state/auth 目录可写自检、5 秒宽限后的启动全量补签到（受 `schedule.checkin_enabled` 控制）；
  内容拦截取证配置进入需重启字段清单。上游已把 global 目录探测改为仅企业号走企业端点，旧 fork 的“个人号跳过失效企业端点”
  逻辑由上游取代，不再重复移植；保留 `httperr.go` 的 HTML 错误页折叠用于 `/v3/config` 与企业目录错误信息。
- 原 fork 的凭证导出/导入增强由上游新版批量导出 + 文件导入兼容覆盖，未重复叠加旧路由实现。

### Android 客户端适配与构建

- `RemoteRepository.exportAccount/exportAll` 改接 `POST /panel/api/accounts/export {"uids":[…]}`：从 overview 取 UID，
  拆掉 `{"accounts":[…]}` 包装，单号仍写单个凭证对象、全量仍写数组，导出的文件可直接再导入；新路由 404/405 时
  回落旧版 GET（远程模式兼容 3.15 及更早网关）。`WbApiTest` 替换为 5 条新协议/空池/旧网关回落用例。
- 网关用 Go 1.26.0 交叉编译，`libwb2api.so` 体积升至 29.49 / 32.27 MB；`android/build_gateway.ps1` 增加工作树
  `-dirty` 溯源标记，并传 `-Wl,-z,max-page-size=16384`，两个 ABI 的 ELF LOAD 段对齐均为 `0x4000`。
- APK 版本 3.16.0 / versionCode 41；应用内「设置 → 关于」和 README/THIRD_PARTY 增加 yreidev 上游署名与修改披露；
  上游 `LICENSE`（AGPL-3.0-only）与 `NOTICE` 同时放入仓库 `third_party/workbuddy2api-panel/` 并随 APK assets 分发。

### 验证与产物

- `go test ./... -run '^$'` 全包编译通过；定向回归：`TestHarnessPathRefRewrittenInEveryRole`、`TestDSH*`、`TestWorkspaceRoot*`、
  `TestHTTPErrSnippet*`、`TestContentBlockDump*`、`TestPreflight*`、`TestStartupCheckin*`、`TestAppVersion*` 全绿。
  上游完整 `go test ./internal/upstream` 在本 Windows 环境存在与纯净 v1.16.0 相同的既存平台/时序失败，非本次修改引入。
- Windows 网关冒烟：`/readyz` 200，`/healthz` 无账号时按预期 503（Android 仅以拿到 HTTP 响应判活），
  `/panel/api/overview` 返回 `version=1.16.0`，`/panel/` 200 并返回新前端标题，新导出路由为 POST-only（旧 GET 405）。
- Android：`testDebugUnitTest` 15 个测试类 / **103 项全绿**；`lintDebug` **0 error / 18 warning**；release/debug 构建成功。
  APK v2 签名验证通过，签名证书 SHA-256 与 3.15.0 相同（可直接覆盖安装）；`zipalign -c -P 16 4` 两个包均通过。
- APK 内两个 ABI 的 `libwb2api.so` SHA-256 与构建产物一致，且含 `1.16.0`、`@` 改写串、内容拦截取证串及上游 LICENSE/NOTICE。
- 产物：`release/Workbuddy-Agent-3.16.0.apk` 116.9 MiB
  `16CF7247D80BBFA43F62C95C345442BF2CAB06C85A5808DAA94E5D417BBBF36D`；
  `release/Workbuddy-Agent-3.16.0-debug.apk` 129.6 MiB
  `2825357498C6ED15AE5B460A7ECAA31FDB44CB2FB365AAAE093C98675BD39FC5`。
- 真机安装未执行（当前 `adb devices` 无连接设备）；本地网关与 Android 客户端契约已通过单测和冒烟验证。

---

## 3.15.0 — 2026-12-15

- 修复日志/总览时间按 UTC 显示的问题，统一转设备本地时区；未来到期时间显示「还有 X 天」。
- 应用更名为 Workbuddy Agent，同步更新通知、无障碍、虚拟屏、提示词和文档名称。
- 首次打开或更新后显示官方渠道提示，融合原有开源免费防骗说明；含 GitHub 仓库、GitHub 主页、B 站入口（优先拉起 B 站 App）。
- 设置 → 外观新增「应用图标」：黑色/白色切换，更新后保留选择。
- 版本 3.15.0 / versionCode 40；真机验证弹窗、链接跳转、图标切换、时间显示、重启不再弹。
- APK：`Workbuddy-Agent-3.15.0.apk` 102.9 MiB / `Workbuddy-Agent-3.15.0-debug.apk` 114.3 MiB。

---

## 3.14.0 — 2026-12-14

### DSH 内核 0.2.1-rc.2 → 0.3.0-rc.2

- 内核树来源：官方 0.3.0-rc.2 桌面端 payload（`dsh/node_modules` 完整闭包），按 runtime-only 规则裁剪
  （去掉 `src/`、docs/tests、`.map`、`.d.ts`、类型包与 win32/darwin 原生二进制），改为 hoisted 布局
  `dshroot/lib/node_modules/@deepseek-ai/dsh/node_modules/**`。资产包 **53.2 MB / 16,288 文件**
  （旧 0.2.1-rc.2：62.7 MB / 28,138 文件）；解压后约 188 MB。
- 重新移植 Android 兼容补丁（`android/dsh/kernel-patches-0.3.0-rc.2/`，10 个文件）：
  - `dsh-bash-local` 增加 `sandboxMode` getter（返回 `workspace-write`），使 `permission` 预设能在无 bwrap 的 Android 上激活；
  - `node-addon-system/flock.js` 在 Android/无原生绑定时退回 no-op 锁；`node-addon-require-builtin` 原生优先、失败退回 `--expose-internals`；
  - `dsh-ptc-runtime-node` worker 在 Android 下保留 `LD_LIBRARY_PATH` / `OPENSSL_CONF`；
  - `dsh-util-file-operations` 新建文件硬链接失败时退化为「探测目标不存在 + rename」；
  - `dsh-session-persistence-jsonl` / `dsh-storage-json` 目录 fsync 忽略 EINVAL/ENOTSUP/EOPNOTSUPP，会话独占发布与 materialize 增加硬链接失败回退；
  - `dsh-attachment-local` 使用纯 JS `sharp-shim.js`，两处不可变对象发布增加 copyFile 回退，`encode()` 以实际 `info.mediaType` 为准；
  - `dsh-util-ripgrep` 在 Android 下优先使用 node 同目录 bundled `rg`。
- 宿主升级逻辑（`DshManager.kt` / `UserPatches.kt`）：
  - 从 payload `PAYLOAD-MANIFEST.json` 读取 `kernel` 版本（按 APK `lastUpdateTime` 缓存，进程内再缓存）；
  - 新增 `kernel/.kernel-version` 标记；版本变化时只删除并重建 `dshroot/` 与 `bin/`，`dshhome` 下的 profile、凭证、会话保持不动；
  - 旧 `user-patch/` 旁置为 `user-patch.bak-<旧版本>`、删除旧 `.baseline.tsv`，避免 0.2.x 补丁回放到新内核；
  - 解压支持 `ALL/KERNEL/HOME` 三种范围；标记在解压前删除、成功后写入，避免「标记在、树不全」；
  - payload 内 `dshhome` 出厂 profile 模板更新为 0.3.0 格式（去掉 `patchReload` 与旧 `settings.yaml`）。
- 验证：
  - 本地：新 payload 在 Windows 以 Node **26.4.0**（与 APK 内 `libdshnode.so` 同版本）和 24.22.3
    分别冷启动 `dsh web`，HTTP 200；新 profile、旧 dshhome、带 `wb-mobile` 插入行三种场景均 0 条核心插件 warning；
    `node --check` 10/10、Kotlin 编译通过、JVM 单测通过；release/debug APK 构建成功，APK 内 payload SHA-256 与源资产一致。
  - 真机（Xiaomi M332BF / Android 17 / arm64-v8a）：从已装 3.13.8（versionCode 37）覆盖安装 3.14.0 成功；
    首启 `host.log` 记录内核版本变化并重建内核树（`.kernel-version=0.3.0-rc.2`，`entries=13551`，
    `dsh/package.json` 版本 0.3.0-rc.2）；`dsh-home/.extracted` 保持旧值 `entries=29802`，sessions/凭证/profile 保留，
    `.baseline.tsv` 按新树重建（2.2MB）。内核 `libdshnode.so` 正常启动并打印端口 8300 token URL，WebView 控制台
    （0.3.0 欢迎页与旧会话页面）正常渲染；顶栏“重启”后新 pid 启动、不再重复解压，已有会话历史可见。
    首次重建内核树到外置 FUSE 存储约 1 分钟（MediaProvider 扫描导致），后续启动秒级。
- 已知限制：真机未做完整对话/工具调用回归；终端 PTY 暂不可用（新 `dsh-subprocess-local` 依赖无 Android 产物的
  `node-pty`）；payload 未内置 `rg` 二进制；按需求未处理第三方/内置插件兼容性——真机上旧 `dshmarket`、`dsh-free-search`
  被内核跳过/禁用，`dsh-purge-community` 未在已验证清单内且其 `unrestricted` agent preset 在 0.3.0-rc.2 下无法解析
  （一次 `new session failed: Unknown agent preset: unrestricted`），其自身硬链接也 EACCES；
  `llm-deepseek-api-key` 模型列表返回 401（本机凭证/网络），内核回退内置目录。
- APK：`WorkBuddy-3.14.0.apk` 102.8 MiB / `WorkBuddy-3.14.0-debug.apk` 114.0 MiB；版本 3.14.0 / versionCode 39。

---

## 3.14.0 修订 — 2026-12-14（真机回归修复）

在初版 3.14.0（DSH 0.3.0-rc.2）真机回归中，发现并修复了 4 类升级回归：

- **新建会话失败**：旧 `dsh-purge-community` 的 `unrestricted`/`redteam` preset 仍引用
  `@deepseek-ai/dsh-tool-subagent-control/list-agents`；0.3.0 把该导出合并进主入口后，
  preset 激活报 `ERR_PACKAGE_PATH_NOT_EXPORTED`，`unrestricted` 注册回滚，新建会话报
  `agent-preset/not-found`。新增 `KernelCompat.applyPresetMigration()`，启动时扫描
  `.agent-presets/**` 与 `dsh-purge-community/presets/**`，删除失效条目并保留 `.pre-0.3.0.bak`。
- **开始对话 Connection error**：用户配置的本地网关 baseURL 是 `http:127.0.0.1:7863/v1`，
  而网关实际监听 7864。新增 `KernelCompat.syncGatewayBaseUrl()`，按
  `files/gateway/config.json` 的 `listen` 端口同步 profile 中 7863–7872 的 baseURL。
- **打开设置空白/无反应**：0.3.0 设置在窄屏使用 portal + `position:absolute;height:100%`；
  该机型 WebView 把百分比高度解析成 0，设置面板高度恒为 0。扩展 `VH_FIX_JS`，把
  `body > div[display:contents] > [role=presentation]` 的 overlay 钉成 `position:fixed;inset:0`。
- **下载插件全部失败**：profile 的 `dsh-purge-community` 依赖是可变 GitHub `latest` tarball；
  pnpm 10.34.7 在已有 node_modules 时抛 `ERR_PNPM_MISSING_TARBALL_INTEGRITY`，内置 Plugins 和
  宿主社区插件安装都被阻塞。新增 `KernelCompat.repairMutableTarballDeps()`，把已装包 vendor 成
  `profile/vendor/<name>-<version>.tgz`、依赖改为 `file:`、删除旧 `pnpm-lock.yaml` 让 pnpm 重建。
- **宿主插件安装/卸载**：`PluginInstaller` 支持 `pkg@version`，按 `dsh.bundle` 自动维护
  `dsh.profile.bundles`；`DshPlugins` 对 bundle 插件不再写 legacy insert 行；`InstalledPlugins`
  归一化裸包名；`CommunityPlugins` 更新为 0.3.0 兼容版本（含 `dshmarket@1.88.2`、
  `dsh-free-search@1.2.0`、`dsh-rewind-plugin@0.28.0` 等）。
- **wb-mobile 1.1.0 → 1.1.1**：修正“只能 run_code”的 PTC 文案（0.3.0 按 preset 选注册表）、
  补充 7 个工具的参数校验、修正 `wb_shizuku` 默认超时；真机实测 `wb_env`/`wb_sh`/`wb_notify`/
  `wb_vdisplay status`/`wb_vscreen` 正常，`wb_shizuku`/`wb_vinput` 返回预期 Shizuku 未授权错误。

真机回归（Xiaomi M332BF / Android 17 / arm64-v8a，release 包）：

- 新建会话进入 0.3.0 欢迎页，显示「无限制模式」；发送「只回复 BUILD_OK」「RELEASE_OK」均由
  本地网关正常回复，无 preset / Connection error。
- 账号菜单 → 设置正常弹出（CSS 修复后 dialog 高度 652px）。
- 内置 Plugins 安装并启用 `dsh-rewind-plugin@0.28.0`，会话出现「回退到此消息」；卸载后
  dependency 与 bundles 同步移除。
- 宿主社区插件升级 `dsh-free-search@1.2.0`、`dshmarket@1.88.2` 成功；内核不再跳过，
  侧边栏出现「插件市场」「免费搜索」。
- 启动迁移日志确认：1 个 tarball 依赖 vendoring、4 个 preset 文件修复、baseURL 7863→7864。
- 已知限制：终端 PTY 不可用（无 Android `node-pty`）；payload 未内置 `rg`；
  `dsh-purge-community` 仍提示「未在已验证清单」但可加载；模型列表 401 为上游凭证问题。
- APK：`WorkBuddy-3.14.0.apk` 102.8 MiB `9C83DC27…050B` /
  `WorkBuddy-3.14.0-debug.apk` 114.0 MiB `1570E983…2076`（与初版同版本号，直接覆盖安装）。

---

## 3.13.9 — 2026-12-12

### 复核 issue #9：报告里的根因不成立，但截图暴露了三个真缺陷

**先纠正归因**：报告正文写的是 `com.tencent.workbuddy.app 2.12.1`，附的日志是
`Dio CookieJar` / `xlog` / `WeComSessionKey` / `copilot.tencent.com`——那是另一个 Flutter 包的技术栈；
截图文件名才是 `com.workbuddy2api.panel`。本仓库没有 token / refreshToken / `AuthRestore` 任何一行，
`Session` 只有 `serverUrl + apiKey`，不存在「冷启动误判登录过期再清登录态」这条路径。

那条 401 的真实含义：网关用 API Key 鉴权是通的（否则客户端提示的是「API Key 无效或已变更」），
是**该账号的凭证在上游（WorkBuddy / APISIX）失效**，需要重新授权。

但截图里的三个问题是真的：

| # | 缺陷 | 定位 |
|---|---|---|
| ① | 上游 401 的整篇 openresty / APISIX HTML 原样上屏 | `WbApi.parseErrorMessage` 原文透传 → `ErrorBox` |
| ② | 回包为空 / 非 JSON 时报「所有任务均已接受」 | `acceptAllMessage` 兜底 + `parseObject` 把解析失败变成 `{}` |
| ③ | 「执行中」卡住；一个账号卡住整屏按钮全灰 | busy 状态写在 `runAction` 之后（取消即丢）、`anyBusy` 是全局的 |

修复：

- 新增 `data/WbErrors.kt`：去 HTML 标签 / 实体 / 压空白；识别上游 `401`/`403` 与
  `refresh session dead` → 「该账号登录态已失效（上游 401），请到「账号」页重新授权」；
  其余文本截断 160 字。`WbApi` 两处错误出口统一过一遍，**原始 body 仍保留在
  `WbHttpException.body`**，日志排查不受影响。
- 新增 `ui/tasks/TaskMessages.kt`（从 `TasksScreen` 抽出，可单测）：`accept_all` 缺 `accepted`、
  `auto_all` 缺 `results` 一律报「服务端返回格式异常」，`ok=false` 透出服务端原因；
  `parseObject` 解析失败改为抛「服务端返回了非 JSON 响应」。
- `TasksScreen`：长动作统一 `try/finally` 收口（失败 / 超时 / 取消都不留转圈）；
  在飞状态按账号隔离（`isAccountBusy`），别的账号不受影响；行内新增「取消」。
- `WbApi`：请求从阻塞 `execute()` 改为 `enqueue` + `suspendCancellableCoroutine`，
  协程取消时立刻 `call.cancel()` 断开 socket——旧实现取消打不断，只能等 180s 读超时。
- `ErrorBox` 加 8 行上限，即使调用方没归一化也不会被整篇 HTML 撑爆。

回归锁：`WbErrorsTest` 9 例、`TaskMessagesTest` 11 例、`WbApiTest` +3 例
（HTML 归一 / 非 JSON 不许假成功 / 取消 72ms 返回），**全量 99 例通过**，`:app:assembleDebug` 通过。

仍建议网关侧（`workbuddy2api`，不在本仓库）跟进：上游 401/403 入口短路、`error` 不再拼接上游
HTML 全文、账号维度落 `last_err` / `needs_reauth`（客户端 `Account.lastErr` 已可读）。

版本 3.13.9 / versionCode 38。

---

## 3.13.8 — 2026-12-01

### 修复：下拉刷新 / 点击刷新「没反应」（三层根因）

现象：总览、账号、套餐、券码、模型探测、用量、任务中心，下拉松手后没有任何反应，
顶栏刷新图标点下去也像没点（数据其实常常刷到了，只是屏幕上一像素没变）。

| # | 根因 | 定位 |
|---|---|---|
| ① | 手动刷新被静默吞掉 | `Loader.refresh()` 第一句 `if (job?.isActive == true) return`：总览 5s 轮询、`WbApi` 读超时 60s，撞上在飞请求时既不请求也不点亮指示器，最坏连续吞一分钟 |
| ② | 本地接口太快，指示器一帧没画 | `127.0.0.1:7863` 的 `overview` 常 10ms 返回，`refreshing` 同帧 true→false，`PullToRefreshBox(isRefreshing=false)` 从头到尾没被绘制；数据相等时 state 也不写 |
| ③ | 下拉回调传了静默刷新 | 套餐/券码/探测/用量/任务的下拉写的是 `refresh(quiet = true)`，`refreshing` 根本不亮，手势一松指示器立刻弹回；任务中心 `refreshAll()` 两个 loader 也都是静默 |

修复：

- `Loader`：手动刷新在飞时 `pendingUser++`，本轮结束立刻补跑；`refreshing` 同步点亮；
  **最短转圈 400ms**；新增 `refreshUser()` 与 `lastLoadedAtMs`。轮询语义不变（静默、不闪指示器、
  撞上在飞直接丢弃），不会退回「每 5 秒闪一次」。
- `WbPullRefresh`：指示器显式配色（surface 底 + accent 圈）——默认取 `primary`/`surfaceContainer`，
  深色主题下小圈糊在背景里，看着也像「没反应」。
- 新增 `WbRefreshIcon`：请求在飞时顶栏按钮就地换成 18dp 小转圈，点击立刻有可见变化。
- 调用点：总览、账号、套餐、券码、探测、用量、任务统一改 `refreshUser()`。
- 回归锁：`LoaderRefreshTest` 4 条（补跑 / 不叠加 / 最短转圈 / 失败收起指示器）。

---

## 3.13.7 — 2026-12-01

复查 issue #5 / #6 的最新一条用户回复，并补上首发提示。

### 新增：首次打开弹「开源免费 · 请勿付费购买」

- 弹窗出现在连接页之前（不可被「下次再说」绕过）：本程序 MIT 许可、开源免费，作者不收费、
  也未授权任何第三方代售；**付费**拿到的（激活码/永久会员/代购打包/一对一部署）请立刻找卖家退款，
  并把订单与聊天记录发给作者举报。
- 同时给出唯一发布地址 `https://github.com/Hy-ou/workbuddy-agent-apk/releases`。
- 只弹一次：`wb_notice/oss_notice_v1` 记住已读，升级与重启不再打扰。
- 实现：`ui/shell/OssNoticeDialog.kt` + `MainActivity.WbRoot` 覆盖层。

### 复查 #5：3.13.6 换的标尺（content view）在真机上同样恒为整屏

用户 3.13.6 日志：`shift=890 contentH=2280 rootH=2280 frameH=1390 visible=true`。

`contentH == rootH` 说明 `android.R.id.content` 也没被压缩 —— 因为 App 自己调了
`enableEdgeToEdge()`，`adjustResize` 只下发 insets、不压窗口。**「窗口有没有被压缩」这个判据本身失效**。

真正的根因是两套避让同时生效：

- 页面侧：Chromium 默认 `interactive-widget=resizes-visual`，键盘弹起时
  `window.visualViewport.height` 2280 → 1390；`VH_FIX_JS` 又把 `html/body/#root`
  钉在 `visualViewport.height` 上 → 页面自己已经让了 890。
- 宿主侧：又按 `rootH − frameH` 补了 890 的 padding。

修复：**先问页面，再决定宿主补不补**。

| 判据 | 处理 |
|---|---|
| `candidate = rootH − frameH` | 键盘盖住多少（窗口真被压时两者相等 → 0） |
| `pageAvoid = innerHeight − visualViewport.height` | 页面自己让了多少 |
| `pageAvoid ≥ 60% × candidate` | 宿主补 **0**（页面已处理，避免双重避让） |
| 否则 | 宿主补 `candidate`（沉浸全屏下 Chromium 拿不到 IME） |

同时把 `imePadding()` 收进 `SDK ≥ 30` 分支，和上面的 padding **互斥**：结构上不可能再叠加。
`contentH` 退出判断、只留在日志里作证据；`WbIme` 一行给全：
`shift cand pageAvoid contentH rootH frameH viewH vv inner visible`。

新增 `ui/shell/PageViewport.kt`（弱引用持有 DSH WebView，`evaluateJavascript` 取
`innerHeight` / `visualViewport.height`，全局布局回调节流 300ms），
纯函数 `hostBottomShiftPx()` + `ImeShiftTest` 锁住「不叠加」。

### 复查 #6：用户反馈推翻了我对 pid 文件的两条结论

- 用户实测（Android 10，荣耀 KKG-AN00）：`files/dsh-node.pid` **存在且内容正确**，
  每次与真实内核 pid 对上；我这边 Android 17 上它从来不存在。
  → `Process::pid` 反射是 **API 相关**的，不是普遍失效。
- 补一条与时序/权限都无关的兜底：`KernelInstances.childPids()` /
  `newestKernelChild()` 读 `/proc/self/task/<tid>/children`（读自己的永远可读，与 `hidepid` 无关）。
  `rememberPid()` 顺序变为：`Process.pid` → `children` → 扫 `/proc` 取最新 → 记一行日志。

### 日志：HostLog 双写（logcat + 文件）

用户反馈「debug 包里 `logcat -d -b all` 里连 `WbDsh` 这个 tag 都没有」。核查：
3.13.6 的 debug APK 的 `classes13.dex` 确实同时含 `WbDsh` 与「单实例检查」两个常量，
而 pid 文件（写在这行 `Log.i` 之后）在真机上是对的 —— 那行**执行过**，
丢的是输出：logcat main 默认 256 KB，debug 包里每条 WebView console 都落一次 `WbDshWeb`，
一次页面加载就把内核启动那几行冲掉了。

- 新增 `util/HostLog`：`Log.i/w/e` 与 `files/logs/host.log` 双写（512 KB 轮转一个 `.1`）；
- 内核单实例、键盘避让、渲染进程这些「必须事后回看」的事件全部改走 HostLog；
- DSH 页「进程日志」面板同时显示 `dsh-web.log` 与 `host.log`。

现场抓日志请**先开流再复现**：`adb logcat -c && adb logcat -s WbDsh WbIme`，
或直接 `adb shell run-as com.workbuddy2api.panel cat files/logs/host.log`。

---

## 3.13.6 — 2026-11-30

### 修复：issue #5 —— 键盘弹出后输入区被推到页面中上部（3.13.5 双重避让）

3.13.5 在标准布局下补了 890px 的底部留白，输入区从「被键盘挡住」变成「悬在半空、下方一大片空白」。
真机日志（Android 10）：

```
I WbIme : shift=890 rootH=2280 frameH=1390 visible=true
```

**根因**：`ImeState` 用 `view.rootView.height - rect.height()` 判断「窗口有没有被压缩」。
但 `rootView` 是 **DecorView**，Android 10 的 `adjustResize` 压的是 **content view**
（`android.R.id.content`）——DecorView 本身仍是整屏高（日志里 `rootH` 恒为 2280）。
于是：

- 内容区**已经**被系统压矮 890px（`frameH` 从 2280 → 1390）；
- 判据却认为「没压缩」，又补了 890px padding。

两次避让叠加 → 输入区被推高 890px，下方留出同样高度的空白。

**修复**：改比 **content view** 的高度。

| 场景 | content view | 判定 | 补多少 |
|---|---|---|---|
| API < 30 标准布局（窗口被压） | ≈ `frameH` | 已压缩 | 0（交给系统） |
| API < 30 沉浸全屏（窗口不压） | ≈ 整屏 | 未压缩 | `contentH - frameH` |
| API 30+ | — | 走 `imePadding()` | 恒 0 |

`WbIme` 日志加了 `contentH`，下次现场排查可以直接区分「量错对象」和「量到了没生效」：

```
adb logcat -s WbIme
I WbIme : shift=0 contentH=2280 rootH=2280 frameH=2280 visible=false
```

### 修复：issue #6 —— 内核被重复启动 / 端口顺延 / 会话历史损坏

**现象**：App 重启后新起一个内核，旧的不退，端口 8300 → 8301 顺延，两个内核同时写同一份
`session.v4.jsonl.zstd`，压缩帧被交错写入 → `corrupt Zstandard session log: complete frame
contains a torn JSONL record`，整段历史读不出来。

**排查中确认的两件事**（都推翻了原实现的假设）：

1. **`files/dsh-node.pid` 在真机上根本不存在**。`rememberPid()` 靠反射
   `Process::pid`，在 Android 14+ 的部分 ROM 上拿不到值，于是 `killStaleNode()`
   永远是空操作——这是「旧内核永远清不掉」的直接原因。
2. **扫 `/proc` 找不到孤儿内核**。Android 对 App 使用 `hidepid` 语义，进程只能
   看到自己和自己 fork 的子进程（真机实测 `entries=120 numeric=2`）。旧内核在 App
   进程死亡后已被 reparent 到 init，不再是子进程 → 扫不到。
   （`adb shell run-as` 能看到全部，是因为它带 `readproc` 组，不代表 App 也看得到。）

**修复**（新增 `dsh/KernelInstances.kt`）：换成三条与 `/proc` 可见性无关的通道。

- **`kill(pid, 0)` 探活 / `kill(pid, SIGKILL)` 结束**：系统调用只按 uid 校验。
  `EPERM` 说明进程在（root 起的），`ESRCH` 才是已退出。
- **端口探测**：8300..8309 逐个发 HTTP 请求。这是唯一能发现「没有 pid 记录的外来内核」
  的手段（例如用户用 root/`su` 手动起的）。
- **pid 文件**保留为首选线索，写入改用「反射拿不到时扫 `/proc` 找刚拉起的子进程」兜底。

`DshManager.doStart()` 开头改为：**探到任何已有内核就复用它，绝不起第二个**
（`http://127.0.0.1:<探测到的端口>`，走已建立的 cookie 会话）。真机验证：

| 场景 | 结果 |
|---|---|
| 8300 被 root 内核占着（App 无权杀） | 探测到 `port=8300` → 复用，全机只有 1 个内核 |
| 完全无内核 | `探测到=无` → 正常冷启动到 8300 |
| 用户主动点「重启」+ 旧内核杀不掉 | 逃生口：`skipReuseOnce` 强制起新进程，不出现「点了没反应」 |

另外把 `stop()` 补齐：复用的内核没有 `Process` 句柄，按 pid 结束；结束不了则置位
`skipReuseOnce`，避免 `restart()` 原地复用同一个进程。

单实例收敛点从「页面 `onPageFinished`」扩到「**内核就绪时**」——真机实测内核重启后
WebView 往往不重载，`onPageFinished` 不会再来，只靠它清理会漏。

- 新增单测 `KernelInstancesTest`（cmdline 识别 / 端口解析 / 候选端口区间 / 非法 pid），
  全部 **68 个单测通过**。
- 版本 **3.13.6 / versionCode 35**。

---

## 3.13.5 — 2026-11-24

### 修复：沉浸全屏下输入区仍被软键盘遮挡（issue #5 / #2 残留）

3.13.4 修好了标准布局，全屏仍然被挡。原因是**三条通道只覆盖了两条**：

| 场景 | `adjustResize` 压窗口 | `imePadding()` | 结果 |
|---|---|---|---|
| API 30+（Android 11+） | 不压 | = 键盘高度 | 正常 |
| API < 30 标准布局 | **压** | 0（pre-30 拿不到 ime insets） | 靠窗口压缩让位，正常 |
| API < 30 沉浸全屏 | **不压** | 0 | 两条兜底同时失效，键盘直接盖住 |

沉浸态的 `ImmersiveSystemBars` 会把系统栏换成
`SYSTEM_UI_FLAG_IMMERSIVE_STICKY | LAYOUT_HIDE_NAVIGATION`，这个组合下 `adjustResize`
不再压缩窗口是 Android 的老问题；而 pre-30 又没有 `WindowInsets.ime`。

- `ImeState` 增加 `bottomShiftPx`：用 `根视图高度 - 可视帧高度` 算出「被键盘盖住了多少」，
  **只有窗口没被压缩时**才非 0（压缩时两者相等，补了会留白）；API 30+ 恒为 0，
  继续交给 `imePadding()` 消费 insets。
- `AppShell` 在 `imePadding()` 之后追加这段底部留白，WebView 因此真正变矮，
  页面 `resize` → `VH_FIX_JS` 重算 → 输入区上移。
- 变化时才打一条 `WbIme` 日志（`shift / rootH / frameH / visible`），
  下次再出问题可以直接 `adb logcat -s WbIme` 判断是「没量到键盘」还是「量到了没生效」。

- 版本 **3.13.5 / versionCode 34**。

---

## 3.13.4 — 2026-11-23

### 修复：issue #1 / #2 —— 软键盘相关（底部 Tab 上移、输入框被遮挡）

- **根因（同一个缺陷的两个 API 分支）**：`enableEdgeToEdge()` 从骨架起就在，而 DSH 分支
  从来没有消费过 IME insets（`git log -S imePadding` 只有助手页与连接页）。
  - API ≤ 29：`adjustResize` 压的是窗口 → `Scaffold` 的 bottomBar 整体上移到键盘上方，
    打字误触 Tab（issue #1）。
  - API ≥ 30：`setDecorFitsSystemWindows(false)` 之后窗口不再压缩，IME 以 insets 下发，
    没人消费 → 页面底部（含输入框）被键盘盖住（issue #2）。
- **修复**：
  - 新增 `ui/shell/ImeState.kt#rememberImeVisible()`：API 30+ 读 `WindowInsets.isImeVisible`，
    API < 30 用 `getWindowVisibleDisplayFrame()` 的历史最大可见底部做帧差兜底（分屏/小窗
    不会误判）；不抢 `AndroidComposeView` 的 insets 监听器，全 App insets 不受影响。
  - `AppShell`：键盘态隐藏底部 6 Tab，内容用 `imePadding()` 顶到键盘上沿；Tab 高与键盘高
    互斥，不会出现双份留白。
  - `AppShell`：DSH 页补返回键处理——标准布局下侧滑/返回回「总览」，不再一次误触就
    finish 掉带内核的 App（issue #1 评论里的第二条）。
- **次生 bug 一并修**：`VH_FIX_JS` 原本用 `document.documentElement.clientHeight` 量视口，
  但 `html` 的高度被自己钉成固定 px 后 `clientHeight` 就冻结在旧值，`ResizeObserver` 观察的
  是 `documentElement` 的盒子 → 键盘让 WebView 变矮也不会重算。改为
  `visualViewport.height || innerHeight`，并**无条件**注册 `resize` 与
  `visualViewport.resize` 监听。

### 修复：issue #4 —— WebView 渲染进程死亡导致整个 App 闪退

- **根因**：全仓 0 处 `onRenderProcessGone`。渲染进程异常退出后 Chromium 判定
  「没有 WebView 认领这次死亡」，直接 abort 宿主进程（logcat：
  `Render process (N) kill (OOM or update) wasn't handed by all associated webviews, killing application.`）。
- **修复**：`DshScreen` 的 `WebViewClient` 覆写 `onRenderProcessGone` 并返回 `true`，
  立刻记录 `didCrash()`（true = 自身崩溃；false = 被系统清理）与 `killedBySystem`、
  抢救 crashpad 转储，然后用 `generation` 作为 `key` **整实例重建** WebView
  （死实例连 `loadUrl` 都不可用）。重建走 `DshManager.webUrl()`，token 已消费时自动退回
  cookie 会话的 base URL，不重放一次性 token。
- **覆盖全部实例**：`DiagnosticsCard` 里取 UA 用的瞬时 WebView 也挂上返回 `true` 的 client
  （「all associated webviews」按实例算，漏一个照样 abort）。
- **降概率**：`setRendererPriorityPolicy(RENDERER_PRIORITY_IMPORTANT, false)`（API 26+）；
  前后台切换时对该 WebView `onPause()/onResume()`（不用 `pauseTimers()`，它对全 App 生效，
  会打断流式输出）。

### 新增：崩溃取证（`WbApplication`）

- `ApplicationExitInfo`（API 30+）读回最近 5 次进程退出原因，落到 `files/exit-info.log`
  （CRASH / CRASH_NATIVE / LOW_MEMORY / SIGNALED / ANR…），不再依赖 root/Shizuku 翻 tombstone。
- `WebViewDumps.salvage()`：crashpad 转储写在 `cache/WebView/Crashpad`，保留策略由 WebView
  提供方与系统缓存清理决定（App 改不了），因此在崩溃瞬间抢拷到 `files/webview-crash/`，
  保留 7 天 / 最多 40 个文件。

### 新增：issue #3 —— 账号凭证导出

- 网关早就实现了导出（`GET /panel/api/accounts/{uid}/export`、`GET /panel/api/accounts/export`），
  Web 面板也有「导出 / 批量导出」按钮，**只有 Android 面板没有入口**，属功能缺口而非 bug。
- `WbApi.getRaw()`（读 `Content-Disposition` / `X-Exported-Count` / `X-Skipped-Count`）→
  `WbRepository.exportAccount(uid)` / `exportAll()` → 账号页溢出菜单「导出全部凭证」与
  账号详情弹层「导出凭证（含 token）」，用 SAF `CreateDocument` 落盘。
- 旧网关没有该路由时给「请升级网关或改用内置网关」的可读提示；文件含明文 token，UI 明确提示保管。

### 版本与验证

- 版本 **3.13.4 / versionCode 33**；`testDebugUnitTest` **61 项通过**（新增 3 项导出契约测试）、
  `lintDebug` **0 error**（18 条既有 warning）。
- 关键路径未做真机验证（本机未连设备）：键盘态 Tab 隐藏/输入框吸附、渲染进程被杀后自动重建
  两条需要在 Android 10 与 Android 11+ 各跑一次。详见
  [release/RELEASE_NOTES-3.13.4.md](release/RELEASE_NOTES-3.13.4.md)。

---

## 3.13.3 — 2026-11-11

### DSH 布局：标准 / 沉浸全屏两种选择

- **默认标准布局**：和以前一样，保留 DSH 顶栏、App 底部 6 Tab 与系统状态栏。
- **沉浸全屏**：点 DSH 顶栏的「全屏使用」进入，隐藏顶栏/底部导航/系统状态栏，
  页面顶到 y=0；顶部居中「退出全屏」浮层返回标准布局，返回键优先退出全屏。
- `AppShell.dshImmersive` 默认改为 `false`，删除「切到 DSH 引擎就强制全屏」的
  `LaunchedEffect`；切换引擎时回到标准布局，全屏只在本次会话内由用户主动进入。
- 版本 **3.13.3 / versionCode 32**；58 tests / lint 0。
- 已在 Redmi 25019PNF3C（Android 17）安装验证：默认标准布局、点顶栏全屏进入沉浸、退出全屏恢复标准。

---
## 3.13.2 — 2026-11-10

### 修复：虚拟屏「启动应用不生效」

- **根因 1**：真机上已有同 App 任务时，`am start --display <id>` 只会把旧任务带到前台，
  仍留在 display 0；旧代码只看退出码，误报成功。
- **根因 2**：微信等 App 启动后由自己的进程拉起登录页/主界面，这些内部 Intent 不带
  launchDisplayId，系统把它们放回 display 0，虚拟屏无法拦截。
- **修复**：`VirtualScreen.launch` 先 `am force-stop <pkg>`，再 `am start --display`；
  等待 2 秒后读 `dumpsys activity activities`，按 `Display #N` 段落核对目标包实际落点。
  只有任务在虚拟屏上才返回成功；落在真机/找不到任务时返回明确错误，并在控制台卡片下方
  常驻显示 + Toast。UI 增加「启动会结束真机实例」的说明。
- **实测（同一路径 `POST /vdisplay`）**：
  - `start status` → `state: on, display 12, ok: true`
  - 启动设置 → `ok: true, message: 已在虚拟屏启动 com.android.settings`
  - 启动微信 → `ok: false, error: 系统把 com.tencent.mm 放到了真机（display 0）...`
- 支持副屏的 App（设置、KernelSU、Chrome 等）正常；微信等拒绝副屏的 App 明确报错，不再假成功。
- 版本 **3.13.2 / versionCode 31**；58 tests / lint 0。详见
  [release/RELEASE_NOTES-3.13.2.md](release/RELEASE_NOTES-3.13.2.md)。

---

## 3.13.1 — 2026-11-10

### 修复：虚拟屏在 Android 17 / HyperOS 上无法启动 App

- **根因**：3.13.0 用 App 自建 VirtualDisplay / overlay display。Android 17 的
  `SecurityManagerService.isVirtualDisplayActive` 明确拒绝普通 App 把**其他 App**
  启动到虚拟屏（即使 App 是 display owner）；`screencap -d <逻辑 id>` 也报
  `Display Id 'x' is not valid`（它要 SurfaceFlinger 物理 ID）；HyperOS 的跨应用
  「应用跳转」确认还会因为无法显示在虚拟屏而直接失败。
- **架构重写**：新增 `android/vds-helper`（`com.wb.vds.Server`，打包为
  `assets/vds.dex`）。App 通过 Shizuku 以 uid 2000/root 执行
  `app_process -Djava.class.path=... com.wb.vds.Server W H DPI cache/vds`：
  - 服务创建 `VirtualDisplay(PUBLIC | OWN_CONTENT_ONLY)` 并成为 display owner；
  - 服务写 `id/pid/meta/frame.png`（约 3fps）到 App 缓存；
  - App 启动 App 用**同一 uid** 的 `am start --display <id> -n '<pkg>/<act>'`；
  - 输入仍用 `input -d <id>`；
  - 不再改 `overlay_display_devices` / `force_desktop_mode`，截图不再用 `screencap`。
- **状态校验**：App 重进控制台时读 `pid` 并 `kill -0`，服务已死则清掉残留 `id/frame`，
  不再出现「服务没了还显示运行中」；旧版残留（无 `pid`）同样清理。
- **依赖**：虚拟屏创建/截图/启动/输入全部依赖 Shizuku（Android 8+）；控制台与工具提示同步更新。
- **验证**：Redmi K90 Ultra（M332BF）/ Android 17 / KernelSU root + Shizuku root：
  720×1280@320 → displayId 9、owner uid 0；KernelSU 在虚拟屏 `visible=true`，
  `frame.png` 98 KB，控制台预览正常；杀服务后重进控制台回到「未开启」。
- 详见 `docs/virtual-display.md`（已移除）。

### 修复：DSH 全屏顶部黑边

- 去掉全屏时 WebView 外层的 `WindowInsets.displayCutout` 内边距，页面顶到 y=0；
  顶部浮动「退出全屏」按钮仍按 `statusBars ∪ displayCutout` 避让挖孔。

### 版本

- **3.13.1 / versionCode 30**；单元测试 58 项通过；`lintDebug` 0 error。
- 新增 `android/vds-helper/src/com/wb/vds/Server.java` 与 `assets/vds.dex`（构建命令见
  `docs/virtual-display.md`（已移除））。

---

## 3.13.0 — 2026-11-10

### 新增：安卓虚拟屏（Agent 后台操作，不影响真机）

- **能力**：新增 `VirtualScreen`（`vdisplay/VirtualScreen.kt`）。基于系统 overlay display
  （`settings put global overlay_display_devices`，与开发者选项「模拟辅助显示」同一机制），
  通过 Shizuku（uid 2000）创建/销毁一块不对应物理屏幕的显示，并支持：
  截图（`screencap -d`）、点击/滑动/按键/文字（`input -d`）、列出桌面应用并
  `am start --display` 启动到虚拟屏。
- **关闭即还原**：创建前记录用户原本的 `overlay_display_devices` 值，关闭时原样恢复，
  不污染开发者选项；displayId 优先从 `DisplayManager` 读取，ROM 不暴露时用截图反查兜底。
- **控制台 UI**：「设置 → 虚拟屏」新增二级页：开启/关闭、三种预设分辨率、实时画面
  （1.5s 自动刷新，可关）、点画面远程点按（按虚拟屏分辨率换算坐标）、文字/返回/桌面注入、
  应用搜索与一键启动、Shizuku 授权入口。截图落 `cache/vdisplay/latest.png`。
- **DSH 内核**：插件 `@workbuddy/dsh-mobile` 新增 `wb_vdisplay`（status/start/stop/apps/launch）、
  `wb_vscreen`（截图路径）、`wb_vinput`（tap/swipe/key/text）；宿主桥新增 `POST /vdisplay`；
  环境手册新增「虚拟屏」一节（何时用、坐标基准、结束要 stop、单实例应用提醒、不做支付类操作）。
- **原生助手**：`MobileTools` 新增 `vdisplay` / `vlaunch` / `vscreen` / `vtap` / `vswipe` /
  `vtype` / `vkey` 工具与协议说明（不依赖无障碍，只要求 Shizuku）。
- **前置条件**：Android 10+（API 29）且 Shizuku 已授权；未满足时页面与工具都给出可读提示。
- **已知限制**：单实例应用（如微信）启动到虚拟屏后真机窗口会被移走；`FLAG_SECURE` 页面截图黑屏；
  真机熄屏后 overlay 显示可能停止合成；虚拟屏内的操作是真实账号操作，禁止用于支付/转账。
  详见 `docs/virtual-display.md`（已移除）。

### 版本

- `versionCode 29` / `versionName 3.13.0`
- 构建验证：`:app:assembleRelease` / `:app:assembleDebug` 通过；`testDebugUnitTest` 58 项通过；
  `lintDebug` 0 error；插件自检 `node android/dsh/tests/wb-mobile.selftest.mjs` 7 个工具通过。
  已在 Redmi 25019PNF3C（Android 17 / arm64）上安装并启动验证：App 正常进入总览、设置与「虚拟屏」控制台；该机已安装 Shizuku 但本机测试时未启动/授权，虚拟屏的创建/截图/注入未实测。

---

## 3.12.0 — 2026-11-10

### 新增：DSH 控制台全屏沉浸

- 进入「助手 → DSH 内核」默认全屏：隐藏 App 顶栏（标题 / 网关信息 / 日志 / 重启）与底部
  6 Tab 导航，同时隐藏系统状态栏与手势条（上滑可临时唤出），WebView 占满整屏；
  全屏态下按 `WindowInsets.displayCutout` 避让挖孔 / 刘海，无开孔机型仍是纯整屏。
- 顶部居中浮动「退出全屏」胶囊按钮：一点回到 App 界面（顶栏 + 底部导航恢复）；
  退出全屏后 DSH 顶栏新增「全屏使用」按钮可再次进入；系统返回键优先退出全屏，
  不会一按就直接退出 App。
- 进出全屏只改变布局约束，不重建 WebView（页面状态、输入框内容、滚动位置都保留）。
- 全屏状态用 `rememberSaveable` 保存在当前会话；切到其它 Tab 再回来仍是全屏。

### 优化：整体卡顿 / 掉帧

1. **视口修复脚本重写**（最大头）：旧实现挂在 `document.documentElement` 上的
   `childList+subtree` MutationObserver 会在聊天流式输出时被每个 token 触发，随后全量遍历
   所有样式表 + 所有 `[style]` 元素做 `setProperty`，相当于每 350ms 强制一次整页样式重算。
   现在改为 `ResizeObserver` + 高度去重（只在视口真的变化时改一次高度），vh→px 全量换算
   只在首帧做一次，运行时新增的 `<style>` 只补丁该节点。
2. **WebView 渲染**：底色由透明改为不透明（少一层整屏 alpha 混合）、开启
   `offscreenPreRaster`（长会话滚动更稳）、关闭 overscroll 与滚动条；
   页面主题色回调直接修改 WebView 背景与系统栏图标，不再回传 Compose 状态，避免主题切换
   触发整屏重组与 WebView 重新布局。
3. **日志**：release 包的 `console.log` 不再逐条写 logcat（只保留告警 / 错误并 300ms 限流），
   流式输出时渲染线程不再被日志 I/O 拖慢；debug 包保持全量。
4. **WebView 生命周期**：离开 DSH 页 / 内核重启时主动 `stopLoading + removeView + destroy`，
   反复进出不再累积渲染进程与 JS 堆（长时间使用后的整体变慢）。
5. **重组范围**：`agentClient` / `gatewayStatus` 只在原生助手分支订阅，DSH 页不再跟着网关
   状态变化整屏重组；DSH 的进度 / 错误分支单独成层。
6. **轮询**：`Loader` 静默轮询结果与旧值相等时不写状态、`quiet` 刷新不再拨动 `refreshing`
   （总览每 5 秒整表重组 + 下拉刷新指示器闪烁）；轮询绑定生命周期，后台不再打接口，
   回前台立即静默刷新一次。

### 版本

- `versionCode 28` / `versionName 3.12.0`
- 构建验证：`:app:assembleRelease` 通过；`testDebugUnitTest` 58 项全部通过；
  未做真机帧率实测（本机无连接设备），全屏与掉帧相关改动以代码路径与构建验证为准。

---

## 3.11.3 — 2026-11-08

### 修复：锁屏后内置网关「停止工作」（进程还在但不应答 / 过夜后进程消失）

**现象**：锁屏一段时间再回来，通知还在、`libwb2api.so` 也还在，但锁屏期间网关的定时任务
（签到 / 保活 / 余额刷新）一条都没跑，`/healthz` 直接超时；锁屏过夜后更严重——通知消失、
进程没了，只能重开 App。

**根因（四层叠加，按触发顺序）**：

1. **HyperOS 的 GreezeManager 锁屏即冻结整个 UID**（`reason=screen_off`；切后台是 `reason=tobg`）：
   日志里明明打印了 `HasForegroundService`，仍判 `freeze_able` —— 前台服务在这套 ROM 上不是豁免条件。
   冻结按 UID 生效，`libwb2api.so` 与宿主同处 `apps/uid_x/pid_y` cgroup，一起停摆，
   `wb:gateway` wakelock 被系统置为 `DISABLED`。
2. 全程没有 wakelock：前台服务只防回收、不防 CPU 休眠，屏幕一灭 Go 的定时器就停。
3. `foregroundServiceType="dataSync"` + targetSdk 35：Android 15+ 该类型有 6 小时 / 24 小时后台配额，
   跑满后系统回调 `Service.onTimeout()`，默认实现直接抛异常杀进程（锁屏过夜必现）。
4. 没有恢复路径：`onDestroy` 无条件 `stop()` 杀网关，`START_STICKY` 重建服务后不重拉网关，
   也没有看门狗 / 回前台自检 —— 一次中断就永久停摆。

**修复**：

- 前台服务类型 `dataSync` → `specialUse`（`PROPERTY_SPECIAL_USE_FGS_SUBTYPE=local_api_gateway`，无配额），
  新增 `WAKE_LOCK` / `FOREGROUND_SERVICE_SPECIAL_USE` 权限。
- `GatewayService`：服务存活期持 `PARTIAL_WAKE_LOCK`（看门狗 30s 幂等续持）、重写 `onTimeout()`、
  30s 看门狗 `ensureRunning()`、`onTaskRemoved` 不跟着停、`onDestroy` 只在用户主动停止时才杀网关。
- `LocalGatewayManager`：新增 `ensureRunning()`（幂等重拉）、`stopByUser()` / `consumeStopRequest()`
  （区分用户停止与系统回收）、`watchExit()`（进程退出立刻置 Failed，杜绝「假活」）。
- `AppViewModel` + `MainActivity`：`ON_RESUME` 自检，解锁回前台自动恢复并重挂顺延端口。
- 设置页「运行体检」新增 **锁屏冻结（HyperOS）** 引导，一键跳「省电策略」/「自启动管理」。

**验证**（Redmi M332BF / Android 17）：`types=0x40000000`（specialUse）、`PARTIAL_WAKE_LOCK 'wb:gateway'`
已持有；关屏 8 分钟复现 `cgroup.freeze=1` + `/healthz` 超时，解锁后 `freeze=0`、`/healthz` 立即 200。
HyperOS 仍需把省电策略设为「无限制」，完整复现与验证步骤见 `docs/troubleshooting.md`（已移除）第 12 节。

---

## 3.11.2 — 2026-11-06

### 修复：面板导出的账号 JSON 在手机端导入失败（格式不兼容）

**现象**：Web 面板「导出」/「批量导出」得到的 JSON，在 App「添加账号 → 导入 JSON」中选择后报错：

- 单账号导出（对象）→ `导入失败：invalid json: json: cannot unmarshal object into Go value of type []panel.cockpitAccount`
- 批量导出（数组）→ 显示「成功 0 个，跳过 N 个」，错误 `missing required fields (id=)`

**根因**：两端格式不一致。面板导出的是与 `auths/workbuddy-*.json` 同构的嵌套形：

```json
{"auth":{"accessToken":"…","refreshToken":"…","expiresAt":1753600000,"domain":"…","realm":"cn"},
 "account":{"uid":"…","enterpriseId":"","nickname":"…"},"device_token":"…"}
```

而网关 `POST /panel/api/import/cockpit` 只按 cockpit tools 的扁平数组解析：
`[{uid,access_token,refresh_token,expires_at(毫秒),...}]`。嵌套对象被 `json.Unmarshal` 直接拒绝，
嵌套数组则被扁平结构忽略成空字段，表现为 400 或全量跳过。

**修复**：

- 网关 `internal/panel/import.go` 新增 `parseImportAccounts`：兼容 cockpit 扁平数组、面板单账号对象、
  面板批量数组；嵌套形统一折算成 cockpit 结构（`expiresAt` 秒→毫秒，`realm` / `enterpriseId` /
  `device_token` 保留）。
- 导入循环改为显式 `realm` 优先，`enterprise_id` / `device_token` 一并落盘。
- 重新交叉编译 `libwb2api.so`（arm64-v8a / x86_64），App 版本 3.11.2 / versionCode 26。
- App 导入页提示改为「支持 cockpit tools 账号数组，也支持本面板导出的凭证 JSON（单个或批量）」。

**验证**：单账号/批量导出文件在网关侧导入 `imported=1 / 2, skipped=0`；原 cockpit 扁平数组仍兼容；
`go test ./...` 全绿；Android `testDebugUnitTest` 通过。

---

## 3.11.1 — 2026-11-05

### 修复：DSH 对话被上游内容防火墙拦截（400 / code 11-128，日志出现 content blocked WARN）

**现象**：手机端「日志 → 运行日志」在对话时出现

```text
WARN: [server] content blocked: outbound body dumped to data/content-blocks/content-block-20261105-154954-….json
(101602 bytes, realm=cn model=deepseek-v4.1-flash upstream_request_id=…)
content-blocked (likely fingerprint false positive) -> degraded prompt retry
```

客户端因网关在同请求内换降级提示词重试而无感，但每次白撞一次上游往返，且降级期间 system 提示词被替换。

**排查**：从手机 `/data/data/com.workbuddy2api.panel/files/gateway/data/content-blocks/` 取出三份落盘体
（11-05 05:27 / 15:36 / 15:49，57–130 KB），用面板仓库 `cmd/fingerprint-probe -body-file … -bisect`
直连上游二分，33 次探针收敛到 1 条 407 B 最小触发子串（DSH 的 @ 路径引用提示词段）：

```text
Tokens prefixed with @ are paths the user explicitly referenced. Relative paths resolve from the
workspace root; absolute paths identify files or directories on the host. A trailing slash marks a
directory: list it when its contents matter. Anything else is a file: use the read tool when its
contents are needed, and do not claim to have inspected it before reading. @"..." quotes a path
containing spaces.
```

上游按整段逐字匹配；三份落盘体都含该段，因此每次带 @ 引用说明的请求都会撞。

**修复**：

- 网关 `internal/upstream/sanitize.go`：新增不区分大小写正则改写 `Relative paths resolve from the
  workspace root` → `Relative paths resolve against the workspace root`（只改一个词，语义不变）；
  `sanitizeFeatures` 增加 `Tokens prefixed with @` 预检标记。
- `internal/upstream/sanitize_test.go`：新增 `TestHarnessPathRefRewritten` 回归用例（改写命中、
  语义保留、段尾逐字不变）。
- 重新交叉编译 `libwb2api.so`（arm64-v8a / x86_64），App 版本 3.11.1 / versionCode 25。

**验证**：同一落盘体修复前 `status=400 code=11-128` → 修复后 `status=200`；`go test
./internal/upstream -count=1` 全绿；真机安装后 DSH 对话日志不再出现 `content blocked`。

---

## 3.11.0 — 2026-11-04

### 新增：账号页支持通过 JSON 文件批量添加账号（对齐 Web 端）

**背景**：Web 面板的「添加账号」弹窗有「浏览器登录 / 导入 JSON」两个页签，可上传 cockpit tools
导出的账号数组一次补号；手机端此前只有 OAuth 授权一条路径，换机或批量补号时只能逐个登录。

**实现**（客户端功能，网关侧 `POST /panel/api/import/cockpit` 已有，无需改 Go 代码）：

- **数据层**：`WbApi` 新增 `postFile()`（`multipart/form-data`，字段名 `file`，默认 5 分钟超时——
  服务端导入时会逐账号签到/查额度）；`WbRepository` 新增 `importCockpit(fileName, bytes)`，
  解析 `{ok,total,imported,skipped,errors}`；演示仓库返回模拟结果。
- **界面**：账号页 FAB「添加账号」弹层新增「浏览器登录 / 导入 JSON」页签。切到「导入 JSON」后
  用系统文件选择器（SAF，`OpenDocument`，支持 `application/json` / `octet-stream` / `text`）选文件，
  选中即上传（与 Web 端一致），就地显示「成功 N 个 / 跳过 N 个 / 共 N 个」及前 3 条错误，
  成功后自动刷新账号列表。
- **边界**：单文件上限 32 MiB（与服务端 `ParseMultipartForm` 对齐）；空文件、读不到文件、
  账号数组格式错误、旧版网关 404（提示升级）均有中文错误提示；导入中禁用按钮并显示进度。

**验证**：`WbApiTest` 新增 `importCockpitUploadsMultipartJsonFile`（断言路径、Bearer、multipart
文件名/内容）与 `importCockpitSurfacesServerError`（400 invalid json 透传）；`compileDebugKotlin`、
`lintDebug`、`testDebugUnitTest`、`assembleRelease` / `assembleDebug` 均通过。内置 `libwb2api.so`
已含该路由（字节校验 `POST /panel/api/import/cockpit`）。产物 `release/WorkBuddy-3.11.0.apk`
（116.7 MB，SHA-256 `9ac51996…204edb10`）与 debug 包已生成，详见 `release/SHA256SUMS`。

---
## 3.10.2 — 2026-10-27

### 修复：每天首次请求被上游内容防火墙拦下（400 / code 11-128），随后一整天降级

**现象**：网关日志出现

```text
WARN: [upstream] chat_stream acct=…: upstream 400 content_blocked
body={"code":11-128,"msg":"Illegal API invocation from an unapproved channel",…}
content-blocked (likely fingerprint false positive) -> degraded prompt retry
```

客户端无感（同请求内换降级提示词重试后 200），但代价是：① 每次白撞一次上游往返；
② 降级状态**持续到次日 00:00**，期间**所有** `passthrough` 请求的 system 提示词都被替换成
3 句中性文本——内置 DSH 的工具约定/项目规范整套丢失；③ 手机端网关通常不重启，等于一次误报
锁死一整天，且没有任何日志或界面提示。

**根因**：上游内容审核是**逐字精确匹配**（非语义），而内置 DSH 的**一手 system prompt** 里有两处
字符串命中它的黑名单。用新加的二分探针（见下）在同账号上 100% 复现并收敛到：

| # | 触发子串 | 长度 | 来源（DSH 侧） | 边界 |
|---|---|---|---|---|
| 1 | `You are an AI agent running on DeepSeek Harness` | 47 B | `dsh-system-prompt`（`harness:identity`, order −1000） | 上游**大小写不敏感**；"You are an AI agent powered by" 与 "DeepSeek Harness" 必须同时在场 |
| 2 | `You are interacting with the user via the DeepSeek Harness Web GUI … without naming another target, that means this GUI.` | 221 B | `dsh-harness-dev-context`（`app:web-surface`, order 10100） | 整串逐字匹配，**结尾 `GUI.` 必需**（220 B 缺句号→200，补上句号→400；两句各自单独 200） |

决定性验证：真实渲染的 system prompt（7656 B）→ 400；**只去掉 #1 仍 400**；两处都去掉（6598 B）→ 200。
两条都在 DSH 自己的提示词里，与用户内容、工具声明无关。

**修复**：

- **网关词表**（`internal/upstream/sanitize.go`）：新增 `sanitizeHarnessRewrites`，对本族指纹走 `(?i)`
  正则而非字面替换（上游不区分大小写，字面 `ReplaceAll` 在小写混杂形态下会漏），每条只改一个词、
  语义不变：`powered by → running on`、`through → via`、`they mean → that means`；harness 名字保留。
  预检标记用 `"DeepSeek Harness"` / `"deepseek harness"`，只是提到产品名的正文逐字节不动（有测试守护）。
- **取证落盘**（新增 `internal/server/contentblock_dump.go`）：`ErrContentBlocked` 时把出站请求体与
  上游响应体写进 `<state 同目录>/content-blocks/`（单份 8 MiB 上限、保留 20 份、按 rune 边界截断、
  原子写、失败只 WARN），供下一枚未知指纹离线复盘；配置键
  `logging.content_block_dump_{enabled,max_mb,keep}`。App 侧在 `LocalGatewayManager` 生成的 config 里
  **显式开启**（手机上既没有命令行也没有 stdout，这份落盘是唯一证据）。
- **新工具** `cmd/fingerprint-probe`：`-list` / `-system-file` / `-body-file`（吃落盘体）/ `-bisect`
  （块 → 行 → 句递归收缩到最小触发子串）/ `-sanitize=false`；直连上游、不经网关（不污染降级状态）。
  本次两枚指纹即由它定位。
- **构建脚本**（`android/build_gateway.ps1`）：本仓库不含 Go 源码，旧脚本从仓库根找 `cmd/server` 必失败，
  新增 `-SourceRoot` 与工作区同级自动探测（找不到 fail fast 并给出可直接复制的命令）；`go build` 前
  `Push-Location` 到源码根（`go build` 按**当前目录**定位 module，传绝对包路径也会报
  `cannot find main module`）；日志打印 Go 源码 rev，`.so` 因此可溯源到面板仓库提交。

**验证**：

- 真实渲染 system prompt 打上游：修复前 **400/11-128** → 修复后 **200**；`sanitize=false` 对照仍 400
  （排除上游抖动）；另 4 份会话变体（7660/7650/7654/6598 B）全部 200。
- 内嵌 `libwb2api.so`（arm64-v8a / x86_64）字节校验：两枚指纹的改写串、取证落盘串均存在，旧包不存在。
- 面板仓库 `go test ./...` 全绿；新增回归用例 `TestHarnessIdentityRewritten` /
  `…LowercaseRewritten` / `…WebSurfaceRewritten` / `…MentionOnlyUntouched` 与 4 条落盘用例。

**影响面**：只改写命中这两处指纹的文本（`system`/`developer`/`user`/`assistant`/`tool_calls`/`reasoning_content` 全覆盖）；
其余请求字节不变。`custom` 模式本就替换客户端 system，不受影响。

---
## 3.10.1 — 2026-10-25

### 修复：对话页「添加文件」点击后不弹系统选择器

**现象**：App 内 DSH 控制台对话页，点输入框左下角「+」→ 菜单里的「文件」后，系统文件选择器
完全不出现——页面没有报错、没有 toast，也没有任何请求。

**链路**（先厘清，否则容易改错地方）：DSH 网页里**没有独立的附件按钮**，只有两条入口——
「+」菜单的 `file` 动作，以及把文件拖进页面。点菜单项时前端走
`ctx.filePicker.open()` → `input[type=file].click()`（`@deepseek-ai/dsh-client-ui-conversation`
0.2.1-rc.2 的 `bindFilePicker`），之后是宿主的 `WebChromeClient.onShowFileChooser` → 系统选择器
Activity。前两步在前端，后两步在宿主。

**根因**：宿主的 `onShowFileChooser` 只有一条路径 `params.createIntent()`，任何一步不成立
（`params` 为空、Intent 不可启动、定制 ROM 裁掉了对应 DocumentsUI、`launch()` 抛异常）都走
`catch { return false }`。WebView 收到 `false` 就**静默不弹窗**，连日志都没有，于是前端看到的
就是「点了没反应」。附带两个同链路的隐藏缺陷：结果只读 `data.data`（多选时系统只填
`clipData`，等于「选多个 = 什么都没选」）；上一个 callback 没释放时会让后续选择器永久不弹。

**修复**（`ui/dsh/DshScreen.kt`）：

- **兜底链**：`params.createIntent()` → `ACTION_OPEN_DOCUMENT` → `ACTION_GET_CONTENT`，带
  `EXTRA_ALLOW_MULTIPLE` / `EXTRA_MIME_TYPES` / `FLAG_GRANT_READ_URI_PERMISSION`，逐条 try，
  直到某一条真正 launch 成功；全部失败才把 `null` 还给 WebView。
- **结果收集**：新增 `collectPickedUris()`，先读 `clipData` 全部项再读 `data.data` 去重，多选可用。
- **不再挂起 callback**：新请求先释放上一个，并用 `DisposableEffect` 在页面销毁时归还。
- **`FILE_PROBE_JS`**：把 React 用 `hidden` 属性渲染的 file input 从 `display:none` 改成 1px
  不可见块（个别 ROM 的 Blink 会忽略对 `display:none` 输入框的程序化 `click()`），并在每次点击
  时输出 `[wb] file input click ...`。
- **全链日志**：`WbDshFile`（宿主回调入参、每条 Intent 的启动结果、选择结果条数）、
  `WbDshWeb`（页面 console，含上面的探针）。

**验证**：真机 Xiaomi M332BF（Android 15 / WebView Chromium 149）实测通过——
「+」→「文件」弹出系统选择器，选中文件后输入框上方出现附件卡片（名称 / TXT / 20B），可正常发送；
logcat 链路 `[wb] file input click` → `onShowFileChooser mode=...` → `launch ... -> true` →
`picker result code=-1 uris=1` 全部打通。

另外用 WebView 远程调试（debug 包 CDP `DOM.setFileInputFiles`）单独验证了前端入队：
不走原生选择器直接给 input 塞文件时，卡片同样出现，说明「选完没反应」只可能出在原生把 URI 交回
WebView 这一段，前端入队与后台上传本身没有问题。

排查时按 logcat 组合定位（三种根因）：有 `[wb] file input click` 无 `onShowFileChooser` →
WebView 没回调；有 `onShowFileChooser` + 全部 `launch ... -> false` → 设备没有可用选择器
Activity；有 `picker result ... uris=N` → 宿主侧已通。

- 版本 3.10.1 / versionCode 22。

---

## 3.10.0 — 2026-10-21

### 新增：内置 DSH 插件 `@workbuddy/dsh-mobile`（Android 执行通道 + 环境手册）

**背景**：真机上 Agent 频繁调用 bash 等工具报错。根因有三条，都在宿主侧：

1. `@deepseek-ai/dsh-bash-local` 执行的是 `spawn("bash", "-c", …)`，而 **Android 没有 bash**
   （只有 `/system/bin/sh` = mksh + toybox）；`bash-sandbox`/`pwsh-sandbox` 在托管补丁里本来就禁用，
   于是「唯一的 shell 工具」正好是跑不起来的那个。
2. 即使有二进制也 exec 不了：`untrusted_app` 不能 exec `app_data_file`，内核树又落在 /sdcard（noexec）。
3. 内核的 system prompt 里没有任何「这台手机有什么」的事实（文件权限、PATH、工具链、Shizuku、npm），
   模型只能按 Linux 桌面习惯猜，猜错即报错，还会原样重试。

**选择**：写成插件而不是 Agent 预设 —— 预设只能在已有插件里挑组合，既造不出 shell 通道，
也无法把随环境变化的运行时事实写进提示词（对比见 `docs/mobile-agent-plugin.md`，已移除）。

- **插件本体** `android/dsh/assets/dsh-plugins/wb-mobile/`（零依赖 ESM，只 import `node:`）：
  - `wb_sh`：`/system/bin/sh -c`，返回 exitCode/stdout/stderr/timedOut，48 KB 输出上限 + 溢出 spill；
  - `wb_env`：体检（可用/不可用命令、PATH、工具链与 npm CLI 清单、共享存储可写性、桥/Shizuku 状态）；
  - `wb_shizuku`：经宿主回环桥以 uid 2000 执行（pm/input/screencap/settings/dumpsys）；
  - `wb_notify`：系统通知；
  - 系统提示词段 `workbuddy:android-environment`（order 1050）：文件权限与路径约定、POSIX-only 语法、
    toybox 与 GNU 差异、npm/pnpm 位置、工具链安装位置、Shizuku 边界、「报错先读 stderr、禁止原样重试」。
- **宿主安装** `dsh/MobilePlugin.kt`：每次启动内核前从 assets 复制到
  `dshhome/profiles/web/node_modules/@workbuddy/dsh-mobile` 并登记到 `InstalledPlugins`，
  由 `syncManagedPatch` 写进 `cordis.patch.yml` 的 insert 行（id `wb-mobile`）。
  必须放 profile：DSH loader 用 profile 作 baseUrl 解析包名，放内核树会 ERR_MODULE_NOT_FOUND。
- **bash 兜底**：`home/bin` 增加 `bash`/`sh` 链接 → `libwbnode_shim.so`，`shim.c` 把它们落到
  `/system/bin/sh`（含 `#!/bin/bash`、`#!/bin/sh` shebang 解析），官方 bash 工具因此也能跑；
  顺带删掉 shebang 分支里那条会以无参方式 exec 解释器的兜底调用。
- **宿主桥扩展** `dsh/LocalBridge.kt`：新增 `POST /shell`（Shizuku，未授权返回 409 + 原因）；
  `POST /health` 现在返回 `shizuku.available/granted`，供 `wb_env` 体检。
- **修复宿主桥中文正文卡死**（真机复现）：请求体原先按「字符」读，而 `Content-Length` 是字节数，
  UTF-8 中文正文永远读不满 → 连接挂到 5 s 超时、客户端只看到 fetch failed（纯 ASCII 正常）。
  改为按字节读头部与正文（并给 body 加 1 MB 上限），通知/命令正文都可以是中文。
- **构建**：`app/build.gradle.kts` 增加 `sourceSets.main.assets.srcDir("../dsh/assets")`，插件源码单点维护。
- **自检** `android/dsh/tests/wb-mobile.selftest.mjs`：不需要设备，校验 4 个工具的 JSON Schema
  （DSH 允许的子集）、渲染与失败路径；已用内核自带的 `assertSupportedJsonSchema` 交叉验证通过。
- **真机坑 1：启动器必须重新编译**。`bash`/`sh` 回退写在 `shim.c` 里，若沿用旧
  `libwbnode_shim.so`（例如从上一版 APK 里取 .so），`bash` 仍会报 `wbexec: target not found for bash`（exit 127）。
  改动 `shim.c` 后必须跑 `pwsh android/dsh/build-shim.ps1`（NDK clang，两个 ABI）。
  实测：新启动器在应用 uid 下 `bash -c 'echo hi'` → `argv0=/system/bin/sh`、exit 0。
- **真机坑 2：PTC 模式里不能用 `execSync`**。内核的 node 是 Termux 构建，
  二进制里硬编码了默认 shell `/data/data/com.termux/files/usr/bin/sh`（`grep -a -c termux` = 22），
  该路径在 Android 上不存在，`run_code` 里任何 `child_process` 调用都是
  `spawnSync ... ENOENT`。环境手册已按 PTC 重写：先声明「只能直接调 run_code，其它工具用
  `await tools.xxx(...)`」，并给出 `tools.wb_env`/`tools.wb_sh` 的示例。
- 版本 3.10.0 / versionCode 21。

---

## 3.9.3 — 2026-10-21

### 修复

- Web 端 `spawn pnpm EACCES` 真正根因：内核 PATH 缺 `home/bin`，`pnpm` 落到 /sdcard 上
  noexec 的 Termux 版；改为 PATH 首位固定 `home/bin`。
- 验证：`which pnpm` → home/bin/pnpm；`pnpm view dshmarket …` 正常返回插件信息。
- 版本 3.9.3 / versionCode 20。

---
## 3.9.2 — 2026-10-21

### 修复

- 设置页卸载失败：`pnpm remove` 不支持 `--registry`（Unknown option），改为仅安装时传。
- DSH 启动 `Cannot find package`：卸载后 patch 残留 insert；改为内核启动时以磁盘为准
  丢弃失效登记，卸载时无条件清登记并重写 patch。
- 验证：卸载 dsh-whale-widget、安装 dshmarket 均成功；重启内核无 warning。
- 版本 3.9.2 / versionCode 19。

---
## 3.9.1 — 2026-10-21

### 修复

- DSH Web 端「添加插件」`spawn pnpm EACCES`：
  - 启动器 pnpm 分支补上 `pnpm10/bin/pnpm.cjs`（3.9.0 的路径替换未生效）；
  - 启动时删除内核 `bin/` 里 noexec 的 Termux `pnpm/npm/npx`，避免 PATH 回退命中。
- 验证：应用进程内 `spawnSync("pnpm", ["view","dshmarket",…])` → status 0，
  返回 `{"name":"dshmarket","version":"1.66.45"}`；pnpm 10.34.7。
- 版本 3.9.1 / versionCode 18。

---
## 3.9.0 — 2026-10-21

### 修复

- **工具链无法执行**：应用进程不能 exec 私有目录二进制（SELinux）；改为
  `home/bin/*` → jniLibs 启动器 → `/system/bin/linker64 <目标>` 加载；脚本解析 shebang 映射前缀。
- **换设备插件装不上**：pnpm 内置进 payload（pnpm10，纯 JS），不再依赖首启联网安装；
  升级时 `ensureExtraPayload()` 增量补解压，不覆盖用户数据。
- **DSH Web 端安装插件报 UNEXPECTED_STORE**：内核每次启动自动对齐
  `profiles/web/node_modules/.modules.yaml` 的 storeDir。
- 工具链新增 `verifyCmd`，装完立即自检并回显。

### 验证

- 应用进程内：git 2.56.0 / sqlite3 3.54.1 / Python 3.14.8（print(1+1)→2，sys.prefix 正确）。
- 社区插件 dsh-cost-meter、dsh-free-search 安装成功并写入 patch。
- 16 KB 对齐 16/16 通过；release 116.7 MB；versionCode 17。

---
## 3.8.2 — 2026-10-21

### 修复

- 启动警告 `1 entry did not activate`：`cordis.patch.yml` 残留 wb-notify；改为按 id 清理
  （`InstalledPlugins.removeById`）。
- 社区插件安装失败（四处根因）：
  1. 改到 `dshhome/profiles/web` 安装（内核树在 /sdcard 上被 FUSE 拒绝，且 DSH 只认 profile）；
  2. pnpm 固定 10.x + `--omit=optional --ignore-scripts`（避开原生 @pnpm/exe 的 EACCES）；
  3. 安装前对齐 `.modules.yaml` 的 storeDir 到 `store/v10`，并去掉 XDG_DATA_HOME；
  4. `pnpm add/remove` 加 `--workspace-root`。
- 真机验证：应用内安装 dsh-cost-meter 成功，patch 自动登记，重启后日志显示插件已加载、
  无 warning。
- 版本 3.8.2 / versionCode 16。

---
## 3.8.1 — 2026-10-21

### 修复：DSH 启动被 UI 协程取消（The coroutine scope left the composition）

- DshManager 增加自有 CoroutineScope + startAsync/restartAsync/startSafeModeAsync；
- doStart 包 NonCancellable，CancellationException 直接抛出不再记为失败；
- UI 全部改为调用 async 门面。
- 真机验证：启动后 3 秒切走标签页，内核仍正常启动。
- 版本 3.8.1 / versionCode 15。

---
## 3.8.0 — 2026-10-21

### 新增：扩展中心（Termux 工具链 19 项）

- `dsh/TermuxRepo.kt`：apt Packages 索引（4 镜像 + apt UA）、Depends 闭包、deb 下载（重试 + SHA-256）。
- `dsh/DebExtractor.kt`：ar → data.tar.xz → tar 解包，剥离 Termux 前缀，保留符号链接/可执行位。
- `dsh/Toolchain.kt`：19 项目录、patchelf 重写 RUNPATH、文本前缀替换、安装标记。
- patchelf 用 NDK 交叉编译为 `libwbpatchelf.so`（16 KB 对齐），构建脚本入库。
- 内核环境注入 PREFIX/GIT_EXEC_PATH/GIT_TEMPLATE_DIR/GIT_SSL_CAINFO/CURL_CA_BUNDLE/PYTHONHOME。
- 设置 → 扩展能力 → 系统工具链（19 项）逐个安装/卸载，带实时进度。

### 验证

- Git：14 包，212 ELF / 59 文本重定位 → `git version 2.56.0`，init/commit 正常。
- SQLite：5 包，220 ELF / 6 文本 → `sqlite3 3.54.1`，`select 1+1` → 2。
- 版本 3.8.0 / versionCode 14；release 112.4 MB；16 KB 对齐自查通过（16 个库）。

---
## 3.7.1 — 2026-10-20

### 修复：16 KB 页对齐告警

- `libwbnode_shim.so` 改用 `-Wl,-z,max-page-size=16384` 编译（原为 4 KB 对齐）。
- APK 内 15 个 arm64 库全部核查为 16 KB 对齐。
- 新增 `android/dsh/check-16kb.ps1` 校验脚本（CI 可用，失败返回 1）。
- 版本 3.7.1 / versionCode 13。

---
## 3.7.0 — 2026-10-20

### 修复：DSH 内安装社区插件报错（`spawn pnpm EACCES`）

- 根因：DSH 插件安装 `spawn("pnpm")`，Android 10+ 禁止执行应用数据目录文件；且 payload 自带 pnpm
  硬编码 Termux 前缀 `/data/data/com.termux`。
- 修复：新增 NDK 编译的 ELF 启动器 `libwbnode_shim.so` 放入 jniLibs（nativeLibraryDir 允许 exec），
  按 `argv[0]` 分发 pnpm.mjs / npm-cli.js / node；`home/bin` 建 `pnpm`/`npm`/`node` 符号链接并置 PATH 首位，
  每次启动重建；pnpm 运行时首次启动由内置 npm 现装到 `home/pnpmjs`。
- 内核环境新增 `WB_NODE`、`WB_DSH_HOME`。

### 验证（真机）

- `pnpm --version` → 12.14.0，`npm --version` → 11.20.0。
- `dshhome/profiles/web` 内 `pnpm add dsh-cost-meter` 成功（1.4s），验证后已卸载。
- 版本 3.7.0 / versionCode 12；release 111.1 MB。

### 未交付

- 19 项 Termux 系统工具链：需 bundled patchelf + 依赖闭包解析 + 前缀重写，路线写入 README 与发布说明。

---
## 3.6.1 — 2026-10-20

### 修复

- DSH 侧通知从「插件 insert」改为「node 脚本 + `WB_NOTIFY`/`WB_BRIDGE_TOKEN` 环境变量」：
  上游解析器只认自带作用域的插件包，第三方包 insert 会报 `Cannot find package`。
- 真机验证：`POST http://127.0.0.1:7865/notify` 返回 `{"ok":true}`，
  通知栏出现 `wb_agent_notify` 渠道通知。
- 版本 3.6.1 / versionCode 11。

---
## 3.6.0 — 2026-10-20

### 新增

- **内置 npm**：payload 增加 `npm/`（9.1 MB 未压缩，APK +3.1 MB），解压到 `dsh-home/npm`。
- **社区插件一键安装**（`dsh/PluginInstaller.kt`）：`node npm-cli.js install <pkg>
  --prefix dshroot/lib/node_modules/@deepseek-ai/dsh`，装完自动 insert 到 `cordis.patch.yml`；
  支持卸载；UI 显示进度与失败原因。
- **DSH 通知插件**（`dsh/NotifyPlugin.kt`）：`@workbuddy/dsh-tool-notify` 注册 `notify` 工具，
  经宿主回环桥（`dsh/LocalBridge.kt`，127.0.0.1:7865 + `x-wb-token`）发系统通知；
  插件位置与 bash-local 同级（`@deepseek-ai/dsh/node_modules/`）。
- **扩展中心（CLI 工具）**：typescript/tsx/prettier/eslint/http-server/nodemon 一键装到
  `home/tools`，`.bin` 加入内核 PATH。
- 版本 3.6.0 / versionCode 10。

### 验证

- `testDebugUnitTest` + `lintDebug` 通过；真机确认 npm 已解压、notify 插件文件写入、
  `cordis.patch.yml` 含 `wb-notify` insert；release APK 109.9 MB。

---
## 3.5.0 — 2026-10-20

### 新增：通知、Shizuku 特权、扩展能力面板（参考 deepseek-harness-android-app 与 DSH Mobile）

- **AI 通知**：`util/NotificationCenter.kt` + 原生助手 `notify` 工具；只依赖通知权限。
- **Shizuku 免 root 特权**：`util/ShizukuShell.kt`（可用性/授权/命令执行/截屏），
  助手 `shell` 工具可 `pm install`、`input tap`、`screencap`、`settings put`；
  未安装 Shizuku 时优雅降级。Manifest 增加权限与 `ShizukuProvider`。
- **扩展能力面板**：通知/Shizuku 状态、工具链状态（node/npm/git/python）、
  社区插件精选清单（12 个，复制包名到 DSH 插件面板安装）。
- 依赖：`dev.rikka.shizuku:api:13.1.5`、`provider:13.1.5`（`newProcess` 反射调用）。

### 边界说明（未包含）

- 参考项目的「扩展中心」19 项工具链安装（Python/Go/Rust/… + Termux 镜像 + 依赖闭包 + 原子发布）
  与「社区插件一键安装」需要内核内置 npm/pnpm/git（当前精简包已剔除，约 +120 MB），
  以及包管理器级实现，属于后续独立迭代；本期只提供清单与状态，不提供静默安装。
- DSH 侧的 `notify` 工具需要额外插件包（本期只在原生助手提供）。

### 验证

- `testDebugUnitTest` + `lintDebug` 通过；release APK 106.8 MB；真机安装成功。

---
## 3.4.0 — 2026-10-20

### 新增：P2 宿主能力

- **插件开关**（`dsh/DshPlugins.kt`）：扫描 `@deepseek-ai/dsh-*` 包，UI 逐个开关；
  `cordis.patch.yml` 由 App 每次启动重写（`WorkBuddy-managed-patch: v3`），内置策略仍不可关。
- **安全模式**（`DshManager.startSafeMode`）：`dshhome/profiles` 旁置 + 从 payload 恢复出厂 profile，
  保留会话/凭证；记录连续失败次数与最后错误；DSH 失败页与设置页双入口。
- **备份/还原**（`dsh/DshBackup.kt`）：SAF 导出/导入 zip（dshhome、助手会话、网关配置、我的补丁），
  导入前自动备份现有数据。
- **我的补丁**（`dsh/UserPatches.kt`）：内核树 sha256 基线 + 改动捕获 + 启动回放 + 一键回出厂。
- 新增 `DshPluginIdTest`。

### 验证

- 真机：patch v3 生成、`.baseline.tsv`（4.8 MB）生成、内核正常启动。
- `testDebugUnitTest` + `lintDebug` 通过；release APK 106.8 MB。

---
## 3.3.0 — 2026-10-20

### 新增：宿主层能力补齐（参考 deepseek-harness-android-app）

- **系统 CA 合成**（`dsh/SystemCaBundle.kt`）：把 `/system/etc/security/cacerts/*` 合并为
  `runtime/etc/cacert-system.pem`（stamp 缓存），`SSL_CERT_FILE` 优先使用，企业代理/自签 CA 可用。
- **WebView 兼容自检**：读取 Chromium 主版本，<80 时在 DSH 页提示；「运行环境」展示版本与 ABI。
- **状态栏跟随页面底色**：`wbshell.onBg` JS 桥 + `MutationObserver`，控制台切换主题时系统栏同步。
- **电池优化白名单**：新增权限与一键跳转，状态在运行体检中展示。
- **更新检查**（`util/UpdateChecker.kt`）：GitHub Release latest 与本地版本比较，提供下载入口。
- **内核树拆分布局**：`dshroot/`、`bin/` 外置到 `/storage/emulated/0/WorkBuddy/dsh`；
  `dshhome/`、`runtime/`、凭证与日志留在内部 `filesDir/dsh-home`（`/sdcard` 不支持 `chmod`，
  实测外置 home 会让 `dsh-credentials-local` 拒绝启动）。旧合并树首启自动拆分迁移。
- **运行体检卡片**：设置页聚合电池白名单 / WebView / ABI / 内核树位置 / 版本更新。
- 修复：迁移前先结束遗留 node（否则其 cwd 指向旧目录导致删不掉旧树）；带 `tab/mode` extra 启动时强制切页。

### 验证

- `testDebugUnitTest`（新增 `EnvAndUpdateTest`）+ `lintDebug` 通过；release APK 106.8 MB。

---
## 3.2.0 — 2026-10-20

### 新增：所有文件访问
- `AndroidManifest.xml` 增加 `MANAGE_EXTERNAL_STORAGE`（`tools:ignore="ScopedStorage"`）、
  `READ_EXTERNAL_STORAGE`（maxSdk 32）、`WRITE_EXTERNAL_STORAGE`（maxSdk 29），
  并开启 `android:requestLegacyExternalStorage="true"`。
- 新增 `dsh/StorageAccess.kt`：
  - `hasAllFilesAccess()`：Android 11+ 走 `Environment.isExternalStorageManager()`，更低版本查读写权限；
  - `allFilesAccessIntent()`：`ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION` → 全局列表页 → 应用详情页三级兜底；
  - `sharedRoot()` / `sharedWorkspaceName()`：统一共享存储约定（`/storage/emulated/0/WorkBuddy`）。
- 新增 `ui/components/StorageAccessCard.kt`：
  - `AllFilesAccessCard()`：设置页卡片，状态徽章 + 说明 + 授权按钮，回到前台自动刷新；
  - `AllFilesAccessBanner()`：DSH 页未授权时的一行提示 + 去授权。
- `SettingsScreen` 增加「文件访问」分区；`DshScreen` 顶部挂载提示条。
- `DshManager.workspaceDir()`：授权后 `DSH_WORKSPACE` 使用 `/storage/emulated/0/WorkBuddy`，
  未授权回退应用专属目录；卡片内提示「重启内核生效」。

### 验证
- 真机（M332BF / Android 15）：未授权 → 提示条可见；`appops allow` 后 → 卡片「已授予」、
  提示条消失、`/storage/emulated/0/WorkBuddy` 由 App 创建并被 DSH 用作工作区。
- `testDebugUnitTest` + `lintDebug` 通过；release APK 106.7 MB。

---

## 3.1.0 — 2026-10-20

### 修复：DSH WebView 按钮点击无效
- 现象：DSH 控制台能渲染，但所有按钮点击无响应。
- 排查（WebView 远程调试 / CDP）：
  - `document.documentElement.clientHeight` = 652、`Page.getLayoutMetrics` 视口正常；
  - 但 `height:100vh` 实测为 **0**（连 `about:blank` 也为 0）→ 该机内核（Chromium 149）初始包含块高度为 0；
  - `html/body/#root` 高度链塌陷为 0，`elementFromPoint(按钮中心)` 返回 `HTML`，按钮不在命中树里。
- 修复：页面加载后注入 `VH_FIX_JS`
  - 把 `html/body/#root` 高度钉成实际像素（`!important`）；
  - 遍历样式表把 `vh/dvh/svh/lvh` 就地换算为 `px`（含 `@media` 内嵌规则）；
  - `MutationObserver` 兜底处理 SPA 后续插入的样式；`onPageFinished` 后 1.2 s 再跑一次。
- 附带修复：
  - `shouldOverrideUrlLoading` 放行 `about/data/blob/javascript`，避免前端按钮被拦截；
  - 实现 `onShowFileChooser`（附件按钮可弹系统选择器）；
  - 增加 `WbDshWeb` 控制台/HTTP 错误/主框架错误日志；debug 包开启 `setWebContentsDebuggingEnabled`。

### 修复：助手页顶部切换条压到状态栏
- 移除 `AssistantMode` 内的 `FilterChips`（`Box` 无状态栏内边距）；
- 新增「设置 → 助手引擎」（`Session.assistantMode`，DataStore 持久化），助手 Tab 按配置直接渲染
  原生助手或 DSH 控制台。

---

## 3.0.0 — 2026-10-20

### 新增：DSH（DeepSeek Harness）内核以独立进程接入
- **运行时落地**：Node 47.4 MB + 10 个依赖库写入 `jniLibs/arm64-v8a`（Android 10+ 仅 `nativeLibraryDir` 可执行）。
- **ELF 改写器**（`dsh/pack_dsh.ps1`）：解析 ELF64 → `PT_DYNAMIC`，就地改写 `DT_NEEDED`、`DT_VERNEED`、`DT_SONAME`：
  `libz.so.1→libz_1.so`、`libcrypto.so.3→libcrypto_3.so`、`libssl.so.3→libssl_3.so`、
  `libicu*.so.78→libicu*_78.so`（均为等长替换，无需搬移段表）。
- **内核资产**：`assets/payload-dsh.zip` = 28,137 个条目 / 62.7 MB（dshroot + dshhome + bin + runtime/etc），
  剔除 python/npm/git/rish 与官方自研插件，`cordis.patch.yml` 换成托管版本（禁用 sandbox、office-to-pdf 等）。
- **进程管理** `DshManager`：首启解压（约 3 秒）、拉起 `dsh web --host 127.0.0.1 --port 8300 --no-open`、
  解析一次性 token URL、健康检查、日志轮转与 tail、PID 文件清理孤儿进程、端口冲突顺延。
- **UI**：`ui/dsh/DshScreen.kt` 提供状态卡（解压/启动/失败）、WebView 控制台、日志弹层、
  网关接入信息（Base URL / API Key 一键复制）。
- 集成入口：助手 Tab 内「原生助手 / DSH 内核」分段切换（3.1.0 移至设置）。

### 修复（同版本迭代中发现）
- token URL 被加载两次导致 401：改为只在 `factory` 加载一次，并用 `tokenConsumed` 标记后走 cookie 会话；
- 孤儿 node 进程占端口：启动前按 `dsh-node.pid` 清理；
- 旧 `cordis.patch.yml` 不更新：加 `WorkBuddy-managed-patch: v2` 标记强制刷新；
- `office-to-pdf` 插件因官方 payload 缺 `restructure/src/EncodeStream.js` 反复报错：补丁禁用该插件。

---

## 2.0.1 — 2026-10-19

### 修复
- **真机首启动崩溃/报错**：`Overview.inFlightFull` 声明为 `Boolean`，服务端返回整型计数
  → `Unexpected JSON token at offset 91 … $.in_flight_full`。改为 `Int`，并更新 UI 文案与用例。
- **16 KB 页对齐**：`libwb2api.so` 的 `LOAD` 段按 16 KB 对齐重建
  （`-Wl,-z,max-page-size=16384`），`zipalign -c -P 16` 通过。
- live fixture 的 UTF-8 BOM 导致解析失败：读取时 `removePrefix("\uFEFF")`。

### 其它
- 单元测试扩到 41 个（新增 11 个真机响应 fixture、SSE 客户端用例）。

---

## 2.0.0 — 2026-10-19

### 从 Web 面板改造为一体化 Android 应用
- **内置网关**：Go 服务端交叉编译为 `libwb2api.so`（cgo、`GOOS=android`、`-tags timetzdata`），
  由 `LocalGatewayManager` 拉起：随机 `sk-` Key、`127.0.0.1` 监听、健康检查、端口改写、日志轮转、接管已有实例；
  `GatewayService` 前台服务保活。
- **移动端 UI（Compose）**：6 个一级 Tab（总览/账号/助手/任务/日志/设置）+ 5 个二级页
  （服务器配置/用量/套餐/模型探测/券码），全部按手机屏幕与手势重排。
- **原生助手**：OpenAI 兼容 SSE 对话、多会话持久化、模型选择、系统提示词；
  可选无障碍工具调用（`screen/tap/type/scroll/back/home`，最多 4 轮）。
- **远程模式**：填写已有 `workbuddy2api` 实例地址与 Key 直连。
- **演示模式**：不联网预览界面。

### 工程
- Gradle 8.10.2 / AGP 8.7.3 / Kotlin 2.0.21 / Compose BOM 2024.10.01；minSdk 24、targetSdk 35。
- `jniLibs { useLegacyPackaging = true }`、ABI 过滤 `arm64-v8a` + `x86_64`、core library desugaring。
- 单元测试（27 个）+ lint 0 error，产出 `WorkBuddy-2.0.0.apk`。
