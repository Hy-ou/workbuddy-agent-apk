package com.workbuddy2api.panel.ui.accounts

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.workbuddy2api.panel.data.Account
import com.workbuddy2api.panel.data.AccountAction
import com.workbuddy2api.panel.data.AccountAuth
import com.workbuddy2api.panel.data.ActionResult
import com.workbuddy2api.panel.data.BulkAction
import com.workbuddy2api.panel.data.ExportResult
import com.workbuddy2api.panel.data.ProxyAccountInfo
import com.workbuddy2api.panel.data.WbHttpException
import com.workbuddy2api.panel.data.WbRepository
import com.workbuddy2api.panel.data.proxyAccountSummary
import com.workbuddy2api.panel.ui.components.ConfirmDialog
import com.workbuddy2api.panel.ui.components.InfoRow
import com.workbuddy2api.panel.ui.components.LocalSnackbar
import com.workbuddy2api.panel.ui.components.Mono
import com.workbuddy2api.panel.ui.components.RealmBadge
import com.workbuddy2api.panel.ui.components.SectionHeader
import com.workbuddy2api.panel.ui.components.StatGrid
import com.workbuddy2api.panel.ui.components.StatTileData
import com.workbuddy2api.panel.ui.components.StatusChip
import com.workbuddy2api.panel.ui.components.Tone
import com.workbuddy2api.panel.ui.components.WbButton
import com.workbuddy2api.panel.ui.components.WbCard
import com.workbuddy2api.panel.ui.proxies.BindProxySheet
import com.workbuddy2api.panel.ui.proxies.rememberProxiesLoader
import com.workbuddy2api.panel.ui.state.Loadable
import com.workbuddy2api.panel.ui.theme.LocalWbColors
import com.workbuddy2api.panel.util.agoText
import com.workbuddy2api.panel.util.compactNum
import com.workbuddy2api.panel.util.creditsText
import com.workbuddy2api.panel.util.msText
import com.workbuddy2api.panel.util.remainText
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.Locale

/** 操作网格中的一项。 */
private data class AcctActionItem(
    val label: String,
    val action: AccountAction,
    val tone: Tone = Tone.Neutral,
    val primary: Boolean = false,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
)

