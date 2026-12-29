# Workbuddy Agent 3.18.0

发布日期：2026-12-29

## 核心更新

- **原生端直接添加其他平台账号与渠道**：不再必须跳转网页面板。进入「账号」页，可在「WorkBuddy / 其他平台」之间切换；点右下角「添加账号」先选择产品与地区（共 9 项）：
  - **蚂蚁数科 MaaS**：粘贴 API Key（`sk-...`，支持每行一个批量导入），可选填控制台 Cookie 与备注名。
  - **豆包**：粘贴 Cookie（`sessionid=...; sid_tt=...; uid_tt=...`）或会话 JSON。Android 内置网关不依赖桌面客户端与 Chrome CDP，本机一键导入/扫码登录仅桌面网关可用。
  - **TraeWork / Trae Code / Qoder / 商汤小浣熊**：支持浏览器授权（可粘贴完整回调地址；Qoder 自动轮询）以及凭证 JSON / Qoder PAT 导入；Trae 可选填设备 ID（did）。
- **原生平台账号管理**：新增「其他平台」列表与详情弹层，可查看状态、额度快照/套餐、模型目录、控制台 Cookie 配置与签到摘要，并支持刷新额度、刷新模型目录、签到（Trae 国内 / 豆包只读查询）和删除账号。
- **设置页瘦身**：原先铺在设置首页的「扩展能力」（AI 通知、Shizuku、Termux 系统工具链、社区插件、CLI 工具）与「DSH 工具」（插件开关、安全模式、备份/还原、我的补丁）整体迁入「**设置 → 扩展与工具**」二级页面；设置首页只保留一个入口卡片。
- 内置网关版本保持 `workbuddy2api-panel 1.17.0-beta.1`（上游基线 v1.16.2 + 本地 fork 修改：蚂蚁数科 MaaS、豆包接入与跨渠道模型映射中继）。

## 使用提示

- 在「账号 → 其他平台」点「添加账号」默认进入蚂蚁数科 MaaS 表单；左右滑动「产品与地区」可切换豆包、Trae、Qoder、商汤小浣熊与 WorkBuddy。
- 豆包签到只做只读状态查询，不代发签到写接口，请到豆包客户端手动签到领取。
- 连接旧版远程网关（不支持 `/panel/api/providers`）时，「其他平台」会提示升级网关，不影响 WorkBuddy 账号。
- 旧版遗留的 `Workbuddy-Agent-3.17.0*.apk` 仍保留在本目录，3.18.0 为本次最新构建。

## 验证

- Android JVM 单测：**17 个测试类 / 114 项全绿**（新增平台 API 契约、MaaS/豆包/Qoder/Trae/小浣熊凭证解析与归一化测试）；`lintDebug` **0 error / 20 warning**。
- `assembleRelease` / `assembleDebug` 成功；APK v2 签名验证通过（证书与 3.16.0/3.17.0 相同，可直接覆盖安装）；`zipalign -c -P 16 4` 两个包均通过。
- 无线调试真机（Xiaomi M332BF / Android 17 / arm64-v8a）：从 3.17.0 覆盖安装 3.18.0 release 成功；应用版本 3.18.0、内置网关 1.17.0-beta.1；验证了「其他平台」空态、添加账号产品列表、MaaS API Key 表单、豆包 Cookie 表单、小浣熊浏览器授权/导入凭证表单；用测试用假 Key 走通 MaaS 原生导入 → 列表 → 详情 → 删除（测试账号已清理）；设置首页已无工具链/插件长列表，「扩展与工具」二级页面正常打开。
- 未使用真实 MaaS / 豆包 / Trae / Qoder / 小浣熊凭证做上游推理回归；平台适配由网关定向测试覆盖，原生端验证了接口契约与添加/管理链路。

## 许可与署名

本项目自研部分仍为 MIT；内置网关基于 [yreidev/workbuddy2api-panel](https://github.com/yreidev/workbuddy2api-panel) v1.16.2 并含本地修改（1.17.0-beta.1），该部分按 **AGPL-3.0-only** 提供。许可见 `third_party/workbuddy2api-panel/` 与 APK 内 `assets/third_party/workbuddy2api-panel/`；豆包协议参考 [XDTrees/dsh-xdpool](https://github.com/XDTrees/dsh-xdpool)（MIT），致谢见 `PROVIDERS-NOTICE`。对应修改后源码已推送到 [Hy-ou/workbuddy2api-panel · sync/yreidev-v1.16.0](https://github.com/Hy-ou/workbuddy2api-panel/tree/sync/yreidev-v1.16.0)（提交 `8f72370`）。

## 校验值

```
173D43A05A7C6D32E6DDE131D584CF9E71C9600EE294FFEDDEACC017EDD1EB7B  Workbuddy-Agent-3.18.0.apk
4C6634E8229F6E6B8C1339F21490EAFE7D2F00BC6E3A02FEB8C5F17FC3C5D51A  Workbuddy-Agent-3.18.0-debug.apk
```

- `Workbuddy-Agent-3.18.0.apk`：123,443,620 字节（117.7 MiB）
- `Workbuddy-Agent-3.18.0-debug.apk`：137,045,945 字节（130.7 MiB）
