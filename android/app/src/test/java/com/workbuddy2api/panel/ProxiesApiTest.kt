package com.workbuddy2api.panel

import com.workbuddy2api.panel.data.ProxyPoolInput
import com.workbuddy2api.panel.data.ProxySettings
import com.workbuddy2api.panel.data.RemoteWbRepository
import com.workbuddy2api.panel.data.proxyAccountSummary
import com.workbuddy2api.panel.data.proxyBindSummary
import com.workbuddy2api.panel.data.proxyExitLine
import com.workbuddy2api.panel.data.proxyPoolChoiceLabel
import com.workbuddy2api.panel.data.proxyStatusText
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 代理池与重登 / 测活 / 鉴权巡检接口契约测试。 */
class ProxiesApiTest {
    private lateinit var server: MockWebServer

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After fun tearDown() {
        server.shutdown()
    }

    private fun repo() = RemoteWbRepository(server.url("/").toString(), "sk-test")

    private fun enqueueJson(body: String, code: Int = 200) {
        server.enqueue(MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body))
    }

    @Test fun proxiesResponseParsesPoolsProxiesExitAndAccountBindings() = runBlocking {
        enqueueJson(
            """
            {
              "view": {
                "settings": {"require_bound": true, "health_minutes": 10, "exit_minutes": 30, "rebind_minutes": 20, "expiry_warn_days": 5},
                "pools": [{"id":"p1","name":"国内","max_per_proxy":3,"default_for":["cn"],"proxies":2,"usable":1,"accounts":2,"waiting":1}],
                "proxies": [{
                  "id":"x1","name":"港一","url":"socks5://u:***@1.2.3.4:1080","scheme":"socks5","host":"1.2.3.4:1080","pool":"p1",
                  "expires_at":null,"usable":true,"accounts":["u1","u2"],
                  "health":{"state":"ok","latency_ms":52,"exit":{"ip":"9.9.9.9","country":"香港","isp":"PCCW","checked_at":"2026-12-30T10:00:00Z"}}
                },{
                  "id":"x2","name":"不通节点","url":"http://5.6.7.8:8080","scheme":"http","host":"5.6.7.8:8080","pool":"p1",
                  "expires_at":"2026-12-31T00:00:00Z","expired":true,"usable":false,"accounts":[],
                  "health":{"state":"down","error":"connect refused"}
                }],
                "default_exit":{"ip":"1.1.1.1","country":"中国"},
                "warnings":{"down":1,"expired":1,"expiring":0,"waiting":1,"blocked":1}
              },
              "accounts": {
                "u1":{"pool":"p1","pool_name":"国内","proxy":"x1","proxy_name":"港一","exit_ip":"9.9.9.9","exit_geo":"香港"}
              }
            }
            """.trimIndent(),
        )
        val r = repo().proxies()
        val req = server.takeRequest()
        assertEquals("GET", req.method)
        assertEquals("/panel/api/proxies", req.path)
        assertEquals("Bearer sk-test", req.getHeader("Authorization"))

        assertEquals(1, r.view.pools.size)
        assertEquals("国内", r.view.pools[0].name)
        assertEquals(listOf("cn"), r.view.pools[0].defaultFor)
        assertEquals(2, r.view.proxies.size)
        val px = r.view.proxies[0]
        assertTrue(px.usable)
        assertEquals("可用 · 52ms", proxyStatusText(px).first)
        assertEquals("9.9.9.9（香港 · PCCW）", proxyExitLine(px))
        assertEquals("已到期", proxyStatusText(r.view.proxies[1]).first)
        assertTrue(r.view.settings.requireBound)
        assertEquals(1, r.view.warnings.down)
        assertEquals("港一 · 9.9.9.9", proxyAccountSummary(r.accounts["u1"]))
        assertEquals("默认池（国内→国内）", proxyPoolChoiceLabel("", r.view.pools))
        assertEquals("不绑代理（默认线路）", proxyPoolChoiceLabel("-", r.view.pools))
    }

    @Test fun bindProxiesEncodesPoolProxyAndUnbindCorrectly() = runBlocking {
        repeat(3) {
            enqueueJson("""{"ok":true,"results":[{"uid":"u1","proxy":"x1","proxy_name":"港一","waiting":false}]}""")
        }
        val r = repo()
        r.bindProxies(listOf("u1"), pool = "p1")
        val b1 = server.takeRequest()
        assertEquals("/panel/api/proxies/bind", b1.path)
        assertEquals("p1", kotlinx.serialization.json.Json.parseToJsonElement(b1.body.readUtf8()).jsonObject["pool"]!!.jsonPrimitive.content)

        r.bindProxies(listOf("u1"), proxy = "x1")
        val b2 = server.takeRequest()
        assertEquals("x1", kotlinx.serialization.json.Json.parseToJsonElement(b2.body.readUtf8()).jsonObject["proxy"]!!.jsonPrimitive.content)

        r.bindProxies(listOf("u1"), unbind = true)
        val b3 = server.takeRequest()
        assertEquals("true", kotlinx.serialization.json.Json.parseToJsonElement(b3.body.readUtf8()).jsonObject["unbind"]!!.jsonPrimitive.content)
    }

    @Test fun poolCrudAndSettingsUseExpectedEndpoints() = runBlocking {
        enqueueJson("""{"ok":true,"id":"pool_new"}""")
        val id = repo().createProxyPool(ProxyPoolInput("香港池", 2, defaultCn = true, defaultGlobal = false, adoptUnbound = true))
        assertEquals("pool_new", id)
        val createReq = server.takeRequest()
        assertEquals("/panel/api/proxy_pools", createReq.path)
        val cj = kotlinx.serialization.json.Json.parseToJsonElement(createReq.body.readUtf8()).jsonObject
        assertEquals(2, cj["max_per_proxy"]!!.jsonPrimitive.content.toInt())
        assertEquals("true", cj["default_cn"]!!.jsonPrimitive.content)

        enqueueJson("""{"ok":true,"moved":3}""")
        val moved = repo().rebalanceProxyPool("pool_new")
        assertEquals(3, moved.moved)
        assertEquals("/panel/api/proxy_pools/pool_new/rebalance", server.takeRequest().path)

        enqueueJson("""{"ok":true,"settings":{"require_bound":true,"health_minutes":15}}""")
        val saved = repo().saveProxySettings(ProxySettings(requireBound = true, healthMinutes = 15))
        assertTrue(saved.requireBound)
        assertEquals(15, saved.healthMinutes)
        assertEquals("/panel/api/proxies/settings", server.takeRequest().path)
    }

    @Test fun previewAndImportProxiesSendTextSchemePool() = runBlocking {
        enqueueJson("""{"lines":[{"no":1,"text":"1.2.3.4:1080","url":"http://1.2.3.4:1080"},{"no":2,"text":"bad","error":"格式错误"}]}""")
        val preview = repo().previewProxies("1.2.3.4:1080\nbad", "http")
        assertEquals(2, preview.size)
        assertTrue(preview[0].isValid)
        assertFalse(preview[1].isValid)
        val pBody = kotlinx.serialization.json.Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals("http", pBody["scheme"]!!.jsonPrimitive.content)

        enqueueJson("""{"ok":true,"added":["a","b"],"lines":[]}""")
        val imp = repo().importProxies("a\nb", "socks5h", poolId = "p1", expiresAtIso = null)
        assertEquals(2, imp.addedCount)
        val iBody = kotlinx.serialization.json.Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals("p1", iBody["pool"]!!.jsonPrimitive.content)
        assertEquals("socks5h", iBody["scheme"]!!.jsonPrimitive.content)
    }

    @Test fun reloginUsesAccountReloginRouteAndFallsBackOn404() = runBlocking {
        enqueueJson("""{"ok":true,"url":"https://auth.example/u","state":"st-1","realm":"cn"}""")
        val r = repo()
        val s = r.reloginStart("uid-123", "cn")
        assertEquals("st-1", s.state)
        val req1 = server.takeRequest()
        assertEquals("POST", req1.method)
        assertEquals("/panel/api/accounts/uid-123/relogin", req1.path)

        enqueueJson("404 page not found", code = 404)
        enqueueJson("""{"ok":true,"url":"https://auth.example/fallback","state":"st-2","realm":"cn"}""")
        val s2 = r.reloginStart("uid-123", "cn")
        assertEquals("st-2", s2.state)
        assertEquals("/panel/api/accounts/uid-123/relogin", server.takeRequest().path)
        val fb = server.takeRequest()
        assertEquals("/panel/api/login/start", fb.path)
    }

    @Test fun loginStartAndImportIncludeProxyPool() = runBlocking {
        enqueueJson("""{"ok":true,"url":"https://a","state":"s1"}""")
        repo().loginStart("cn", pool = "pool-9")
        val l = kotlinx.serialization.json.Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals("pool-9", l["pool"]!!.jsonPrimitive.content)

        enqueueJson("""{"ok":true,"total":2,"imported":2}""")
        val res = repo().importCockpit("a.json", "{}".toByteArray(), proxyPool = "pool-9")
        assertTrue(res.ok)
        val req = server.takeRequest()
        val rawBody = req.body.readUtf8()
        assertTrue(rawBody.contains("name=\"proxy_pool\""))
        assertTrue(rawBody.contains("pool-9"))
    }

    @Test fun livenessAuthCheckAndProviderProxyEndpoints() = runBlocking {
        enqueueJson("""{"result":{"at":"2026-12-30T10:00:00Z","ok":false,"status":401,"model":"m","error":"401"},"reply":""}""")
        val lv = repo().accountLiveness("u-1")
        assertEquals(401, lv.result!!.status)
        assertEquals("/panel/api/accounts/u-1/liveness", server.takeRequest().path)

        enqueueJson("""{"ok":true,"started":true}""")
        assertTrue(repo().triggerAuthCheck())
        assertEquals("/panel/api/auth_check", server.takeRequest().path)

        enqueueJson("""{"results":[{"id":"pa_1","ok":true}],"ok":1,"failed":[]}""")
        val pr = repo().providerBindProxy("pa_1", "proxy-7")
        assertTrue(pr.ok)
        val pb = kotlinx.serialization.json.Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals("proxy", pb["action"]!!.jsonPrimitive.content)
        assertEquals("proxy-7", pb["proxy_id"]!!.jsonPrimitive.content)

        enqueueJson("""{"started":true,"total":2}""")
        val bl = repo().batchAccountAction("liveness", listOf("u1", "u2"))
        assertTrue(bl.ok)
        assertTrue(bl.started)
        val bb = kotlinx.serialization.json.Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertEquals("liveness", bb["action"]!!.jsonPrimitive.content)
    }

    @Test fun proxyBindSummaryFormatsCountsAndErrors() {
        val summary = proxyBindSummary(
            listOf(
                com.workbuddy2api.panel.data.ProxyBindResult(uid = "1", proxy = "a"),
                com.workbuddy2api.panel.data.ProxyBindResult(uid = "2", waiting = true),
                com.workbuddy2api.panel.data.ProxyBindResult(uid = "3", error = "已满"),
            ),
        )
        assertTrue(summary.contains("成功 1 个"))
        assertTrue(summary.contains("等代理 1 个"))
        assertTrue(summary.contains("失败 1 个"))
    }
}
