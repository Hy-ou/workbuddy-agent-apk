package com.workbuddy2api.panel.data

import kotlinx.serialization.json.JsonObject

/**
 * 账号凭证导出的结果。
 *
 * [content] 是可直接再导入网关的凭证 JSON（单号为对象、全量为数组，含明文 token），
 * 由调用方写入用户选择的文件；[fileName] 为本地生成的保存文件名。
 */
data class ExportResult(
    val fileName: String,
    val content: String,
    val exported: Int,
    val skipped: Int,
)

/**
 * 面板数据仓库：UI 只依赖这个接口。
 *
 * 远程实现 [RemoteWbRepository] 走 HTTP；[DemoWbRepository] 提供离线演示数据。
 * 所有方法失败时抛异常（[WbHttpException] 或 [java.io.IOException]），
 * message 已是可直接展示的中文。
 */
interface WbRepository {
    /** 展示用的服务器标识，如 `127.0.0.1:7863`。 */
    val serverLabel: String

    /** 是否演示数据。 */
    val isDemo: Boolean get() = false

    suspend fun overview(): Overview
    suspend fun logs(): List<LogEntry>
    suspend fun requestMetrics(): RequestMetrics
    suspend fun requestLogs(
        limit: Int = 200,
        outcome: String? = null,
        from: Long? = null,
        to: Long? = null,
    ): RequestLogsPage
    suspend fun models(): List<ModelInfo>

    suspend fun accountTasks(uid: String): AccountTasks
    suspend fun acceptTasks(uid: String, codes: List<String>): ActionResult
    suspend fun acceptAllTasks(uid: String): JsonObject
    suspend fun claimTask(uid: String, code: String): ActionResult
    suspend fun autoTask(uid: String, code: String): ActionResult
    suspend fun autoAllTasks(uid: String): JsonObject
    suspend fun scanAll(): ScanResult
    suspend fun runQueue(concurrency: Int = 2): QueueStartResult
    suspend fun taskQueue(): QueueStatus

    suspend fun schoolVouchers(): SchoolVouchersPage
    suspend fun packages(): List<PackageAccount>
    suspend fun usage(hours: Int? = null): UsageSnapshot
    suspend fun modelProbes(): ModelProbes

    suspend fun config(): ConfigEnvelope
    suspend fun saveConfig(patch: JsonObject): ConfigSaveResult

    suspend fun loginStart(realm: String, pool: String = ""): LoginStart
    suspend fun loginPoll(state: String): LoginPoll

    /** 原账号重新登录（`POST accounts/{uid}/relogin`）；旧网关 404 时回落 `login/start`。 */
    suspend fun reloginStart(uid: String, realm: String = "cn"): LoginStart

    /** 单账号测活（`POST accounts/{uid}/liveness`）。 */
    suspend fun accountLiveness(uid: String, model: String = ""): AccountLivenessResp

    /**
     * 触发网关后台一轮只读鉴权/余额巡检（`POST auth_check`）。
     * 立即返回是否启动成功；旧网关无此路由时返回 false 而不抛错。
     */
    suspend fun triggerAuthCheck(): Boolean

    /**
     * 上传 cockpit tools 导出的账号数组 JSON，批量导入账号池。
     *
     * 与服务端 `POST /panel/api/import/cockpit` 一致：返回总数/成功/跳过数与逐条错误。
     * [proxyPool]：空 = 默认池，`"-"` = 不绑代理，其余为代理池 ID。
     */
    suspend fun importCockpit(fileName: String, content: ByteArray, proxyPool: String = ""): ImportResult

    /**
     * 导出一个账号的凭证 JSON（与网关 `auths/workbuddy-*.json` 同构，可直接放回 auths/ 目录）。
     *
     * 网关 v1.16 走 `POST /panel/api/accounts/export {"uids":[uid]}`，取回包
     * `accounts[0]` 解包后写入；旧版网关回落 `GET /panel/api/accounts/{uid}/export`。
     * **内容含 accessToken / refreshToken 明文**，只能落进用户自己选的文件，不要写日志、不要缓存。
     */
    suspend fun exportAccount(uid: String): ExportResult

