package com.workbuddy2api.panel.ui.accounts

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.workbuddy2api.panel.data.Account
import com.workbuddy2api.panel.data.WbHttpException
import com.workbuddy2api.panel.data.WbRepository
import com.workbuddy2api.panel.ui.components.InfoRow
import com.workbuddy2api.panel.ui.components.LocalSnackbar
import com.workbuddy2api.panel.ui.components.StatusChip
import com.workbuddy2api.panel.ui.components.Tone
import com.workbuddy2api.panel.ui.components.WbButton
import com.workbuddy2api.panel.ui.components.WbCard
import com.workbuddy2api.panel.ui.theme.LocalWbColors
import com.workbuddy2api.panel.util.creditsText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 原账号重新登录弹层（保留原 UID、代理绑定与设备标识，仅换发新 token）：
 * 调 `POST /panel/api/accounts/{uid}/relogin`，成功后网关 `ReplaceLogin` 自动清理
 * 旧会话的 auth_invalid / 12153 计数 / session dead 禁用并恢复选号。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReloginAccountSheet(
    repo: WbRepository,
    account: Account,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    val colors = LocalWbColors.current
    val snackbar = LocalSnackbar.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var starting by remember(account.uid) { mutableStateOf(false) }
    var authUrl by remember(account.uid) { mutableStateOf<String?>(null) }
    var loginState by remember(account.uid) { mutableStateOf<String?>(null) }
    var error by remember(account.uid) { mutableStateOf<String?>(null) }
    var doneMsg by remember(account.uid) { mutableStateOf<String?>(null) }
    var doneWarn by remember(account.uid) { mutableStateOf<String?>(null) }

    fun openBrowser(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar("未找到浏览器，请手动打开链接") }
        } catch (e: Exception) {
            error = "无法打开浏览器：${e.message}"
        }
    }

    fun start() {
        if (starting) return
        starting = true
        error = null
        scope.launch {
            try {
                val res = repo.reloginStart(account.uid, account.realm.ifBlank { "cn" })
                if (res.url.isBlank() || res.state.isBlank()) {
                    error = res.error.ifBlank { "网关未返回授权链接（旧版网关可能不支持原账号重登）" }
                    return@launch
                }
                authUrl = res.url
                loginState = res.state
                openBrowser(res.url)
            } catch (e: Exception) {
                error = acctErrorMessage(e)
            } finally {
                starting = false
            }
        }
    }

    LaunchedEffect(loginState) {
        val st = loginState ?: return@LaunchedEffect
        while (true) {
            delay(2500L)
            try {
                val poll = repo.loginPoll(st)
                if (poll.done) {
                    val creditsTxt = if (poll.credits >= 0) " · 余额 ${creditsText(poll.credits)}" else ""
                    doneMsg = "已重新登录「${poll.nickname.ifBlank { account.nickname.ifBlank { "该账号" } }}」$creditsTxt"
                    val proxyTxt = poll.proxy?.let { pv ->
                        when {
                            pv.proxyName.isNotBlank() && pv.exitIp.isNotBlank() -> "沿用代理：${pv.proxyName}（${pv.exitIp}）"
                            pv.proxyName.isNotBlank() -> "沿用代理：${pv.proxyName}"
                            else -> null
                        }
                    }
                    if (poll.stillDisabled) {
                        doneWarn = "凭证已更新，但账号仍处于禁用状态（${poll.disabledReason.ifBlank { "可能为人工禁用" }}）。若是刚重新授权，可在详情里点「解冻」恢复。"
                    } else if (proxyTxt != null) {
                        doneWarn = proxyTxt
                    } else {
                        doneWarn = null
                    }
                    onChanged()
                    delay(2200L)
                    onDismiss()
                    break
                }
                if (poll.error.isNotBlank()) {
                    error = poll.error
                    loginState = null
                    break
                }
            } catch (e: WbHttpException) {
                error = if (e.status == 404) "授权会话已过期，请重新发起" else e.message
                loginState = null
                break
            } catch (e: Exception) {
                error = acctErrorMessage(e)
                loginState = null
                break
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    account.nickname.ifBlank { "未命名账号" },
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                StatusChip("重新登录", Tone.Accent)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "将为该账号重新发起 OAuth 授权（UID 不变、代理绑定保留），授权成功后自动替换新令牌并解除登录失效状态。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink3,
            )
            Spacer(Modifier.height(10.dp))
            WbCard {
                InfoRow("原因", com.workbuddy2api.panel.data.AccountAuth.shortReason(account))
                InfoRow("UID", account.uid, mono = true)
                InfoRow("地区", if (account.realm == "global") "国际版" else "国内版")
            }

            when {
                doneMsg != null -> {
                    Spacer(Modifier.height(14.dp))
                    Text(doneMsg.orEmpty(), style = MaterialTheme.typography.titleSmall, color = colors.ok)
                    doneWarn?.let {
                        Spacer(Modifier.height(4.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = colors.warn)
                    }
                    Spacer(Modifier.height(12.dp))
                    WbButton("完成", onClick = onDismiss, modifier = Modifier.fillMaxWidth(), primary = true)
                }

                loginState != null -> {
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.accent)
                        Spacer(Modifier.size(10.dp))
                        Text("等待浏览器完成授权…", style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("请在打开的浏览器页面中登录同一个账号；完成后本窗口会自动关闭。", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
                    Spacer(Modifier.height(12.dp))
                    WbButton(
                        text = "重新打开授权页",
                        onClick = { authUrl?.let { openBrowser(it) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    WbButton(
                        text = "取消本次授权",
                        onClick = {
                            loginState = null
                            authUrl = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                else -> {
                    Spacer(Modifier.height(14.dp))
                    WbButton(
                        text = if (starting) "正在创建授权…" else "开始浏览器授权",
                        onClick = { start() },
                        modifier = Modifier.fillMaxWidth(),
                        primary = true,
                        enabled = !starting,
                    )
                }
            }

            error?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.bad)
            }
        }
    }
}
