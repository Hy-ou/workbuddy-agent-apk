package com.workbuddy2api.panel

import com.workbuddy2api.panel.data.ProviderCheckinStatus
import com.workbuddy2api.panel.data.parseProviderImportItems
import com.workbuddy2api.panel.data.providerCheckinSummary
import com.workbuddy2api.panel.data.providerSupportsCheckin
import com.workbuddy2api.panel.data.providerTargetLabel
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ProviderImportTest {
    @Test fun maasPlainKeysBecomeBatchItemsWithSuffixNames() {
        val items = parseProviderImportItems("maas:cn", "MaaS", "sk-1\n\n sk-2 \n")
        assertEquals(2, items.size)
        assertEquals("MaaS-1", items[0].name)
        assertEquals("MaaS-2", items[1].name)
        assertEquals("sk-1", items[0].credential["api_key"]?.jsonPrimitive?.content)
        assertEquals("sk-2", items[1].credential["api_key"]?.jsonPrimitive?.content)
    }

    @Test fun maasSingleKeyKeepsCustomNameAndJsonCredential() {
        val single = parseProviderImportItems("maas:cn", "主力", "sk-only")
        assertEquals(1, single.size)
        assertEquals("主力", single[0].name)
        assertEquals("sk-only", single[0].credential["api_key"]?.jsonPrimitive?.content)

        val json = parseProviderImportItems(
            "maas:cn", "", """{"api_key":"sk-json","console_cookie":"IAM=x","console_tenant_id":"t1"}""",
        )
        assertEquals(1, json.size)
        assertEquals("IAM=x", json[0].credential["console_cookie"]?.jsonPrimitive?.content)
        assertEquals("t1", json[0].credential["console_tenant_id"]?.jsonPrimitive?.content)
    }

    @Test fun doubaoPlainCookieAndJsonWrappers() {
        val plain = parseProviderImportItems("doubao:cn", "豆包号", "sessionid=s; sid_tt=t; uid_tt=u")
        assertEquals(1, plain.size)
        assertEquals("sessionid=s; sid_tt=t; uid_tt=u", plain[0].credential["cookie"]?.jsonPrimitive?.content)

        val wrapper = """{"session":{"cookies":{"sessionid":"s1","sid_tt":"t1"}}}"""
        val wrapped = parseProviderImportItems("doubao:cn", "", wrapper)
        assertEquals(1, wrapped.size)
        assertEquals(wrapper, wrapped[0].credential["cookie"]?.jsonPrimitive?.content)

        val cookieObj = """{"cookie":"sessionid=s2; sid_tt=t2"}"""
        val parsed = parseProviderImportItems("doubao:cn", "", cookieObj)
        assertEquals("sessionid=s2; sid_tt=t2", parsed[0].credential["cookie"]?.jsonPrimitive?.content)
    }

    @Test fun qoderPlainPatAndTraeJson() {
        val qoder = parseProviderImportItems("qoder:cn", "", "qoder_pat_123")
        assertEquals("qoder_pat_123", qoder[0].credential["pat"]?.jsonPrimitive?.content)

        val trae = parseProviderImportItems("traecode:cn", "Trae号", """{"access_token":"a","refresh_token":"r"}""")
        assertEquals(1, trae.size)
        assertEquals("traecode:cn", trae[0].target)
        assertEquals("Trae号", trae[0].name)
        assertEquals("a", trae[0].credential["access_token"]?.jsonPrimitive?.content)
        try {
            parseProviderImportItems("traework:cn", "", "not-json")
            fail("Trae 纯文本应要求完整 JSON")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("JSON"))
        }
    }

    @Test fun exportedRecordsKeepTargetNameAndProxy() {
        val raw = """
            {"accounts":[
              {"target":"maas:cn","name":"MaaS A","proxy_id":"p1","credential":{"api_key":"sk-a"}},
              {"target":"doubao:cn","name":"豆包 B","credential":{"cookie":"sessionid=s"}}
            ]}
        """.trimIndent()
        val items = parseProviderImportItems("workbuddy:cn", "", raw)
        assertEquals(2, items.size)
        assertEquals("maas:cn", items[0].target)
        assertEquals("MaaS A", items[0].name)
        assertEquals("p1", items[0].proxyId)
        assertEquals("doubao:cn", items[1].target)
        assertEquals("sessionid=s", items[1].credential["cookie"]?.jsonPrimitive?.content)
    }

    @Test fun raccoonOfficialFieldsAreNormalized() {
        val raw = """
            {"access_token":"a","refresh_token":"r","office_identity":"org-9",
             "clientDeviceId":"dev-1","osVersion":"14.5.0","os":"macos",
             "deviceName":"macbook","expiresAt":1798556177486}
        """.trimIndent()
        val items = parseProviderImportItems("raccoon:cn", "", raw)
        assertEquals(1, items.size)
        val c = items[0].credential
        assertEquals("org-9", c["org_code"]?.jsonPrimitive?.content)
        assertEquals("dev-1", c["device_id"]?.jsonPrimitive?.content)
        assertEquals("14.5.0", c["os_version"]?.jsonPrimitive?.content)
        assertEquals("macos", c["machine_os"]?.jsonPrimitive?.content)
        assertEquals("macbook", c["machine_hostname"]?.jsonPrimitive?.content)
        assertEquals("1798556177", c["expires_at"]?.jsonPrimitive?.content)
    }

    @Test fun checkinSummaryAndTargetHelpers() {
        assertEquals("签到成功（+10 credits）", providerCheckinSummary(ProviderCheckinStatus(status = "claimed", credits = 10.0, unit = "credits")))
        assertEquals("今日已签到", providerCheckinSummary(ProviderCheckinStatus(status = "already")))
        assertEquals("签到失败：boom", providerCheckinSummary(ProviderCheckinStatus(status = "failed", message = "boom")))
        assertTrue(providerSupportsCheckin(listOf("doubao:cn")))
        assertTrue(providerSupportsCheckin(listOf("traework:cn")))
        assertFalse(providerSupportsCheckin(listOf("maas:cn", "qoder:cn")))
        assertEquals("蚂蚁数科 MaaS", providerTargetLabel("maas:cn"))
        assertEquals("豆包", providerTargetLabel("doubao:cn"))
        assertEquals("unknown", providerTargetLabel("unknown"))
    }
}
