package com.workbuddy2api.panel.ui.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.workbuddy2api.panel.data.ProviderAccount
import com.workbuddy2api.panel.data.ProviderCheckinStatus
import com.workbuddy2api.panel.data.ProviderQuotaPackage
import com.workbuddy2api.panel.data.ProviderQuotaStatus
import com.workbuddy2api.panel.data.ProvidersPage
import com.workbuddy2api.panel.data.WbRepository
import com.workbuddy2api.panel.data.ProxiesResp
import com.workbuddy2api.panel.data.proxyExitLine
import com.workbuddy2api.panel.data.proxyStatusText
import com.workbuddy2api.panel.ui.proxies.ProviderProxySelector
import com.workbuddy2api.panel.ui.proxies.rememberProxiesLoader
import com.workbuddy2api.panel.data.providerCheckinSummary
import com.workbuddy2api.panel.data.providerSupportsCheckin
import com.workbuddy2api.panel.data.providerTargetLabel
import com.workbuddy2api.panel.data.trimNumber
import com.workbuddy2api.panel.ui.components.ConfirmDialog
import com.workbuddy2api.panel.ui.components.EmptyState
import com.workbuddy2api.panel.ui.components.ErrorBox
import com.workbuddy2api.panel.ui.components.InfoRow
import com.workbuddy2api.panel.ui.components.LoadingBox
import com.workbuddy2api.panel.ui.components.LocalSnackbar
import com.workbuddy2api.panel.ui.components.SectionHeader
import com.workbuddy2api.panel.ui.components.StatusChip
import com.workbuddy2api.panel.ui.components.Tone
import com.workbuddy2api.panel.ui.components.WbButton
import com.workbuddy2api.panel.ui.components.WbCard
import com.workbuddy2api.panel.ui.components.WbPullRefresh
import com.workbuddy2api.panel.ui.state.Loadable
import com.workbuddy2api.panel.ui.theme.LocalWbColors
import com.workbuddy2api.panel.util.agoText
import com.workbuddy2api.panel.util.clockText
import com.workbuddy2api.panel.util.parseIso
import com.workbuddy2api.panel.util.shortUid
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant

/** 平台账号状态：与 Web 面板「已停止派发 / 暂停选号 / 需要处理 / 冷却中 / 可用」对齐。 */
private data class ProviderStatus(val label: String, val tone: Tone)

private fun providerStatus(account: ProviderAccount): ProviderStatus {
    if (account.disabled || account.manualDisabled) return ProviderStatus("已停止派发", Tone.Neutral)
    if (account.paused) return ProviderStatus("暂停选号", Tone.Warn)
    if (account.error.isNotBlank()) return ProviderStatus("需要处理", Tone.Bad)
    val until = parseIso(account.coolUntil)
    if (until != null && until.isAfter(Instant.now())) return ProviderStatus("冷却中", Tone.Warn)
    return ProviderStatus("可用", Tone.Ok)
}

private fun quotaSummary(quota: ProviderQuotaStatus?): String {
    val snap = quota?.snapshot ?: return "额度未获取"
    val unit = snap.unit.takeIf { it.isNotBlank() } ?: "单位未确认"
    val balance = snap.balance
    val total = snap.total
    return when {
        balance != null && total != null -> "余额 ${trimNumber(balance)} / ${trimNumber(total)} $unit"
        balance != null -> "余额 ${trimNumber(balance)} $unit"
        total != null && snap.used != null -> "已用 ${trimNumber(snap.used)} / ${trimNumber(total)} $unit"
        snap.used != null -> "已用 ${trimNumber(snap.used)} $unit"
        else -> "额度未知"
    }
}

private fun packageSummary(p: ProviderQuotaPackage): String {
    val unit = p.unit.takeIf { it.isNotBlank() } ?: ""
    return when {
        p.unlimited -> "不限量"
        p.total != null && p.used != null -> "总额 ${trimNumber(p.total)} · 已用 ${trimNumber(p.used)} $unit".trim()
        p.total != null -> "额度 ${trimNumber(p.total)} $unit".trim()
        else -> "额度未知"
    }
}

