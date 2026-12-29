package com.workbuddy2api.panel.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** 平台产品与地区（与网关 `/panel/api/providers` 的 `targets` 保持一致）。 */
data class ProviderTarget(val id: String, val label: String)

val PROVIDER_TARGETS = listOf(
    ProviderTarget("workbuddy:cn", "WorkBuddy 国内"),
    ProviderTarget("workbuddy:global", "WorkBuddy 国际"),
    ProviderTarget("traework:cn", "TraeWork 国内"),
    ProviderTarget("traecode:cn", "Trae Code 国内"),
    ProviderTarget("qoder:cn", "Qoder 国内"),
    ProviderTarget("qoder:global", "Qoder 国际"),
    ProviderTarget("raccoon:cn", "商汤小浣熊 国内"),
    ProviderTarget("maas:cn", "蚂蚁数科 MaaS"),
    ProviderTarget("doubao:cn", "豆包"),
)

fun providerTargetLabel(target: String): String =
    PROVIDER_TARGETS.firstOrNull { it.id == target }?.label ?: target

fun isWorkBuddyTarget(target: String): Boolean = target.startsWith("workbuddy:")

/** 与网关 `providers.SupportsCheckin` 一致：Trae 国内两通道与豆包支持签到状态查询。 */
fun providerSupportsCheckin(targets: List<String>): Boolean =
    targets.any { it == "traework:cn" || it == "traecode:cn" || it == "doubao:cn" }

/** 网关 `providers/login` 支持的浏览器授权渠道（MaaS 只用 API Key，豆包原生端只用 Cookie）。 */
fun providerSupportsBrowserLogin(target: String): Boolean =
    target == "traework:cn" || target == "traecode:cn" ||
        target == "qoder:cn" || target == "qoder:global" || target == "raccoon:cn"

@Serializable
data class ProvidersPage(
    val targets: List<String> = emptyList(),
    val accounts: List<ProviderAccount> = emptyList(),
)

@Serializable
data class ProviderModel(
    val id: String = "",
    val name: String = "",
    val tools: Boolean = false,
    @SerialName("context_window") val contextWindow: Long = 0,
    @SerialName("max_output_tokens") val maxOutput: Long = 0,
)

@Serializable
data class ProviderQuotaPackage(
    val name: String = "",
    val unit: String = "",
    val total: Double? = null,
    val used: Double? = null,
    val unlimited: Boolean = false,
    val hidden: Boolean = false,
    @SerialName("starts_at") val startsAt: String = "",
    @SerialName("ends_at") val endsAt: String = "",
    @SerialName("expires_at") val expiresAt: String = "",
    @SerialName("refresh_at") val refreshAt: String = "",
)

@Serializable
data class ProviderQuotaSnapshot(
    @SerialName("fetched_at") val fetchedAt: String = "",
    val unit: String = "",
    val balance: Double? = null,
    val used: Double? = null,
    val total: Double? = null,
    val exceeded: Boolean? = null,
    @SerialName("expires_at") val expiresAt: String = "",
    @SerialName("refresh_at") val refreshAt: String = "",
    val packages: List<ProviderQuotaPackage>? = null,
)

@Serializable
data class ProviderQuotaStatus(
    val snapshot: ProviderQuotaSnapshot? = null,
    @SerialName("checked_at") val checkedAt: String = "",
    val error: String = "",
)

@Serializable
data class ProviderCheckinStatus(
    @SerialName("checked_at") val checkedAt: String = "",
    val day: String = "",
    val status: String = "",
    val credits: Double? = null,
    @SerialName("extra_credits") val extraCredits: Double? = null,
    val unit: String = "",
    val message: String = "",
    @SerialName("quota_error") val quotaError: String = "",
)

@Serializable
data class ProviderLivenessResult(
    val ok: Boolean = false,
    val model: String = "",
    val status: Int = 0,
    val error: String = "",
    @SerialName("ttfb_ms") val ttfbMs: Long = 0,
    @SerialName("duration_ms") val durationMs: Long = 0,
)

@Serializable
data class RaccoonRewardStatus(
    val status: String = "",
    val points: Int = 0,
    val source: String = "",
    val message: String = "",
)

