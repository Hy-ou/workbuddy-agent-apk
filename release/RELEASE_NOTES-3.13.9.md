# WorkBuddy 3.13.9

修 issue #9 暴露的三个缺陷：**上游 401 的整篇 HTML 直接上屏**、**回包异常时报假成功**、
**「执行中」卡住且一个账号冻结整屏**。并订正一条关键归因：报告附的日志不是本 App 的。

---

## 1. 先把归因说清楚

报告正文写的是 `com.tencent.workbuddy.app 2.12.1`，附的日志是 `Dio CookieJar` / `xlog` /
`[WeComSessionKey]` / `copilot.tencent.com`——这是另一个 **Flutter** 包的技术栈；
而截图文件名是 `com.workbuddy2api.panel`。本仓库没有 token / refreshToken / `AuthRestore` 任何一行，
`Session` 只有 `serverUrl + apiKey`，不存在「冷启动误判登录过期、清空登录态」这条路径。

那条 401 的真实含义是：**网关的 API Key 鉴权是通的**（否则提示会是「API Key 无效或已变更」），
是**该账号的凭证在上游（WorkBuddy / APISIX）失效** —— 需要重新授权，不是本地登录态被清空。

但截图里的三个问题确实存在，都在客户端：

| # | 现象 | 根因 |
|---|---|---|
| ① | 任务卡里是一整篇 `<html>…openresty…APISIX…` | 网关把上游响应体原样塞进 `error`，客户端原样上屏 |
| ② | 上游已 401，却可能提示「所有任务均已接受」 | `accept_all` 缺 `accepted` 字段时兜「成功」；`parseObject` 把解析失败变成 `{}` |
| ③ | 「执行中」长时间不消失；一个账号卡住，整屏按钮全灰 | busy 状态写在 `runAction` 之后（取消即丢）；`anyBusy` 是全局的 |

## 2. 改了什么

### 错误文案归一（新增 `data/WbErrors.kt`）

- 去 HTML 标签 / 解实体 / 压空白；
- 识别上游 `401` / `403` / `refresh session dead` → **「该账号登录态已失效（上游 401），请到「账号」页重新授权」**；
- 其余上游状态码 → 「上游服务返回 502，稍后重试」；
- 其它文本截断到 160 字；
- `WbApi` 的两处错误出口统一过一遍，**原始 body 仍保留在 `WbHttpException.body`**，日志排查不受影响。

### 不再假成功（新增 `ui/tasks/TaskMessages.kt`）

- `accept_all`：`accepted` 缺失 → 「服务端返回格式异常」；只有服务端明确给 0 才提示「所有任务均已接受」；
- `auto_all`：`results` 缺失 → 格式异常；`results: []` 才是「没有可自动化的任务」；
- `run_queue`：`ok=false` 且无说明 → 「启动失败」；
- `ok=false` 时优先透出服务端 `error` / `message`（同样经过归一化）；
- `parseObject` 解析失败改为抛「服务端返回了非 JSON 响应」，不再返回空对象。

### 「执行中」不再卡住，且按账号隔离

- 长动作统一 `try/finally` 收口：失败 / 超时 / 用户取消都会把行内「执行中」清掉；
- 在飞状态按账号隔离：别的账号在跑，不影响这张卡的按钮；
- 行内新增**「取消」**：`call.cancel()` 真断 socket，前端立刻回到可操作状态
  （旧实现是阻塞 `execute()`，取消根本打不断，只能等 180s 读超时）；
- 取消只停前端等待，服务端动作可能仍在执行 —— 文案里已经说明，并提示稍后刷新。

### 兜底

- `ErrorBox` 加 8 行上限：即使某个调用点没做归一化，也不会被整篇 HTML 撑爆一屏。

## 3. 验证

- 单元测试全量 **99 例通过**（新增 `WbErrorsTest` 9、`TaskMessagesTest` 11、`WbApiTest` +3）：
  - 上游 401 + 整篇 APISIX HTML → 归一为中文提示，且不含 `<`；
  - `accept_all` 返回 `200 + 非 JSON` → 抛错，不出现「所有任务均已接受」；
  - 取消在飞请求 → **72 ms** 返回（阈值 3 s；改之前必然要等满读超时）；
- `:app:assembleDebug` 构建通过；
- 真机未覆盖：本次改动是纯客户端错误处理与状态机，未在 Android 10 设备上复跑 issue #9 的复现路径。

## 4. 仍需网关侧（`workbuddy2api`，不在本仓库）

1. 上游 `401/403` 在 `list tasks` / `accept_all` / `auto_all` 入口**短路**，不再逐任务重试；
2. `error` 不再拼接上游 HTML 全文（只留状态码 + 前 200 字节，其余落 `gateway.log`）；
3. 账号维度落 `last_err` / `needs_reauth`，`overview` 暴露出来（客户端 `Account.lastErr` 已可读），
   任务卡就能直接亮「重新授权」徽标。

版本 3.13.9 / versionCode 38。
