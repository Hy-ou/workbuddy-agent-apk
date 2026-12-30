package com.workbuddy2api.panel.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// 代理池模型（与网关 internal/proxies 及 /panel/api/proxies 对齐）。
// 列表返回的代理 url 密码已打码（***）；导出接口才返回明文密码。
// Go 里的 time.Time 字段在 JSON 中可能是 RFC3339 字符串或 null（*time.Time）。

@Serializable
data class ProxySettings(
    @SerialName("require_bound") val requireBound: Boolean = false,
    @SerialName("health_minutes") val healthMinutes: Int = 5,
    @SerialName("exit_minutes") val exitMinutes: Int = 60,
    @SerialName("rebind_minutes") val rebindMinutes: Int = 30,
    @SerialName("expiry_warn_days") val expiryWarnDays: Int = 3,
    @SerialName("exit_ip_urls") val exitIpUrls: List<String>? = null,
)

@Serializable
data class ProxyExit(
    val ip: String = "",
    val country: String = "",
    val region: String = "",
    val city: String = "",
    val isp: String = "",
    val source: String = "",
    @SerialName("checked_at") val checkedAt: String? = null,
    val error: String = "",
) {
    val geoText: String
        get() = listOf(country, region, city)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")
            .let { loc ->
                when {
                    loc.isNotBlank() && isp.isNotBlank() -> "$loc · $isp"
                    loc.isNotBlank() -> loc
                    else -> isp
                }
            }
}

@Serializable
data class ProxyHealth(
    val state: String = "",
    @SerialName("checked_at") val checkedAt: String? = null,
    @SerialName("latency_ms") val latencyMs: Long = 0,
    val error: String = "",
    @SerialName("down_since") val downSince: String? = null,
    val exit: ProxyExit? = null,
    @SerialName("prev_exit_ip") val prevExitIp: String = "",
    @SerialName("exit_changed_at") val exitChangedAt: String? = null,
)

@Serializable
data class ProxyPool(
    val id: String = "",
    val name: String = "",
    @SerialName("max_per_proxy") val maxPerProxy: Int = 0,
    @SerialName("default_for") val defaultFor: List<String>? = null,
    val proxies: Int = 0,
    val usable: Int = 0,
    val accounts: Int = 0,
    val waiting: Int = 0,
)

@Serializable
data class ProxyItem(
    @SerialName("platform_accounts") val platformAccounts: List<String>? = null,
    val id: String = "",
    val name: String = "",
    val url: String = "",
    val scheme: String = "",
    val host: String = "",
    val pool: String = "",
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    val health: ProxyHealth = ProxyHealth(),
    val accounts: List<String> = emptyList(),
    val full: Boolean = false,
    val over: Boolean = false,
    val usable: Boolean = false,
    val expired: Boolean = false,
    val expiring: Boolean = false,
    @SerialName("dup_exit") val dupExit: List<String>? = null,
    @SerialName("same_as_default") val sameAsDefault: Boolean = false,
    @SerialName("exit_changed") val exitChanged: Boolean = false,
)

@Serializable
data class ProxyWarnings(
    val down: Int = 0,
    val expired: Int = 0,
    val expiring: Int = 0,
    val waiting: Int = 0,
    val blocked: Int = 0,
)

@Serializable
data class ProxiesView(
    val settings: ProxySettings = ProxySettings(),
    val pools: List<ProxyPool> = emptyList(),
    val proxies: List<ProxyItem> = emptyList(),
    @SerialName("default_exit") val defaultExit: ProxyExit? = null,
    val warnings: ProxyWarnings = ProxyWarnings(),
)

/** 一个账号当前的代理绑定与出口信息（没绑也没被拦时各字段为空）。 */
@Serializable
data class ProxyAccountInfo(
    val pool: String = "",
    @SerialName("pool_name") val poolName: String = "",
    val proxy: String = "",
    @SerialName("proxy_name") val proxyName: String = "",
    val manual: Boolean = false,
    @SerialName("exit_ip") val exitIp: String = "",
    @SerialName("exit_geo") val exitGeo: String = "",
    val waiting: Boolean = false,
    val blocked: String = "",
)

@Serializable
data class ProxiesResp(
    val view: ProxiesView = ProxiesView(),
    val accounts: Map<String, ProxyAccountInfo> = emptyMap(),
)

@Serializable
data class ProxyLine(
    val no: Int = 0,
    val text: String = "",
    val name: String = "",
    val url: String = "",
    val error: String = "",
    val duplicate: String = "",
    @SerialName("duplicate_of") val duplicateOf: String = "",
) {
    val isValid: Boolean get() = error.isBlank() && duplicate.isBlank()
}

@Serializable
data class ProxyPreviewResp(val lines: List<ProxyLine>? = null)

