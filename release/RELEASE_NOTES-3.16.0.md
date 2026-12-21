# Workbuddy Agent 3.16.0

发布日期：2026-12-21

## 核心更新

- **内置 Go 网关升级到 `yreidev/workbuddy2api-panel` v1.16.0**：从原 `linguo2625469` 1.13.0-panel + 本地 fork 基线直接同步，网关版本号现为 `1.16.0`；React 管理面板也已重新构建并嵌入网关二进制。
- 上游 v1.10–v1.16 的后端能力随网关入包：账号测活与定时测活、按号代理与代理池、每号 RPM/TPM 限额、批量操作、账号分组与优先级（支持负数）、多平台上游（Trae 国内、Qoder、商汤小浣熊国内）、模型多路由候选池、渠道/分组级模型屏蔽、国际版个人号签到、官方客户端身份与请求头更新等。
- **原生 Android 界面保持现有页面入口**；代理池、多平台账号、模型路由等新增能力主要位于升级后的网关/内嵌 Web 面板与 API，自定义配置仍可通过原生「服务器配置」编辑。

## 兼容与修复

- 账号凭证导出改接上游 v1.16 的 `POST /panel/api/accounts/export {"uids":[...]}`：单号导出仍写单个凭证对象，全量导出仍写可直接再导入的凭证数组；连接旧版远程网关时自动回落旧 GET 接口。
- 保留本 fork 的 DSH 脱敏与取证：`Tokens prefixed with @` 路径引用说明段在 system / user / assistant / tool 所有角色均改写；拦截取证继续落到 `content-blocks/`；启动目录可写自检和启动补签到继续生效；模型目录错误页继续折叠为单行摘要。上游 v1.16 自带的通用 DSH/品牌净化与 `workspace root` 脱敏同时保留。
- 网关改用 **Go 1.26.0** 构建；`libwb2api.so`（arm64-v8a / x86_64）强制 16 KB ELF 页对齐，APK 通过 16 KB `zipalign` 校验。
- 上游 v1.16 行为变更：`socks5://` 由网关本地解析域名，`socks5h://` 才由代理解析；如使用旧代理配置请按需调整。

## 验证

- Android JVM 单测：**15 个测试类 / 103 项，全部通过**（含新增的 v1.16 导出协议、旧网关回落、空账号池导出用例）。
- `lintDebug`：**0 error**（18 条既有 warning）；`assembleRelease` / `assembleDebug` 成功；APK v2 签名校验通过，签名证书与 3.15.0 相同，可直接覆盖安装。
- 网关：`go test ./... -run '^$'` 全包编译通过；DSH 脱敏、HTML 错误折叠、取证落盘、启动补签到、版本一致性等定向回归通过；Windows 本机启动冒烟：`/readyz`、`/panel/api/overview`、`/panel/`、导出新路由均符合预期。
- APK 内 `libwb2api.so` 的 SHA-256 与交叉编译产物一致；已内嵌上游 `LICENSE` 与 `NOTICE`。

## 许可与署名

本项目自研部分仍为 MIT；内置网关基于 [yreidev/workbuddy2api-panel](https://github.com/yreidev/workbuddy2api-panel) v1.16.0 并含本地修改，该部分按 **AGPL-3.0-only** 提供。许可见 `third_party/workbuddy2api-panel/` 与 APK 内 `assets/third_party/workbuddy2api-panel/`；修改后的对应网关源码已公开在 [Hy-ou/workbuddy2api-panel · sync/yreidev-v1.16.0](https://github.com/Hy-ou/workbuddy2api-panel/tree/sync/yreidev-v1.16.0)（提交 `ffad450`）。

## 校验值

```
16CF7247D80BBFA43F62C95C345442BF2CAB06C85A5808DAA94E5D417BBBF36D  Workbuddy-Agent-3.16.0.apk
2825357498C6ED15AE5B460A7ECAA31FDB44CB2FB365AAAE093C98675BD39FC5  Workbuddy-Agent-3.16.0-debug.apk
```

- `Workbuddy-Agent-3.16.0.apk`：122,620,219 字节（116.9 MiB）
- `Workbuddy-Agent-3.16.0-debug.apk`：135,908,287 字节（129.6 MiB）
