package com.workbuddy2api.panel

import com.workbuddy2api.panel.data.Account
import com.workbuddy2api.panel.data.AccountAuth
import com.workbuddy2api.panel.data.LivenessInfo
import com.workbuddy2api.panel.data.SessionRevokedInfo
import com.workbuddy2api.panel.ui.accounts.acctState
import com.workbuddy2api.panel.ui.accounts.acctStatusLabel
import com.workbuddy2api.panel.ui.accounts.filterAccounts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.OffsetDateTime

/**
 * 账号「需重新登录鉴权」识别回归锁。
 *
 * 覆盖：
 * - 网关显式 auth_invalid / cool_kind=auth / session_revoked / 12153 禁用；
 * - 区分人工禁用与上游 11140 风控封禁（这两类不应提示重新登录）；
 * - 兼容旧网关只在测活/reason 里留下 401 文本的形态。
 */
class AccountAuthTest {

    private fun ts(offsetSeconds: Long): String =
        OffsetDateTime.now().plusSeconds(offsetSeconds).toString()

    @Test
    fun `auth_invalid 字段为 true 时优先判定需重新登录`() {
        val a = Account(uid = "u1", nickname = "甲", authInvalid = true, authError = "upstream 401")
        assertTrue(AccountAuth.needsRelogin(a))
        assertEquals("需重新登录", acctStatusLabel(acctState(a)))
        assertEquals(AccountAuth.RELOGIN_LABEL, AccountAuth.badge(a)?.first)
        assertTrue(AccountAuth.badge(a)!!.second)
    }

    @Test
    fun `12153 与 refresh session dead 禁用视为需重新登录`() {
        assertTrue(AccountAuth.needsRelogin(Account(uid = "u1", disabled = true, disabledReason = "12153 session dead")))
        assertTrue(AccountAuth.needsRelogin(Account(uid = "u2", disabled = true, disabledReason = "refresh session dead")))
        assertTrue(AccountAuth.needsRelogin(Account(uid = "u3", disabled = true, reason = "refresh session dead")))
        // 兼容旧网关 overview 只填 reason、disabled_reason 为空且 disabled=false 但处于 auth 冷却
        assertTrue(AccountAuth.needsRelogin(Account(uid = "u4", disabled = false, reason = "12153 session dead", cooling = true)))
    }

    @Test
    fun `session_revoked 或 cool_kind=auth 未禁用也判定需重新登录`() {
        assertTrue(
            AccountAuth.needsRelogin(
                Account(
                    uid = "u1",
                    disabled = false,
                    sessionRevoked = SessionRevokedInfo(reason = "session_revoked", title = "会话已吊销"),
                ),
            ),
        )
        assertEquals("会话已吊销", AccountAuth.shortReason(Account(sessionRevoked = SessionRevokedInfo(title = "会话已吊销"))))
        assertTrue(AccountAuth.needsRelogin(Account(uid = "u2", cooling = true, coolKind = "auth", reason = "upstream 401")))
    }

    @Test
    fun `人工禁用与 11140 风控禁用不误判为需重新登录`() {
        assertFalse(
            AccountAuth.needsRelogin(
                Account(uid = "m1", disabled = true, disabledReason = "manual disable (panel)", reason = "manual disable (panel)"),
            ),
        )
        assertFalse(
            AccountAuth.needsRelogin(
                Account(
                    uid = "w1",
                    disabled = true,
                    disabledReason = "account restricted by upstream (11140 request illegal); appeal via official WorkBuddy support, re-login usually does not help",
                ),
            ),
        )
    }

    @Test
    fun `普通限流冷却与可用账号不误判`() {
        assertFalse(AccountAuth.needsRelogin(Account(uid = "ok", cooling = false, reason = "")))
        assertFalse(
            AccountAuth.needsRelogin(
                Account(uid = "429", cooling = true, coolKind = "soft_rate", reason = "429 rate limit", lastSuccess = ts(-60)),
            ),
        )
    }

