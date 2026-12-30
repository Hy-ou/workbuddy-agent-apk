package com.workbuddy2api.panel.ui.proxies

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.workbuddy2api.panel.data.PROXY_POOL_NONE
import com.workbuddy2api.panel.data.ProxyAccountInfo
import com.workbuddy2api.panel.data.ProxiesResp
import com.workbuddy2api.panel.data.WbRepository
import com.workbuddy2api.panel.data.proxyBindSummary
import com.workbuddy2api.panel.data.proxyExitLine
import com.workbuddy2api.panel.data.proxyPoolChoiceLabel
import com.workbuddy2api.panel.data.proxyStatusText
import com.workbuddy2api.panel.ui.components.FilterChips
import com.workbuddy2api.panel.ui.components.LocalSnackbar
import com.workbuddy2api.panel.ui.components.StatusChip
import com.workbuddy2api.panel.ui.components.Tone
import com.workbuddy2api.panel.ui.components.WbButton
import com.workbuddy2api.panel.ui.components.WbCard
import com.workbuddy2api.panel.ui.state.Loadable
import com.workbuddy2api.panel.ui.theme.LocalWbColors
import kotlinx.coroutines.launch

/**
 * 给一批 WorkBuddy 账号绑定 / 改绑 / 解绑代理：
 * - 绑到池（池内按「绑号最少」自动分代理并固定）；
 * - 单独指定某个代理（指定到具体出口 IP）；
 * - 解绑（回默认线路）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BindProxySheet(
    repo: WbRepository,
    uids: List<String>,
    initialPoolId: String = "",
    initialProxyId: String = "",
    accountNames: Map<String, String> = emptyMap(),
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    val colors = LocalWbColors.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val loader = rememberProxiesLoader(repo, uids)
    val data = (loader.state as? Loadable.Ready<ProxiesResp>)?.data
    val pools = data?.view?.pools.orEmpty()
    val proxies = data?.view?.proxies.orEmpty()

    val initialMode = when {
        initialProxyId.isNotBlank() -> 1
        initialPoolId.isNotBlank() -> 0
        else -> 0
    }
    var mode by remember(uids) { mutableIntStateOf(initialMode) }
    var poolId by remember(uids) { mutableStateOf(initialPoolId.ifBlank { pools.firstOrNull()?.id.orEmpty() }) }
    var proxyId by remember(uids) { mutableStateOf(initialProxyId.ifBlank { proxies.firstOrNull()?.id.orEmpty() }) }
    var busy by remember { mutableStateOf(false) }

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
            Text(
                "绑定代理（${uids.size} 个账号）",
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "指定后，这些账号的对话、签到、余额、任务与令牌刷新全部走绑定 IP，不回落本机直连。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink3,
            )
            Spacer(Modifier.height(12.dp))

            FilterChips(
                labels = listOf("绑到代理池", "指定单个代理", "解绑代理"),
                selectedIndex = mode,
                onSelect = { mode = it },
            )
            Spacer(Modifier.height(12.dp))

            when {
                data == null && loader.state is Loadable.Loading -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.height(18.dp), strokeWidth = 2.dp, color = colors.accent)
                        Spacer(Modifier.padding(horizontal = 6.dp))
                        Text("读取代理池…", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
                    }
                }
                mode == 2 -> {
                    Text(
                        "解绑后账号退出代理池，走设备默认网络或环境变量全局代理。若开启了「只许走号的代理」，解绑后账号将被暂停出站。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.warn,
                    )
                }
                mode == 0 -> {
                    if (pools.isEmpty()) {
                        Text("还没有代理池，请先关闭本窗口，到「设置 → 代理池」新建池并导入代理。", style = MaterialTheme.typography.bodyMedium, color = colors.warn)
                    } else {
                        val ids = pools.map { it.id }
                        FilterChips(
                            labels = pools.map { it.name },
                            selectedIndex = ids.indexOf(poolId).coerceAtLeast(0),
                            onSelect = { poolId = ids[it] },
                        )
                        Spacer(Modifier.height(8.dp))
                        pools.firstOrNull { it.id == poolId }?.let { p ->
                            WbCard {
                                Text(p.name, style = MaterialTheme.typography.titleSmall, color = colors.ink)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    com.workbuddy2api.panel.data.proxyPoolSummary(p),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (p.usable > 0) colors.ok else colors.warn,
                                )
                                Text(
                                    "按绑号最少自动分配池内可用代理；已分到该池代理的账号保持不变。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.ink3,
                                )
                            }
                        }
                    }
                }
                else -> {
                    if (proxies.isEmpty()) {
                        Text("还没有代理，请先到「设置 → 代理池」导入。", style = MaterialTheme.typography.bodyMedium, color = colors.warn)
                    } else {
                        val ids = proxies.map { it.id }
                        FilterChips(
                            labels = proxies.map { it.name.ifBlank { it.host } },
                            selectedIndex = ids.indexOf(proxyId).coerceAtLeast(0),
                            onSelect = { proxyId = ids[it] },
                        )
                        Spacer(Modifier.height(8.dp))
                        proxies.firstOrNull { it.id == proxyId }?.let { p ->
                            val (st, kind) = proxyStatusText(p)
                            WbCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        p.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.ink,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    StatusChip(st, if (kind == "ok") Tone.Ok else Tone.Warn)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(proxyExitLine(p), style = MaterialTheme.typography.bodySmall, color = colors.accent)
                                Text("地址：${p.url}", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
                                Text("已绑 ${p.accounts.size} 个号" + if ((p.platformAccounts?.size ?: 0) > 0) " + ${p.platformAccounts?.size} 个平台号" else "", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
                            }
                        }
                    }
                }
            }

            // 当前绑定预览
            data?.accounts?.let { map ->
                val sample = uids.mapNotNull { u ->
                    val info: ProxyAccountInfo = map[u] ?: return@mapNotNull null
                    if (info.proxy.isBlank() && !info.waiting) null else {
                        val name = accountNames[u] ?: u.take(8)
                        "$name：${info.proxyName.ifBlank { info.poolName.ifBlank { "等代理" } }}${if (info.exitIp.isNotBlank()) "（${info.exitIp}）" else ""}"
                    }
                }
                if (sample.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "当前已绑：\n" + sample.take(5).joinToString("\n") + if (sample.size > 5) "\n…共 ${sample.size} 个" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.ink3,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WbButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f), enabled = !busy)
                WbButton(
                    text = if (busy) "保存中…" else "保存绑定",
                    onClick = {
                        if (busy) return@WbButton
                        busy = true
                        scope.launch {
                            try {
                                val results = when (mode) {
                                    2 -> repo.bindProxies(uids = uids, unbind = true)
                                    1 -> repo.bindProxies(uids = uids, proxy = proxyId)
                                    else -> repo.bindProxies(uids = uids, pool = poolId)
                                }
                                snackbar.showSnackbar(
                                    if (mode == 2) "已解绑 ${uids.size} 个账号的代理" else proxyBindSummary(results),
                                )
                                onChanged()
                                onDismiss()
                            } catch (e: Exception) {
                                snackbar.showSnackbar("绑定失败：${e.message ?: "未知错误"}")
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.weight(2f),
                    primary = true,
                    enabled = !busy && !(mode == 0 && pools.isEmpty()) && !(mode == 1 && proxies.isEmpty()),
                )
            }
        }
    }
}
