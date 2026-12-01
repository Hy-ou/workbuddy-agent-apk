# WorkBuddy 3.13.7

复查 issue [#5](https://github.com/Hy-ou/workbuddy-agent-apk/issues/5) /
[#6](https://github.com/Hy-ou/workbuddy-agent-apk/issues/6) 的最新一条用户回复，
外加一个首发提示：**本程序开源免费，花钱买的请立刻退款**。

---

## 0. 首次打开弹「开源免费」提示（新增）

第一次打开 App 时弹一个不可绕过的对话框：

- 本程序是 MIT 许可的**开源免费**软件，作者不收费、也没有授权任何第三方代售；
- 如果你是**付费**拿到的（「激活码」「永久会员」「代购打包」「一对一部署」都算），
  请立即联系卖家退款，并把订单/聊天记录发给作者举报；
- 下面给出唯一的发布地址：`https://github.com/Hy-ou/workbuddy-agent-apk/releases`。

只弹一次（`wb_notice/oss_notice_v1` 记住已读），之后升级/重启不再打扰。
这个 APK 自带完整网关 + DSH 内核，可以被任何人二次打包挂到网盘/闲鱼上收「激活费」，
用户手里如果没有原始发布地址，这一屏就是唯一的自证渠道 —— 所以它出现在连接页之前。

---

## 1. #5 键盘避让：3.13.6 的判据也被真机推翻了

用户反馈（Android 10 真机，3.13.6）：

```
I WbIme : shift=890 contentH=2280 rootH=2280 frameH=1390 visible=true
```

`contentH == rootH == 2280` 说明 3.13.6 换的标尺（`android.R.id.content`）在这台机器上
**同样恒为整屏** —— 因为我们自己调了 `enableEdgeToEdge()`，`adjustResize` 根本不再压窗口，
只把 insets 下发。于是「是否被压缩」这个判据本身就没有意义了。

### 真正的原因：两套避让同时生效

- **页面侧**：Chromium 默认 `interactive-widget=resizes-visual`，键盘弹起时会自己把
  `window.visualViewport.height` 从 2280 缩到 1390；页面里 `VH_FIX_JS` 又把
  `html/body/#root` 钉在 `visualViewport.height` 上 → 页面自己已经让掉 890。
- **宿主侧**：又按 `rootH − frameH` 补了 890 的底部 padding。

两次叠加 → WebView 只剩 500，输入区被推到页面中上部，下面 890 全是空白。
这解释了「全屏/非全屏表现一致」：跟系统栏无关，纯粹是两套机制同时生效。

### 修复：先问页面，再决定宿主补不补

| 判据 | 含义 |
|---|---|
| `candidate = rootH − frameH` | 键盘盖住了多少（窗口真被压缩时两者相等 → 0） |
| `pageAvoid = innerHeight − visualViewport.height` | **页面自己**已经让掉多少 |
| `pageAvoid ≥ 60% × candidate` | 页面自己处理了 → 宿主补 **0** |
| 否则 | 页面让不了（沉浸全屏下 Chromium 拿不到 IME）→ 宿主补 `candidate` |

同时把 `imePadding()` 收进 `SDK ≥ 30` 分支 —— 和上面的 padding **互斥**，
同一时刻只有一条通道在让位，从结构上不可能再叠加。

`contentH` 不再参与判断，只在日志里保留作为证据。`WbIme` 日志现在一行给全：

```
I WbIme : shift=0 cand=890 pageAvoid=884 contentH=2280 rootH=2280 frameH=1390 viewH=2280 vv=1390 inner=2280 visible=true
```

- `pageAvoid ≈ cand` → 页面自己在让，宿主不补（应该看到 `shift=0`）；
- `pageAvoid = 0` → 页面没让，宿主补（`shift=cand`）。

---

## 2. #6 内核单实例：用户的反馈修正了我的两个结论

用户实测（荣耀 KKG-AN00 / Android 10）：`files/dsh-node.pid` **存在且内容正确**，
和实际内核 pid 一一对上；而我那台 Android 17 上它从来不存在。

### 结论修正

`Process::pid` 反射是 **API 相关**的：Android 10 上拿得到，Android 17 上拿不到。
所以「pid 文件永远不写」只在新系统成立，不是普遍现象。

### 补了一条与时序/权限都无关的兜底

`rememberPid()` 拿不到反射值时，先读 **`/proc/self/task/<tid>/children`**
（新增 `KernelInstances.childPids()` / `newestKernelChild()`）：

- 这条路与 `hidepid` 语义无关 —— 读自己的 `children` 永远可读；
- 它正好覆盖「刚 fork 出来的那个内核」，比扫全量 `/proc` 更准，也比端口探测更早。

顺序变成：`Process.pid` → `children` → 扫 `/proc` 取最新 → 都没有就记一行日志。

---

## 3. 日志：不再只依赖 logcat 环形缓冲

用户反馈「装的 debug 包，`logcat -d -b all` 里连 `WbDsh` 这个 tag 都没有」。核查结论：

- 3.13.6 的 debug APK 里确实带着这段代码（`classes13.dex` 同时含 `WbDsh` 与「单实例检查」）；
- 而 pid 文件（写在这一行 `Log.i` **之后**）在真机上是对的 —— 说明那行**执行过**。

所以丢的是**输出**，不是调用：logcat main 默认只有 256 KB，debug 包里 DSH 页面每条
console 消息都落一次 `WbDshWeb`，一次页面加载就能把内核启动那一刻的行冲出缓冲；
`logcat -d` 事后 dump 只拿得到「还在缓冲里」的部分。

修复：新增 `util/HostLog`，`Log.i/w/e` 与 `files/logs/host.log` **双写**（512 KB 轮转一个 `.1`）。
内核单实例、键盘避让、渲染进程这几类「必须事后回看」的事件全部走它。
DSH 页的「进程日志」面板现在同时给出 `dsh-web.log` 与 `host.log`。

仍然实时看 logcat 的话，**先开流再复现**，别事后 dump：

```bash
adb logcat -c && adb logcat -s WbDsh WbIme
# 或直接看文件（不受缓冲影响）
adb shell run-as com.workbuddy2api.panel cat files/logs/host.log
```

---

## 升级

- 覆盖安装即可，配置/账号/会话都保留。
- 想看这一版到底改了什么：设置 → 关于 → 进程日志（宿主日志在其中）。
