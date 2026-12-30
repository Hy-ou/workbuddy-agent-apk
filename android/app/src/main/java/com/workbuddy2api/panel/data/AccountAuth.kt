package com.workbuddy2api.panel.data

/**
 * 账号「登录态失效 / 需要重新授权」的统一判定。
 *
 * 兼容三代数据来源：
 * 1. 新版内置网关显式字段：`auth_invalid`、`auth_error`、`cool_kind == "auth"`、
 *    `session_revoked`、`session_dead_fails`；
 * 2. 网关原有禁用语义：`disabled_reason` 为 `12153 session dead` / `refresh session dead`，
 *    或 `session_revoked` 探测确认吊销；
 * 3. 远程旧版网关只把上游 401 写进 `reason` / `last_liveness.error` / 任务错误文本的场景。
 */
object AccountAuth {
    const val MANUAL_DISABLE_REASON: String = "manual disable (panel)"

    /** 展示给用户的固定状态文案。 */
    const val RELOGIN_LABEL: String = "需重新登录"
    const val SUSPECT_LABEL: String = "鉴权异常"

    private val DEAD_REASON_RE = Regex(
        "12153|refresh session dead|offline user session not found|session_revoked|" +
            "refresh token revoked|invalid_grant|refresh token is empty|re-login required|" +
            "登录态已失效|登录态失效|需要重新登录|重新授权",
        RegexOption.IGNORE_CASE,
    )

    /** 上游鉴权失败信号（比 WbErrors 多覆盖 /v3/config status 401、status 401、invalid_grant 等格式）。 */
    fun isAuthErrorText(raw: String): Boolean {
        if (raw.isBlank()) return false
        if (WbErrors.isAccountAuthExpired(raw)) return true
        if (DEAD_REASON_RE.containsMatchIn(raw)) return true
        val lower = raw.lowercase()
        if (Regex("""\b(status|http|code)[\s:=_-]*401\b""").containsMatchIn(lower)) return true
        if (Regex("""\b401\b""").containsMatchIn(lower) &&
            (lower.contains("unauthorized") || lower.contains("unauthor") || lower.contains("token") ||
                lower.contains("auth") || lower.contains("session") || lower.contains("鉴权"))
        ) {
            return true
        }
        return false
    }

    /** 禁用原因是否属于「会话/登录态失效」，而不是人工禁用或上游 11140 风控封禁。 */
    fun isSessionDeadReason(reason: String): Boolean {
        val r = reason.trim()
        if (r.isEmpty() || r == MANUAL_DISABLE_REASON) return false
        return r == "12153 session dead" || r == "refresh session dead" || DEAD_REASON_RE.containsMatchIn(r)
    }

    /** 这个账号是否需要引导用户「重新登录 / 重新授权」。 */
    fun needsRelogin(account: Account): Boolean {
        // 1. 网关显式认证失效标记
        if (account.authInvalid) return true
        // 2. 服务端确认会话已吊销（即使号池还没把它标 disabled）
        if (account.sessionRevoked != null) return true
        // 3. 人工禁用不是登录态问题
        if (account.disabled && account.disabledReason.trim() == MANUAL_DISABLE_REASON) return false
        // 4. 已禁用且禁用原因是会话失效
        if (account.disabled) {
            if (isSessionDeadReason(account.disabledReason) || isSessionDeadReason(account.reason)) return true
            if (isAuthErrorText(account.authError)) return true
            return false
        }
        // 5. 未禁用但当前处于鉴权冷却，或 reason 明确为会话失效
        if (account.coolKind.trim().equals("auth", ignoreCase = true)) return true
        if (account.cooling && isSessionDeadReason(account.reason)) return true
        if (isSessionDeadReason(account.authError)) return true
        // 连续 12153（会话/RT 失效）已达 1 次即提示重新登录：RT 被吊销通常不会自愈，早提示早处理；
        // 若属于临时抖动误报，下一轮保活/刷新成功会自动把 session_dead_fails 清零，标识随之消失。
        if (account.sessionDeadFails > 0) return true
        // 6. 最近一次测活明确 401 失败，且测活时间晚于最近成功时间
        val lv = account.lastLiveness
        if (lv != null && !lv.ok && (lv.status == 401 || isAuthErrorText(lv.error))) {
            val lvAt = com.workbuddy2api.panel.util.parseIso(lv.at.orEmpty())
            val okAt = com.workbuddy2api.panel.util.parseIso(account.lastSuccess)
            if (lvAt != null && (okAt == null || lvAt.isAfter(okAt))) return true
        }
        return false
    }

    /** 是否属于「疑似鉴权异常」：未达需重登，但记录了 auth_error。 */
    fun isAuthSuspect(account: Account): Boolean =
        !needsRelogin(account) && account.authError.isNotBlank()

    /** 账号卡片/详情上的鉴权角标文案与严重度（null = 无鉴权异常）。 */
    fun badge(account: Account): Pair<String, Boolean>? = when {
        needsRelogin(account) -> RELOGIN_LABEL to true
        isAuthSuspect(account) -> SUSPECT_LABEL to false
        else -> null
    }

    /** 账号鉴权异常的可读说明（一行短句，用于卡片/详情/总览提示）。 */
    fun shortReason(account: Account): String {
        val revoked = account.sessionRevoked
        if (revoked != null) {
            val detail = revoked.title.ifBlank { revoked.content }.ifBlank { revoked.reason }
            if (detail.isNotBlank()) return detail.take(60)
            return "服务端会话已被吊销"
        }
        val raw = account.authError.ifBlank {
            when {
                account.disabled -> account.disabledReason.ifBlank { account.reason }
                account.coolKind == "auth" -> account.reason
                else -> account.reason.takeIf { isSessionDeadReason(it) }.orEmpty()
            }
        }
        return when {
            raw.isBlank() -> "上游返回 401，登录态已失效"
            WbErrors.isAccountAuthExpired(raw) || isAuthErrorText(raw) ->
                "登录态失效（401），需重新授权"
            else -> WbErrors.plainText(raw).take(60)
        }
    }

    /**
     * 重登 / 导入时的代理池选择归一：
     * - 空串 = 使用网关默认池；
     * - `"-"` = 明确不绑代理；
     * - 池 ID = 绑定指定池。
     */
    fun normalizePoolChoice(raw: String): String = raw.trim()
}
