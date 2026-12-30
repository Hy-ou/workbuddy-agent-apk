package com.workbuddy2api.panel.data

import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * 演示模式仓库：完整走一遍 UI，但不访问网络。
 *
 * 账号动作会真实修改内存里的状态（暂停/禁用/签到/刷新余额），
 * 方便演示交互效果；重启 App 后恢复初始演示数据。
 */
class DemoWbRepository(private val delayMs: Long = 120) : WbRepository {
    override val serverLabel: String = "演示模式"
    override val isDemo: Boolean = true

    private suspend fun tick() {
        if (delayMs > 0) delay(delayMs)
    }

    private val accounts = DemoData.accounts()
    private val demoLogs = DemoData.logs().toMutableList()

    override suspend fun overview(): Overview {
        tick()
        val disabled = accounts.count { it.disabled }
        val paused = accounts.count { it.paused && !it.disabled }
        val cooling = accounts.count { it.cooling && !it.disabled && !it.paused }
        val healthy = (accounts.size - disabled - paused - cooling).coerceAtLeast(0)
        return Overview(
            version = "1.4.2-demo",
            uptimeSec = 86_412,
            authRequired = false,
            redisMode = "noop",
            stickySessions = 3,
            total = accounts.size,
            healthy = healthy,
            cooling = cooling,
            disabled = disabled,
            paused = paused,
            inFlightFull = 0,
            accounts = accounts.toList(),
            modelLocks = DemoData.modelLocks(),
        )
    }

    override suspend fun logs(): List<LogEntry> {
        tick()
        return demoLogs.toList()
    }

    override suspend fun requestMetrics(): RequestMetrics {
        tick()
        return RequestMetrics(
            startedAt = DemoData.logs().first().ts,
            completed = 501,
            inFlight = 0,
            succeeded = 401,
            failed = 100,
            successRate = 80.0,
            httpSuccessRate = 80.0,
            avgDurationMs = 4009.3,
            recent = DemoData.requestLogs(),
            archive = ArchiveInfo(enabled = true, dir = "data/request-logs", files = 1, bytes = 178_348),
        )
    }

    override suspend fun requestLogs(limit: Int, outcome: String?, from: Long?, to: Long?): RequestLogsPage {
        tick()
        val rows = DemoData.requestLogs().let { list ->
            if (outcome.isNullOrBlank()) list else list.filter { it.outcome == outcome }
        }.take(limit)
        return RequestLogsPage(entries = rows, limit = limit)
    }

    override suspend fun models(): List<ModelInfo> {
        tick()
        return DemoData.models()
    }

    override suspend fun accountTasks(uid: String): AccountTasks {
        tick()
        return AccountTasks(ok = true, tasks = DemoData.tasks())
    }

    override suspend fun acceptTasks(uid: String, codes: List<String>): ActionResult {
        tick()
        return ActionResult(ok = true, message = "已接受 ${codes.size} 个任务（演示）")
    }

    override suspend fun acceptAllTasks(uid: String): JsonObject {
        tick()
        return buildJsonObject { put("ok", true); put("accepted", 3) }
    }

    override suspend fun claimTask(uid: String, code: String): ActionResult {
        tick()
        return ActionResult(ok = true, message = "已领取奖励 +100 分 +5 能（演示）", credit = 100.0, energy = 5.0)
    }

    override suspend fun autoTask(uid: String, code: String): ActionResult {
        tick()
        return ActionResult(
            ok = true,
            message = "演示模式：已模拟完成任务",
            progressBefore = "3/5",
            progressAfter = "5/5",
            claimed = true,
            credit = 100.0,
            energy = 5.0,
        )
    }

    override suspend fun autoAllTasks(uid: String): JsonObject {
        tick()
        return buildJsonObject {
            put("ok", true)
            put("results", JsonArray(emptyList()))
        }
    }

    override suspend fun scanAll(): ScanResult {
        tick()
        val items = accounts.filter { !it.disabled }.map {
            ScanAccountItem(uid = it.uid, nickname = it.nickname, growth = DemoData.tasks().take(3))
        }
        return ScanResult(ok = true, accounts = items, pendingCount = items.size * 3)
    }

