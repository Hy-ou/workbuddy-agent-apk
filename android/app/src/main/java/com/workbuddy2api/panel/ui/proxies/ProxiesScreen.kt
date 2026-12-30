package com.workbuddy2api.panel.ui.proxies

import android.annotation.SuppressLint

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.workbuddy2api.panel.data.Account
import com.workbuddy2api.panel.data.ProxiesResp
import com.workbuddy2api.panel.data.ProxyItem
import com.workbuddy2api.panel.data.ProxyLine
import com.workbuddy2api.panel.data.ProxyPool
import com.workbuddy2api.panel.data.ProxyPoolInput
import com.workbuddy2api.panel.data.ProxySettings
import com.workbuddy2api.panel.data.WbRepository
import com.workbuddy2api.panel.data.proxyExitLine
import com.workbuddy2api.panel.data.proxyExpiryText
import com.workbuddy2api.panel.data.proxyPoolSummary
import com.workbuddy2api.panel.data.proxyStatusText
import com.workbuddy2api.panel.ui.components.ConfirmDialog
import com.workbuddy2api.panel.ui.components.EmptyState
import com.workbuddy2api.panel.ui.components.ErrorBox
import com.workbuddy2api.panel.ui.components.FilterChips
import com.workbuddy2api.panel.ui.components.LoadingBox
import com.workbuddy2api.panel.ui.components.LocalSnackbar
import com.workbuddy2api.panel.ui.components.Mono
import com.workbuddy2api.panel.ui.components.SectionHeader
import com.workbuddy2api.panel.ui.components.StatusChip
import com.workbuddy2api.panel.ui.components.Tone
import com.workbuddy2api.panel.ui.components.WbButton
import com.workbuddy2api.panel.ui.components.WbCard
import com.workbuddy2api.panel.ui.components.WbPullRefresh
import com.workbuddy2api.panel.ui.components.WbTextField
import com.workbuddy2api.panel.ui.components.WbTopBar
import com.workbuddy2api.panel.ui.state.Loadable
import com.workbuddy2api.panel.ui.state.rememberPollingLoader
import com.workbuddy2api.panel.ui.theme.LocalWbColors
import kotlinx.coroutines.launch
import java.time.OffsetDateTime