/**
 * 账号详情底部弹层：关键指标 + 登录鉴权状态（401 醒目提示与重新登录入口）+ 代理出口 + 状态明细 + 运维动作。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountDetailSheet(
    account: Account,
    repo: WbRepository,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    val colors = LocalWbColors.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var running by remember { mutableStateOf<AccountAction?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }
    var showRelogin by remember { mutableStateOf(false) }
    var showBindProxy by remember { mutableStateOf(false) }
    var livenessBusy by remember { mutableStateOf(false) }

    val needRelogin = AccountAuth.needsRelogin(account)
    val authSuspect = AccountAuth.isAuthSuspect(account)

    // 当前账号的代理信息（overview 轮询刷新时自动带上）
    val proxyLoader = rememberProxiesLoader(repo, account.uid)
    val proxyData = (proxyLoader.state as? Loadable.Ready)?.data
    val proxyInfo: ProxyAccountInfo? = proxyData?.accounts?.get(account.uid)

    val context = LocalContext.current
    var exporting by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<ExportResult?>(null) }
    val exportSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val data = pendingExport
        pendingExport = null
        if (uri == null || data == null) {
            exporting = false
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            runCatching { writeExportFile(context, uri, data.content) }
                .onSuccess { snackbar.showSnackbar(acctExportMessage(data)) }
                .onFailure { snackbar.showSnackbar("导出失败：${it.message}") }
            exporting = false
        }
    }

    fun run(action: AccountAction) {
        if (running != null) return
        running = action
        scope.launch {
            try {
                val result = repo.accountAction(account.uid, action)
                snackbar.showSnackbar(acctActionResultMessage(result, action))
                onChanged()
                if (action == AccountAction.REMOVE) onDismiss()
            } catch (e: Exception) {
                snackbar.showSnackbar(acctErrorMessage(e))
            } finally {
                running = null
            }
        }
    }

    fun runLiveness() {
        if (livenessBusy) return
        livenessBusy = true
        scope.launch {
            try {
                val r = repo.accountLiveness(account.uid)
                val res = r.result
                snackbar.showSnackbar(
                    when {
                        res == null -> r.reply.ifBlank { "测活已执行" }
                        res.ok -> "测活通过（${res.model}）" + if (res.error.isBlank()) "" else ""
                        res.status == 401 || AccountAuth.isAuthErrorText(res.error) -> "测活失败：上游 401 登录态失效，请点「重新登录」"
                        else -> "测活失败（HTTP ${res.status}）：${res.error.take(100)}"
                    },
                )
                onChanged()
            } catch (e: Exception) {
                snackbar.showSnackbar("测活失败：${acctErrorMessage(e)}")
            } finally {
                livenessBusy = false
            }
        }
    }

    val state = acctState(account)
    val actions = buildList {
        if (!account.enterprise) {
            add(
                AcctActionItem(
                    label = if (account.checkinDone) "已签到" else "签到",
                    action = AccountAction.CHECKIN,
                    enabled = !account.checkinDone,
                ),
            )
        }
        add(AcctActionItem(label = if (account.enterprise) "刷新额度" else "刷新余额", action = AccountAction.BALANCE))
        if (account.paused) {
            add(AcctActionItem("恢复选号", AccountAction.RESUME))
        } else {
            add(AcctActionItem("暂停选号", AccountAction.PAUSE))
        }
        if (!account.disabled) {
            add(AcctActionItem("禁用", AccountAction.DISABLE, tone = Tone.Bad))
        }
        if (account.cooling || account.disabled || account.paused) {
            // 登录态失效时「解冻」不是主恢复方式：重新登录才是真正的解法。
            add(
                AcctActionItem(
                    label = if (needRelogin) "仅解冻（不换凭证）" else "解冻",
                    action = AccountAction.REVIVE,
                    primary = !needRelogin,
                ),
            )
        }
        add(AcctActionItem(label = "移除", action = AccountAction.REMOVE, tone = Tone.Bad, destructive = true))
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
                    text = account.nickname.ifBlank { "未命名账号" },
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                RealmBadge(account.realm)
                if (account.enterprise) {
                    Spacer(Modifier.width(6.dp))
                    EnterpriseChip()
                }
                Spacer(Modifier.width(8.dp))
                StatusChip(
                    text = if (needRelogin) AccountAuth.RELOGIN_LABEL else acctStatusLabel(state),
                    tone = if (needRelogin) Tone.Bad else acctStatusTone(state),
                )
            }
            Spacer(Modifier.height(4.dp))
            Mono(account.uid, size = 12.sp, color = colors.ink3)

            // 登录态失效提示 + 主按钮「重新登录」
            if (needRelogin || authSuspect) {
                Spacer(Modifier.height(12.dp))
                WbCard {
                    Text(
                        if (needRelogin) "该账号需要重新登录鉴权" else "该账号出现鉴权异常",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (needRelogin) colors.bad else colors.warn,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        AccountAuth.shortReason(account) +
                            (if (account.sessionDeadFails > 0) "（12153 连续 ${account.sessionDeadFails} 次）" else ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.ink2,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "点下方「重新登录」在原账号上换发新令牌；仅点「解冻」不会更新失效的 refreshToken。",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.ink3,
                    )
                    Spacer(Modifier.height(10.dp))
                    WbButton(
                        text = "重新登录（推荐）",
                        onClick = { showRelogin = true },
                        modifier = Modifier.fillMaxWidth(),
                        primary = true,
                        tone = Tone.Bad,
                    )
                }
            } else {
                Spacer(Modifier.height(10.dp))
                WbButton(
                    text = "重新登录此账号（换发令牌）",
                    onClick = { showRelogin = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Spacer(Modifier.height(16.dp))
            StatGrid(
                items = listOf(
                    StatTileData("余额", creditsText(account.credits), tone = Tone.Ok),
                    StatTileData("总额度", if (account.creditsTotal < 0) "不限" else creditsText(account.creditsTotal)),
                    StatTileData("临期积分", creditsText(account.creditsExpiring), tone = if (account.creditsExpiring > 0) Tone.Warn else Tone.Neutral),
                    StatTileData("成功次数", compactNum(account.successCount)),
                    StatTileData("连续失败", compactNum(account.consecutiveFails.toLong()), tone = if (account.consecutiveFails > 0) Tone.Bad else Tone.Neutral),
                    StatTileData("在途", compactNum(account.inFlight.toLong()), tone = if (account.inFlight > 0) Tone.Accent else Tone.Neutral),
                    StatTileData("12153 连败", compactNum(account.sessionDeadFails.toLong()), tone = if (account.sessionDeadFails > 0) Tone.Warn else Tone.Neutral),
                    StatTileData("代理状态", if (proxyInfo?.proxy.isNullOrBlank()) "默认线路" else "已绑定", tone = if (proxyInfo?.proxy.isNullOrBlank()) Tone.Neutral else Tone.Accent),
                ),
                columns = 2,
            )

            SectionHeader("代理与出口 IP")
            WbCard {
                val px = proxyInfo
                val proxyFailed = (proxyLoader.state as? Loadable.Failed)?.message
                when {
                    proxyFailed != null -> Text(
                        if (proxyFailed.contains("501") || proxyFailed.contains("404")) "当前服务端未启用代理池接口（需新版内置网关）" else "代理信息读取失败：$proxyFailed",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.ink3,
                    )
                    px == null -> Text("读取代理信息…", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
                    px.proxy.isBlank() && !px.waiting && px.blocked.isBlank() -> Text(
                        "未绑定代理（走默认线路 / 环境变量代理）",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink2,
                    )
                    else -> {
                        if (px.blocked.isNotBlank()) {
                            Text("当前被代理拦截：${px.blocked}", style = MaterialTheme.typography.bodySmall, color = colors.warn)
                            Spacer(Modifier.height(4.dp))
                        }
                        InfoRow("代理", (px.proxyName.ifBlank { "已指定" }) + (if (px.manual) "（单独指定）" else "（池分配）"))
                        InfoRow("代理池", px.poolName.ifBlank { "—" })
                        InfoRow("出口 IP", if (px.exitIp.isNotBlank()) px.exitIp + (if (px.exitGeo.isNotBlank()) "（${px.exitGeo}）" else "") else "尚未查到")
                        if (px.waiting && px.proxy.isBlank()) {
                            Text("正在等代理：池内没有可用空位，账号暂停出站。", style = MaterialTheme.typography.bodySmall, color = colors.warn)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WbButton("绑定 / 修改代理", onClick = { showBindProxy = true }, modifier = Modifier.weight(1.3f), primary = true)
                    WbButton(
                        text = "测活",
                        onClick = { runLiveness() },
                        modifier = Modifier.weight(1f),
                        enabled = !livenessBusy,
                    )
                }
            }

            SectionHeader("状态")
            InfoRow("最近成功", agoText(account.lastSuccess))
            InfoRow("最近错误", account.lastErr.ifBlank { "—" })
            InfoRow(if (needRelogin) "登录失效原因" else "当前原因", AccountAuth.shortReason(account).takeIf { needRelogin || authSuspect } ?: account.reason.ifBlank { "—" })
            InfoRow("冷却剩余", if (account.cooling) remainText(account.coolRemainingSec) else "—")
            InfoRow("熔断剩余", acctBreakerRemaining(account).let { if (it > 0) remainText(it) else "—" })
            InfoRow("临期最早到期", agoText(account.creditsEarliestExpiry))
            account.lastLiveness?.let { lv ->
                InfoRow("上次测活", "${if (lv.ok) "通过" else "失败"} · ${agoText(lv.at.orEmpty())}" + (if (!lv.ok) " · HTTP ${lv.status}" else ""))
            }

            if (account.modelCosts.isNotEmpty()) {
                SectionHeader("模型成本")
                account.modelCosts.forEach { cost ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Mono(text = cost.model.ifBlank { "—" }, modifier = Modifier.weight(1f), size = 12.sp, color = colors.ink2)
                        Text("¥${acctCostText(cost.costPer1k)}/1k", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = colors.ink)
                        Spacer(Modifier.width(10.dp))
                        Text("${cost.samples} 次", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
                    }
                }
            }

            account.tokenUsage?.let { usage ->
                SectionHeader("Token 用量")
                InfoRow("请求数", compactNum(usage.requestCount), mono = true)
                InfoRow("输入 Tokens", compactNum(usage.promptTokens), mono = true)
                InfoRow("输出 Tokens", compactNum(usage.completionTokens), mono = true)
                InfoRow("总 Tokens", compactNum(usage.totalTokens), mono = true)
                InfoRow("最近延迟", msText(usage.lastLatencyMs), mono = true)
                InfoRow("最近速度", "${acctCostText(usage.lastTokensPerSecond)} tok/s", mono = true)
                InfoRow("最近模型", usage.lastModel.ifBlank { "—" }, mono = true)
                InfoRow("最近使用", agoText(usage.lastUsedAt))
            }

            SectionHeader("操作")
            Text(text = "提示：任务中心在底部「任务」页。", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
            Spacer(Modifier.height(10.dp))

            running?.let { current ->
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.accent)
                    Spacer(Modifier.width(10.dp))
                    Text("正在执行「${current.label}」…", style = MaterialTheme.typography.bodySmall, color = colors.ink2)
                }
                Spacer(Modifier.height(10.dp))
            }

            actions.chunked(2).forEach { rowItems ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowItems.forEach { item ->
                        WbButton(
                            text = item.label,
                            onClick = {
                                if (item.destructive) confirmRemove = true else run(item.action)
                            },
                            modifier = Modifier.weight(1f),
                            enabled = running == null && item.enabled,
                            primary = item.primary,
                            tone = item.tone,
                        )
                    }
                    if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
            }

            WbButton(
                text = if (exporting) "正在导出…" else "导出凭证（含 token）",
                onClick = {
                    if (!exporting) {
                        exporting = true
                        scope.launch {
                            try {
                                val result = repo.exportAccount(account.uid)
                                pendingExport = result
                                exportSaver.launch(result.fileName)
                            } catch (e: Exception) {
                                exporting = false
                                snackbar.showSnackbar(acctExportFailure(e))
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = running == null && !exporting,
            )
        }
    }

    if (showRelogin) {
        ReloginAccountSheet(
            repo = repo,
            account = account,
            onDismiss = { showRelogin = false },
            onChanged = onChanged,
        )
    }

    if (showBindProxy) {
        val currentPool = proxyInfo?.pool.orEmpty()
        val currentProxy = proxyInfo?.takeIf { it.manual }?.proxy.orEmpty()
        BindProxySheet(
            repo = repo,
            uids = listOf(account.uid),
            initialPoolId = currentPool,
            initialProxyId = currentProxy,
            accountNames = mapOf(account.uid to account.nickname.ifBlank { account.uid.take(8) }),
            onDismiss = { showBindProxy = false },
            onChanged = {
                proxyLoader.refresh(quiet = true)
                onChanged()
            },
        )
    }

    if (confirmRemove) {
        ConfirmDialog(
            title = "移除账号",
            text = "移除后不可恢复，确认移除该账号？",
            confirmText = "移除",
            destructive = true,
            onConfirm = {
                confirmRemove = false
                run(AccountAction.REMOVE)
            },
            onDismiss = { confirmRemove = false },
        )
    }
}

/** 金额 / 速率展示：最多 4 位小数，去掉无意义的尾零。 */
private fun acctCostText(value: Double): String {
    val text = String.format(Locale.US, "%.4f", value)
    return text.trimEnd('0').trimEnd('.').ifBlank { "0" }
}