    override suspend fun runQueue(concurrency: Int): QueueStartResult {
        tick()
        return QueueStartResult(ok = true, started = false, message = "演示模式不执行真实任务队列")
    }

    override suspend fun taskQueue(): QueueStatus {
        tick()
        return QueueStatus(running = false, started = false, total = 0, seq = 0, items = emptyList())
    }

    override suspend fun schoolVouchers(): SchoolVouchersPage {
        tick()
        return DemoData.vouchers()
    }

    override suspend fun packages(): List<PackageAccount> {
        tick()
        return DemoData.packages()
    }

    override suspend fun usage(hours: Int?): UsageSnapshot {
        tick()
        return DemoData.usage()
    }

    override suspend fun modelProbes(): ModelProbes {
        tick()
        return DemoData.probes()
    }

    override suspend fun config(): ConfigEnvelope {
        tick()
        return DemoData.config()
    }

    override suspend fun saveConfig(patch: JsonObject): ConfigSaveResult {
        tick()
        return DemoData.configPatchResult()
    }

    override suspend fun loginStart(realm: String, pool: String): LoginStart {
        tick()
        return LoginStart(ok = true, url = "https://example.com/demo-login", state = "demo-state", realm = realm)
    }

    override suspend fun reloginStart(uid: String, realm: String): LoginStart {
        tick()
        return LoginStart(ok = true, url = "https://example.com/demo-relogin", state = "demo-relogin-$uid", realm = realm)
    }

    override suspend fun accountLiveness(uid: String, model: String): AccountLivenessResp {
        tick()
        val a = accounts.firstOrNull { it.uid == uid }
        val dead = a?.let { AccountAuth.needsRelogin(it) } == true
        return AccountLivenessResp(
            result = LivenessInfo(
                at = java.time.OffsetDateTime.now().toString(),
                ok = !dead,
                model = model.ifBlank { "demo-model" },
                status = if (dead) 401 else 200,
                error = if (dead) "upstream client (http 401)" else "",
            ),
            reply = if (dead) "" else "ok",
        )
    }

    override suspend fun triggerAuthCheck(): Boolean {
        tick()
        return true
    }

    override suspend fun loginPoll(state: String): LoginPoll {
        tick()
        if (state.startsWith("demo-relogin-")) {
            val uid = state.removePrefix("demo-relogin-")
            val idx = accounts.indexOfFirst { it.uid == uid }
            if (idx >= 0) {
                accounts[idx] = accounts[idx].copy(
                    disabled = false, disabledReason = "", authInvalid = false, authError = "",
                    cooling = false, coolKind = "", coolRemainingSec = 0, reason = "", sessionRevoked = null,
                )
            }
            return LoginPoll(
                ok = true, done = true, uid = uid, nickname = "已重登账号（演示）",
                realm = accounts.getOrNull(idx)?.realm ?: "cn", credits = 500.0, creditsTotal = 500.0,
            )
        }
        return LoginPoll(
            ok = true, done = true, uid = "demo-new-account", nickname = "新账号（演示）",
            realm = "cn", credits = 500.0, creditsTotal = 500.0, checkinMessage = "签到成功 +100",
        )
    }

    override suspend fun importCockpit(fileName: String, content: ByteArray, proxyPool: String): ImportResult {
        tick()
        if (content.isEmpty()) return ImportResult(ok = false, error = "文件为空（演示）")
        return ImportResult(
            ok = true,
            total = 3,
            imported = 2,
            skipped = 1,
            errors = listOf("missing required fields (id=demo-3)"),
        )
    }

    override suspend fun exportAccount(uid: String): ExportResult {
        tick()
        val a = accounts.firstOrNull { it.uid == uid }
            ?: return ExportResult("workbuddy-agent-$uid.json", "[]\n", 0, 1)
        return ExportResult(
            fileName = "workbuddy-agent-$uid.json",
            content = demoExportJson(listOf(a)),
            exported = 1,
            skipped = 0,
        )
    }

    override suspend fun exportAll(): ExportResult {
        tick()
        return ExportResult(
            fileName = "workbuddy-agent-accounts-demo.json",
            content = demoExportJson(accounts),
            exported = accounts.size,
            skipped = 0,
        )
    }

