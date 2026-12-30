package com.workbuddy2api.panel.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.URLEncoder

/** 通过 HTTP 访问面板 API 的仓库实现。 */
class RemoteWbRepository(serverUrl: String, apiKey: String) : WbRepository {
    private val api = WbApi(serverUrl, apiKey)

    override val serverLabel: String =
        normalizeServerUrl(serverUrl).removePrefix("https://").removePrefix("http://")

    private suspend inline fun <reified T> getJson(path: String, timeout: Long = 60): T =
        WbJson.decodeFromString(api.get(path, timeout))

    private suspend inline fun <reified T> postJson(path: String, body: String? = null, timeout: Long = 60): T =
        WbJson.decodeFromString(api.post(path, body, timeout))

    override suspend fun overview(): Overview = getJson("overview")

    override suspend fun logs(): List<LogEntry> = getJson<LogsPage>("logs").entries

    override suspend fun requestMetrics(): RequestMetrics = getJson("request_metrics")

    override suspend fun requestLogs(limit: Int, outcome: String?, from: Long?, to: Long?): RequestLogsPage {
        val q = buildList {
            add("limit=$limit")
            outcome?.takeIf { it.isNotBlank() }?.let { add("outcome=" + enc(it)) }
            from?.let { add("from=$it") }
            to?.let { add("to=$it") }
        }.joinToString("&")
        return getJson("request_logs?$q")
    }

    override suspend fun models(): List<ModelInfo> =
        getJson<ModelsPage>("models", timeout = 120).models ?: emptyList()

    override suspend fun accountTasks(uid: String): AccountTasks =
        getJson("accounts/${enc(uid)}/tasks", timeout = 120)

    override suspend fun acceptTasks(uid: String, codes: List<String>): ActionResult {
        val body = buildJsonObject {
            put("task_codes", JsonArray(codes.map { JsonPrimitive(it) }))
        }.toString()
        return postJson("accounts/${enc(uid)}/tasks/accept", body, timeout = 120)
    }

    override suspend fun acceptAllTasks(uid: String): JsonObject =
        parseObject(api.post("accounts/${enc(uid)}/tasks/accept_all", null, 180))

    override suspend fun claimTask(uid: String, code: String): ActionResult {
        val body = buildJsonObject { put("task_code", code) }.toString()
        return postJson("accounts/${enc(uid)}/tasks/claim", body, timeout = 120)
    }

    override suspend fun autoTask(uid: String, code: String): ActionResult {
        val body = buildJsonObject { put("task_code", code) }.toString()
        return postJson("accounts/${enc(uid)}/tasks/auto", body, timeout = 300)
    }

    override suspend fun autoAllTasks(uid: String): JsonObject =
        parseObject(api.post("accounts/${enc(uid)}/tasks/auto_all", null, 330))

    override suspend fun scanAll(): ScanResult = postJson("tasks/scan_all", null, timeout = 180)

    override suspend fun runQueue(concurrency: Int): QueueStartResult {
        val body = buildJsonObject { put("concurrency", concurrency.coerceIn(1, 4)) }.toString()
        return postJson("tasks/run_queue", body, timeout = 120)
    }

    override suspend fun taskQueue(): QueueStatus = getJson("tasks/queue")

    override suspend fun schoolVouchers(): SchoolVouchersPage =
        getJson("school/vouchers", timeout = 120)

    override suspend fun packages(): List<PackageAccount> =
        getJson<PackagesPage>("packages", timeout = 180).accounts

    override suspend fun usage(hours: Int?): UsageSnapshot {
        val path = if (hours != null) "usage?hours=$hours" else "usage"
        return getJson(path)
    }

    override suspend fun modelProbes(): ModelProbes = getJson("model_probes")

    override suspend fun config(): ConfigEnvelope = getJson("config")

    override suspend fun saveConfig(patch: JsonObject): ConfigSaveResult =
        postJson("config", patch.toString(), timeout = 60)

    override suspend fun loginStart(realm: String, pool: String): LoginStart {
        val body = buildJsonObject {
            put("realm", if (realm == "global") "global" else "cn")
            if (pool.isNotBlank()) put("pool", pool)
        }.toString()
        return postJson("login/start", body, timeout = 60)
    }

    override suspend fun loginPoll(state: String): LoginPoll =
        getJson("login/poll?state=" + enc(state), timeout = 60)

    override suspend fun reloginStart(uid: String, realm: String): LoginStart =
        try {
            postJson("accounts/${enc(uid)}/relogin", "{}", timeout = 60)
        } catch (e: WbHttpException) {
            if (e.status == 404 || e.status == 405) {
                loginStart(realm = realm, pool = "")
            } else {
                throw e
            }
        }