private fun checkinDoneToday(status: ProviderCheckinStatus?): Boolean {
    if (status == null) return false
    val today = LocalDate.now(ZoneId.of("Asia/Shanghai")).toString()
    return status.day == today && (status.status == "claimed" || status.status == "already")
}

@Composable
fun ProviderAccountsPane(
    repo: WbRepository,
    state: Loadable<ProvidersPage>,
    refreshing: Boolean,
    query: String,
    onRefresh: () -> Unit,
    onChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWbColors.current
    var selectedId by remember { mutableStateOf<String?>(null) }

    when (state) {
        is Loadable.Loading -> LoadingBox(modifier.fillMaxSize())
        is Loadable.Failed -> ErrorBox(
            message = if (state.message.contains("404") || state.message.contains("405")) {
                "当前服务器不支持平台账号管理（需升级网关或使用内置网关）"
            } else {
                state.message
            },
            onRetry = onRefresh,
        )
        is Loadable.Ready -> {
            val page = state.data
            val q = query.trim().lowercase()
            val accounts = remember(page.accounts, q) {
                if (q.isEmpty()) page.accounts else page.accounts.filter { a ->
                    a.name.lowercase().contains(q) ||
                        a.targets.any { it.lowercase().contains(q) || providerTargetLabel(it).lowercase().contains(q) }
                }
            }
            WbPullRefresh(
                refreshing = refreshing,
                onRefresh = onRefresh,
                modifier = modifier.fillMaxSize(),
            ) {
                if (accounts.isEmpty()) {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
                        item {
                            EmptyState(
                                title = if (page.accounts.isEmpty()) "还没有其他平台账号" else "没有匹配的平台账号",
                                subtitle = if (page.accounts.isEmpty()) {
                                    "点右下角「添加账号」选择蚂蚁数科 MaaS、豆包、Trae、Qoder 或商汤小浣熊"
                                } else {
                                    "换个搜索词试试"
                                },
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(accounts, key = { it.accountId }) { account ->
                            ProviderAccountCard(
                                repo = repo,
                                account = account,
                                onOpen = { selectedId = account.accountId },
                                onChanged = onChanged,
                            )
                        }
                    }
                }
            }
            val selected = selectedId?.let { id -> page.accounts.firstOrNull { it.accountId == id } }
            if (selected != null) {
                ProviderAccountDetailSheet(
                    repo = repo,
                    account = selected,
                    onDismiss = { selectedId = null },
                    onChanged = onChanged,
                )
            }
        }
    }
}

@Composable
private fun ProviderAccountCard(
    repo: WbRepository,
    account: ProviderAccount,
    onOpen: () -> Unit,
    onChanged: () -> Unit,
) {
    val colors = LocalWbColors.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    var quotaBusy by remember(account.accountId) { mutableStateOf(false) }
    var checkinBusy by remember(account.accountId) { mutableStateOf(false) }
    val status = providerStatus(account)
    val targets = account.targets.joinToString(" / ") { providerTargetLabel(it) }
    val canCheckin = providerSupportsCheckin(account.targets)
    val proxyLoader = rememberProxiesLoader(repo, account.proxyId)
    val boundProxy = remember((proxyLoader.state as? Loadable.Ready<ProxiesResp>)?.data, account.proxyId) {
        (proxyLoader.state as? Loadable.Ready<ProxiesResp>)?.data?.view?.proxies?.firstOrNull { it.id == account.proxyId }
    }

    WbCard(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = account.name.ifBlank { providerTargetLabel(account.targets.firstOrNull().orEmpty()) },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = targets.ifBlank { "平台账号" },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.ink3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusChip(status.label, status.tone)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = quotaSummary(account.quota),
            style = MaterialTheme.typography.titleSmall,
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        account.quota?.error?.takeIf { it.isNotBlank() }?.let { err ->
            Text(
                text = (if (account.quota?.snapshot != null) "刷新失败 · 显示上次额度：" else "额度查询失败：") + err,
                style = MaterialTheme.typography.bodySmall,
                color = colors.warn,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(4.dp))
        if (account.proxyId.isNotBlank()) {
            Text(
                text = if (boundProxy != null) "代理：${boundProxy.name} · ${boundProxy.health.exit?.ip?.ifBlank { boundProxy.host } ?: boundProxy.host}"
                else "已绑定代理 ID：${account.proxyId.take(10)}…",
                style = MaterialTheme.typography.labelSmall,
                color = colors.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
        }
        Text(
            text = buildString {
                append("模型 ${account.models.size} 个")
                if (account.hasConsoleCookie) append(" · 已配置控制台 Cookie")
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.ink3,
        )
        account.lastCheckin?.let { c ->
            Text(
                text = "签到：" + providerCheckinSummary(c),
                style = MaterialTheme.typography.bodySmall,
                color = if (c.status == "failed") colors.bad else colors.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        account.error.takeIf { it.isNotBlank() }?.let { err ->
            Text(
                text = "错误：$err",
                style = MaterialTheme.typography.bodySmall,
                color = colors.bad,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            WbButton(
                text = if (quotaBusy) "查询中…" else "刷新额度",
                onClick = {
                    if (quotaBusy) return@WbButton
                    quotaBusy = true
                    scope.launch {
                        try {
                            val q = repo.providerQuota(account.accountId, true)
                            snackbar.showSnackbar(
                                if (q.error.isNotBlank()) "额度查询失败：${q.error}" else "额度已刷新：" + quotaSummary(q),
                            )
                            onChanged()
                        } catch (e: Exception) {
                            snackbar.showSnackbar("额度查询失败：${e.message ?: "未知错误"}")
                        } finally {
                            quotaBusy = false
                        }
                    }
                },
                enabled = !quotaBusy,
                modifier = Modifier.weight(1f),
            )
            if (canCheckin) {
                WbButton(
                    text = when {
                        checkinBusy -> "检查中…"
                        checkinDoneToday(account.lastCheckin) -> "重新检查"
                        else -> "签到"
                    },
                    onClick = {
                        if (checkinBusy) return@WbButton
                        checkinBusy = true
                        scope.launch {
                            try {
                                val res = repo.providerCheckin(account.accountId)
                                val msg = res.checkin?.let { providerCheckinSummary(it) } ?: "签到完成"
                                snackbar.showSnackbar(msg)
                                onChanged()
                            } catch (e: Exception) {
                                snackbar.showSnackbar("签到失败：${e.message ?: "未知错误"}")
                            } finally {
                                checkinBusy = false
                            }
                        }
                    },
                    enabled = !checkinBusy,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderAccountDetailSheet(
    repo: WbRepository,
    account: ProviderAccount,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    val colors = LocalWbColors.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var quotaBusy by remember(account.accountId) { mutableStateOf(false) }
    var modelsBusy by remember(account.accountId) { mutableStateOf(false) }
    var checkinBusy by remember(account.accountId) { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val status = providerStatus(account)
    val canCheckin = providerSupportsCheckin(account.targets)
    val isDoubao = account.targets.contains("doubao:cn")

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
                Column(Modifier.weight(1f)) {
                    Text(
                        text = account.name.ifBlank { "平台账号" },
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.ink,
                    )
                    Text(
                        text = account.targets.joinToString(" / ") { providerTargetLabel(it) },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.ink3,
                    )
                }
                StatusChip(status.label, status.tone)
            }
            Spacer(Modifier.height(10.dp))
            InfoRow(label = "账号 ID", value = shortUid(account.accountId), mono = true)
            InfoRow(label = "优先级", value = account.priority.toString(), mono = true)
            account.groups?.takeIf { it.isNotEmpty() }?.let {
                InfoRow(label = "分组", value = it.joinToString("、"), mono = false)
            }
            if (account.error.isNotBlank()) {
                Text(
                    text = "错误：${account.error}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.bad,
                )
            }

            // 代理绑定（平台账号走显式单代理）
            Spacer(Modifier.height(12.dp))
            val proxyLoader = rememberProxiesLoader(repo, account.accountId)
            val proxies = (proxyLoader.state as? Loadable.Ready<ProxiesResp>)?.data?.view?.proxies.orEmpty()
            var selectedProxyId by remember(account.accountId, account.proxyId) { mutableStateOf(account.proxyId) }
            var proxySaving by remember(account.accountId) { mutableStateOf(false) }
            SectionHeader(title = "出站代理（IP 隔离防风控）")
            WbCard {
                if (proxies.isEmpty()) {
                    Text(
                        "尚未导入代理。到「设置 → 代理池」导入代理 IP 后，即可在此指定该账号的出站 IP。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.ink3,
                    )
                } else {
                    ProviderProxySelector(
                        repo = repo,
                        proxyId = selectedProxyId,
                        onProxyChange = { selectedProxyId = it },
                    )
                    Spacer(Modifier.height(10.dp))
                    val changed = selectedProxyId != account.proxyId
                    WbButton(
                        text = if (proxySaving) "保存中…" else if (changed) "保存代理绑定" else "保存 / 应用代理",
                        onClick = {
                            if (proxySaving) return@WbButton
                            proxySaving = true
                            scope.launch {
                                try {
                                    val r = repo.providerBindProxy(account.accountId, selectedProxyId)
                                    snackbar.showSnackbar(
                                        if (r.ok) {
                                            if (selectedProxyId.isBlank()) "已解绑代理，恢复默认线路" else "代理已绑定到该账号"
                                        } else "保存失败：${r.error.ifBlank { r.message }}",
                                    )
                                    onChanged()
                                } catch (e: Exception) {
                                    snackbar.showSnackbar("保存代理失败：${e.message}")
                                } finally {
                                    proxySaving = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        primary = changed,
                        enabled = !proxySaving,
                    )
                    val boundPx = proxies.firstOrNull { it.id == account.proxyId }
                    if (boundPx != null) {
                        Spacer(Modifier.height(6.dp))
                        val (stTxt, _) = proxyStatusText(boundPx)
                        Text("当前生效：${boundPx.name}（$stTxt） · ${proxyExitLine(boundPx)}", style = MaterialTheme.typography.bodySmall, color = colors.accent)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            SectionHeader(
                title = "额度",
                subtitle = account.quota?.checkedAt?.let { "最近查询：" + clockText(it) } ?: "尚未查询",
            )
            WbCard {
                val snap = account.quota?.snapshot
                if (snap == null) {
                    Text("额度未获取", style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
                } else {
                    Text(quotaSummary(account.quota), style = MaterialTheme.typography.titleMedium, color = colors.ink)
                    snap.fetchedAt.takeIf { it.isNotBlank() && !it.startsWith("0001-") }?.let {
                        Text("更新时间：${clockText(it)}", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
                    }
                    snap.expiresAt.takeIf { it.isNotBlank() && !it.startsWith("0001-") }?.let {
                        Text("到期：${clockText(it)}", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
                    }
                    snap.refreshAt.takeIf { it.isNotBlank() && !it.startsWith("0001-") }?.let {
                        Text("重置：${clockText(it)}", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
                    }
                    snap.packages?.takeIf { it.isNotEmpty() }?.forEachIndexed { index, p ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${p.name.ifBlank { "额度包 ${index + 1}" }}${if (p.hidden) "（上游隐藏包）" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.ink2,
                        )
                        Text(packageSummary(p), style = MaterialTheme.typography.bodySmall, color = colors.ink3)
                    }
                }
                account.quota?.error?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(4.dp))
                    Text("查询失败：$it", style = MaterialTheme.typography.bodySmall, color = colors.warn)
                }
                Spacer(Modifier.height(10.dp))
                WbButton(
                    text = if (quotaBusy) "查询中…" else "刷新额度",
                    onClick = {
                        if (quotaBusy) return@WbButton
                        quotaBusy = true
                        scope.launch {
                            try {
                                val q = repo.providerQuota(account.accountId, true)
                                snackbar.showSnackbar(
                                    if (q.error.isNotBlank()) "额度查询失败：${q.error}" else "额度已刷新",
                                )
                                onChanged()
                            } catch (e: Exception) {
                                snackbar.showSnackbar("额度查询失败：${e.message ?: "未知错误"}")
                            } finally {
                                quotaBusy = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !quotaBusy,
                    primary = true,
                )
            }

            Spacer(Modifier.height(12.dp))
            SectionHeader(title = "模型", subtitle = "共 ${account.models.size} 个")
            WbCard {
                if (account.models.isEmpty()) {
                    Text("尚未获取模型目录", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
                } else {
                    account.models.take(30).forEach { m ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = m.id,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.ink2,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (m.tools) StatusChip("工具", Tone.Ok)
                        }
                    }
                    if (account.models.size > 30) {
                        Text("另有 ${account.models.size - 30} 个模型未显示", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
                    }
                }
                Spacer(Modifier.height(10.dp))
                WbButton(
                    text = if (modelsBusy) "刷新中…" else "刷新模型目录",
                    onClick = {
                        if (modelsBusy) return@WbButton
                        modelsBusy = true
                        scope.launch {
                            var total = 0
                            val errors = mutableListOf<String>()
                            for (t in account.targets) {
                                try {
                                    total += repo.providerModels(account.accountId, t).size
                                } catch (e: Exception) {
                                    errors += "${providerTargetLabel(t)}：${e.message ?: "失败"}"
                                }
                            }
                            snackbar.showSnackbar(
                                if (errors.isEmpty()) "模型目录已刷新（$total 个）"
                                else "部分刷新失败：${errors.joinToString("；")}",
                            )
                            modelsBusy = false
                            onChanged()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !modelsBusy,
                )
            }

            if (canCheckin) {
                Spacer(Modifier.height(12.dp))
                SectionHeader(title = "签到", subtitle = if (isDoubao) "只读查询，不代发签到写请求" else null)
                WbCard {
                    account.lastCheckin?.let { c ->
                        Text(providerCheckinSummary(c), style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
                        c.checkedAt.takeIf { it.isNotBlank() && !it.startsWith("0001-") }?.let {
                            Text("检查时间：${agoText(it)}", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
                        }
                        c.quotaError.takeIf { it.isNotBlank() }?.let {
                            Text("刷新额度失败：$it", style = MaterialTheme.typography.bodySmall, color = colors.warn)
                        }
                    } ?: Text("尚未查询签到状态", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
                    if (isDoubao) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "豆包签到写接口会吞扣当日额度，网关只查询今日是否已签，请到豆包客户端手动签到领取。",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.ink3,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    WbButton(
                        text = when {
                            checkinBusy -> "检查中…"
                            isDoubao -> "查询签到状态"
                            checkinDoneToday(account.lastCheckin) -> "重新检查签到"
                            else -> "立即签到"
                        },
                        onClick = {
                            if (checkinBusy) return@WbButton
                            checkinBusy = true
                            scope.launch {
                                try {
                                    val res = repo.providerCheckin(account.accountId)
                                    val msg = res.checkin?.let { providerCheckinSummary(it) } ?: "签到完成"
                                    snackbar.showSnackbar(msg)
                                    onChanged()
                                } catch (e: Exception) {
                                    snackbar.showSnackbar("签到失败：${e.message ?: "未知错误"}")
                                } finally {
                                    checkinBusy = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !checkinBusy,
                        primary = !isDoubao,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            WbButton(
                text = "删除账号",
                onClick = { confirmDelete = true },
                modifier = Modifier.fillMaxWidth(),
                tone = Tone.Bad,
            )
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "删除平台账号",
            text = "将移除「${account.name.ifBlank { "平台账号" }}」的本地凭证和全部产品通道，历史用量保留。",
            confirmText = "删除",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                scope.launch {
                    try {
                        repo.providerDelete(account.accountId)
                        snackbar.showSnackbar("已删除平台账号")
                        onChanged()
                        onDismiss()
                    } catch (e: Exception) {
                        snackbar.showSnackbar("删除失败：${e.message ?: "未知错误"}")
                    }
                }
            },
            onDismiss = { confirmDelete = false },
        )
    }
}