    /** 演示导出体：只保留形状（嵌套 auth/account），token 是占位串，不参与任何真实鉴权。 */
    private fun demoExportJson(list: List<Account>): String {
        val docs = list.map { a ->
            buildJsonObject {
                putJsonObject("auth") {
                    put("accessToken", "demo-access-${a.uid}")
                    put("refreshToken", "demo-refresh-${a.uid}")
                    put("expiresAt", 0)
                    put("domain", "")
                    put("realm", a.realm)
                }
                putJsonObject("account") {
                    put("uid", a.uid)
                    put("enterpriseId", "")
                    put("nickname", a.nickname)
                }
            }
        }
        return JsonArray(docs).toString()
    }

    override suspend fun accountAction(uid: String, action: AccountAction): ActionResult {
        tick()
        val index = accounts.indexOfFirst { it.uid == uid }
        if (index < 0) return ActionResult(ok = false, error = "账号不存在（演示）")
        when (action) {
            AccountAction.REVIVE -> accounts[index] = accounts[index].copy(
                disabled = false, paused = false, cooling = false, coolKind = "",
                coolRemainingSec = 0, reason = "", until = "", breakerFails = 0,
                disabledReason = "", authInvalid = false, authError = "",
            )
            AccountAction.DISABLE -> accounts[index] = accounts[index].copy(
                disabled = true, reason = "manual disable (panel)", disabledReason = "manual disable (panel)",
            )
            AccountAction.PAUSE -> accounts[index] = accounts[index].copy(paused = true)
            AccountAction.RESUME -> accounts[index] = accounts[index].copy(paused = false)
            AccountAction.BALANCE -> {
                val a = accounts[index]
                val credits = if (a.creditsTotal > 0) minOf(a.creditsTotal, a.credits + 10) else a.credits + 10
                accounts[index] = a.copy(credits = credits)
            }
            AccountAction.CHECKIN -> accounts[index] = accounts[index].copy(checkinDone = true)
            AccountAction.REMOVE -> accounts.removeAt(index)
        }
        demoLogs += LogEntry(ts = java.time.OffsetDateTime.now().toString(), ch = "task", text = "${action.label} uid=$uid（演示）")
        val message = when (action) {
            AccountAction.CHECKIN -> "签到成功（演示）"
            AccountAction.BALANCE -> "余额已刷新（演示）"
            AccountAction.REMOVE -> "账号已移除（演示）"
            AccountAction.REVIVE -> "已解冻（演示）"
            else -> "${action.label}成功（演示）"
        }
        return ActionResult(ok = true, message = message)
    }

    override suspend fun bulkAction(action: BulkAction): ActionResult {
        delay(if (action.async) 300 else 1200)
        demoLogs += LogEntry(
            ts = java.time.OffsetDateTime.now().toString(),
            ch = "task",
            text = "${action.label} 已开始（演示）",
        )
        return ActionResult(ok = true, started = action.async, message = "${action.label}已开始（演示）")
    }

    override suspend fun batchAccountAction(action: String, uids: List<String>): ActionResult {
        tick()
        return ActionResult(ok = true, started = true, total = uids.size, message = "已对 ${uids.size} 个账号执行 $action（演示）")
    }

    override suspend fun providers(): ProvidersPage {
        tick()
        return ProvidersPage(targets = PROVIDER_TARGETS.map { it.id })
    }

    override suspend fun providerImport(
        target: String,
        name: String,
        credential: JsonObject,
        proxyId: String,
    ): ProviderImportResult {
        tick()
        throw UnsupportedOperationException("演示模式不连接网关，无法导入平台账号")
    }

    override suspend fun providerLogin(
        target: String,
        mode: String,
        deviceId: String,
        proxyId: String,
    ): ProviderLogin {
        tick()
        throw UnsupportedOperationException("演示模式不连接网关，无法发起平台授权")
    }

    override suspend fun providerLoginComplete(state: String, callback: String): ProviderLogin {
        tick()
        throw UnsupportedOperationException("演示模式不连接网关，无法完成平台授权")
    }

    override suspend fun providerQuota(id: String, force: Boolean): ProviderQuotaStatus {
        tick()
        throw UnsupportedOperationException("演示模式不连接网关")
    }