    override suspend fun accountLiveness(uid: String, model: String): AccountLivenessResp {
        val body = buildJsonObject {
            if (model.isNotBlank()) put("model", model)
        }.toString()
        return postJson("accounts/${enc(uid)}/liveness", body, timeout = 120)
    }

    override suspend fun triggerAuthCheck(): Boolean = runCatching {
        val obj = parseObject(api.post("auth_check", "{}", timeoutSec = 30))
        (obj["started"] as? JsonPrimitive)?.booleanOrNull ?: true
    }.getOrDefault(false)

    override suspend fun importCockpit(fileName: String, content: ByteArray, proxyPool: String): ImportResult {
        val fields = if (proxyPool.isNotBlank()) mapOf("proxy_pool" to proxyPool) else emptyMap()
        return WbJson.decodeFromString(
            api.postFile("import/cockpit", fileName, content, timeoutSec = 300, extraFields = fields),
        )
    }

    override suspend fun accountAction(uid: String, action: AccountAction): ActionResult =
        postJson("accounts/${enc(uid)}/${action.path}", null, timeout = 120)

    override suspend fun bulkAction(action: BulkAction): ActionResult =
        postJson(action.path, null, timeout = if (action.async) 30 else 180)

    override suspend fun batchAccountAction(action: String, uids: List<String>): ActionResult {
        val body = buildJsonObject {
            put("action", action)
            put("uids", JsonArray(uids.map { JsonPrimitive(it) }))
        }.toString()
        val root = parseObject(api.post("accounts/batch", body, timeoutSec = 60))
        val failed = (root["failed"] as? JsonArray)?.size ?: 0
        val started = (root["started"] as? JsonPrimitive)?.booleanOrNull ?: false
        val total = (root["total"] as? JsonPrimitive)?.let { (it as? JsonPrimitive)?.contentOrNull?.toIntOrNull() } ?: uids.size
        return ActionResult(
            ok = failed == 0,
            started = started,
            total = total,
            message = if (action == "liveness") {
                if (started) "已开始后台测活 $total 个账号" else "已提交测活请求"
            } else {
                "成功 ${uids.size - failed} 个" + (if (failed > 0) "，失败 $failed 个" else "")
            },
            error = if (failed > 0 && action != "liveness") "有 $failed 个账号操作未成功" else "",
        )
    }

    override suspend fun providers(): ProvidersPage = getJson("providers", timeout = 60)

    override suspend fun providerImport(
        target: String,
        name: String,
        credential: JsonObject,
        proxyId: String,
    ): ProviderImportResult {
        val body = buildJsonObject {
            put("target", target)
            if (name.isNotBlank()) put("name", name)
            if (proxyId.isNotBlank()) put("proxy_id", proxyId)
            put("credential", credential)
        }.toString()
        return postJson("providers/import", body, timeout = 90)
    }

    override suspend fun providerLogin(
        target: String,
        mode: String,
        deviceId: String,
        proxyId: String,
    ): ProviderLogin {
        val body = buildJsonObject {
            put("target", target)
            if (mode.isNotBlank()) put("mode", mode)
            if (deviceId.isNotBlank()) put("device_id", deviceId)
            if (proxyId.isNotBlank()) put("proxy_id", proxyId)
        }.toString()
        return postJson("providers/login", body, timeout = 60)
    }

    override suspend fun providerLoginComplete(state: String, callback: String): ProviderLogin {
        val body = buildJsonObject {
            put("state", state)
            if (callback.isNotBlank()) put("callback", callback)
        }.toString()
        return postJson("providers/login/complete", body, timeout = 90)
    }

    override suspend fun providerQuota(id: String, force: Boolean): ProviderQuotaStatus {
        val body = buildJsonObject { put("force", force) }.toString()
        return postJson("providers/accounts/${enc(id)}/quota", body, timeout = 60)
    }

    override suspend fun providerModels(id: String, target: String): List<ProviderModel> {
        val body = buildJsonObject { put("target", target) }.toString()
        return postJson<ProviderModelsPage>("providers/accounts/${enc(id)}/models", body, timeout = 90).models
    }

    override suspend fun providerCheckin(id: String): ProviderCheckinResult =
        postJson("providers/accounts/${enc(id)}/checkin", "{}", timeout = 60)

