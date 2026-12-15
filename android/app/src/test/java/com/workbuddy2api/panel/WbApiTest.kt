package com.workbuddy2api.panel

import com.workbuddy2api.panel.data.QueueStartResult
import com.workbuddy2api.panel.data.RemoteWbRepository
import com.workbuddy2api.panel.data.WbApi
import com.workbuddy2api.panel.data.WbHttpException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.ServerSocket
import kotlin.concurrent.thread

class WbApiTest {

    private lateinit var server: MockWebServer

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After fun tearDown() {
        server.shutdown()
    }

    private fun api(): WbApi = WbApi(server.url("/").toString(), "sk-test")

    @Test fun getSendsBearerAndMapsPath() = runBlocking {
        server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody("{\"ok\":true}"))
        val body = api().get("overview")
        assertEquals("{\"ok\":true}", body)
        val req = server.takeRequest()
        assertEquals("/panel/api/overview", req.path)
        assertEquals("Bearer sk-test", req.getHeader("Authorization"))
    }

    @Test fun postSendsJsonBody() = runBlocking {
        server.enqueue(MockResponse().setBody("{\"ok\":true}"))
        api().post("accounts/u1/checkin", "{}")
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("{}", req.body.readUtf8())
        assertTrue(req.getHeader("Content-Type")!!.startsWith("application/json"))
    }

    @Test fun importCockpitUploadsMultipartJsonFile() = runBlocking {
        server.enqueue(
            MockResponse().setHeader("Content-Type", "application/json")
                .setBody("{\"ok\":true,\"total\":2,\"imported\":2,\"skipped\":0,\"errors\":null}"),
        )
        val repo = RemoteWbRepository(server.url("/").toString(), "sk-test")
        val json = "[{\"uid\":\"u1\",\"access_token\":\"a\",\"refresh_token\":\"r\"}]"
        val res = repo.importCockpit("cockpit-accounts.json", json.toByteArray())

        assertTrue(res.ok)
        assertEquals(2, res.total)
        assertEquals(2, res.imported)
        assertEquals(0, res.skipped)
        assertTrue(res.errors.isEmpty())

        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/panel/api/import/cockpit", req.path)
        assertEquals("Bearer sk-test", req.getHeader("Authorization"))
        assertTrue(req.getHeader("Content-Type")!!.startsWith("multipart/form-data"))
        val body = req.body.readUtf8()
        assertTrue(body.contains("name=\"file\""))
        assertTrue(body.contains("filename=\"cockpit-accounts.json\""))
        assertTrue(body.contains("\"uid\":\"u1\""))
    }

    @Test fun importCockpitParsesSkippedErrors() = runBlocking {
        server.enqueue(
            MockResponse().setHeader("Content-Type", "application/json")
                .setBody(
                    "{\"ok\":true,\"total\":1,\"imported\":0,\"skipped\":1," +
                        "\"errors\":[\"missing required fields (id=x)\"]}",
                ),
        )
        val repo = RemoteWbRepository(server.url("/").toString(), "k")
        val res = repo.importCockpit("bad-entry.json", "[{}]".toByteArray())
        assertEquals(1, res.total)
        assertEquals(0, res.imported)
        assertEquals(1, res.skipped)
        assertEquals(1, res.errors.size)
        assertTrue(res.errors[0].contains("missing required fields"))
    }

    @Test fun importCockpitSurfacesServerError() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(400)
                .setBody("{\"ok\":false,\"error\":\"invalid json: unexpected end of JSON input\"}"),
        )
        val repo = RemoteWbRepository(server.url("/").toString(), "k")
        try {
            repo.importCockpit("bad.json", "not-json".toByteArray())
            fail("expected WbHttpException")
        } catch (e: WbHttpException) {
            assertEquals(400, e.status)
            assertTrue(e.message!!.contains("invalid json"))
        }
    }

    @Test fun unauthorizedMapsToApiKeyMessage() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401).setBody("{\"ok\":false,\"error\":\"invalid_api_key\"}"))
        try {
            api().get("overview")
            fail("expected WbHttpException")
        } catch (e: WbHttpException) {
            assertEquals(401, e.status)
            assertTrue(e.message!!.contains("API Key"))
        }
    }

    @Test fun errorEnvelopeMessageIsSurfaced() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(502).setBody("{\"ok\":false,\"error\":\"user resource: boom\"}"))
        try {
            api().get("accounts/u1/balance")
            fail("expected WbHttpException")
        } catch (e: WbHttpException) {
            assertEquals(502, e.status)
            assertEquals("user resource: boom", e.message)
        }
    }

    /**
     * issue #9：上游 401 时网关把整篇 openresty / APISIX 错误页塞进 `error`，
     * 上屏前必须归一成中文提示，但原始 body 要留着给日志排查。
     */
    @Test fun upstreamAuthHtmlIsHumanized() = runBlocking {
        server.enqueue(
            MockResponse().setResponseCode(502).setBody(
                "{\"ok\":false,\"error\":\"list tasks: upstream client (http 401): " +
                    "<html><head><title>401 Authorization Required</title></head>" +
                    "<body><center><h1>401 Authorization Required</h1></center>" +
                    "<hr><center>openresty</center></body></html>\"}",
            ),
        )
        try {
            api().get("accounts/u1/tasks")
            fail("expected WbHttpException")
        } catch (e: WbHttpException) {
            assertEquals(502, e.status)
            assertEquals("该账号登录态已失效（上游 401），请到「账号」页重新授权", e.message)
            assertFalse(e.message!!.contains("<"))
            assertTrue(e.body.contains("<html>"))
        }
    }

    /**
     * issue #9：`accept_all` 返回 200 + 非 JSON（代理错误页 / 被截断的响应）时必须报错，
     * 不能被解析成空对象、再读成「所有任务均已接受」。
     */
    @Test fun acceptAllNonJsonBodyFailsInsteadOfFakeSuccess() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html><body>gateway</body></html>"))
        val repo = RemoteWbRepository(server.url("/").toString(), "k")
        try {
            repo.acceptAllTasks("u1")
            fail("expected WbHttpException")
        } catch (e: WbHttpException) {
            assertTrue(e.message!!.contains("非 JSON"))
        }
    }

    @Test fun plainTextErrorFallsBackToStatus() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(405).setBody("Method Not Allowed"))
        try {
            api().get("checkin_all")
            fail("expected WbHttpException")
        } catch (e: WbHttpException) {
            assertEquals(405, e.status)
            assertTrue(e.message!!.contains("405"))
        }
    }

    /**
     * issue #9：点「取消」必须立刻断开在飞请求。
     *
     * 旧实现走阻塞的 `call.execute()`，协程取消完全打不断它，只能等读超时（任务中心最坏 180s）。
     * 这里用一个只接受连接、永远不回响应的假服务器模拟「卡住的上游」，取消必须立刻返回。
     */
    @Test fun cancelAbortsInFlightCallPromptly() = runBlocking {
        ServerSocket(0).use { stalled ->
            val accepted = CompletableDeferred<Unit>()
            val acceptor = thread(isDaemon = true, name = "stalled-upstream") {
                runCatching {
                    stalled.accept().use { socket ->
                        accepted.complete(Unit)
                        // 一直挂到客户端主动断开（取消时 call.cancel() 会关掉这条连接）。
                        while (socket.getInputStream().read() >= 0) Unit
                    }
                }
            }
            val api = WbApi("http://127.0.0.1:${stalled.localPort}", "k")
            val job = launch(Dispatchers.IO) { runCatching { api.get("accounts/u1/tasks", 180) } }
            withTimeout(5_000) { accepted.await() }
            val startedAt = System.currentTimeMillis()
            job.cancelAndJoin()
            val elapsed = System.currentTimeMillis() - startedAt
            assertTrue("取消应立即返回，实际 ${elapsed}ms", elapsed < 3_000)
            acceptor.join(2_000)
        }
    }

    @Test fun connectionFailureIsChineseIOException() = runBlocking {
        val dead = WbApi("http://127.0.0.1:1", "k")
        try {
            dead.get("overview")
            fail("expected IOException")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("无法连接服务器"))
        }
    }

    @Test fun requestLogsBuildsQuery() = runBlocking {
        server.enqueue(
            MockResponse().setHeader("Content-Type", "application/json")
                .setBody("{\"entries\":[],\"limit\":50}"),
        )
        val repo = RemoteWbRepository(server.url("/").toString(), "k")
        val page = repo.requestLogs(limit = 50, outcome = "success", from = 1L, to = 2L)
        assertEquals(50, page.limit)
        val path = server.takeRequest().path!!
        assertTrue(path.contains("limit=50"))
        assertTrue(path.contains("outcome=success"))
        assertTrue(path.contains("from=1"))
        assertTrue(path.contains("to=2"))
    }

    @Test fun runQueuePostsConcurrency() = runBlocking {
        server.enqueue(
            MockResponse().setHeader("Content-Type", "application/json")
                .setBody("{\"ok\":true,\"started\":false,\"message\":\"全部账号没有待办任务\"}"),
        )
        val repo = RemoteWbRepository(server.url("/").toString(), "k")
        val res: QueueStartResult = repo.runQueue(concurrency = 3)
        assertTrue(res.ok)
        assertEquals("全部账号没有待办任务", res.message)
        val req = server.takeRequest()
        assertEquals("/panel/api/tasks/run_queue", req.path)
        assertTrue(req.body.readUtf8().contains("\"concurrency\":3"))
    }

    @Test fun exportAllParsesFilenameAndCounts() = runBlocking {
        // 与服务端 internal/panel/export.go 的 contracts 对齐：文件名走 Content-Disposition，
        // 数量走 X-Exported-Count / X-Skipped-Count。
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json; charset=utf-8")
                .setHeader("Content-Disposition", "attachment; filename=\"workbuddy-accounts-20261106-001500.json\"")
                .setHeader("X-Exported-Count", "6")
                .setHeader("X-Skipped-Count", "1")
                .setBody("[{\"auth\":{\"accessToken\":\"a\"}}]"),
        )
        val repo = RemoteWbRepository(server.url("/").toString(), "k")
        val res = repo.exportAll()
        assertEquals("workbuddy-accounts-20261106-001500.json", res.fileName)
        assertEquals(6, res.exported)
        assertEquals(1, res.skipped)
        assertTrue(res.content.contains("accessToken"))
        val req = server.takeRequest()
        assertEquals("/panel/api/accounts/export", req.path)
        assertEquals("Bearer k", req.getHeader("Authorization"))
    }

    @Test fun exportAccountFallsBackToLocalFilename() = runBlocking {
        // 没有 Content-Disposition（中间层剥头）时用本地兜底名，文件名为空会让 SAF 无法保存。
        server.enqueue(
            MockResponse().setHeader("Content-Type", "application/json").setBody("{\"auth\":{}}"),
        )
        val repo = RemoteWbRepository(server.url("/").toString(), "k")
        val res = repo.exportAccount("u-1")
        assertEquals("workbuddy-agent-u-1.json", res.fileName)
        assertEquals(0, res.exported)
        assertEquals(0, res.skipped)
        assertEquals("/panel/api/accounts/u-1/export", server.takeRequest().path)
    }

    @Test fun exportOnOldGatewaySurfacesHttpError() = runBlocking {
        // 旧网关没有 /export 路由：必须是 WbHttpException，UI 才能提示「升级网关」。
        server.enqueue(MockResponse().setResponseCode(404).setBody("404 page not found"))
        val repo = RemoteWbRepository(server.url("/").toString(), "k")
        try {
            repo.exportAll()
            fail("expected WbHttpException")
        } catch (e: WbHttpException) {
            assertEquals(404, e.status)
        }
    }
}