    override suspend fun providerModels(id: String, target: String): List<ProviderModel> {
        tick()
        return emptyList()
    }

    override suspend fun providerCheckin(id: String): ProviderCheckinResult {
        tick()
        throw UnsupportedOperationException("演示模式不连接网关")
    }

    override suspend fun providerDelete(id: String): ActionResult {
        tick()
        throw UnsupportedOperationException("演示模式不连接网关")
    }

    override suspend fun providerBindProxy(id: String, proxyId: String): ActionResult {
        tick()
        throw UnsupportedOperationException("演示模式不连接网关")
    }

    private val demoPools = mutableListOf(
        ProxyPool(id = "demo-pool-cn", name = "国内常用", maxPerProxy = 3, defaultFor = listOf("cn"), proxies = 2, usable = 2, accounts = 2),
    )
    private val demoProxies = mutableListOf(
        ProxyItem(
            id = "demo-px-1", name = "香港节点01", url = "socks5://user:***@203.0.113.10:1080",
            scheme = "socks5", host = "203.0.113.10:1080", pool = "demo-pool-cn",
            health = ProxyHealth(state = "ok", latencyMs = 48, exit = ProxyExit(ip = "203.0.113.10", country = "中国香港", isp = "HKBN")),
            accounts = listOf("90985b0b-8960-4a1e-9801-7864eaf91d86"), usable = true,
        ),
        ProxyItem(
            id = "demo-px-2", name = "新加坡节点02", url = "http://user:***@203.0.113.11:8080",
            scheme = "http", host = "203.0.113.11:8080", pool = "demo-pool-cn",
            health = ProxyHealth(state = "ok", latencyMs = 86, exit = ProxyExit(ip = "203.0.113.11", country = "新加坡")),
            accounts = listOf("ba84e00b-c2c7-40f4-9551-3ee2ffa86bb6"), usable = true,
        ),
    )
    private val demoBindings = mutableMapOf(
        "90985b0b-8960-4a1e-9801-7864eaf91d86" to ProxyAccountInfo(
            pool = "demo-pool-cn", poolName = "国内常用", proxy = "demo-px-1", proxyName = "香港节点01",
            exitIp = "203.0.113.10", exitGeo = "中国香港",
        ),
        "ba84e00b-c2c7-40f4-9551-3ee2ffa86bb6" to ProxyAccountInfo(
            pool = "demo-pool-cn", poolName = "国内常用", proxy = "demo-px-2", proxyName = "新加坡节点02",
            exitIp = "203.0.113.11", exitGeo = "新加坡",
        ),
    )

    override suspend fun proxies(): ProxiesResp {
        tick()
        val pools = demoPools.map { p ->
            val inPool = demoProxies.filter { it.pool == p.id }
            p.copy(proxies = inPool.size, usable = inPool.count { it.usable })
        }
        return ProxiesResp(
            view = ProxiesView(pools = pools, proxies = demoProxies.toList(), defaultExit = ProxyExit(ip = "198.51.100.8", country = "本地直连")),
            accounts = demoBindings.toMap(),
        )
    }

    override suspend fun previewProxies(text: String, scheme: String): List<ProxyLine> {
        tick()
        return text.lines().mapIndexedNotNull { i, raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@mapIndexedNotNull null
            val valid = line.contains(":") && (line.contains("@") || line.split(":").size >= 2)
            ProxyLine(
                no = i + 1, text = line, url = line, error = if (valid) "" else "无法识别代理格式",
            )
        }
    }

    override suspend fun importProxies(text: String, scheme: String, poolId: String, expiresAtIso: String?): ProxyImportResp {
        tick()
        val lines = previewProxies(text, scheme)
        val added = mutableListOf<String>()
        lines.filter { it.isValid }.forEachIndexed { idx, line ->
            val id = "demo-px-${System.nanoTime()}-$idx"
            added += id
            demoProxies += ProxyItem(
                id = id, name = line.name.ifBlank { line.url }, url = line.url, scheme = scheme,
                pool = poolId, usable = true, health = ProxyHealth(state = "ok"),
            )
        }
        return ProxyImportResp(ok = true, lines = lines, added = added)
    }

