package com.workbuddy2api.panel

import com.workbuddy2api.panel.data.WbErrors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * issue #9 回归锁：上游 401 时网关会把整篇 openresty / APISIX 错误页塞进 `error` 字段，
 * 归一化之后必须是一句能照做的中文，而不是让人看不懂的 HTML。
 */
class WbErrorsTest {

    private val apisixHtml = """
        list tasks: upstream client (http 401): <html>
        <head><title>401 Authorization Required</title></head>
        <body>
        <center><h1>401 Authorization Required</h1></center>
        <hr><center>openresty</center>
        <p><em>Powered by <a href="https://apisix.apache.org/">APISIX</a>.</em></p>
        </body>
        </html>
    """.trimIndent()

    @Test
    fun `上游 401 归一为重新授权提示`() {
        val text = WbErrors.humanize(apisixHtml)
        assertEquals("该账号登录态已失效（上游 401），请到「账号」页重新授权", text)
        assertTrue(WbErrors.isAccountAuthExpired(apisixHtml))
    }

    @Test
    fun `归一后不再含 HTML 标签`() {
        val text = WbErrors.humanize(apisixHtml)
        assertFalse(text.contains("<"))
        assertFalse(text.contains("openresty"))
    }

    @Test
    fun `refresh session dead 同样判为登录态失效`() {
        val raw = "list tasks: refresh session dead"
        assertTrue(WbErrors.isAccountAuthExpired(raw))
        assertEquals("该账号登录态已失效（上游 401），请到「账号」页重新授权", WbErrors.humanize(raw))
    }

    @Test
    fun `上游 5xx 给状态码而不是整页 HTML`() {
        val text = WbErrors.humanize("list tasks: upstream client (http 502): <html><body>Bad Gateway</body></html>")
        assertEquals("上游服务返回 502，稍后重试", text)
    }

    @Test
    fun `上游 429 不算登录态失效`() {
        val raw = "list tasks: upstream client (http 429): rate limited by upstream"
        assertFalse(WbErrors.isAccountAuthExpired(raw))
        assertEquals("上游服务返回 429，稍后重试", WbErrors.humanize(raw))
    }

    @Test
    fun `普通中文提示原样保留`() {
        assertEquals("user resource: boom", WbErrors.humanize("user resource: boom"))
        assertEquals("该账号已有任务动作在执行中，请稍后再试", WbErrors.humanize("该账号已有任务动作在执行中，请稍后再试"))
    }

    @Test
    fun `纯 HTML 错误页只留可读文本`() {
        assertEquals("Bad & Gateway", WbErrors.humanize("<html>\n<body>\nBad &amp; Gateway\n</body>\n</html>"))
    }

    @Test
    fun `超长文本截断到上限`() {
        val text = WbErrors.humanize("错".repeat(400))
        assertEquals(WbErrors.MAX_LEN + 1, text.length)
        assertTrue(text.endsWith("…"))
    }

    @Test
    fun `空白错误给兜底文案`() {
        assertEquals("请求失败，请重试", WbErrors.humanize("  \n\t "))
    }
}
