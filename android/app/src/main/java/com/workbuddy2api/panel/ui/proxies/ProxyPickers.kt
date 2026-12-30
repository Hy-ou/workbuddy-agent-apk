package com.workbuddy2api.panel.ui.proxies

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.workbuddy2api.panel.data.PROXY_POOL_NONE
import com.workbuddy2api.panel.data.ProxiesResp
import com.workbuddy2api.panel.data.WbRepository
import com.workbuddy2api.panel.data.proxyExitLine
import com.workbuddy2api.panel.data.proxyPoolChoiceLabel
import com.workbuddy2api.panel.data.proxyPoolSummary
import com.workbuddy2api.panel.data.proxyStatusText
import com.workbuddy2api.panel.ui.components.FilterChips
import com.workbuddy2api.panel.ui.components.Tone
import com.workbuddy2api.panel.ui.state.Loader
import com.workbuddy2api.panel.ui.state.Loadable
import com.workbuddy2api.panel.ui.state.rememberLoader
import com.workbuddy2api.panel.ui.theme.LocalWbColors

@Composable
fun rememberProxiesLoader(repo: WbRepository, vararg keys: Any?): Loader<ProxiesResp> =
    rememberLoader(repo, *keys) { repo.proxies() }

internal fun isProxyUnsupportedMessage(msg: String): Boolean =
    msg.contains("501") || msg.contains("404") || msg.contains("405") ||
        msg.contains("proxy pool not available") || msg.contains("代理管理未启用")

/**
 * WorkBuddy 账号「代理池」选择器（用于添加账号、导入 JSON）：
 * 选项 = 默认池 / 各个池 / 不绑代理；`value`：空 = 默认池，`"-"` = 不绑代理，其余 = 池 ID。
 */
@Composable
fun ProxyPoolSelector(
    repo: WbRepository,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "代理池（新号出口 IP 分配）",
    reloadKey: Any? = null,
    onOpenProxyManager: (() -> Unit)? = null,
) {
    val colors = LocalWbColors.current
    val loader = rememberProxiesLoader(repo, reloadKey)
    val state = loader.state
    val resp = (state as? Loadable.Ready<ProxiesResp>)?.data
    val failedMsg = (state as? Loadable.Failed)?.message.orEmpty()
    val unsupported = isProxyUnsupportedMessage(failedMsg)
    val pools = resp?.view?.pools.orEmpty()

    Column(modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = colors.ink2)
        Spacer(Modifier.height(4.dp))
        when {
            unsupported -> {
                Text(
                    "当前服务器未启用代理池（需内置新版网关或升级服务端）。账号将走默认网络线路。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.ink3,
                )
            }
            state is Loadable.Loading -> {
                Text("正在读取代理池…", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
            }
            else -> {
                val values = listOf("") + pools.map { it.id } + PROXY_POOL_NONE
                val labels = values.map { proxyPoolChoiceLabel(it, pools) }
                val idx = values.indexOf(value).coerceAtLeast(0)
                FilterChips(labels = labels, selectedIndex = idx, onSelect = { onValueChange(values[it]) })
                val selectedPool = pools.firstOrNull { it.id == value }
                val desc = when {
                    selectedPool != null -> proxyPoolSummary(selectedPool)
                    value == PROXY_POOL_NONE -> "登录与后续请求走设备默认网络（或环境变量全局代理）"
                    pools.isEmpty() -> "还没有代理池。点下方「管理代理池」创建池并导入代理 IP，或先使用默认线路。"
                    else -> "按域使用默认池（在池卡片上勾选「默认池」设置）；登录请求本身也会走分到的代理。"
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (selectedPool != null) colors.accent else colors.ink3,
                )
            }
        }
        if (onOpenProxyManager != null) {
            Text(
                text = "管理代理池 / 导入代理 IP →",
                style = MaterialTheme.typography.labelMedium,
                color = colors.accent,
                modifier = Modifier
                    .clickable(onClick = onOpenProxyManager)
                    .padding(vertical = 8.dp),
            )
        }
    }
}

/**
 * 其它平台账号（Trae / Qoder / MaaS / 豆包等）的显式单代理选择器：
 * `proxyId` = "" 表示不绑定（默认线路），其它值为代理 ID。
 */
@Composable
fun ProviderProxySelector(
    repo: WbRepository,
    proxyId: String,
    onProxyChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    reloadKey: Any? = null,
) {
    val colors = LocalWbColors.current
    val loader = rememberProxiesLoader(repo, reloadKey)
    val resp = (loader.state as? Loadable.Ready<ProxiesResp>)?.data ?: return
    val proxies = resp.view.proxies
    val requireBound = resp.view.settings.requireBound

    Column(modifier.fillMaxWidth()) {
        Text("出站代理（防止同 IP 风控）", style = MaterialTheme.typography.labelLarge, color = colors.ink2)
        Spacer(Modifier.height(4.dp))
        if (proxies.isEmpty()) {
            Text(
                if (requireBound) "当前开启了「只许走号的代理」，请先到「设置 → 代理池」添加代理。"
                else "还没有导入代理 IP；可先到「设置 → 代理池」添加后在此指定。",
                style = MaterialTheme.typography.bodySmall,
                color = if (requireBound) colors.warn else colors.ink3,
            )
            return@Column
        }
        val options = listOf("") + proxies.map { it.id }
        val labels = listOf("默认线路") + proxies.map { p ->
            val (st, _) = proxyStatusText(p)
            "${p.name}（${st.take(6)}）"
        }
        FilterChips(
            labels = labels,
            selectedIndex = options.indexOf(proxyId).coerceAtLeast(0),
            onSelect = { onProxyChange(options[it]) },
        )
        val chosen = proxies.firstOrNull { it.id == proxyId }
        if (chosen != null) {
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    proxyExitLine(chosen),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (chosen.usable) colors.accent else colors.warn,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                androidx.compose.material3.Text(
                    text = chosen.url,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.ink3,
                    maxLines = 1,
                )
            }
        } else if (requireBound) {
            Text("已开启「只许走号的代理」，不选代理将无法出站。", style = MaterialTheme.typography.bodySmall, color = colors.warn)
        }
    }
}