    override suspend fun exportProxies(): String {
        tick()
        return demoProxies.joinToString("\n") { "${it.url} ${it.name}" }
    }

    override suspend fun updateProxy(id: String, name: String, url: String, poolId: String, expiresAtIso: String?, clearExpiry: Boolean): ActionResult {
        tick()
        val idx = demoProxies.indexOfFirst { it.id == id }
        if (idx < 0) return ActionResult(ok = false, error = "代理不存在")
        demoProxies[idx] = demoProxies[idx].copy(name = name, url = url.ifBlank { demoProxies[idx].url }, pool = poolId)
        return ActionResult(ok = true)
    }

    override suspend fun testProxy(id: String): ActionResult {
        tick()
        return ActionResult(ok = demoProxies.any { it.id == id })
    }

    override suspend fun testAllProxies(): ActionResult {
        tick()
        return ActionResult(ok = true, total = demoProxies.size)
    }

    override suspend fun switchProxyScheme(ids: List<String>, scheme: String): ActionResult {
        tick()
        return ActionResult(ok = true, message = "已切换 ${ids.size} 个代理协议（演示）")
    }

    override suspend fun deleteProxies(ids: List<String>): ActionResult {
        tick()
        demoProxies.removeAll { it.id in ids }
        return ActionResult(ok = true, deleted = ids.size)
    }

    override suspend fun deleteUnavailableProxies(): ActionResult {
        tick()
        val before = demoProxies.size
        demoProxies.removeAll { !it.usable }
        return ActionResult(ok = true, deleted = before - demoProxies.size)
    }

    override suspend fun saveProxySettings(settings: ProxySettings): ProxySettings {
        tick()
        return settings
    }

    override suspend fun bindProxies(uids: List<String>, pool: String, proxy: String, unbind: Boolean): List<ProxyBindResult> {
        tick()
        return uids.map { uid ->
            if (unbind || (pool.isBlank() && proxy.isBlank())) {
                demoBindings.remove(uid)
                ProxyBindResult(uid = uid)
            } else {
                val targetProxy = proxy.ifBlank { demoProxies.firstOrNull { it.pool == pool && it.usable }?.id.orEmpty() }
                val px = demoProxies.firstOrNull { it.id == targetProxy }
                val info = ProxyAccountInfo(
                    pool = px?.pool ?: pool, poolName = demoPools.firstOrNull { it.id == (px?.pool ?: pool) }?.name.orEmpty(),
                    proxy = targetProxy, proxyName = px?.name.orEmpty(), manual = proxy.isNotBlank(),
                    exitIp = px?.health?.exit?.ip.orEmpty(), waiting = targetProxy.isBlank(),
                )
                demoBindings[uid] = info
                ProxyBindResult(uid = uid, proxy = targetProxy, proxyName = info.proxyName, waiting = info.waiting)
            }
        }
    }

    override suspend fun createProxyPool(input: ProxyPoolInput): String {
        tick()
        val id = "demo-pool-${demoPools.size + 1}"
        demoPools += ProxyPool(
            id = id, name = input.name, maxPerProxy = input.maxPerProxy,
            defaultFor = buildList {
                if (input.defaultCn) add("cn")
                if (input.defaultGlobal) add("global")
            },
        )
        return id
    }

    override suspend fun updateProxyPool(id: String, input: ProxyPoolInput): ActionResult {
        tick()
        val idx = demoPools.indexOfFirst { it.id == id }
        if (idx < 0) return ActionResult(ok = false, error = "池不存在")
        demoPools[idx] = demoPools[idx].copy(
            name = input.name, maxPerProxy = input.maxPerProxy,
            defaultFor = buildList {
                if (input.defaultCn) add("cn")
                if (input.defaultGlobal) add("global")
            },
        )
        return ActionResult(ok = true)
    }

    override suspend fun deleteProxyPool(id: String): ActionResult {
        tick()
        demoPools.removeAll { it.id == id }
        return ActionResult(ok = true)
    }

    override suspend fun rebalanceProxyPool(id: String): ActionResult {
        tick()
        return ActionResult(ok = true, moved = 0)
    }
}
