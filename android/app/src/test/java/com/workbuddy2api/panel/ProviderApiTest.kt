package com.workbuddy2api.panel

import com.workbuddy2api.panel.data.RemoteWbRepository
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

/** 原生端平台账号（MaaS / 豆包 / Trae / Qoder / 小浣熊）API 契约测试。 */
class ProviderApiTest {
    private lateinit var server: MockWebServer

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After fun tearDown() {
        server.shutdown()
    }

    private fun repo(): RemoteWbRepository = RemoteWbRepository(server.url("/").toString(), "sk-test")

    @Test fun providersParsesTargetsAccountsQuotaModelsAndCheckin() = runBlocking {
        server.enqueue(
            MockResponse().setHeader("Content-Type", "application/json").setBody(
                """
                {"targets":["workbuddy:cn","maas:cn","doubao:cn"],
                 "accounts":[{"account_id":"pa_1","targets":["maas:cn"],"name":"MaaS 测试",
                   "has_console_cookie":true,"priority":3,"groups":["主力"],
                   "models":[{"id":"deepseek-v4.1-flash-1214","name":"DS","tools":true,"context_window":131072}],
                   "quota":{"snapshot":{"balance":12.5,"total":20,"unit":"credits",
                     "packages":[{"name":"套餐","total":10,"used":2,"unit":"credits"}]},
                     "checked_at":"2026-12-29T22:00:00+08:00"},
                   "last_checkin":{"day":"2026-12-29","status":"already","credits":5,"unit":"credits"}}],
                 "usage":[]}
                """.trimIndent(),
            ),
        )
        val page = repo().providers()
        assertTrue(page.targets.contains("maas:cn"))
        assertTrue(page.targets.contains("doubao:cn"))
        assertEquals(1, page.accounts.size)
        val a = page.accounts[0]
        assertEquals("pa_1", a.accountId)
        assertEquals("MaaS 测试", a.name)
        assertEquals(listOf("maas:cn"), a.targets)
        assertTrue(a.hasConsoleCookie)
        assertEquals(3, a.priority)
        assertEquals(listOf("主力"), a.groups)
        assertEquals(1, a.models.size)
        assertEquals("deepseek-v4.1-flash-1214", a.models[0].id)
        assertTrue(a.models[0].tools)
        assertEquals(131072L, a.models[0].contextWindow)
        assertEquals(12.5, a.quota?.snapshot?.balance)
        assertEquals(20.0, a.quota?.snapshot?.total)
        assertEquals(2.0, a.quota?.snapshot?.packages?.first()?.used)
        assertEquals("already", a.lastCheckin?.status)
        val req = server.takeRequest()
        assertEquals("/panel/api/providers", req.path)
        assertEquals("GET", req.method)
    }

    @Test fun providerImportPostsTargetNameAndCredential() = runBlocking {
        server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody("""{"account_id":"pa_2"}"""))
        val cred = buildJsonObject {
            put("api_key", "sk-fake")
            put("console_cookie", "IAM=abc")
        }
        val res = repo().providerImport("maas:cn", "MaaS-1", cred)
        assertEquals("pa_2", res.accountId)
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/panel/api/providers/import", req.path)
        assertEquals("Bearer sk-test", req.getHeader("Authorization"))
        val body = req.body.readUtf8()
        assertTrue(body.contains("\"target\":\"maas:cn\""))
        assertTrue(body.contains("\"name\":\"MaaS-1\""))
        val obj = com.workbuddy2api.panel.data.WbJson.parseToJsonElement(body).jsonObject
        assertEquals("sk-fake", obj["credential"]!!.jsonObject["api_key"]!!.jsonPrimitive.content)
        assertEquals("IAM=abc", obj["credential"]!!.jsonObject["console_cookie"]!!.jsonPrimitive.content)
    }

    @Test fun providerLoginAndCompleteCarryStateAndReward() = runBlocking {
        server.enqueue(
            MockResponse().setHeader("Content-Type", "application/json").setBody(
                """{"target":"qoder:cn","state":"st-1","url":"https://qoder.cn/device/selectAccounts?x=1","pending":true,"local_callback":false}""",
            ),
        )
        val login = repo().providerLogin("qoder:cn")
        assertEquals("st-1", login.state)
        assertEquals("qoder:cn", login.target)
        assertTrue(login.pending)
        val req1 = server.takeRequest()
        assertEquals("/panel/api/providers/login", req1.path)
        val body1 = req1.body.readUtf8()
        assertTrue(body1.contains("\"target\":\"qoder:cn\""))
        assertFalse(body1.contains("\"mode\""))

        server.enqueue(
            MockResponse().setHeader("Content-Type", "application/json").setBody(
                """{"target":"qoder:cn","state":"st-1","account_id":"pa_3","pending":false,"desktop_reward":{"status":"granted","points":3000}}""",
            ),
        )
        val done = repo().providerLoginComplete("st-1")
        assertFalse(done.pending)
        assertEquals("pa_3", done.accountId)
        assertEquals("granted", done.desktopReward?.status)
        assertEquals(3000, done.desktopReward?.points)
        val req2 = server.takeRequest()
        assertEquals("/panel/api/providers/login/complete", req2.path)
        assertEquals("st-1", com.workbuddy2api.panel.data.WbJson.parseToJsonElement(req2.body.readUtf8())
            .jsonObject["state"]!!.jsonPrimitive.content)
    }

    @Test fun providerQuotaModelsCheckinDeleteEndpoints() = runBlocking {
        val repo = repo()
        server.enqueue(
            MockResponse().setHeader("Content-Type", "application/json").setBody(
                """{"snapshot":{"balance":8,"unit":"credits"},"checked_at":"2026-12-29T22:00:00+08:00","error":"partial"}""",
            ),
        )
        val quota = repo.providerQuota("pa_1", true)
        assertEquals(8.0, quota.snapshot?.balance)
        assertEquals("partial", quota.error)
        val reqQuota = server.takeRequest()
        assertEquals("/panel/api/providers/accounts/pa_1/quota", reqQuota.path)
        assertTrue(reqQuota.body.readUtf8().contains("\"force\":true"))

        server.enqueue(
            MockResponse().setHeader("Content-Type", "application/json").setBody("""{"models":[{"id":"m1","tools":true}]}"""),
        )
        val models = repo.providerModels("pa_1", "maas:cn")
        assertEquals(1, models.size)
        assertEquals("m1", models[0].id)
        val reqModels = server.takeRequest()
        assertEquals("/panel/api/providers/accounts/pa_1/models", reqModels.path)
        assertTrue(reqModels.body.readUtf8().contains("\"target\":\"maas:cn\""))

        server.enqueue(
            MockResponse().setHeader("Content-Type", "application/json").setBody(
                """{"ok":true,"checkin":{"day":"2026-12-29","status":"claimed","credits":10,"unit":"credits"}}""",
            ),
        )
        val checkin = repo.providerCheckin("pa_1")
        assertTrue(checkin.ok)
        assertEquals("claimed", checkin.checkin?.status)
        assertEquals(10.0, checkin.checkin?.credits)
        assertEquals("/panel/api/providers/accounts/pa_1/checkin", server.takeRequest().path)

        server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody("""{"ok":true}"""))
        assertTrue(repo.providerDelete("pa_1").ok)
        assertEquals("/panel/api/providers/accounts/pa_1/delete", server.takeRequest().path)
    }
}