@Serializable
data class ProviderAccount(
    @SerialName("account_id") val accountId: String = "",
    val targets: List<String> = emptyList(),
    val name: String = "",
    val groups: List<String>? = null,
    val priority: Int = 0,
    val disabled: Boolean = false,
    @SerialName("manual_disabled") val manualDisabled: Boolean = false,
    val paused: Boolean = false,
    @SerialName("in_flight") val inFlight: Int = 0,
    @SerialName("cool_until") val coolUntil: String = "",
    val error: String = "",
    val models: List<ProviderModel> = emptyList(),
    val validated: Boolean = false,
    val quota: ProviderQuotaStatus? = null,
    @SerialName("last_checkin") val lastCheckin: ProviderCheckinStatus? = null,
    @SerialName("last_liveness") val lastLiveness: ProviderLivenessResult? = null,
    @SerialName("mobile_reward") val mobileReward: RaccoonRewardStatus? = null,
    @SerialName("has_console_cookie") val hasConsoleCookie: Boolean = false,
    @SerialName("console_tenant_id") val consoleTenantId: String = "",
    @SerialName("proxy_id") val proxyId: String = "",
    @SerialName("blocked_models") val blockedModels: List<String>? = null,
    @SerialName("liveness_model") val livenessModel: String = "",
    @SerialName("checkin_device_id") val checkinDeviceId: String = "",
)

@Serializable
data class ProviderLogin(
    val target: String = "",
    val mode: String = "",
    val state: String = "",
    val url: String = "",
    @SerialName("expires_at") val expiresAt: String = "",
    @SerialName("account_id") val accountId: String = "",
    val pending: Boolean = false,
    @SerialName("local_callback") val localCallback: Boolean = false,
    @SerialName("desktop_reward") val desktopReward: RaccoonRewardStatus? = null,
)

@Serializable
data class ProviderImportResult(
    @SerialName("account_id") val accountId: String = "",
)

@Serializable
data class ProviderCheckinResult(
    val ok: Boolean = false,
    val checkin: ProviderCheckinStatus? = null,
)

@Serializable
data class ProviderModelsPage(
    val models: List<ProviderModel> = emptyList(),
)

/** 一次平台账号导入请求的载荷（字段形状与 `POST /panel/api/providers/import` 一致）。 */
data class ProviderImportItem(
    val target: String,
    val name: String,
    val credential: JsonObject,
    val proxyId: String = "",
)

/**
 * 把用户粘贴的文本拆成平台账号导入项。
 *
 * 支持：
 * - 面板导出的平台账号记录（含 `target` / `credential` 字段）或数组；
 * - MaaS 每行一个 API Key（`sk-...`）批量导入；
 * - 豆包 Cookie 字符串、`{"cookie":"..."}`、dsh-xdpool 会话 JSON（数组或 `{session:{cookies}}`）；
 * - Qoder PAT 纯文本，以及 Trae / Qoder / 小浣熊的完整凭证 JSON。
 */