    /**
     * 批量导出全部账号凭证为单个 JSON 数组（元素与单账号导出一致）。
     *
     * 网关 v1.16 先取 overview 的 UID 列表，再 `POST /panel/api/accounts/export` 批量导出，
     * 拆掉 `accounts` 包装层写成数组；旧版网关回落 `GET /panel/api/accounts/export`。
     */
    suspend fun exportAll(): ExportResult

    suspend fun accountAction(uid: String, action: AccountAction): ActionResult
    suspend fun bulkAction(action: BulkAction): ActionResult
    /** 多选账号批量操作（`POST accounts/batch`），支持 `liveness` / `revive` / `disable` / `pause` / `resume`。 */
    suspend fun batchAccountAction(action: String, uids: List<String>): ActionResult

    // ── 其他平台账号（Trae / Qoder / 商汤小浣熊 / 蚂蚁数科 MaaS / 豆包）──

    /** 平台账号列表与可选渠道（`GET /panel/api/providers`）；旧网关可能没有该路由。 */
    suspend fun providers(): ProvidersPage

    /** 导入一条平台账号凭证（`POST /panel/api/providers/import`）。 */
    suspend fun providerImport(
        target: String,
        name: String,
        credential: JsonObject,
        proxyId: String = "",
    ): ProviderImportResult

    /** 发起平台浏览器授权 / 扫码登录（`POST /panel/api/providers/login`）。 */
    suspend fun providerLogin(
        target: String,
        mode: String = "",
        deviceId: String = "",
        proxyId: String = "",
    ): ProviderLogin

    /** 检查并完成平台授权；回调为空时由网关本地回调或上游轮询判断。 */
    suspend fun providerLoginComplete(state: String, callback: String = ""): ProviderLogin

    /** 查询单个平台账号额度；`force=true` 忽略缓存。 */
    suspend fun providerQuota(id: String, force: Boolean = true): ProviderQuotaStatus

    /** 刷新并返回某个平台账号的模型目录。 */
    suspend fun providerModels(id: String, target: String): List<ProviderModel>

    /** 平台账号签到（Trae 国内 / 豆包只读查询）。 */
    suspend fun providerCheckin(id: String): ProviderCheckinResult

    /** 给平台账号绑定/改绑/解绑（proxyId=""）代理（`POST providers/batch` action=proxy）。 */
    suspend fun providerBindProxy(id: String, proxyId: String): ActionResult

    /** 移除平台账号凭证。 */
    suspend fun providerDelete(id: String): ActionResult

    // ── 代理池（`GET/POST /panel/api/proxies*`、`proxy_pools*`）──

    suspend fun proxies(): ProxiesResp
    suspend fun previewProxies(text: String, scheme: String = "http"): List<ProxyLine>
    suspend fun importProxies(
        text: String,
        scheme: String = "http",
        poolId: String = "",
        expiresAtIso: String? = null,
    ): ProxyImportResp

    /** 导出全部代理（含明文密码，每行 `url 名字`，按池分组注释）。 */
    suspend fun exportProxies(): String
    suspend fun updateProxy(
        id: String,
        name: String,
        url: String,
        poolId: String,
        expiresAtIso: String? = null,
        clearExpiry: Boolean = false,
    ): ActionResult

    suspend fun testProxy(id: String): ActionResult
    suspend fun testAllProxies(): ActionResult
    suspend fun switchProxyScheme(ids: List<String>, scheme: String): ActionResult
    suspend fun deleteProxies(ids: List<String>): ActionResult
    suspend fun deleteUnavailableProxies(): ActionResult
    suspend fun saveProxySettings(settings: ProxySettings): ProxySettings

    /** WorkBuddy 账号批量绑定代理：`pool` / `proxy` / `unbind` 三选一。 */
    suspend fun bindProxies(
        uids: List<String>,
        pool: String = "",
        proxy: String = "",
        unbind: Boolean = false,
    ): List<ProxyBindResult>

    suspend fun createProxyPool(input: ProxyPoolInput): String
    suspend fun updateProxyPool(id: String, input: ProxyPoolInput): ActionResult
    suspend fun deleteProxyPool(id: String): ActionResult
    suspend fun rebalanceProxyPool(id: String): ActionResult

    /** 释放底层连接。 */
    fun close() {}
}
