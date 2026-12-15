# DSH 0.3.0-rc.2 Android 补丁

本目录是 APK 内置 DSH 内核（0.3.0-rc.2）相对官方桌面端 `dsh/node_modules` 的全部改动。
运行时由 `android/dsh/pack_kernel.ps1` 把 `node_modules/` 覆盖到裁剪后的内核树上。

- 来源：DeepSeek Harness 0.3.0-rc.2 桌面端 `resources/app/dsh/node_modules`（完整依赖闭包）。
- 布局：hoisted；安装到 `assets/payload-dsh.zip` 的
  `dshroot/lib/node_modules/@deepseek-ai/dsh/node_modules/**`。
- 裁剪：去掉 `src/`（`main`/`exports` 指向它的包除外）、docs/tests、`.map`、`.d.ts`、
  win32/darwin 原生包与平台二进制；保留 `lib/`、`dist/`、`locale/`、`presets/`、`scripts/` 等运行期文件。

## 改动清单

| 文件 | 作用 |
|---|---|
| `@deepseek-ai/dsh-bash-local/lib/index.js` | `sandboxMode` getter 返回 `workspace-write`，让 `permission` 预设能在无 bwrap 的 Android 激活 |
| `@deepseek-ai/node-addon-system/lib/flock.js` | 非 linux/darwin 或原生 addon 加载失败时退回 no-op 锁 |
| `node-addon-require-builtin/lib/index.js` | 原生优先，失败退回 `--expose-internals` 的 `createRequire` |
| `@deepseek-ai/dsh-ptc-runtime-node/lib/index.js` | Android worker 保留 `LD_LIBRARY_PATH` / `OPENSSL_CONF` |
| `@deepseek-ai/dsh-util-ripgrep/lib/index.js` | Android 优先使用 node 同目录 bundled `rg` |
| `@deepseek-ai/dsh-util-file-operations/lib/index.js` | 新建文件硬链接失败时「探测目标 + rename」 |
| `@deepseek-ai/dsh-session-persistence-jsonl/lib/index.js` | 目录 fsync 尽力而为；独占发布 / materialize 硬链接失败回退 |
| `@deepseek-ai/dsh-attachment-local/lib/index.js` | sharp 纯 JS 替身、json fsync 尽力而为、不可变对象硬链接失败退回 copyFile、encode 使用实际 mediaType |
| `@deepseek-ai/dsh-attachment-local/lib/sharp-shim.js` | 纯 JS 图片元数据 / PNG 编解码替身（沿用旧 Android 内核 0.2.1 的实现） |
| `@deepseek-ai/dsh-storage-json/lib/index.js` | 目录 fsync 忽略 EINVAL/ENOTSUP/EOPNOTSUPP |

## 未覆盖（已知限制）

- `dsh-subprocess-local` 的终端 PTY：仍依赖无 Android 产物的 `node-pty`。
- payload 未内置 `rg` 二进制：`dsh-util-ripgrep` 的 Android 分支会查找 node 同目录 `rg`，缺失时报错。
- 第三方 / 内置插件对 0.3.0-rc.2 的兼容性未处理。