/** 代理池二级页面：池管理 + 代理列表（导入/测试/编辑/删除/批量）+ 池设置。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProxiesScreen(repo: WbRepository, onBack: () -> Unit) {
    val colors = LocalWbColors.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    val loader = rememberPollingLoader(6_000L, true, repo) { repo.proxies() }
    val overviewLoader = rememberPollingLoader(15_000L, true, repo) { repo.overview() }
    val resp = (loader.state as? Loadable.Ready<ProxiesResp>)?.data
    val overview = (overviewLoader.state as? Loadable.Ready)?.data
    val accountNames = remember(overview) {
        (overview?.accounts.orEmpty()).associate { it.uid to it.nickname.ifBlank { it.uid.take(8) } }
    }
    val accountList = overview?.accounts.orEmpty()

    var poolFilter by remember { mutableStateOf("") } // "" = 全部池
    var statusFilter by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectMode by remember { mutableStateOf(false) }

    var showImport by remember { mutableStateOf(false) }
    var importDefaultPool by remember { mutableStateOf("") }
    var editingPool by remember { mutableStateOf<ProxyPool?>(null) }
    var showNewPool by remember { mutableStateOf(false) }
    var editingProxy by remember { mutableStateOf<ProxyItem?>(null) }
    var bindPoolTarget by remember { mutableStateOf<ProxyPool?>(null) }
    var bindProxyTarget by remember { mutableStateOf<ProxyItem?>(null) }
    var pendingConfirm by remember { mutableStateOf<ProxyConfirm?>(null) }
    var busy by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    // 导出代理（带明文密码，落到用户选择的文件）
    var exportContent by remember { mutableStateOf<String?>(null) }
    val exportSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val content = exportContent
        exportContent = null
        if (uri == null || content == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                        ?: error("无法写入所选文件")
                }
            }.onSuccess { snackbar.showSnackbar("已导出代理列表（含密码，请妥善保管）") }
                .onFailure { snackbar.showSnackbar("导出失败：${it.message}") }
        }
    }

    val pools = resp?.view?.pools.orEmpty()
    val allProxies = resp?.view?.proxies.orEmpty()
    val view = resp?.view
    val poolNames = pools.associate { it.id to it.name }

    val filtered = remember(allProxies, poolFilter, statusFilter, query) {
        val q = query.trim().lowercase()
        allProxies.filter { p ->
            if (poolFilter.isNotEmpty() && p.pool != poolFilter) return@filter false
            if (q.isNotEmpty() && !p.name.lowercase().contains(q) && !p.url.lowercase().contains(q) &&
                !p.host.lowercase().contains(q) && p.health.exit?.ip.orEmpty().contains(q)
            ) return@filter false
            when (statusFilter) {
                1 -> p.usable
                2 -> p.health.state == "down"
                3 -> p.expired || p.expiring
                4 -> p.accounts.isNotEmpty() || (p.platformAccounts?.isNotEmpty() == true)
                else -> true
            }
        }
    }

    fun runAction(label: String, block: suspend () -> String) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                snackbar.showSnackbar(block())
                loader.refresh(quiet = true)
            } catch (e: Exception) {
                snackbar.showSnackbar("$label 失败：${e.message ?: "未知错误"}")
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        WbTopBar(title = "代理池", subtitle = "按账号固定出口 IP · 防止同 IP 批量风控", onBack = onBack) {
            IconButton(
                onClick = {
                    runAction("全部重测") {
                        val r = repo.testAllProxies()
                        "已在后台重测 ${r.total} 个代理"
                    }
                },
                enabled = !busy && allProxies.isNotEmpty(),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "全部重测", tint = colors.ink)
            }
            IconButton(
                onClick = {
                    importDefaultPool = poolFilter
                    showImport = true
                },
            ) {
                Icon(Icons.Filled.Add, contentDescription = "导入代理", tint = colors.ink)
            }
        }

        when (val s = loader.state) {
            is Loadable.Loading -> LoadingBox(Modifier.fillMaxSize())
            is Loadable.Failed -> {
                if (isProxyUnsupportedMessage(s.message)) {
                    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
                        EmptyState(
                            title = "当前服务器未启用代理池",
                            subtitle = "代理池需要内置新版网关或较新的远程 workbuddy2api 服务器（/panel/api/proxies）。",
                            actionText = "重新检查",
                            onAction = { loader.refreshUser() },
                        )
                    }
                } else {
                    ErrorBox(s.message, onRetry = { loader.refreshUser() })
                }
            }
            else -> {
                val data = resp ?: ProxiesResp()
                val st = data.view.settings
                val warn = data.view.warnings
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = if (selectMode) 140.dp else 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // 概览统计
                    item(key = "stats") {
                        WbCard {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatMini("代理", "${allProxies.size}", Modifier.weight(1f))
                                StatMini("可用", "${allProxies.count { it.usable }}", Modifier.weight(1f), Tone.Ok)
                                StatMini("不通", "${warn.down}", Modifier.weight(1f), if (warn.down > 0) Tone.Warn else Tone.Neutral)
                                StatMini("等代理", "${warn.waiting}", Modifier.weight(1f), if (warn.waiting > 0) Tone.Warn else Tone.Neutral)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "未绑代理的号出口：${data.view.defaultExit?.ip ?: "直连 / 环境变量代理"}" +
                                    (data.view.defaultExit?.geoText?.takeIf { it.isNotBlank() }?.let { "（$it）" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.ink3,
                            )
                            if (st.requireBound) {
                                Spacer(Modifier.height(4.dp))
                                Text("已开启「只许走号的代理」：没绑代理的号不发出站请求。", style = MaterialTheme.typography.bodySmall, color = colors.warn)
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                WbButton(
                                    text = "导入代理",
                                    onClick = {
                                        importDefaultPool = poolFilter
                                        showImport = true
                                    },
                                    modifier = Modifier.weight(1f),
                                    primary = true,
                                )
                                WbButton(
                                    text = if (showSettings) "收起设置" else "池设置",
                                    onClick = { showSettings = !showSettings },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (allProxies.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    WbButton(
                                        text = "导出",
                                        onClick = {
                                            scope.launch {
                                                runCatching { repo.exportProxies() }.onSuccess { txt ->
                                                    exportContent = txt
                                                    exportSaver.launch("workbuddy-proxies.txt")
                                                }.onFailure { snackbar.showSnackbar("导出失败：${it.message}") }
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    WbButton(
                                        text = "删掉不可用",
                                        onClick = {
                                            pendingConfirm = ProxyConfirm(
                                                title = "删掉不可用代理",
                                                text = "将删除所有「不通」和「已到期」的代理。绑在这些代理上的号会改绑到同池可用代理，没有空位则等待。",
                                                confirmText = "删除",
                                                destructive = true,
                                            ) {
                                                runAction("清理") {
                                                    val d = repo.deleteUnavailableProxies()
                                                    "已删除 ${d.deleted} 个不可用代理"
                                                }
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        enabled = !busy,
                                        tone = Tone.Bad,
                                    )
                                }
                            }
                        }
                    }

                    if (showSettings && view != null) {
                        item(key = "settings") {
                            ProxySettingsCard(
                                settings = st,
                                busy = busy,
                                onSave = { newSettings ->
                                    if (busy) return@ProxySettingsCard
                                    busy = true
                                    scope.launch {
                                        try {
                                            repo.saveProxySettings(newSettings)
                                            snackbar.showSnackbar("代理池设置已保存并生效")
                                            showSettings = false
                                            loader.refresh(quiet = true)
                                        } catch (e: Exception) {
                                            snackbar.showSnackbar("保存设置失败：${e.message}")
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                            )
                        }
                    }

                    // 代理池（分组）
                    item(key = "pools-header") {
                        SectionHeader(
                            title = "代理池（${pools.size}）",
                            subtitle = "把账号绑到池，池内按最少绑定自动分配固定 IP",
                            trailing = {
                                Text(
                                    "+ 新建池",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showNewPool = true }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                )
                            },
                        )
                    }
                    if (pools.isEmpty()) {
                        item(key = "pools-empty") {
                            WbCard {
                                Text("还没有代理池", style = MaterialTheme.typography.titleSmall, color = colors.ink)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "第 1 步：新建一个池（如「国内」）→ 第 2 步：点「导入代理」粘贴 IP → 第 3 步：在「账号」页给账号绑定该池，或直接勾选「设为默认池」让新登录的号自动入池。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.ink3,
                                )
                            }
                        }
                    } else {
                        items(pools, key = { "pool-" + it.id }) { p ->
                            ProxyPoolCard(
                                pool = p,
                                selectedForFilter = poolFilter == p.id,
                                accountNames = accountNames,
                                onFilter = { poolFilter = if (poolFilter == p.id) "" else p.id },
                                onEdit = { editingPool = p },
                                onImport = {
                                    importDefaultPool = p.id
                                    showImport = true
                                },
                                onBind = { bindPoolTarget = p },
                                onRebalance = {
                                    pendingConfirm = ProxyConfirm(
                                        title = "池内重新均分",
                                        text = "「${p.name}」里未单独指定的号将重新按绑号最少分配代理。这会改变部分账号的出口 IP，确认继续？",
                                        confirmText = "重新均分",
                                    ) {
                                        runAction("重新均分") {
                                            val r = repo.rebalanceProxyPool(p.id)
                                            "重新均分完成，${r.moved} 个号更换了代理"
                                        }
                                    }
                                },
                                onDelete = {
                                    pendingConfirm = ProxyConfirm(
                                        title = "删除代理池",
                                        text = if (p.proxies > 0) "池「${p.name}」里还有 ${p.proxies} 个代理，请先移走或删除池内代理。" else "确认删除代理池「${p.name}」？",
                                        confirmText = "删除",
                                        destructive = true,
                                        enabled = p.proxies == 0,
                                    ) {
                                        runAction("删除池") {
                                            repo.deleteProxyPool(p.id)
                                            if (poolFilter == p.id) poolFilter = ""
                                            "已删除代理池「${p.name}」"
                                        }
                                    }
                                },
                            )
                        }
                    }

                    // 代理表
                    item(key = "proxies-header") {
                        SectionHeader(
                            title = "代理列表（${filtered.size}/${allProxies.size}）",
                            subtitle = "长按或点「批量」多选；点卡片看出口 IP 与绑定账号",
                            trailing = {
                                Text(
                                    if (selectMode) "退出批量" else "批量",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            selectMode = !selectMode
                                            if (!selectMode) selected = emptySet()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                )
                            },
                        )
                    }

                    item(key = "proxies-filter") {
                        Column {
                            FilterChips(
                                labels = listOf("全部池") + pools.map { it.name },
                                selectedIndex = (listOf("") + pools.map { it.id }).indexOf(poolFilter).coerceAtLeast(0),
                                onSelect = { poolFilter = (listOf("") + pools.map { it.id })[it] },
                            )
                            Spacer(Modifier.height(6.dp))
                            FilterChips(
                                labels = listOf("全部", "可用", "不通", "到期/临期", "已绑号"),
                                selectedIndex = statusFilter,
                                onSelect = { statusFilter = it },
                            )
                            Spacer(Modifier.height(6.dp))
                            WbTextField(
                                value = query,
                                onValueChange = { query = it },
                                label = "搜索代理",
                                placeholder = "名称 / IP / 端口 / 出口 IP",
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    if (filtered.isEmpty()) {
                        item(key = "proxies-empty") {
                            WbCard {
                                Text(
                                    if (allProxies.isEmpty()) "还没有代理，点右上角 + 粘贴或批量导入。" else "当前筛选下没有代理。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.ink3,
                                )
                            }
                        }
                    } else {
                        items(filtered, key = { "px-" + it.id }) { p ->
                            ProxyItemCard(
                                proxy = p,
                                poolName = poolNames[p.pool].orEmpty(),
                                accountNames = accountNames,
                                selectMode = selectMode,
                                checked = p.id in selected,
                                onToggleSelect = {
                                    selected = if (p.id in selected) selected - p.id else selected + p.id
                                },
                                onTest = {
                                    if (busy) return@ProxyItemCard
                                    busy = true
                                    scope.launch {
                                        snackbar.showSnackbar("正在测试「${p.name}」…")
                                        try {
                                            repo.testProxy(p.id)
                                            val fresh = repo.proxies().view.proxies.firstOrNull { it.id == p.id }
                                            val (st, _) = fresh?.let { proxyStatusText(it) } ?: ("已测试" to "ok")
                                            snackbar.showSnackbar("「${p.name}」测试结果：$st · ${proxyExitLine(fresh ?: p)}")
                                        } catch (e: Exception) {
                                            snackbar.showSnackbar("测试失败：${e.message}")
                                        } finally {
                                            busy = false
                                            loader.refresh(quiet = true)
                                        }
                                    }
                                },
                                onEdit = { editingProxy = p },
                                onDelete = {
                                    pendingConfirm = ProxyConfirm(
                                        title = "删除代理",
                                        text = "确认删除代理「${p.name}」？绑在它上面的 ${p.accounts.size} 个号将改绑同池其它代理或等待代理。",
                                        confirmText = "删除",
                                        destructive = true,
                                    ) {
                                        runAction("删除代理") {
                                            repo.deleteProxies(listOf(p.id))
                                            "已删除代理「${p.name}」"
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    // 底部批量操作悬浮条
    if (selectMode && selected.isNotEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            WbCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                Text("已选 ${selected.size} 个代理", style = MaterialTheme.typography.titleSmall, color = colors.ink)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WbButton(
                            text = "改 socks5",
                            onClick = {
                                val ids = selected.toList()
                                runAction("切换协议") {
                                    val r = repo.switchProxyScheme(ids, "socks5")
                                    r.message.ifBlank { "协议已切换" }
                                }
                                selected = emptySet()
                            },
                            modifier = Modifier.weight(1f),
                            enabled = !busy,
                        )
                        WbButton(
                            text = "改 socks5h",
                            onClick = {
                                val ids = selected.toList()
                                runAction("切换协议") {
                                    val r = repo.switchProxyScheme(ids, "socks5h")
                                    r.message.ifBlank { "协议已切换" }
                                }
                                selected = emptySet()
                            },
                            modifier = Modifier.weight(1f),
                            enabled = !busy,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WbButton(
                            text = "删除所选",
                            onClick = {
                                val ids = selected.toList()
                                pendingConfirm = ProxyConfirm(
                                    title = "删除所选代理",
                                    text = "确认删除选中的 ${ids.size} 个代理？",
                                    confirmText = "删除",
                                    destructive = true,
                                ) {
                                    runAction("批量删除") {
                                        repo.deleteProxies(ids)
                                        "已删除 ${ids.size} 个代理"
                                    }
                                }
                                selected = emptySet()
                            },
                            modifier = Modifier.weight(1f),
                            tone = Tone.Bad,
                        )
                        WbButton(
                            text = "取消选择",
                            onClick = { selected = emptySet() },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    // 弹层与对话框
    if (showNewPool || editingPool != null) {
        ProxyPoolEditSheet(
            initial = editingPool,
            busy = busy,
            onDismiss = {
                showNewPool = false
                editingPool = null
            },
            onSubmit = { input ->
                if (busy) return@ProxyPoolEditSheet
                busy = true
                scope.launch {
                    try {
                        val editing = editingPool
                        if (editing == null) {
                            val id = repo.createProxyPool(input)
                            if (input.adoptUnbound) {
                                // 新建时已由网关处理 adopt；把新建的池应用到当前筛选，方便紧接着导代理
                                poolFilter = id
                            }
                            snackbar.showSnackbar("已创建代理池「${input.name}」")
                        } else {
                            repo.updateProxyPool(editing.id, input)
                            snackbar.showSnackbar("已保存代理池「${input.name}」")
                        }
                        showNewPool = false
                        editingPool = null
                        loader.refresh(quiet = true)
                    } catch (e: Exception) {
                        snackbar.showSnackbar("保存池失败：${e.message}")
                    } finally {
                        busy = false
                    }
                }
            },
        )
    }

    editingProxy?.let { p ->
        ProxyEditSheet(
            proxy = p,
            pools = pools,
            busy = busy,
            onDismiss = { editingProxy = null },
            onSave = { name, url, poolId, clearExpiry, expiryIso ->
                if (busy) return@ProxyEditSheet
                busy = true
                scope.launch {
                    try {
                        repo.updateProxy(p.id, name, url, poolId, expiresAtIso = expiryIso, clearExpiry = clearExpiry)
                        snackbar.showSnackbar("已保存代理「${name.ifBlank { p.name }}」")
                        editingProxy = null
                        loader.refresh(quiet = true)
                    } catch (e: Exception) {
                        snackbar.showSnackbar("修改失败：${e.message}")
                    } finally {
                        busy = false
                    }
                }
            },
            onBindAccounts = {
                editingProxy = null
                bindProxyTarget = p
            },
        )
    }

    if (showImport) {
        ImportProxiesSheet(
            repo = repo,
            pools = pools,
            initialPoolId = importDefaultPool,
            onDismiss = { showImport = false },
            onNeedNewPool = {
                showImport = false
                showNewPool = true
            },
                    onDone = {
                        showImport = false
                        loader.refresh(quiet = true)
                    },
        )
    }

    bindPoolTarget?.let { pool ->
        PoolAccountBindSheet(
            repo = repo,
            pool = pool,
            accounts = accountList,
            bindings = resp?.accounts.orEmpty(),
            onDismiss = { bindPoolTarget = null },
            onDone = {
                bindPoolTarget = null
                loader.refresh(quiet = true)
                overviewLoader.refresh(quiet = true)
            },
        )
    }

    bindProxyTarget?.let { px ->
        val accounts = accountList
        ModalBottomSheet(
            onDismissRequest = { bindProxyTarget = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface,
        ) {
            DirectProxyAccountsContent(
                repo = repo,
                proxy = px,
                accounts = accounts,
                onDone = {
                    bindProxyTarget = null
                    loader.refresh(quiet = true)
                    overviewLoader.refresh(quiet = true)
                },
            )
        }
    }

    pendingConfirm?.let { c ->
        ConfirmDialog(
            title = c.title,
            text = c.text,
            confirmText = if (c.enabled) c.confirmText else "知道了",
            destructive = c.destructive && c.enabled,
            onConfirm = {
                pendingConfirm = null
                if (c.enabled) c.action()
            },
            onDismiss = { pendingConfirm = null },
        )
    }
}

private data class ProxyConfirm(
    val title: String,
    val text: String,
    val confirmText: String,
    val destructive: Boolean = false,
    val enabled: Boolean = true,
    val action: () -> Unit,
)

@Composable
private fun StatMini(label: String, value: String, modifier: Modifier = Modifier, tone: Tone = Tone.Neutral) {
    val colors = LocalWbColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface2)
            .padding(10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.ink3, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            color = when (tone) {
                Tone.Ok -> colors.ok
                Tone.Warn -> colors.warn
                Tone.Bad -> colors.bad
                Tone.Accent -> colors.accent
                else -> colors.ink
            },
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun ProxyPoolCard(
    pool: ProxyPool,
    selectedForFilter: Boolean,
    accountNames: Map<String, String>,
    onFilter: () -> Unit,
    onEdit: () -> Unit,
    onImport: () -> Unit,
    onBind: () -> Unit,
    onRebalance: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalWbColors.current
    val tags = buildList {
        if (pool.defaultFor?.contains("cn") == true) add("国内默认池")
        if (pool.defaultFor?.contains("global") == true) add("国际默认池")
        if (selectedForFilter) add("已筛选")
    }
    WbCard(onClick = onFilter) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(pool.name, style = MaterialTheme.typography.titleMedium, color = colors.ink, modifier = Modifier.weight(1f))
            tags.forEach { t ->
                StatusChip(t, if (t == "已筛选") Tone.Accent else Tone.Ok)
                Spacer(Modifier.width(4.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(proxyPoolSummary(pool), style = MaterialTheme.typography.bodySmall, color = colors.ink3)
        if (pool.waiting > 0) {
            Spacer(Modifier.height(4.dp))
            Text("有 ${pool.waiting} 个号在等代理：请导入更多 IP 或调高每代理上限。", style = MaterialTheme.typography.bodySmall, color = colors.warn)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WbButton("导 IP 入池", onClick = onImport, modifier = Modifier.weight(1f), primary = true)
            WbButton("绑定账号", onClick = onBind, modifier = Modifier.weight(1f))
            WbButton("编辑", onClick = onEdit, modifier = Modifier.weight(0.8f))
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WbButton("重新均分", onClick = onRebalance, modifier = Modifier.weight(1f))
            WbButton("删除池", onClick = onDelete, modifier = Modifier.weight(1f), tone = Tone.Bad)
        }
    }
}

@Composable
private fun ProxyItemCard(
    proxy: ProxyItem,
    poolName: String,
    accountNames: Map<String, String>,
    selectMode: Boolean,
    checked: Boolean,
    onToggleSelect: () -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalWbColors.current
    val (stText, stKind) = proxyStatusText(proxy)
    val tone = when (stKind) {
        "ok" -> Tone.Ok
        "down", "expired" -> Tone.Bad
        else -> Tone.Neutral
    }
    WbCard(onClick = if (selectMode) onToggleSelect else onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selectMode) {
                Checkbox(checked = checked, onCheckedChange = { onToggleSelect() })
            }
            Column(Modifier.weight(1f)) {
                Text(proxy.name.ifBlank { proxy.host }, style = MaterialTheme.typography.titleSmall, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${proxy.scheme.uppercase()} · ${poolName.ifBlank { "未入池" }}" +
                        " · ${proxy.accounts.size} 号",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.ink3,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusChip(stText, tone)
        }
        Spacer(Modifier.height(6.dp))
                Mono(proxy.url, size = 11.5.sp, color = colors.ink2)
        Spacer(Modifier.height(4.dp))
        Text("出口：${proxyExitLine(proxy)}", style = MaterialTheme.typography.bodySmall, color = colors.accent)
        proxy.health.error.takeIf { it.isNotBlank() && stKind == "down" }?.let {
            Text("原因：${it.take(100)}", style = MaterialTheme.typography.bodySmall, color = colors.bad, maxLines = 2)
        }
        proxyExpiryText(proxy).takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = if (proxy.expired || proxy.expiring) colors.warn else colors.ink3)
        }
        val flags = buildList {
            if (proxy.dupExit?.isNotEmpty() == true) add("出口重复(${proxy.dupExit.joinToString(",")})")
            if (proxy.sameAsDefault) add("与默认出口同 IP")
            if (proxy.exitChanged) add("24h 内 IP 变过")
            if (proxy.full) add("已满")
            if (proxy.over) add("超上限")
        }
        if (flags.isNotEmpty()) {
            Text(flags.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = colors.warn)
        }
        val boundPreview = proxy.accounts.map { accountNames[it] ?: it.take(8) }
        Text(
            buildString {
                append("绑定 ${proxy.accounts.size} 个 WB 号")
                if (!proxy.platformAccounts.isNullOrEmpty()) append(" + ${proxy.platformAccounts.size} 个平台号")
                if (boundPreview.isNotEmpty()) append("：" + boundPreview.take(3).joinToString("、") + if (boundPreview.size > 3) " 等" else "")
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.ink3,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!selectMode) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WbButton("测试", onClick = onTest, modifier = Modifier.weight(1f), primary = true)
                WbButton("编辑/改绑", onClick = onEdit, modifier = Modifier.weight(1.4f))
                WbButton("删除", onClick = onDelete, modifier = Modifier.weight(1f), tone = Tone.Bad)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProxyPoolEditSheet(
    initial: ProxyPool?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (ProxyPoolInput) -> Unit,
) {
    val colors = LocalWbColors.current
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var maxStr by remember { mutableStateOf((initial?.maxPerProxy ?: 0).takeIf { it > 0 }?.toString() ?: "") }
    var cn by remember { mutableStateOf(initial?.defaultFor?.contains("cn") == true) }
    var gl by remember { mutableStateOf(initial?.defaultFor?.contains("global") == true) }
    var adopt by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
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
            Text(if (initial == null) "新建代理池" else "编辑代理池", style = MaterialTheme.typography.titleLarge, color = colors.ink)
            Spacer(Modifier.height(12.dp))
            WbTextField(value = name, onValueChange = { name = it }, label = "池名称", placeholder = "例如：国内常用、香港专线", modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            WbTextField(
                value = maxStr,
                onValueChange = { maxStr = it.filter { c -> c.isDigit() } },
                label = "每个代理最多绑定账号数（0 或留空 = 不限）",
                placeholder = "例如 2 或 3，防单 IP 号过多",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            SwitchLine("设为国内版新号默认池", "新登录/导入的国内版号自动进入此池分配 IP", cn) { cn = it }
            SwitchLine("设为国际版新号默认池", "新登录/导入的国际版号自动进入此池分配 IP", gl) { gl = it }
            if (initial == null || (!cn && initial.defaultFor?.contains("cn") != true) || (!gl && initial.defaultFor?.contains("global") != true)) {
                SwitchLine(
                    "同时纳入现有未绑代理的号",
                    "开启后会把已有但没绑代理的号也放进默认池（会改变这些号的出口 IP）",
                    adopt,
                ) { adopt = it }
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WbButton("取消", onClick = onDismiss, modifier = Modifier.weight(1f), enabled = !busy)
                WbButton(
                    text = if (busy) "保存中…" else "保存",
                    onClick = {
                        if (name.isBlank()) return@WbButton
                        onSubmit(
                            ProxyPoolInput(
                                name = name.trim(),
                                maxPerProxy = maxStr.toIntOrNull() ?: 0,
                                defaultCn = cn,
                                defaultGlobal = gl,
                                adoptUnbound = adopt && (cn || gl),
                            ),
                        )
                    },
                    modifier = Modifier.weight(2f),
                    primary = true,
                    enabled = !busy && name.isNotBlank(),
                )
            }
        }
    }
}

@Composable
private fun SwitchLine(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalWbColors.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = colors.ink)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = colors.ink3)
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.accent, checkedThumbColor = colors.bg),
        )
    }
}

@SuppressLint("AuthLeak")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProxyEditSheet(
    proxy: ProxyItem,
    pools: List<ProxyPool>,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, url: String, poolId: String, clearExpiry: Boolean, expiryIso: String?) -> Unit,
    onBindAccounts: () -> Unit,
) {
    val colors = LocalWbColors.current
    var name by remember { mutableStateOf(proxy.name) }
    var url by remember { mutableStateOf(proxy.url) }
    var poolId by remember { mutableStateOf(proxy.pool) }
    var clearExpiry by remember { mutableStateOf(false) }
    var expiryDays by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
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
            Text("编辑代理", style = MaterialTheme.typography.titleLarge, color = colors.ink)
            Spacer(Modifier.height(6.dp))
            Text(
                proxyExitLine(proxy) + "\n密码留作 *** 时自动沿用原密码；改 IP/端口/协议会立即重新测速。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink3,
            )
            Spacer(Modifier.height(12.dp))
            WbTextField(value = name, onValueChange = { name = it }, label = "名称", modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            WbTextField(value = url, onValueChange = { url = it }, label = "代理地址", placeholder = "socks5://user:pass@ip:port", singleLine = false, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Text("所属代理池", style = MaterialTheme.typography.labelLarge, color = colors.ink2)
            Spacer(Modifier.height(4.dp))
            val ids = pools.map { it.id }
            FilterChips(
                labels = pools.map { it.name },
                selectedIndex = ids.indexOf(poolId).coerceAtLeast(0),
                onSelect = { poolId = ids[it] },
            )
            Spacer(Modifier.height(8.dp))
            WbTextField(
                value = expiryDays,
                onValueChange = { expiryDays = it.filter { c -> c.isDigit() } },
                label = "延长/设置到期天数（留空不改）",
                placeholder = "例如 30",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            SwitchLine("清除到期时间", "不再按到期日暂停该代理", clearExpiry) { clearExpiry = it }
            Spacer(Modifier.height(12.dp))
            WbButton("给账号单独指定此代理（选号）", onClick = onBindAccounts, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WbButton("取消", onClick = onDismiss, modifier = Modifier.weight(1f), enabled = !busy)
                WbButton(
                    text = if (busy) "保存中…" else "保存",
                    onClick = {
                        val expIso = expiryDays.toIntOrNull()?.takeIf { it > 0 }?.let {
                            OffsetDateTime.now().plusDays(it.toLong()).toString()
                        }
                        onSave(name.trim(), url.trim(), poolId, clearExpiry && expIso == null, expIso)
                    },
                    modifier = Modifier.weight(2f),
                    primary = true,
                    enabled = !busy && poolId.isNotBlank(),
                )
            }
        }
    }
}

@SuppressLint("AuthLeak")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportProxiesSheet(
    repo: WbRepository,
    pools: List<ProxyPool>,
    initialPoolId: String,
    onDismiss: () -> Unit,
    onNeedNewPool: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = LocalWbColors.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()

    var text by remember { mutableStateOf("") }
    var schemeIndex by remember { mutableIntStateOf(0) }
    val schemes = listOf("http", "socks5", "socks5h")
    var poolId by remember { mutableStateOf(initialPoolId.ifBlank { pools.firstOrNull()?.id.orEmpty() }) }
    var expiryDays by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf<List<ProxyLine>?>(null) }
    var busy by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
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
            Text("导入代理 IP", style = MaterialTheme.typography.titleLarge, color = colors.ink)
            Spacer(Modifier.height(6.dp))
            Text(
                "一行一个，支持：\n" +
                    "socks5://用户:密码@IP:端口 备注名\n" +
                    "IP:端口:用户:密码\n" +
                    "用户:密码@IP:端口\n" +
                    "# 开头为注释。未写协议的行按下方默认协议解析；国内短效代理建议 socks5，海外防 DNS 污染建议 socks5h。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink3,
            )
            Spacer(Modifier.height(12.dp))
            WbTextField(
                value = text,
                onValueChange = {
                    text = it
                    lines = null
                },
                label = "代理列表",
                placeholder = "socks5://user:pass@1.2.3.4:1080 香港01\n1.2.3.5:8080:user:pass",
                singleLine = false,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Text("默认协议（未写协议的行）", style = MaterialTheme.typography.labelLarge, color = colors.ink2)
            FilterChips(labels = listOf("HTTP", "SOCKS5（本地解析）", "SOCKS5H（代理解析）"), selectedIndex = schemeIndex, onSelect = { schemeIndex = it })
            Spacer(Modifier.height(8.dp))
            Text("导入到池", style = MaterialTheme.typography.labelLarge, color = colors.ink2)
            if (pools.isEmpty()) {
                Text("需要先建一个代理池才能导入。", style = MaterialTheme.typography.bodySmall, color = colors.warn)
                Spacer(Modifier.height(8.dp))
                WbButton("去新建代理池", onClick = onNeedNewPool, primary = true, modifier = Modifier.fillMaxWidth())
            } else {
                val ids = pools.map { it.id }
                FilterChips(labels = pools.map { it.name }, selectedIndex = ids.indexOf(poolId).coerceAtLeast(0), onSelect = { poolId = ids[it] })
            }
            Spacer(Modifier.height(8.dp))
            WbTextField(
                value = expiryDays,
                onValueChange = { expiryDays = it.filter { c -> c.isDigit() } },
                label = "整批到期天数（可选，留空不过期）",
                placeholder = "例如 30",
                modifier = Modifier.fillMaxWidth(),
            )

            lines?.let { ls ->
                Spacer(Modifier.height(12.dp))
                val valid = ls.count { it.isValid }
                val invalid = ls.count { it.error.isNotBlank() }
                val dup = ls.count { it.duplicate.isNotBlank() }
                Text("预览：可导入 $valid · 重复 $dup · 无法识别 $invalid", style = MaterialTheme.typography.titleSmall, color = if (valid > 0) colors.ok else colors.warn)
                Spacer(Modifier.height(6.dp))
                ls.take(12).forEach { l ->
                    Text(
                        "#${l.no} ${l.text} — " + when {
                            l.error.isNotBlank() -> l.error
                            l.duplicate == "existing" -> "与已有重复"
                            l.duplicate == "batch" -> "本批内重复"
                            else -> "可导入 → ${l.url}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (l.isValid) colors.ink2 else colors.warn,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (ls.size > 12) Text("…其余 ${ls.size - 12} 行从略", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
            }

            Spacer(Modifier.height(16.dp))
            val canImport = !busy && poolId.isNotBlank() && (lines?.any { it.isValid } == true)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WbButton(
                    text = if (busy) "处理中…" else "预览",
                    onClick = {
                        if (text.isBlank() || busy) return@WbButton
                        busy = true
                        scope.launch {
                            try {
                                lines = repo.previewProxies(text, schemes[schemeIndex])
                            } catch (e: Exception) {
                                snackbar.showSnackbar("预览失败：${e.message}")
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !busy && text.isNotBlank(),
                )
                WbButton(
                    text = "确认导入${lines?.let { " (${it.count { l -> l.isValid }})" } ?: ""}",
                    onClick = {
                        if (!canImport) return@WbButton
                        busy = true
                        scope.launch {
                            try {
                                val expIso = expiryDays.toIntOrNull()?.takeIf { it > 0 }
                                    ?.let { OffsetDateTime.now().plusDays(it.toLong()).toString() }
                                val res = repo.importProxies(text, schemes[schemeIndex], poolId, expIso)
                                snackbar.showSnackbar("已导入 ${res.addedCount} 个代理，网关正在后台测连通与出口 IP")
                                onDone()
                            } catch (e: Exception) {
                                snackbar.showSnackbar("导入失败：${e.message}")
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1.4f),
                    primary = true,
                    enabled = canImport,
                )
            }
        }
    }
}

@Composable
private fun ProxySettingsCard(settings: ProxySettings, busy: Boolean, onSave: (ProxySettings) -> Unit) {
    val colors = LocalWbColors.current
    var requireBound by remember { mutableStateOf(settings.requireBound) }
    var health by remember { mutableStateOf(settings.healthMinutes.toString()) }
    var exitMin by remember { mutableStateOf(settings.exitMinutes.toString()) }
    var rebind by remember { mutableStateOf(settings.rebindMinutes.toString()) }
    var warnDays by remember { mutableStateOf(settings.expiryWarnDays.toString()) }
    var urls by remember { mutableStateOf(settings.exitIpUrls.orEmpty().joinToString("\n")) }

    WbCard {
        Text("代理池设置", style = MaterialTheme.typography.titleSmall, color = colors.ink)
        Spacer(Modifier.height(4.dp))
        SwitchLine("只许走号的代理", "开启后未绑代理的账号一律暂停出站（防止回落本机 IP 被关联风控）", requireBound) { requireBound = it }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WbTextField(value = health, onValueChange = { health = it.filter(Char::isDigit) }, label = "健康检查(分)", modifier = Modifier.weight(1f))
            WbTextField(value = exitMin, onValueChange = { exitMin = it.filter(Char::isDigit) }, label = "出口IP查询(分)", modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WbTextField(value = rebind, onValueChange = { rebind = it.filter(Char::isDigit) }, label = "故障改绑(分)", modifier = Modifier.weight(1f))
            WbTextField(value = warnDays, onValueChange = { warnDays = it.filter(Char::isDigit) }, label = "到期提醒(天)", modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        WbTextField(
            value = urls,
            onValueChange = { urls = it },
            label = "查出口 IP 的地址（可选，一行一个）",
            placeholder = "http://ip-api.com/json\nhttps://api.ipify.org?format=json",
            singleLine = false,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        WbButton(
            text = if (busy) "保存中…" else "保存设置",
            onClick = {
                onSave(
                    settings.copy(
                        requireBound = requireBound,
                        healthMinutes = health.toIntOrNull() ?: 5,
                        exitMinutes = exitMin.toIntOrNull() ?: 60,
                        rebindMinutes = rebind.toIntOrNull() ?: 30,
                        expiryWarnDays = warnDays.toIntOrNull() ?: 3,
                        exitIpUrls = urls.lines().map { it.trim() }.filter { it.isNotEmpty() },
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth(),
            primary = true,
            enabled = !busy,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PoolAccountBindSheet(
    repo: WbRepository,
    pool: ProxyPool,
    accounts: List<Account>,
    bindings: Map<String, com.workbuddy2api.panel.data.ProxyAccountInfo>,
    onDismiss: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = LocalWbColors.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var busy by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            Text("把账号绑到「${pool.name}」", style = MaterialTheme.typography.titleLarge, color = colors.ink)
            Spacer(Modifier.height(4.dp))
            Text("勾选要放进这个池的 WorkBuddy 账号（已在此池的号保持不变）。", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WbButton("全选", onClick = { selected = accounts.map { it.uid }.toSet() }, modifier = Modifier.weight(1f))
                WbButton("清空", onClick = { selected = emptySet() }, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(
                Modifier.fillMaxWidth().height(360.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(accounts, key = { it.uid }) { a ->
                    val b = bindings[a.uid]
                    val inPool = b?.pool == pool.id && b.proxy.isNotBlank()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (a.uid in selected) colors.accentSoft else colors.surface2)
                            .clickable {
                                selected = if (a.uid in selected) selected - a.uid else selected + a.uid
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = a.uid in selected, onCheckedChange = {
                            selected = if (a.uid in selected) selected - a.uid else selected + a.uid
                        })
                        Column(Modifier.weight(1f)) {
                            Text(a.nickname.ifBlank { a.uid.take(8) }, style = MaterialTheme.typography.bodyMedium, color = colors.ink, maxLines = 1)
                            Text(
                                if (b?.proxy.isNullOrBlank()) {
                                    if (inPool) "已在池内" else "未绑代理"
                                } else {
                                    "当前：${b?.proxyName.orEmpty()} · ${b?.exitIp.orEmpty()}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.ink3,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WbButton("取消", onClick = onDismiss, modifier = Modifier.weight(1f), enabled = !busy)
                WbButton(
                    text = if (busy) "绑定中…" else "绑定所选 (${selected.size})",
                    onClick = {
                        if (busy || selected.isEmpty()) return@WbButton
                        busy = true
                        scope.launch {
                            try {
                                val res = repo.bindProxies(uids = selected.toList(), pool = pool.id)
                                snackbar.showSnackbar(com.workbuddy2api.panel.data.proxyBindSummary(res))
                                onDone()
                            } catch (e: Exception) {
                                snackbar.showSnackbar("绑定失败：${e.message}")
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.weight(2f),
                    primary = true,
                    enabled = !busy && selected.isNotEmpty(),
                )
            }
        }
    }
}

@Composable
private fun DirectProxyAccountsContent(
    repo: WbRepository,
    proxy: ProxyItem,
    accounts: List<Account>,
    onDone: () -> Unit,
) {
    val colors = LocalWbColors.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<Set<String>>(proxy.accounts.toSet()) }
    var busy by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
        Text("单独指定到「${proxy.name}」", style = MaterialTheme.typography.titleLarge, color = colors.ink)
        Spacer(Modifier.height(4.dp))
        Text(proxyExitLine(proxy), style = MaterialTheme.typography.bodySmall, color = colors.accent)
        Text("勾选后，这些号固定走此代理（手动指定，不随池内均分改动）。", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxWidth().height(340.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(accounts, key = { it.uid }) { a ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (a.uid in selected) colors.accentSoft else colors.surface2)
                        .clickable { selected = if (a.uid in selected) selected - a.uid else selected + a.uid }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = a.uid in selected, onCheckedChange = {
                        selected = if (a.uid in selected) selected - a.uid else selected + a.uid
                    })
                    Text(a.nickname.ifBlank { a.uid.take(8) }, style = MaterialTheme.typography.bodyMedium, color = colors.ink, modifier = Modifier.weight(1f), maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        WbButton(
            text = if (busy) "保存中…" else "保存绑定（已选 ${selected.size}）",
            onClick = {
                if (busy) return@WbButton
                busy = true
                scope.launch {
                    try {
                        val toBind = selected.toList()
                        val toUnbind = proxy.accounts.filter { it !in selected }
                        if (toBind.isNotEmpty()) repo.bindProxies(toBind, proxy = proxy.id)
                        if (toUnbind.isNotEmpty()) repo.bindProxies(toUnbind, pool = proxy.pool)
                        snackbar.showSnackbar("代理绑定已更新")
                        onDone()
                    } catch (e: Exception) {
                        snackbar.showSnackbar("保存失败：${e.message}")
                    } finally {
                        busy = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            primary = true,
            enabled = !busy,
        )
    }
}
