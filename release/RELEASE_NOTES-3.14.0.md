# WorkBuddy 3.14.0

DSH 内核 **0.2.1-rc.2 → 0.3.0-rc.2**。内核树换成 hoisted 布局并重新移植 Android 兼容补丁，APK 更新后
首次启动只重建内核树、保留用户的会话 / 凭证 / 配置。按需求不处理插件兼容性。

---

## 1. 内核升级

| 项 | 旧版 | 新版 |
|---|---|---|
| DSH 内核 | 0.2.1-rc.2 | **0.3.0-rc.2**（官方 0.3.0-rc.2 桌面端 payload 的 JS 内核） |
| Node 运行时 | 26.4.0（官方 Android payload） | 26.4.0（不变；本地用同版本启动验证） |
| 内核布局 | 嵌套（dsh 包内 `node_modules`） | hoisted（`@deepseek-ai/dsh/node_modules/**` 完整闭包） |
| 资产包 | 62.7 MB / 28,138 文件 | **53.2 MB / 16,288 文件** |
| 解压后 | 约 420 MB | 约 188 MB |

裁剪规则：只保留运行期文件（`lib/`、`dist/`、`locale/`、`presets/`、`scripts/` 等），去掉 `src/`、docs/tests、
`.map`、`.d.ts` 以及 win32/darwin 原生包；`main`/`exports` 指向 `src` 的包（如嵌套 `debug`）保留源码目录。

## 2. Android 兼容补丁（`android/dsh/kernel-patches-0.3.0-rc.2/`）

| 包 / 文件 | 改动 |
|---|---|
| `dsh-bash-local/lib/index.js` | 增加 `sandboxMode` getter（`workspace-write`），让 `permission` 预设能在无 bwrap 的 Android 上激活 |
| `node-addon-system/lib/flock.js` | 非 linux/darwin 或原生 addon 加载失败时退回 no-op 锁（`callback(0)`），会话写入不再整体失败 |
| `node-addon-require-builtin/lib/index.js` | 原生优先；`node-addon-native-custom-loader` 不可用时退回 `--expose-internals` 的 `createRequire` |
| `dsh-ptc-runtime-node/lib/index.js` | Android worker 保留 `LD_LIBRARY_PATH` / `OPENSSL_CONF` |
| `dsh-util-file-operations/lib/index.js` | 新建文件 `link()` 遇 EACCES/EPERM/ENOTSUP/EOPNOTSUPP/EXDEV/EMLINK/ENOSYS 时改用「探测目标 + rename」 |
| `dsh-session-persistence-jsonl/lib/index.js` | 目录 fsync 忽略 EINVAL/ENOTSUP/EOPNOTSUPP；`publishCurrentExclusive` 用 `open("wx")` 独占创建回退；`materializePosix` 硬链接失败退回 rename |
| `dsh-attachment-local/lib/index.js` + `lib/sharp-shim.js` | sharp 换成纯 JS 替身（PNG 编解码 / 预设透传）；目录 fsync 尽力而为；不可变对象发布与别名硬链接失败退回 `copyFile` |
| `dsh-storage-json/lib/index.js` | 目录 fsync 忽略 EINVAL/ENOTSUP/EOPNOTSUPP（EIO/ENOSPC 仍抛出） |
| `dsh-util-ripgrep/lib/index.js` | Android 优先使用 node 同目录 bundled `rg`；`@vscode/ripgrep` 导入失败时回退 |

## 3. 宿主升级逻辑（`DshManager.kt` / `UserPatches.kt`）

- 新增 `kernel/.kernel-version` 标记；期望版本从 payload 的 `PAYLOAD-MANIFEST.json` 读取
  （按 `PackageInfo.lastUpdateTime` 缓存，进程内再缓存，避免每次冷启顺序扫 zip）。
- 旧安装（无标记或版本不符）升级时：删除 `dshroot/`、`bin/`、`.extracted`、`.kernel-version` 后重建内核树；
  **`dshhome` 下的 profile / 凭证 / 会话以及 npm、pnpm10、runtime 一律不动**。
- 旧内核的「我的补丁」整目录旁置为 `user-patch.bak-<旧版本>`（不删），`.baseline.tsv` 删除后按新树重算基线。
- 解压分 `ALL / KERNEL / HOME` 三种范围；标记先删、解压成功后再写，避免「标记在、树不全」的自锁。
- payload 内 `dshhome/profiles/web` 出厂模板更新为 0.3.0 格式（去掉 `patchReload`、旧 `settings.yaml`、旧欢迎语补丁）。

## 4. 验证

**本地（Windows，Node 26.4.0 / 24.22.3）**

- 解压后的新 payload 分别以 Node **26.4.0**（与 `libdshnode.so` 同版本）和 24.22.3 启动
  `dsh web --host 127.0.0.1 --port 8300 --no-open`，拿到 token URL 且 HTTP 200。
- 场景：新 profile、保留旧 `dshhome`（旧 `package.json` + 旧根补丁）、追加 `wb-mobile` insert 行，
  三种场景核心插件均 **0 条 warning**（需把 `TEMP/TMP` 指向可写目录）。
- 10 个补丁文件 `node --check`（Node 24 与 26）全过；`flock`、JS fallback、`sharp-shim`、fileOperation 硬链接回退
  动态 smoke 通过。
- `:app:assembleRelease`、`:app:assembleDebug`、`:app:testDebugUnitTest` 构建/测试通过；
  新 APK 内 `assets/payload-dsh.zip` 的 SHA-256 与源资产一致（`81830229…30D1`）。