@Serializable
data class ProxyImportResp(
    val ok: Boolean = true,
    val lines: List<ProxyLine>? = null,
    val added: List<String>? = null,
    val error: String = "",
) {
    val addedCount: Int get() = added?.size ?: 0
}

@Serializable
data class ProxyBindResult(
    val uid: String = "",
    val proxy: String = "",
    @SerialName("proxy_name") val proxyName: String = "",
    val waiting: Boolean = false,
    val error: String = "",
)

@Serializable
data class ProxyBindResp(
    val ok: Boolean = true,
    val results: List<ProxyBindResult> = emptyList(),
)

@Serializable
data class ProxyPoolCreated(val ok: Boolean = false, val id: String = "")

@Serializable
data class ProxySettingsResp(
    val ok: Boolean = false,
    val settings: ProxySettings = ProxySettings(),
)

data class ProxyPoolInput(
    val name: String,
    val maxPerProxy: Int = 0,
    val defaultCn: Boolean = false,
    val defaultGlobal: Boolean = false,
    val adoptUnbound: Boolean = false,
)

const val PROXY_POOL_NONE = "-"

fun ProxyPool.isDefaultFor(realm: String): Boolean = defaultFor?.contains(realm) == true

fun defaultProxyPoolFor(pools: List<ProxyPool>, realm: String): ProxyPool? =
    pools.firstOrNull { pool -> pool.defaultFor?.contains(if (realm == "global") "global" else "cn") == true }

fun proxyPoolChoiceLabel(value: String, pools: List<ProxyPool>): String = when {
    value == PROXY_POOL_NONE -> "不绑代理（默认线路）"
    value.isEmpty() -> {
        val names = listOf("cn" to "国内", "global" to "国际").mapNotNull { (r, label) ->
            defaultProxyPoolFor(pools, r)?.let { "$label→${it.name}" }
        }
        if (names.isEmpty()) "默认池（暂未设置）" else "默认池（${names.joinToString("，")}）"
    }
    else -> pools.firstOrNull { it.id == value }?.name ?: "已选池"
}

fun proxyPoolSummary(p: ProxyPool): String {
    val cap = if (p.maxPerProxy > 0) "每代理限 ${p.maxPerProxy} 号" else "每代理不限号"
    return "${p.proxies} 个代理（可用 ${p.usable}） · 绑 ${p.accounts} 号 · $cap" +
        if (p.waiting > 0) " · ${p.waiting} 号等代理" else ""
}

fun proxyExpiryText(p: ProxyItem): String {
    if (p.expired) return "已到期"
    val raw = p.expiresAt.orEmpty()
    if (raw.isBlank() || raw.startsWith("0001-")) return ""
    val short = com.workbuddy2api.panel.util.parseIso(raw)?.let {
        LocalDateTime.ofInstant(it, ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
    } ?: raw.take(16)
    return if (p.expiring) "快到期（$short）" else "到期 $short"
}

fun proxyStatusText(p: ProxyItem): Pair<String, String> = when {
    p.expired -> "已到期" to "expired"
    p.usable -> {
        val lat = if (p.health.latencyMs > 0) " · ${p.health.latencyMs}ms" else ""
        "可用$lat" to "ok"
    }
    p.health.state == "down" -> "不通" to "down"
    else -> "待测" to "unknown"
}

fun proxyExitLine(p: ProxyItem): String {
    val e = p.health.exit ?: return "出口 IP 未查询"
    val geo = e.geoText
    return when {
        e.ip.isBlank() && e.error.isNotBlank() -> "出口查询失败"
        geo.isNotBlank() -> "${e.ip.ifBlank { "?" }}（$geo）"
        else -> e.ip.ifBlank { "出口 IP 未查询" }
    }
}

fun proxyAccountSummary(info: ProxyAccountInfo?): String? {
    if (info == null) return null
    if (info.blocked.isNotBlank()) return "代理拦截：${info.blocked}"
    if (info.proxy.isBlank() && !info.waiting) return null
    if (info.waiting && info.proxy.isBlank()) return "等代理中（${info.poolName.ifBlank { "已选池" }}）"
    val name = info.proxyName.ifBlank { "已绑定" }
    return if (info.exitIp.isNotBlank()) "$name · ${info.exitIp}" else name
}

fun proxyBindSummary(results: List<ProxyBindResult>): String {
    if (results.isEmpty()) return "没有可绑定的账号"
    val bound = results.count { it.error.isBlank() && !it.waiting && it.proxy.isNotBlank() }
    val waiting = results.count { it.error.isBlank() && it.waiting }
    val failed = results.filter { it.error.isNotBlank() }
    return buildString {
        append("绑定完成：成功 $bound 个")
        if (waiting > 0) append("，等代理 $waiting 个")
        if (failed.isNotEmpty()) append("，失败 ${failed.size} 个（${failed.first().error.take(60)}）")
    }
}
