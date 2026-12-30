package com.workbuddy2api.panel.data

/**
 * 错误文案归一化：把网关 / 上游返回的原始错误变成能直接上屏的一句中文。
 *
 * 背景（issue #9）：账号在上游失效时，网关会把上游的响应体原样塞进 `error` 字段，
 * 客户端拿到的是
 * `list tasks: upstream client (http 401): <html><head><title>401 Authorization Required</title>…openresty…APISIX`。
 * 这类文本会把整张卡片的错误态撑爆，而且完全没告诉用户「该怎么做」。这里做三件事：
 *
 * 1. 去掉 HTML 标签、解常用实体、压空白（上游错误页往往是整篇 HTML）；
 * 2. 识别上游 401/403 与 `refresh session dead` → 统一提示「该账号登录态已失效，请重新授权」；
 * 3. 其余文本截断到 [MAX_LEN] 个字符，避免长文本铺满屏幕。
 *
 * 原始响应体仍然保存在 [WbHttpException.body] 里，日志与排查不受影响。
 */
object WbErrors {

    /** 上屏长度上限：大约 4–6 行，再长就没有信息量了。 */
    const val MAX_LEN = 160

    /** 上游错误页的标签（openresty / APISIX 默认页、代理的 502 页等）。 */
    private val TAG_RE = Regex("<[^>]{1,300}>")

    /** 空白（含 &nbsp; 解出来的 U+00A0）。 */
    private val WS_RE = Regex("[\\s\\u00A0]+")

    /** 网关对上游调用的包裹格式：`… upstream client (http 401): …`。 */
    private val UPSTREAM_RE = Regex("upstream client \\(http (\\d{3})\\)", RegexOption.IGNORE_CASE)

    /** 其它能确定是「账号凭证失效」的措辞。 */
    private val AUTH_RE = Regex(
        "refresh session dead|401 Authorization Required|account_auth_invalid|" +
            "offline user session not found|refresh token revoked|session_revoked",
        RegexOption.IGNORE_CASE,
    )

    private val ENTITIES = listOf(
        "&nbsp;" to " ",
        "&amp;" to "&",
        "&lt;" to "<",
        "&gt;" to ">",
        "&quot;" to "\"",
        "&#39;" to "'",
    )

    /** 这条错误是不是「账号登录态失效，需要重新授权」。 */
    fun isAccountAuthExpired(raw: String): Boolean {
        val code = upstreamStatus(raw)
        return code == "401" || code == "403" || AUTH_RE.containsMatchIn(raw)
    }

    /** 取上游状态码（`upstream client (http 401)` → `401`），取不到给 null。 */
    fun upstreamStatus(raw: String): String? = UPSTREAM_RE.find(raw)?.groupValues?.get(1)

    /**
     * 归一化错误文案。规则见类注释；纯文本且不含上游状态码时原样返回（只做去标签与压空白），
     * 这样既有的中文提示不会被改写。
     */
    fun humanize(raw: String): String {
        val upstream = upstreamStatus(raw)
        val plain = plainText(raw)
        return when {
            upstream == "401" || upstream == "403" || AUTH_RE.containsMatchIn(raw) ->
                "该账号登录态已失效（上游 ${upstream ?: "401"}），请到「账号」页重新授权"
            upstream != null -> "上游服务返回 $upstream，稍后重试"
            plain.isBlank() -> "请求失败，请重试"
            plain.length > MAX_LEN -> plain.take(MAX_LEN).trimEnd() + "…"
            else -> plain
        }
    }

    /** 去标签 / 解实体 / 压空白，只保留可读文本。 */
    fun plainText(raw: String): String {
        var s = raw.replace(TAG_RE, " ")
        ENTITIES.forEach { (entity, value) -> s = s.replace(entity, value) }
        return s.replace(WS_RE, " ").trim()
    }
}
