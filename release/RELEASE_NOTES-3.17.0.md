# Workbuddy Agent 3.17.0

发布日期：2026-12-29

## 核心更新

- **内置 Go 网关同步本地 `workbuddy2api-panel` 修改**：上游基线升级到 `yreidev/workbuddy2api-panel` **v1.16.2**，并合入本 fork 的 **1.17.0-beta.1** 定制（网关版本号 `1.17.0-beta.1`）；React 管理面板已重新构建并嵌入网关二进制。
- **新增蚂蚁数科 MaaS（`maas:cn`）**：支持单个/批量导入 API Key（`sk-...`），走 OpenAI 兼容对话接口；模型目录自动合并两个官方目录并过滤非对话模型，支持原生工具调用、图片输入、`reasoning_content` 透传与渠道内别名解析（如 `deepseek-v4.1-flash` 自动匹配日期版本模型）。可选填控制台 Cookie（`console_cookie` / `console_tenant_id`）查询 Credits 套餐余额、明细与现金余额。
- **新增豆包（`doubao:cn`）**：Cookie 会话鉴权 + 桌面客户端请求头 + 私有字节系 SSE 三行帧解析，支持思考块、`tool_local` 占位应答与 Cookie 轮换自动回写；模型目录合并客户端基线与网页实时菜单（含已开通的 `person-*` 托管模型），自动映射常见 WorkBuddy 模型名；通过 `<tool_call>` XML 提示词协议桥接支持客户端工具调用；额度查询支持套餐窗口与活动额度，签到只做只读状态查询（不代发写接口，请到豆包客户端手动签到）。
- **跨渠道模型映射中继**：`maas:cn` 与 `doubao:cn` 已注册进渠道前缀、密钥 `allowed_targets` / `default_target` 与 `model_routes` 有序候选池。可在 Web 面板「模型与档位 → 模型路由」用 `override_catalog: true` + `targets` 配置 WorkBuddy / MaaS / 豆包候选链，首包前故障自动跨渠道顺延。
- **随上游 v1.16.1–v1.16.2 带入**：单账号粘性会话上限与单号保底积分覆盖、连续多号 `12153` 止损熔断门、>2 MiB 边缘重置只读探针、配置页防风控保守预设、分散签到与账号顺序随机化、会话生命周期上报/心跳、外部设备令牌双平台画像、原账号重新登录、`/v1/models` 展示白名单与标准 `meta`、公告中心、调试诊断与 TTFB/吐速统计、Cockpit 导出格式等。
- **原生 Android UI 不新增页面**：新平台账号在网关 API / 内嵌 Web 面板（`http://127.0.0.1:7863/panel/`）中管理；原生端继续展示 WorkBuddy 账号池。

## 使用提示

- **Android 添加豆包账号**：请使用 Web 面板「添加账号 → 豆包 → 粘贴 Cookie」填入 `sessionid=...; sid_tt=...; uid_tt=...`（或会话 JSON）。「本机客户端一键导入」（Windows 桌面客户端 Cookie 读取）与「浏览器扫码登录」（本机 Chrome/Edge CDP）仅桌面网关可用，Android 内置网关不适用。
- **蚂蚁数科 MaaS**：在 Web 面板「添加账号 → 蚂蚁数科 MaaS」粘贴 API Key 即可；额度查询需要在账号编辑中补充控制台登录 Cookie（可选，不影响推理）。
- 保留本 fork 的 DSH `@` 路径引用脱敏、拦截取证落盘、启动可写自检与启动补签到等定制。

## 验证

- 网关：`go build ./...`、`go test ./... -run '^$'` 全包编译通过；新增 MaaS / 豆包 / 跨渠道中继定向回归全部通过；`gofmt -l` 无输出；`TestSourceFilesHaveLicenseHeader` 通过。
- Web 面板：`tsc -b`、ESLint 0 warning、vitest **31 文件 / 274 项全绿**、Vite 构建成功。
- 网关交叉编译：Go 1.26.0 + NDK r27.3，`libwb2api.so` arm64-v8a 30.44 MB / x86_64 33.31 MB，两个 ABI 的 ELF LOAD 段对齐均为 `0x4000`（16 KB），二进制含 `1.17.0-beta.1`、`maas:cn`、`doubao:cn` 等标识。
- 本机冒烟：`/readyz` 200；`/panel/api/overview` 返回 `version=1.17.0-beta.1`；`/panel/api/providers` 的 `targets` 含 `maas:cn` 与 `doubao:cn`；`/panel/` 200。
- Android：`testDebugUnitTest` **15 个测试类 / 103 项全绿**；`lintDebug` **0 error / 20 warning**；`assembleRelease` / `assembleDebug` 成功；APK v2 签名验证通过（证书与 3.16.0 相同，可直接覆盖安装）；`zipalign -c -P 16 4` 两个包均通过；APK 内两个 ABI 的 `libwb2api.so` SHA-256 与构建产物一致。
- 真机安装未执行（当前 `adb devices` 无连接设备）。

## 许可与署名

本项目自研部分仍为 MIT；内置网关基于 [yreidev/workbuddy2api-panel](https://github.com/yreidev/workbuddy2api-panel) v1.16.2 并含本地修改（1.17.0-beta.1），该部分按 **AGPL-3.0-only** 提供。许可见 `third_party/workbuddy2api-panel/` 与 APK 内 `assets/third_party/workbuddy2api-panel/`；豆包协议参考 [XDTrees/dsh-xdpool](https://github.com/XDTrees/dsh-xdpool)（MIT），致谢见 `PROVIDERS-NOTICE`。对应修改后源码已推送到 [Hy-ou/workbuddy2api-panel · sync/yreidev-v1.16.0](https://github.com/Hy-ou/workbuddy2api-panel/tree/sync/yreidev-v1.16.0)（提交 `8f72370`）。

## 校验值

```
A1C960A0652A77C4ADFB934F6C1B72FF5EE7121F1E816A2D45423E00DBADD824  Workbuddy-Agent-3.17.0.apk
E6CB39CED99B94740D7FD9498C142480EE789FFB79512DC3B2075B75356EB58C  Workbuddy-Agent-3.17.0-debug.apk
```

- `Workbuddy-Agent-3.17.0.apk`：123,356,328 字节（117.6 MiB）
- `Workbuddy-Agent-3.17.0-debug.apk`：136,721,271 字节（130.4 MiB）
