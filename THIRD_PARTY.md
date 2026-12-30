# 第三方组件与许可

本项目自身代码以 MIT 许可发布（见 [LICENSE](LICENSE)）。可执行产物中还包含以下第三方组件，
分发 APK 时请一并遵守它们的许可。

## 随 APK 分发的二进制

| 组件 | 版本 | 许可 | 说明 |
|---|---|---|---|
| Node.js（Android 交叉编译） | 由 DSH 官方 payload 提供 | MIT | `jniLibs/arm64-v8a/libdshnode.so` |
| OpenSSL（libcrypto/libssl） | 3.x | Apache-2.0 | `libcrypto_3.so`、`libssl_3.so` |
| ICU | 78 | Unicode-3.0 | `libicuuc_78.so`、`libicui18n_78.so`、`libicudata_78.so` |
| c-ares | 1.3x | MIT | `libcares.so` |
| SQLite | 3.x | Public Domain | `libsqlite3.so` |
| libffi | 3.4 | MIT | `libffi.so` |
| zlib | 1.3 | Zlib | `libz_1.so` |
| libc++ | LLVM | Apache-2.0 WITH LLVM-exception | `libc++_shared.so` |
| Go 标准库 | 1.26 | BSD-3-Clause | 链接进 `libwb2api.so` |
| workbuddy2api-panel 网关（yreidev v1.16.2 + 本 fork 修改） | 1.17.0-beta.1 | AGPL-3.0-only（上游原有 MIT 部分见其 NOTICE；豆包协议参考 MIT 的 XDTrees/dsh-xdpool） | `libwb2api.so`（arm64-v8a / x86_64）；许可全文与署名见 [`third_party/workbuddy2api-panel/`](third_party/workbuddy2api-panel/) |

## 随 APK 分发的内核树（`assets/payload-dsh.zip` 解压后）

| 组件 | 许可 | 说明 |
|---|---|---|
| `@deepseek-ai/dsh` 及其依赖包 | MIT | DeepSeek Harness Agent 内核 0.3.0-rc.2（含 `android/dsh/kernel-patches-0.3.0-rc.2` 中的 Android 兼容补丁） |
| 第三方 npm 依赖 | 见各包 `LICENSE` | 随内核树保留在 `dshroot/lib/node_modules/**/LICENSE` |

## 源码与设计参考

| 项目 | 许可 | 用途 |
|---|---|---|
| [Sliverkiss/workbuddy2api](https://github.com/Sliverkiss/workbuddy2api) | MIT | 网关原始实现 |
| [linguo2625469/workbuddy2api-panel](https://github.com/linguo2625469/workbuddy2api-panel) | MIT | 网关与管理面板 |
| [yreidev/workbuddy2api-panel](https://github.com/yreidev/workbuddy2api-panel) | AGPL-3.0-only（自 v1.4.0 起） | 当前内置网关/面板基线 v1.16.2；本项目在其上保留 DSH 指纹脱敏、拦截取证落盘、启动补签到等本地修改，并新增蚂蚁数科 MaaS、豆包接入与跨渠道模型映射中继（1.17.0-beta.1）。对应修改后源码见 [Hy-ou/workbuddy2api-panel · sync/yreidev-v1.16.0](https://github.com/Hy-ou/workbuddy2api-panel/tree/sync/yreidev-v1.16.0)（提交 `8f72370`） |
| [XDTrees/dsh-xdpool](https://github.com/XDTrees/dsh-xdpool) | MIT | 豆包协议参数、客户端请求头特征与流式帧字段参考（见 `third_party/workbuddy2api-panel/PROVIDERS-NOTICE`） |
| [deepseek-ai/deepseek-harness](https://github.com/deepseek-ai/deepseek-harness) | MIT | Agent 内核 |
| [woaiys3/deepseek-harness-android-app](https://github.com/woaiys3/deepseek-harness-android-app) | MIT | Android 运行时打包思路与兼容补丁 |

> 说明：本仓库不包含上述项目的完整源码副本，仅通过构建脚本生成二进制/资产；网关源码在同级 `workbuddy2api-panel` 仓库（当前同步基线为 yreidev v1.16.2 加本地 fork 1.17.0-beta.1 修改；APK 3.19.0 在此基础上新增按号 401 状态同步与鉴权巡检、原账号重登收敛、代理池直连泄露修复，并默认关闭上游公告与更新拉取）。分发包含该网关二进制的 APK 时，须遵守 AGPL-3.0-only 源码提供义务及上游 NOTICE 的保留声明、说明文档/界面署名、不得冒充原版等附加条款；对应许可全文与 NOTICE（含 `internal/providers/NOTICE` 的豆包参考致谢）已随仓库保存在 `third_party/workbuddy2api-panel/`。内核树仅应用 Android 兼容补丁（见 `android/dsh/kernel-patches-0.3.0-rc.2`），并替换 `dshhome/cordis.patch.yml`（应用级配置）；各包原始 LICENSE 随内核树保留。