    override suspend fun providerBindProxy(id: String, proxyId: String): ActionResult {
        val body = buildJsonObject {
            put("ids", JsonArray(listOf(JsonPrimitive(id))))
            put("action", "proxy")
            put("proxy_id", proxyId)
        }.toString()
        val root = parseObject(api.post("providers/batch", body, timeoutSec = 60))
        val failed = (root["failed"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
        val firstErr = failed.firstNotNullOfOrNull { (it["error"] as? JsonPrimitive)?.contentOrNull }.orEmpty()
        return ActionResult(
            ok = failed.isEmpty() && firstErr.isBlank(),
            error = firstErr,
            message = if (failed.isEmpty()) "代理绑定已保存" else firstErr,
        )
    }

    override suspend fun providerDelete(id: String): ActionResult =
        postJson("providers/accounts/${enc(id)}/delete", "{}", timeout = 60)

    // ── 代理池 ────────────────────────────────────────────────────────

    override suspend fun proxies(): ProxiesResp = getJson("proxies", timeout = 30)

    override suspend fun previewProxies(text: String, scheme: String): List<ProxyLine> {
        val body = buildJsonObject {
            put("text", text)
            put("scheme", scheme)
        }.toString()
        return postJson<ProxyPreviewResp>("proxies/preview", body, timeout = 30).lines.orEmpty()
    }

    override suspend fun importProxies(
        text: String,
        scheme: String,
        poolId: String,
        expiresAtIso: String?,
    ): ProxyImportResp {
        val body = buildJsonObject {
            put("text", text)
            put("scheme", scheme)
            put("pool", poolId)
            if (!expiresAtIso.isNullOrBlank()) put("expires_at", expiresAtIso)
        }.toString()
        return postJson("proxies/import", body, timeout = 60)
    }

    override suspend fun exportProxies(): String =
        api.getRaw("proxies/export", timeoutSec = 30).body

    override suspend fun updateProxy(
        id: String,
        name: String,
        url: String,
        poolId: String,
        expiresAtIso: String?,
        clearExpiry: Boolean,
    ): ActionResult {
        val body = buildJsonObject {
            put("name", name)
            put("url", url)
            put("pool", poolId)
            if (expiresAtIso != null) put("expires_at", expiresAtIso)
            put("clear_expiry", clearExpiry)
        }.toString()
        return postJson("proxies/${enc(id)}", body, timeout = 60)
    }

    override suspend fun testProxy(id: String): ActionResult =
        postJson("proxies/${enc(id)}/test", "{}", timeout = 50)

    override suspend fun testAllProxies(): ActionResult =
        postJson("proxies/test_all", "{}", timeout = 30)

    override suspend fun switchProxyScheme(ids: List<String>, scheme: String): ActionResult {
        val body = buildJsonObject {
            put("ids", JsonArray(ids.map { JsonPrimitive(it) }))
            put("scheme", scheme)
        }.toString()
        val root = parseObject(api.post("proxies/scheme", body, timeoutSec = 60))
        val updated = (root["updated"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
        val skipped = (root["skipped"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0
        return ActionResult(ok = true, message = "已切换 $updated 个代理为 $scheme" + (if (skipped > 0) "，跳过 $skipped 个" else ""))
    }

    override suspend fun deleteProxies(ids: List<String>): ActionResult {
        val body = buildJsonObject {
            put("ids", JsonArray(ids.map { JsonPrimitive(it) }))
        }.toString()
        return postJson("proxies/delete", body, timeout = 60)
    }

    override suspend fun deleteUnavailableProxies(): ActionResult =
        postJson("proxies/delete_unavailable", "{}", timeout = 60)

    override suspend fun saveProxySettings(settings: ProxySettings): ProxySettings {
        val body = buildJsonObject {
            put("require_bound", settings.requireBound)
            put("health_minutes", settings.healthMinutes)
            put("exit_minutes", settings.exitMinutes)
            put("rebind_minutes", settings.rebindMinutes)
            put("expiry_warn_days", settings.expiryWarnDays)
            settings.exitIpUrls?.let { urls ->
                put("exit_ip_urls", JsonArray(urls.filter { it.isNotBlank() }.map { JsonPrimitive(it) }))
            }
        }.toString()
        return postJson<ProxySettingsResp>("proxies/settings", body, timeout = 30).settings
    }

    override suspend fun bindProxies(
        uids: List<String>,
        pool: String,
        proxy: String,
        unbind: Boolean,
    ): List<ProxyBindResult> {
        val body = buildJsonObject {
            put("uids", JsonArray(uids.map { JsonPrimitive(it) }))
            when {
                unbind -> put("unbind", true)
                proxy.isNotBlank() -> put("proxy", proxy)
                pool.isNotBlank() -> put("pool", pool)
            }
        }.toString()
        return postJson<ProxyBindResp>("proxies/bind", body, timeout = 60).results
    }

    private fun proxyPoolBody(input: ProxyPoolInput): String = buildJsonObject {
        put("name", input.name)
        put("max_per_proxy", input.maxPerProxy)
        put("default_cn", input.defaultCn)
        put("default_global", input.defaultGlobal)
        put("adopt_unbound", input.adoptUnbound)
    }.toString()

    override suspend fun createProxyPool(input: ProxyPoolInput): String =
        postJson<ProxyPoolCreated>("proxy_pools", proxyPoolBody(input), timeout = 30).id

    override suspend fun updateProxyPool(id: String, input: ProxyPoolInput): ActionResult =
        postJson("proxy_pools/${enc(id)}", proxyPoolBody(input), timeout = 30)

    override suspend fun deleteProxyPool(id: String): ActionResult =
        postJson("proxy_pools/${enc(id)}/delete", "{}", timeout = 30)

    override suspend fun rebalanceProxyPool(id: String): ActionResult =
        postJson("proxy_pools/${enc(id)}/rebalance", "{}", timeout = 60)

    /**
     * 导出账号凭证。
     *
     * 网关 v1.16 起改为 `POST /panel/api/accounts/export {"uids":[...]}`，返回
     * `{"accounts":[凭证文档…]}`；旧版网关只有 GET 单号/全量接口。这里优先走新协议，
     * 仅当新路由不存在（404/405）时回落旧 GET，兼容远程模式连到尚未升级的服务器。
     * 对外仍把**单号导出写成单个凭证对象、全量导出写成凭证数组**，所以导出的文件可直接
     * 再导入网关，不把新版 `accounts` 包装层落到用户文件里。
     */
    override suspend fun exportAccount(uid: String): ExportResult {
        val docs = exportDocs(listOf(uid))
        val doc = docs.firstOrNull() ?: throw IOException("导出响应里没有账号凭证")
        return ExportResult(
            fileName = "workbuddy-agent-$uid.json",
            content = doc.toString(),
            exported = 1,
            skipped = 0,
        )
    }

    /** 全量导出：先取 overview 的账号 UID 列表，再按网关新协议一次请求导出。 */
    override suspend fun exportAll(): ExportResult {
        val uids = overview().accounts.map { it.uid }.filter { it.isNotBlank() }.distinct()
        if (uids.isEmpty()) {
            return ExportResult(
                fileName = "workbuddy-agent-accounts.json",
                content = "[]",
                exported = 0,
                skipped = 0,
            )
        }
        val docs = exportDocs(uids)
        return ExportResult(
            fileName = "workbuddy-agent-accounts.json",
            content = JsonArray(docs).toString(),
            exported = docs.size,
            skipped = 0,
        )
    }

    /** 调用 v1.16 的批量导出接口；路由不存在时回落旧版 GET。 */
    private suspend fun exportDocs(uids: List<String>): List<JsonElement> {
        val payload = buildJsonObject {
            put("uids", JsonArray(uids.map { JsonPrimitive(it) }))
        }.toString()
        val text = try {
            api.post("accounts/export", payload, timeoutSec = 120)
        } catch (e: WbHttpException) {
            // 新版路由缺失时旧服务端通常回 404/405 纯文本；业务性的 404（账号不在池里）
            // 仍按新协议报错，不回落。
            if ((e.status == 404 || e.status == 405) && !e.body.contains("账号不在池里")) {
                return exportDocsLegacy(uids)
            }
            throw e
        }
        val root = runCatching { WbJson.parseToJsonElement(text) as? JsonObject }.getOrNull()
            ?: throw IOException("导出响应格式异常：不是 JSON 对象")
        val docs = root["accounts"] as? JsonArray
            ?: throw IOException("导出响应格式异常：缺少 accounts")
        return docs.toList()
    }

    /** 兼容 3.15 及更早的远程网关：单号 GET 返回对象，全量 GET 返回数组。 */
    private suspend fun exportDocsLegacy(uids: List<String>): List<JsonElement> {
        val body = if (uids.size == 1) {
            api.getRaw("accounts/${enc(uids[0])}/export").body
        } else {
            api.getRaw("accounts/export").body
        }
        return when (val el = WbJson.parseToJsonElement(body)) {
            is JsonArray -> el.toList()
            is JsonObject -> listOf(el)
            else -> throw IOException("旧版网关导出响应格式异常")
        }
    }

    override fun close() = api.close()

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    /**
     * 解析 `accept_all` / `auto_all` 的回包。
     *
     * 只有「2xx + JSON 对象」才算成功：解析不了就抛 [WbHttpException]，绝不能返回空对象 ——
     * 否则上层会把 `{}` 读成「所有任务均已接受 / 没有可自动化的任务」，变成假成功
     * （issue #9：上游 401 时用户反而看到「已接受」）。
     */
    private fun parseObject(text: String): JsonObject {
        val obj = runCatching { WbJson.parseToJsonElement(text) as? JsonObject }.getOrNull()
        return obj ?: throw WbHttpException(
            status = -1,
            body = text.take(200),
            message = "服务端返回了非 JSON 响应，请稍后重试",
        )
    }

}
