package com.workbuddy2api.panel

import com.workbuddy2api.panel.data.QueueStartResult
import com.workbuddy2api.panel.ui.tasks.acceptAllMessage
import com.workbuddy2api.panel.ui.tasks.autoAllMessage
import com.workbuddy2api.panel.ui.tasks.queueStartMessage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * issue #9 的另一半：回包不可信时不能兜「成功」文案。
 *
 * 旧实现里 `accept_all` 的 `accepted` 缺失（网关把响应换成了 HTML 错误页 → 解析成空对象）
 * 会被读成「所有任务均已接受」，`auto_all` 会被读成「没有可自动化的任务」——用户看到假成功。
 */
class TaskMessagesTest {

    private fun obj(json: String): JsonObject = Json.parseToJsonElement(json).jsonObject

    @Test
    fun `accept_all 空回包不能报成功`() {
        val text = acceptAllMessage(obj("{}"))
        assertEquals("服务端返回格式异常，请重试", text)
        assertFalse(text.contains("均已接受"))
    }

    @Test
    fun `accept_all ok 为 false 时透出服务端原因`() {
        val text = acceptAllMessage(obj("""{"ok":false,"error":"list tasks: upstream client (http 401)"}"""))
        assertEquals("该账号登录态已失效（上游 401），请到「账号」页重新授权", text)
    }

    @Test
    fun `accept_all 明确 0 且无失败项才是全部已接受`() {
        assertEquals(
            "所有任务均已接受",
            acceptAllMessage(obj("""{"ok":true,"accepted":0,"failed":[]}""")),
        )
    }

    @Test
    fun `accept_all 按接受数量报`() {
        assertEquals("已接受 3 个任务", acceptAllMessage(obj("""{"accepted":3}""")))
    }

    @Test
    fun `accept_all 有失败项时给出失败数`() {
        assertEquals(
            "已接受 0 个 · 失败 1 个，可稍后重试",
            acceptAllMessage(obj("""{"accepted":0,"failed":["skill_x"]}""")),
        )
    }

    @Test
    fun `auto_all 空回包不能报没有任务`() {
        val text = autoAllMessage(obj("{}"))
        assertEquals("服务端返回格式异常，请重试", text)
        assertFalse(text.contains("没有可自动化"))
    }

    @Test
    fun `auto_all results 缺失同样报格式异常`() {
        assertEquals("服务端返回格式异常，请重试", autoAllMessage(obj("""{"ok":true}""")))
    }

    @Test
    fun `auto_all 空数组才是没有可自动化任务`() {
        assertEquals("没有可自动化的任务", autoAllMessage(obj("""{"results":[]}""")))
    }

    @Test
    fun `auto_all 汇总完成 跳过 失败`() {
        val text = autoAllMessage(
            obj(
                """{"results":[{"status":"done"},{"status":"skipped"},{"status":"error"}]}""",
            ),
        )
        assertEquals("一键完成结束：完成 1 · 跳过 1 · 失败 1", text)
    }

    @Test
    fun `run_queue 未启动且没有原因时不假装没待办`() {
        val res = QueueStartResult(ok = false, started = false)
        assertEquals("启动失败：服务端未返回原因，请稍后重试", queueStartMessage(res))
    }

    @Test
    fun `run_queue 透传服务端说明`() {
        val res = QueueStartResult(ok = true, started = false, message = "全部账号没有待办任务")
        assertEquals("全部账号没有待办任务", queueStartMessage(res))
    }
}