/** 账号动作结果 -> 提示文案。 */
internal fun acctActionResultMessage(result: ActionResult, action: AccountAction): String {
    val raw = when {
        action == AccountAction.CHECKIN && result.checkinMessage.isNotBlank() && result.ok -> result.checkinMessage
        action == AccountAction.BALANCE && result.balanceError.isNotBlank() -> "余额刷新失败：${result.balanceError}"
        result.ok -> result.message.ifBlank { "${action.label}成功" }
        else -> result.message.ifBlank {
            result.balanceError.ifBlank {
                result.checkinMessage.ifBlank { result.error.ifBlank { "${action.label}失败" } }
            }
        }
    }
    return com.workbuddy2api.panel.data.WbErrors.humanize(raw)
}

/** 批量动作结果 -> 提示文案；异步批量任务统一提示「已开始」。 */
internal fun acctBulkMessage(result: ActionResult, action: BulkAction): String {
    val succeeded = result.ok || (action.async && result.started)
    if (!succeeded) {
        return result.error.ifBlank {
            result.message.ifBlank {
                result.balanceError.ifBlank { "${action.label}失败" }
            }
        }
    }
    if (action.async) {
        return if (action == BulkAction.LIVENESS_ALL) {
            if (result.total > 0) "已开始测活 ${result.total} 个账号，请稍后在卡片查看结果" else "已开始测活，结果稍后更新在各卡片"
        } else {
            "已开始，稍后查看日志"
        }
    }
    return result.message.ifBlank { "已刷新全部账号额度" }
}

/** 统一异常文案：HTTP 错误用服务端 message，网络错误给中文提示。 */
internal fun acctErrorMessage(error: Throwable): String = when (error) {
    is WbHttpException -> error.message
    is IOException -> error.message ?: "网络异常，请检查连接"
    else -> error.message ?: "操作失败"
}