fun parseProviderImportItems(target: String, name: String, raw: String): List<ProviderImportItem> {
    val text = raw.trim()
    require(text.isNotEmpty()) { "请填写凭证内容" }

    if (!text.startsWith("{") && !text.startsWith("[")) {
        return when (target) {
            "maas:cn" -> {
                val keys = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
                require(keys.isNotEmpty()) { "请填写 MaaS API Key" }
                val base = name.ifBlank { "MaaS" }
                keys.mapIndexed { index, key ->
                    ProviderImportItem(
                        target = target,
                        name = if (keys.size > 1) "$base-${index + 1}" else name,
                        credential = buildJsonObject { put("api_key", key) },
                    )
                }
            }
            "doubao:cn" -> listOf(
                ProviderImportItem(
                    target = target,
                    name = name,
                    credential = buildJsonObject { put("cookie", text) },
                ),
            )
            "qoder:cn", "qoder:global" -> listOf(
                ProviderImportItem(
                    target = target,
                    name = name,
                    credential = buildJsonObject { put("pat", text) },
                ),
            )
            else -> throw IllegalArgumentException("请粘贴完整凭证 JSON")
        }
    }

    val element = runCatching { WbJson.parseToJsonElement(text) }.getOrElse {
        throw IllegalArgumentException("凭证 JSON 格式错误：${it.message}")
    }

    // 豆包会话文件常是数组（doubao-sessions.json）或 {cookies:{...}} 包装，不是逐条账号记录。
    if (target == "doubao:cn" && isDoubaoSessionDocument(element)) {
        return listOf(
            ProviderImportItem(
                target = target,
                name = name,
                credential = buildJsonObject { put("cookie", text) },
            ),
        )
    }

    // 兼容直接粘贴 `/panel/api/providers/export` 的完整响应 {"accounts":[...]}。
    val unwrapped: JsonElement = (element as? JsonObject)?.get("accounts") as? JsonArray ?: element
    val items = when (unwrapped) {
        is JsonArray -> unwrapped.toList()
        is JsonObject -> listOf(unwrapped)
        else -> throw IllegalArgumentException("凭证必须是 JSON 对象或数组")
    }
    require(items.isNotEmpty()) { "导入内容没有账号" }
    return items.mapIndexed { index, el ->
        val obj = el as? JsonObject
            ?: throw IllegalArgumentException("第 ${index + 1} 项必须是凭证对象")
        val recordCredential = obj["credential"] as? JsonObject
        if (recordCredential != null || obj.containsKey("target")) {
            val recordTarget = obj["target"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: target
            val recordName = obj["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: name
            val recordProxy = obj["proxy_id"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val credential = recordCredential ?: throw IllegalArgumentException("第 ${index + 1} 项缺少 credential")
            ProviderImportItem(recordTarget, recordName, normalizeProviderCredential(recordTarget, credential), recordProxy)
        } else {
            ProviderImportItem(target, name, normalizeProviderCredential(target, obj))
        }
    }
}

private fun isDoubaoSessionDocument(el: JsonElement): Boolean = when (el) {
    is JsonObject -> {
        // 逐条记录形如 {"cookie":"..."} / {"credential":{...},"target":"doubao:cn"}；
        // 会话包装则是 {"cookies":{...}} 或 {"session":{"cookies":{...}}}。
        el["cookies"] is JsonObject || (el["session"] as? JsonObject)?.get("cookies") is JsonObject ||
            (el["cookie"] !is JsonPrimitive && el["credential"] == null)
    }
    is JsonArray -> el.isNotEmpty() && el.all { item ->
        val obj = item as? JsonObject ?: return@all false
        obj["credential"] == null && obj["target"] == null && obj["cookie"] == null &&
            obj["sessionid"] == null && obj["session"] != null
    }
    else -> false
}

/** 把官方桌面端 `auth.json` 常见字段归一为面板标准凭证；普通凭证原样返回。 */
fun normalizeProviderCredential(target: String, raw: JsonObject): JsonObject {
    if (target != "raccoon:cn") return raw
    val out = raw.toMutableMap()
    fun text(key: String): String? = (out[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    if (out["org_code"] == null) {
        val org = text("office_identity")
        if (org != null && org != "personal") out["org_code"] = JsonPrimitive(org)
    }
    if (out["device_id"] == null) {
        (text("clientDeviceId") ?: text("client_device_id"))?.let { out["device_id"] = JsonPrimitive(it) }
    }
    if (out["os_version"] == null) {
        (text("osVersion") ?: text("os_version"))?.let { out["os_version"] = JsonPrimitive(it) }
    }
    if (out["machine_os"] == null) {
        text("os")?.let { out["machine_os"] = JsonPrimitive(it) }
    }
    if (out["machine_hostname"] == null) {
        text("deviceName")?.let { out["machine_hostname"] = JsonPrimitive(it) }
    }
    if (out["expires_at"] == null) {
        val rawExp = out["expiresAt"] as? JsonPrimitive
        val sec = when {
            rawExp == null -> null
            rawExp.isString -> rawExp.content.trim().toLongOrNull()
                ?: runCatching { java.time.Instant.parse(rawExp.content.trim()).epochSecond }.getOrNull()
            else -> rawExp.content.toDoubleOrNull()?.toLong()
        }
        if (sec != null && sec > 0) {
            out["expires_at"] = JsonPrimitive(if (sec > 1_000_000_000_000L) sec / 1000 else sec)
        }
    }
    return JsonObject(out)
}

/** 平台账号签到的简短中文摘要（与 Web 面板 `providerCheckinSummary` 对齐）。 */
fun providerCheckinSummary(status: ProviderCheckinStatus): String {
    val unit = status.unit.ifBlank { "credits" }
    val parts = buildList {
        status.credits?.takeIf { it > 0 }?.let { add("+${trimNumber(it)}") }
        status.extraCredits?.takeIf { it > 0 }?.let { add("额外 +${trimNumber(it)}") }
    }
    val reward = if (parts.isEmpty()) "" else "（${parts.joinToString("，")} $unit）"
    return when (status.status) {
        "claimed" -> "签到成功$reward"
        "already" -> "今日已签到$reward"
        "unavailable" -> status.message.ifBlank { "官方未开放每日签到" }
        else -> "签到失败：${status.message.ifBlank { "未知错误" }}"
    }
}

fun trimNumber(value: Double): String =
    if (value == value.toLong().toDouble()) value.toLong().toString() else "%.2f".format(value)
