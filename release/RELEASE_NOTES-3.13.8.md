# WorkBuddy 3.13.8

修「**下滑刷新**和**点击刷新**没反应」，并包含 3.13.7 的全部改动
（issue #5 / #6 复查 + 首发「开源免费 · 请勿付费购买」提示）。

---

## 1. 现象

- 总览、账号、套餐、券码、模型探测、用量统计、任务中心：下拉手势松开后**没有任何反应**；
  顶栏那个刷新图标点下去同样像没点。
- 数据其实经常是刷到了的，但屏幕上**没有任何可见变化**，所以用户判定「没反应」。

## 2. 根因（三层，都要修）

### ① 手动刷新被静默吞掉

`ui/state/Loader.kt` 的 `refresh()` 第一句是：

```kotlin
if (job?.isActive == true) return   // ← 什么都不做，也不点亮指示器
```

而各页都在轮询（总览 5s、日志 8s），`WbApi` 的读超时还是 **60s**。
只要有一个请求在飞，用户的下拉/点击就被丢掉 —— 最坏情况能连续吞掉一分钟的所有手动刷新。

### ② 本地接口太快，指示器一帧都没画出来

网关在 `127.0.0.1:7863`，一次 `overview` 常常 10ms 内返回：

```
refreshing: false → true → false   （同一帧内完成）
```

Compose 只看到最终值 `false`，`PullToRefreshBox(isRefreshing = false)` 的指示器
**从头到尾没被绘制**；数据又是一样的（数据类 equals 相等时还不写 state）——
屏幕上真的一像素都没变。

### ③ 部分页面的下拉回调传的是「静默刷新」

套餐 / 券码 / 模型探测 / 用量统计 / 任务中心的下拉回调写的是
`loader.refresh(quiet = true)`。静默刷新的语义是「不动 `refreshing`」，
于是 `PullToRefreshBox(isRefreshing = false)` 会在手势松开的瞬间把指示器弹回去 ——
看起来就是「下拉没反应」。任务中心的 `refreshAll()` 两个 loader 也都是静默的，
所以连顶栏刷新按钮都不亮。

## 3. 修法

| 层 | 改动 |
|---|---|
| `Loader` | 手动刷新**不再丢弃**：在飞就 `pendingUser++`，这一轮结束立刻补跑；`refreshing` 同步点亮；**最短转圈 400ms**；新增 `refreshUser()`（语义化入口）与 `lastLoadedAtMs` |
| `WbPullRefresh` | 指示器**显式配色**（surface 底 + accent 圈）。默认实现取 `MaterialTheme.primary` / `surfaceContainer`，本 App 的 surface 与容器几乎同色，深色主题下那个小圈经常糊在背景里 |
| `WbRefreshIcon`（新增） | 顶栏刷新按钮：请求在飞时就地换成 18dp 小转圈，点下去**立刻**有可见变化 |
| 调用点 | 总览、账号、套餐、券码、探测、用量、任务全部改 `refreshUser()`；任务中心 `refreshAll()` 的两个 loader 一并改为非静默 |

关键语义（`Loader`）：

```kotlin
fun refresh(quiet: Boolean = false) {
    if (!quiet) {
        refreshing = true                                   // 先给反馈，再决定排不排队
        spinnerUntil = maxOf(spinnerUntil, nowMs() + 400)    // 最短转圈
        if (state !is Loadable.Ready) state = Loadable.Loading
    }
    if (busy) { if (!quiet) pendingUser++; return }          // 手动刷新排队，静默刷新丢弃
    runLoop(firstQuiet = quiet)
}
```

轮询仍然完全静默（不点亮指示器、失败保留旧数据、撞上在飞请求直接丢弃），
所以不会退回「每 5 秒闪一次指示器」那个老问题。

## 4. 回归锁

`LoaderRefreshTest`（新增 4 条，JVM 单测）：

| 用例 | 锁住的行为 |
|---|---|
| 用户刷新撞上在飞请求会补跑一次 | 不再被 `job.isActive` 静默吞掉 |
| 静默刷新不会排队叠加 | 轮询不会因为排队机制变成请求风暴 |
| 指示器有最短转圈时间 | 100ms 时仍在转（本地接口 10ms 也不会一帧不画） |
| 失败后指示器收起并给出错误 | 不会卡在转圈 |

## 5. 验收

- 总览下拉 → 指示器转约 0.4s 后收起（不再「松手即消失、看起来没动」）；
- 顶栏刷新 → 图标立刻变成小转圈；
- 轮询恰好在飞时下拉 → 这一轮结束后仍会补跑一次（`Loader.lastLoadedAtMs` 前进）；
- 套餐 / 券码 / 探测 / 用量 / 任务：下拉与顶栏刷新都有可见反馈。

## 6. 一并包含（3.13.7）

- 首次打开弹「开源免费 · 请勿付费购买」提示 + 唯一发布地址（只弹一次）；
- issue #5：键盘避让改为「先问页面 `visualViewport`，再决定宿主补不补」，与 `imePadding()` 互斥；
- issue #6：`Process::pid` 反射失败时用 `/proc/self/task/<tid>/children` 兜底；
- 日志双写 `files/logs/host.log`（不再只靠 logcat 环形缓冲）。
