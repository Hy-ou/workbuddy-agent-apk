# WorkBuddy 3.13.6

修 issue [#5](https://github.com/Hy-ou/workbuddy-agent-apk/issues/5) 和
[#6](https://github.com/Hy-ou/workbuddy-agent-apk/issues/6)：一个是 3.13.5 把键盘避让补了两次，
一个是内核会被重复拉起并把会话历史写坏。

---

## #5：键盘弹出后输入区悬在页面中上部，下方一大片空白

3.13.5 修好了「被键盘挡住」，但换成了「被推得过高」。真机日志（Android 10）：

```
I WbIme : shift=890 rootH=2280 frameH=1390 visible=true
```

### 根因：拿 DecorView 当标尺

3.13.5 用 `rootView.height - 可视帧高度` 判断「窗口有没有被键盘压缩」。
但 `rootView` 是 **DecorView**，Android 10 的 `adjustResize` 压的是 **content view**
（`android.R.id.content`）——DecorView 本身仍是整屏高，所以日志里 `rootH` 恒为 2280。

于是同时发生了两件事：

- 内容区**已经**被系统压矮 890px（`frameH` 2280 → 1390）；
- 判据却认为「没压缩」，又补了 890px 底部 padding。

两次避让叠加 → 输入区被推高 890px，下方留出同样高度的空白。

### 修复：改比 content view

| 场景 | content view 高度 | 判定 | 补多少 |
|---|---|---|---|
| API < 30 标准布局（窗口被压） | ≈ `frameH` | 已压缩 | **0**（交给系统） |
| API < 30 沉浸全屏（窗口不压） | ≈ 整屏 | 未压缩 | `contentH − frameH` |
| API 30+ | — | 走 `imePadding()` | **0** |

`WbIme` 日志新增 `contentH` 字段，下次现场排查能直接区分「量错对象」和「量到了没生效」：

```
adb logcat -s WbIme
I WbIme : shift=0 contentH=2280 rootH=2280 frameH=2280 visible=false
```

---

## #6：内核被重复启动 / 端口顺延 / 会话历史损坏

App 重启后新起一个内核、旧的不退 → 端口 8300 → 8301 顺延 → 两个内核同时往同一份
`session.v4.jsonl.zstd` 追加 zstd 帧 → 帧结构撕裂 →
`corrupt Zstandard session log: complete frame contains a torn JSONL record`。

### 排查推翻了两条原假设

**1. `files/dsh-node.pid` 在真机上根本不存在。**
`rememberPid()` 靠反射 `Process::pid`，在新系统上拿不到值，于是 `killStaleNode()`
永远是空操作——这是「旧内核永远清不掉」的直接原因。

**2. 扫 `/proc` 找不到孤儿内核。**
Android 对 App 使用 `hidepid` 语义：进程只能看到**自己和自己 fork 的子进程**
（实测 `entries=120 numeric=2`）。旧内核在 App 进程死亡后已被 reparent 到 init，
不再是新进程的子进程 → 扫不到。
（`adb shell run-as` 能看到全部，是因为它带 `readproc` 组，不代表 App 也看得到。）

### 修复：三条与 `/proc` 可见性无关的通道

新增 `dsh/KernelInstances.kt`：

- **`kill(pid, 0)` 探活 / `kill(pid, 9)` 结束** —— 系统调用只按 uid 校验。
  `EPERM` 说明进程在（root 起的），`ESRCH` 才是已退出。
- **端口探测** —— 8300..8309 逐个发 HTTP 请求。这是唯一能发现「没有 pid 记录的外来内核」
  的手段（例如用户用 root/`su` 手动起的）。
- **pid 文件**保留为首选线索，写入增加「反射拿不到时扫 `/proc` 找刚拉起的子进程」兜底。

`doStart()` 开头改为：**探到任何已有内核就复用它，绝不起第二个**
（连 `http://127.0.0.1:<探测到的端口>`，走已建立的 cookie 会话）。

单实例收敛点也从「页面 `onPageFinished`」扩到「**内核就绪时**」——真机实测内核重启后
WebView 往往不重载，那个回调不会再来，只靠它会漏。

`stop()` 补齐：复用的内核没有 `Process` 句柄，按 pid 结束；结束不了则置位
`skipReuseOnce`，避免「点了重启没反应」。

### 真机验证（M332BF / Android 17 / arm64 / KernelSU）

| 场景 | 结果 |
|---|---|
| 8300 被 root 内核占着（App 无权杀） | 探测到 `port=8300` 并复用，**全机仅 1 个内核** |
| 完全无内核 | `探测到=无` → 正常冷启动 8300 |
| 主动点「重启」+ 旧内核杀不掉 | 逃生口：强制起新进程，不再「点了没反应」 |
| 标准布局 + 键盘 / 沉浸全屏 + 键盘 | 输入区紧贴键盘上沿，无空白，无回归 |

新增 `KernelInstancesTest`（6 例，覆盖 cmdline 识别、端口解析、候选端口区间、非法 pid），
全部 **68 个单测通过**。

---

## 升级

覆盖安装即可，会话与凭证保留。

```
versionCode 35 / versionName 3.13.6
```

## 校验

```
sha256sum -c SHA256SUMS --ignore-missing
```