**真机（Xiaomi M332BF / Android 17 / arm64-v8a）**

- 设备原装 **3.13.8（versionCode 37）**，直接覆盖安装 3.14.0（versionCode 39）成功，数据保留。
- 首启进入 DSH：`host.log` 记录「内核版本变化：已装='未知' payload='0.3.0-rc.2' → 重建内核树」；
  内核树从 `/storage/emulated/0/WorkBuddy/dsh` 重建（`KERNEL` scope，`entries=13551 kernel=0.3.0-rc.2`），
  `dshroot/.../dsh/package.json` 的 `version` 为 **0.3.0-rc.2**；`.kernel-version` 为 `0.3.0-rc.2`。
- 数据保留：`dsh-home/.extracted` 仍是旧值 `entries=29802`（未被 payload 覆盖）；`dshhome` 下的
  `sessions/`、`.credentials.yaml`、`attachments/`、`profiles/web`（旧插件与 patch）均在；
  `.baseline.tsv` 已按新内核重建（2.2 MB）。
- 内核独立进程 `libdshnode.so` 正常运行，`dsh-web.log` 打印 `dsh web: http://127.0.0.1:8300/?token=...`；
  经 `adb forward` 未认证访问 8300 返回 **401**；WebView 控制台正常渲染（新 0.3.0 欢迎页 + 旧会话页面均可打开）。
- 点 DSH 页顶栏「重启」后内核 pid 变更、重新打印 token URL，而 `.extracted`/`.kernel-version` 的 mtime 不变
  （**没有再次解压**），控制台恢复并显示已有会话历史。
- 首次重建内核树到外置 FUSE 存储耗时约 1 分钟（旧 0.2.1 首次解压同样受 MediaProvider 扫描影响），之后冷启/重启秒级。

**回归修复后再次验证（release 包，2026-12-14 23:11 起）**

- 新建会话：点「新建会话」成功进入 0.3.0 欢迎页，预设显示「无限制模式」，不再出现
  `new session failed: agent-preset/not-found: Unknown agent preset: unrestricted`。
- 开始对话：发送「只回复 BUILD_OK」等消息由本地网关模型正常回复，不再出现
  `Connection error: connect ECONNREFUSED 127.0.0.1:7863`。
- 打开设置：账号菜单 → 设置 正常弹出；0.3.0 在窄屏使用 portal + `height:100%`，本机 WebView
  把百分比高度解析为 0，宿主注入的视口修复 CSS 已把该 overlay 钉成固定全屏。
- 下载/安装插件：内置 Plugins → 添加插件 成功安装并启用 `dsh-rewind-plugin@0.28.0`（会话里出现
  「回退到此消息」），卸载时 dependency 与 `dsh.profile.bundles` 同步移除；宿主社区插件成功升级
  `dsh-free-search@1.2.0`、`dshmarket@1.88.2`，内核不再跳过，侧边栏出现「插件市场」「免费搜索」。
- 宿主启动迁移：旧 profile 的 GitHub tarball 依赖自动 vendoring 到 `profile/vendor/` 并清理旧
  `pnpm-lock.yaml`；4 个 dsh-purge preset 文件的失效 `list-agents` 行自动移除；模型 baseURL
  从 `http:127.0.0.1:7863/v1` 同步为 `http://127.0.0.1:7864/v1`。
- wb-mobile（1.1.1）：`wb_env`、`wb_sh`、`wb_notify`、`wb_vdisplay status`、`wb_vscreen`
  均在真机会话中实际执行成功；`wb_shizuku`、`wb_vinput` 返回预期的 Shizuku 未授权错误。

## 5. 已知限制

- **真机覆盖范围**：已验证安装/升级、内核启动、控制台渲染、新建会话、发送消息、设置、插件安装/卸载、
  wb-mobile 工具；未做所有模型/插件组合的完整回归。
- **插件兼容性**：本修订已升级 `dshmarket@1.88.2`、`dsh-free-search@1.2.0`，并迁移
  `dsh-purge-community` 的 `unrestricted`/`redteam` preset；purge 仍会打印「未在已验证清单」提示，
  但可加载并注册预设，其自身在 Android 上的硬链接 EACCES 由兼容层/插件侧处理。
- **终端 PTY 不可用**：新 `dsh-subprocess-local` 仍依赖 `node-pty`，无 Android 预编译产物；终端 tab 预计报 `SUBPROCESS_PTY_UNAVAILABLE`。
- **payload 未内置 `rg` 二进制**：grep/glob 工具仍依赖随包 `rg`，缺失时会报 ripgrep 不可用（与旧 payload 相同）。
- `llm-deepseek-api-key` 在真机模型列表请求返回 HTTP 401（本机凭证/网络，与内核升级无关），内核回退内置目录。
- 0.3.0-rc.2 的 `engines` 声明为 `^24.22.3 || >=26.13.1`，随包运行时为 26.4.0；冷启、控制台与重启均正常。

## 6. 校验值

```
9C83DC272BB1CBE24915F19DD58CE2DB035823C7E8D899D686B9524CC9EE050B  WorkBuddy-3.14.0.apk
1570E9837C386C95333795296F7623144B200F1010C0D09C22E37083A9392076  WorkBuddy-3.14.0-debug.apk
```

版本 3.14.0 / versionCode 39（本修订与初版同版本号，直接覆盖安装即可）。