    @Test
    fun `测活 401 晚于最近成功时间时判定需重登_早于成功时间则忽略`() {
        val failAfter = Account(
            uid = "u1",
            lastSuccess = ts(-600),
            lastLiveness = LivenessInfo(at = ts(-30), ok = false, status = 401, error = "<html>401 Authorization Required</html>"),
        )
        assertTrue(AccountAuth.needsRelogin(failAfter))

        val oldFail = Account(
            uid = "u2",
            lastSuccess = ts(-10),
            lastLiveness = LivenessInfo(at = ts(-300), ok = false, status = 401, error = "401"),
        )
        assertFalse(AccountAuth.needsRelogin(oldFail))
    }

    @Test
    fun `12153 会话失效计数出现一次即提示需重登_刷新成功清零后自动消失`() {
        val suspect = Account(uid = "s1", sessionDeadFails = 1, authError = "upstream client (http 401)", disabled = false)
        assertTrue(AccountAuth.needsRelogin(suspect))
        assertEquals("需重新登录" to true, AccountAuth.badge(suspect))

        // 下一轮保活刷新成功，网关清零 sessionDeadFails / 清 auth_error 后，前端不再误标。
        val recovered = suspect.copy(sessionDeadFails = 0, authError = "")
        assertFalse(AccountAuth.needsRelogin(recovered))
        assertEquals(null, AccountAuth.badge(recovered))
    }

    @Test
    fun `isAuthErrorText 覆盖常见上游 401 包裹格式并排除限流`() {
        val positives = listOf(
            "list tasks: upstream client (http 401): <html>401 Authorization Required</html>",
            "upstream client (http 401): invalid token",
            "v3/config status 401: unauthorized",
            "models api status 401: ",
            "登录码: 401 Unauthorized",
            "12153:refresh token failed:idsvc token: invalid_grant: refresh token revoked (http 401)",
            "refresh session dead",
            "session_revoked",
        )
        positives.forEach { raw ->
            assertTrue("expected auth error for: $raw", AccountAuth.isAuthErrorText(raw))
        }
        val negatives = listOf("", "429 rate limit", "余额不足", "500 internal error", "timeout after 30s")
        negatives.forEach { raw ->
            assertFalse("unexpected auth error for: $raw", AccountAuth.isAuthErrorText(raw))
        }
    }

    @Test
    fun `filterAccounts 新筛选下标分流正确`() {
        val list = listOf(
            Account(uid = "a", nickname = "好号", disabled = false),
            Account(uid = "b", nickname = "死号", authInvalid = true, cooling = true, coolKind = "auth"),
            Account(uid = "c", nickname = "冷却", cooling = true, coolKind = "soft_rate"),
            Account(uid = "d", nickname = "暂停", paused = true),
            Account(uid = "e", nickname = "人工禁", disabled = true, disabledReason = "manual disable (panel)"),
            Account(uid = "f", nickname = "连错", consecutiveFails = 3),
        )
        assertEquals(6, filterAccounts(list, "", 0).size)
        assertEquals(listOf("b"), filterAccounts(list, "", 1).map { it.uid })
        // 连败 3 次未达降权阈值（默认 5）的号卡片仍是绿色「可用」，同时在「异常」筛选里列出。
        assertEquals(listOf("a", "f"), filterAccounts(list, "", 2).map { it.uid })
        assertEquals(listOf("c"), filterAccounts(list, "", 3).map { it.uid })
        assertEquals(listOf("d"), filterAccounts(list, "", 4).map { it.uid })
        assertEquals(listOf("e"), filterAccounts(list, "", 5).map { it.uid })
        assertEquals(listOf("f"), filterAccounts(list, "", 6).map { it.uid })
        assertEquals(listOf("a"), filterAccounts(list, "好号", 2).map { it.uid })
    }
}
