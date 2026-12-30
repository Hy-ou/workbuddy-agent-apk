package com.workbuddy2api.panel.ui.accounts

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Checkbox
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.workbuddy2api.panel.data.Account
import com.workbuddy2api.panel.data.AccountAuth
import com.workbuddy2api.panel.data.BulkAction
import com.workbuddy2api.panel.data.ExportResult
import com.workbuddy2api.panel.data.ImportResult
import com.workbuddy2api.panel.data.Overview
import com.workbuddy2api.panel.data.PROVIDER_TARGETS
import com.workbuddy2api.panel.data.ProvidersPage
import com.workbuddy2api.panel.data.WbHttpException
import com.workbuddy2api.panel.data.WbRepository
import com.workbuddy2api.panel.data.isWorkBuddyTarget
import com.workbuddy2api.panel.data.proxyAccountSummary
import com.workbuddy2api.panel.data.proxyBindSummary
import com.workbuddy2api.panel.ui.proxies.BindProxySheet
import com.workbuddy2api.panel.ui.proxies.ProxyPoolSelector
import com.workbuddy2api.panel.ui.components.ConfirmDialog
import com.workbuddy2api.panel.ui.components.EmptyState
import com.workbuddy2api.panel.ui.components.ErrorBox
import com.workbuddy2api.panel.ui.components.FilterChips
import com.workbuddy2api.panel.ui.components.LoadingBox
import com.workbuddy2api.panel.ui.components.LocalSnackbar
import com.workbuddy2api.panel.ui.components.Mono
import com.workbuddy2api.panel.ui.components.RealmBadge
import com.workbuddy2api.panel.ui.components.StatusChip
import com.workbuddy2api.panel.ui.components.Tone
import com.workbuddy2api.panel.ui.components.WbButton
import com.workbuddy2api.panel.ui.components.WbCard
import com.workbuddy2api.panel.ui.components.WbProgress
import com.workbuddy2api.panel.ui.components.WbPullRefresh
import com.workbuddy2api.panel.ui.components.WbTextField
import com.workbuddy2api.panel.ui.components.WbTopBar
import com.workbuddy2api.panel.ui.state.Loadable
import com.workbuddy2api.panel.ui.state.rememberPollingLoader
import com.workbuddy2api.panel.ui.theme.LocalWbColors
import com.workbuddy2api.panel.util.agoText
import com.workbuddy2api.panel.util.compactNum
import com.workbuddy2api.panel.util.creditsText
import com.workbuddy2api.panel.util.msText
import com.workbuddy2api.panel.util.remainText
import com.workbuddy2api.panel.util.shortUid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant

/** 账号列表的状态筛选标签（顺序与 [AccountsScreen] 中的 index 一一对应）。 */
private val ACCOUNT_FILTERS = listOf("全部", "需重登", "可用", "冷却", "暂停", "停用", "异常")

/** 顶部溢出菜单里的批量动作（顺序即展示顺序）。 */
private val BULK_ACTIONS = listOf(
    BulkAction.LIVENESS_ALL,
    BulkAction.CHECKIN_ALL,
    BulkAction.TRAVEL_ALL,
    BulkAction.ACTIVITY_ALL,
    BulkAction.KEEPALIVE_ALL,
    BulkAction.BALANCE_ALL,
)

/**
 * 账号页：搜索 / 状态筛选 / 批量操作 / 添加账号。
 *
 * 数据通过 [WbRepository.overview] 5 秒轮询；点卡片打开 [AccountDetailSheet]。
 * 页面根是 Column（不建 Scaffold），顶部栏由本屏自带。
 */
@Composable
fun AccountsScreen(
    repo: WbRepository,
    authRefreshTick: Long = 0L,
    onOpenProxies: () -> Unit = {},
    requestedReloginUid: String? = null,
    onReloginRequestConsumed: () -> Unit = {},
) {
    val colors = LocalWbColors.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var filterIndex by remember { mutableIntStateOf(0) }
    var section by rememberSaveable { mutableIntStateOf(0) }
    var providerQuery by rememberSaveable { mutableStateOf("") }
    var selectedUid by remember { mutableStateOf<String?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var overflowOpen by remember { mutableStateOf(false) }
    var pendingBulk by remember { mutableStateOf<BulkAction?>(null) }
    var bulkRunning by remember { mutableStateOf(false) }
    var balanceRunning by remember { mutableStateOf(false) }
    var selectMode by remember { mutableStateOf(false) }
    var selectedUids by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBulkBindProxy by remember { mutableStateOf(false) }
    var reloginAccountUid by remember { mutableStateOf<String?>(null) }

    // 凭证导出：网关侧早已实现（GET /panel/api/accounts[/{uid}]/export），Android 面板补入口。
    // 导出内容含 accessToken / refreshToken 明文，只写进用户通过系统文件选择器指定的位置。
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

    /** 批量导出全部账号凭证：先取内容，再让用户选落点（文件名默认用服务端带时间戳的那个）。 */
    fun exportAll() {
        if (exporting) return
        exporting = true
        scope.launch {
            try {
                val result = repo.exportAll()
                pendingExport = result
                exportSaver.launch(result.fileName)
            } catch (e: Exception) {
                exporting = false
                snackbar.showSnackbar(acctExportFailure(e))
            }
        }
    }

    // 显式命名 load，避免 vararg 与尾随 lambda 的解析歧义。
    val loader = rememberPollingLoader(intervalMs = 5000L, load = { repo.overview() })
    val providerLoader = rememberPollingLoader(5000L, section == 1, repo) { repo.providers() }
    // 鉴权巡检完成信号到达时立即静默刷新列表，保证后台 401 巡检结果几秒内可见。
    LaunchedEffect(authRefreshTick) {
        if (authRefreshTick > 0L) loader.refresh(quiet = true)
    }
    // Ready 带泛型参数，显式写出 Overview 以免裸类型推断问题。
    val overview = (loader.state as? Loadable.Ready<Overview>)?.data
    val providerPage = (providerLoader.state as? Loadable.Ready<ProvidersPage>)?.data
    val accounts = overview?.accounts ?: emptyList()
    val filtered = remember(accounts, query, filterIndex) { filterAccounts(accounts, query, filterIndex) }
    val needReloginCount = remember(accounts) { accounts.count { AccountAuth.needsRelogin(it) } }
    val proxyMap = overview?.proxies?.accounts.orEmpty()
    LaunchedEffect(requestedReloginUid, accounts) {
        val uid = requestedReloginUid ?: return@LaunchedEffect
        section = 0
        if (accounts.any { it.uid == uid }) {
            reloginAccountUid = uid
            onReloginRequestConsumed()
        }
    }
    val subtitle = if (section == 0) {
        overview?.let { ov ->
            val total = if (ov.total > 0) ov.total else ov.accounts.size
            "共 $total 个 · 可用 ${ov.healthy}" + (if (needReloginCount > 0) " · $needReloginCount 个需重登" else "")
        }
    } else {
        providerPage?.let { "共 ${it.accounts.size} 个平台账号" } ?: "其他平台账号"
    }

    /** 批量测活（按选中 UID 走网关批量动作）。 */
    fun runBulkLiveness(uids: List<String>) {
        if (bulkRunning) return
        bulkRunning = true
        scope.launch {
            try {
                val res = repo.batchAccountAction("liveness", uids)
                snackbar.showSnackbar(
                    res.message.ifBlank { "已开始测活选中的 ${uids.size} 个账号，稍后查看测活结果" },
                )
            } catch (e: Exception) {
                snackbar.showSnackbar(acctErrorMessage(e))
            } finally {
                bulkRunning = false
                loader.refresh(quiet = true)
            }
        }
    }

    /** 顶栏刷新按钮：同步刷新全部账号额度后重载列表。 */
    fun refreshBalances() {
        if (balanceRunning) return
        balanceRunning = true
        scope.launch {
            try {
                val res = repo.bulkAction(BulkAction.BALANCE_ALL)
                snackbar.showSnackbar(acctBulkMessage(res, BulkAction.BALANCE_ALL))
            } catch (e: Exception) {
                snackbar.showSnackbar(acctErrorMessage(e))
            } finally {
                balanceRunning = false
                loader.refresh(quiet = true)
            }
        }
    }

    /** 执行批量动作；前 4 个是异步任务，balance_all 是同步返回。 */
    fun runBulk(action: BulkAction) {
        if (bulkRunning) return
        bulkRunning = true
        scope.launch {
            try {
                val res = repo.bulkAction(action)
                snackbar.showSnackbar(acctBulkMessage(res, action))
            } catch (e: Exception) {
                snackbar.showSnackbar(acctErrorMessage(e))
            } finally {
                bulkRunning = false
                loader.refresh(quiet = true)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        WbTopBar(title = "账号", subtitle = subtitle) {
            IconButton(onClick = onOpenProxies) {
                Icon(Icons.Outlined.Public, contentDescription = "代理池", tint = colors.ink)
            }
            if (section == 0 && accounts.isNotEmpty()) {
                androidx.compose.material3.TextButton(
                    onClick = {
                        selectMode = !selectMode
                        selectedUids = emptySet()
                    },
                ) {
                    Text(if (selectMode) "退出" else "多选", style = MaterialTheme.typography.labelMedium, color = colors.accent)
                }
            }
            val topBusy = if (section == 0) balanceRunning else providerLoader.refreshing
            IconButton(
                onClick = { if (section == 0) refreshBalances() else providerLoader.refreshUser() },
                enabled = !topBusy,
            ) {
                if (topBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.accent,
                    )
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = "刷新", tint = colors.ink)
                }
            }
            if (section == 0) {
                Box {
                    IconButton(onClick = { overflowOpen = true }, enabled = !bulkRunning) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "批量操作", tint = colors.ink)
                    }
                    DropdownMenu(expanded = overflowOpen, onDismissRequest = { overflowOpen = false }) {
                        // 与 Web 面板的「批量导出」对齐：单个账号的导出在详情弹层里。
                        DropdownMenuItem(
                            text = { Text("导出全部凭证", style = MaterialTheme.typography.bodyMedium) },
                            enabled = !bulkRunning && !exporting,
                            onClick = {
                                overflowOpen = false
                                exportAll()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("立即鉴权巡检", style = MaterialTheme.typography.bodyMedium) },
                            enabled = !bulkRunning,
                            onClick = {
                                overflowOpen = false
                                scope.launch {
                                    val started = repo.triggerAuthCheck()
                                    snackbar.showSnackbar(
                                        if (started) "已开始后台鉴权巡检，失效账号会自动标为「需重新登录」"
                                        else "当前服务端不支持在线鉴权巡检（或巡检正在运行）",
                                    )
                                    delay(2500)
                                    loader.refresh(quiet = true)
                                    delay(5000)
                                    loader.refresh(quiet = true)
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(if (selectMode) "批量绑定代理…" else "批量绑定代理（先进入多选）", style = MaterialTheme.typography.bodyMedium) },
                            enabled = accounts.isNotEmpty(),
                            onClick = {
                                overflowOpen = false
                                if (!selectMode) {
                                    selectMode = true
                                    selectedUids = filtered.map { it.uid }.toSet()
                                }
                            },
                        )
                        BULK_ACTIONS.forEach { action ->
                            DropdownMenuItem(
                                text = { Text(action.label, style = MaterialTheme.typography.bodyMedium) },
                                enabled = !bulkRunning,
                                onClick = {
                                    overflowOpen = false
                                    pendingBulk = action
                                },
                            )
                        }
                    }
                }
            }
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            FilterChips(
                labels = listOf("WorkBuddy", "其他平台"),
                selectedIndex = section,
                onSelect = { section = it },
            )
            Spacer(Modifier.height(4.dp))
            if (section == 0) {
                WbTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = "搜索",
                    placeholder = "搜索昵称 / UID",
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                FilterChips(
                    labels = ACCOUNT_FILTERS,
                    selectedIndex = filterIndex,
                    onSelect = { filterIndex = it },
                )
            } else {
                WbTextField(
                    value = providerQuery,
                    onValueChange = { providerQuery = it },
                    label = "搜索",
                    placeholder = "搜索平台账号 / 渠道（MaaS、豆包、Trae、Qoder…）",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (section == 0) {
                when (val s = loader.state) {
                    is Loadable.Loading -> LoadingBox(Modifier.fillMaxSize())
                    is Loadable.Failed -> ErrorBox(s.message, onRetry = { loader.refresh() })
                    // 其余情况即 Ready：用上面已取出的 overview 渲染，避免裸泛型类型判断。
                    else -> Column(Modifier.fillMaxSize()) {
                        if (needReloginCount > 0) {
                            WbCard(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "$needReloginCount 个账号登录态失效（上游 401），需重新登录",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.bad,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    WbButton(
                                        text = "去重登",
                                        onClick = {
                                            filterIndex = 1
                                            accounts.firstOrNull { AccountAuth.needsRelogin(it) }?.let {
                                                reloginAccountUid = it.uid
                                            }
                                        },
                                        primary = true,
                                        tone = Tone.Bad,
                                    )
                                }
                            }
                        }
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            WbPullRefresh(
                                refreshing = loader.refreshing,
                                onRefresh = { loader.refreshUser() },
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                if (filtered.isEmpty()) {
                                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
                                        item {
                                            EmptyState(
                                                title = if (accounts.isEmpty()) "还没有账号" else "没有匹配的账号",
                                                subtitle = if (accounts.isEmpty()) {
                                                    "点右下角「添加账号」开始授权"
                                                } else {
                                                    "换个筛选条件或搜索词试试"
                                                },
                                            )
                                        }
                                    }
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (selectMode) 180.dp else 96.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(filtered, key = { it.uid }) { account ->
                                            AccountCard(
                                                account = account,
                                                proxySummary = proxyAccountSummary(proxyMap[account.uid]),
                                                selectMode = selectMode,
                                                checked = account.uid in selectedUids,
                                                onToggleSelect = {
                                                    selectedUids = if (account.uid in selectedUids) selectedUids - account.uid else selectedUids + account.uid
                                                },
                                                onClick = {
                                                    if (selectMode) {
                                                        selectedUids = if (account.uid in selectedUids) selectedUids - account.uid else selectedUids + account.uid
                                                    } else {
                                                        selectedUid = account.uid
                                                    }
                                                },
                                                onRelogin = { reloginAccountUid = account.uid },
                                            )
                                        }
                                    }
                                }
                            }
                            if (selectMode) {
                                MultiSelectBar(
                                    totalFiltered = filtered.size,
                                    selectedCount = selectedUids.size,
                                    onSelectAll = { selectedUids = filtered.map { it.uid }.toSet() },
                                    onClear = { selectedUids = emptySet() },
                                    onBindProxy = { if (selectedUids.isNotEmpty()) showBulkBindProxy = true },
                                    onLiveness = {
                                        if (selectedUids.isEmpty() || bulkRunning) return@MultiSelectBar
                                        runBulkLiveness(selectedUids.toList())
                                    },
                                    modifier = Modifier.align(Alignment.BottomCenter),
                                )
                            }
                        }
                    }
                }
            } else {
                ProviderAccountsPane(
                    repo = repo,
                    state = providerLoader.state,
                    refreshing = providerLoader.refreshing,
                    query = providerQuery,
                    onRefresh = { providerLoader.refreshUser() },
                    onChanged = {
                        providerLoader.refresh(quiet = true)
                        loader.refresh(quiet = true)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (!selectMode) {
                ExtendedFloatingActionButton(
                    text = { Text("添加账号", style = MaterialTheme.typography.labelLarge) },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    onClick = { showAddSheet = true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                    containerColor = colors.accent,
                    contentColor = colors.bg,
                )
            }
        }
    }

    if (showBulkBindProxy && selectedUids.isNotEmpty()) {
        BindProxySheet(
            repo = repo,
            uids = selectedUids.toList(),
            accountNames = accounts.associate { it.uid to it.nickname.ifBlank { it.uid.take(8) } },
            onDismiss = { showBulkBindProxy = false },
            onChanged = {
                loader.refresh(quiet = true)
                selectMode = false
                selectedUids = emptySet()
            },
        )
    }

    val reloginTarget = reloginAccountUid?.let { uid -> accounts.firstOrNull { it.uid == uid } }
    if (reloginTarget != null) {
        ReloginAccountSheet(
            repo = repo,
            account = reloginTarget,
            onDismiss = { reloginAccountUid = null },
            onChanged = { loader.refresh(quiet = true) },
        )
    }

    // 详情弹层：从最新一轮轮询结果里取账号，保证弹层内数据也是实时的。
    val selected = selectedUid?.let { uid -> accounts.firstOrNull { it.uid == uid } }
    if (selected != null && section == 0) {
        AccountDetailSheet(
            account = selected,
            repo = repo,
            onDismiss = { selectedUid = null },
            onChanged = { loader.refresh(quiet = true) },
        )
    }

    if (showAddSheet) {
        AddAccountSheet(
            repo = repo,
            defaultTargetIndex = if (section == 1) {
                PROVIDER_TARGETS.indexOfFirst { it.id == "maas:cn" }.coerceAtLeast(0)
            } else {
                0
            },
            onOpenProxies = onOpenProxies,
            onDismiss = { showAddSheet = false },
            onChanged = {
                loader.refresh(quiet = true)
                providerLoader.refresh(quiet = true)
            },
            onProviderChanged = {
                section = 1
                loader.refresh(quiet = true)
                providerLoader.refresh(quiet = true)
            },
        )
    }

    val bulk = pendingBulk
    if (bulk != null) {
        ConfirmDialog(
            title = bulk.label,
            text = if (bulk.async) {
                "将对所有账号执行「${bulk.label}」，任务在后台运行，稍后可在日志页查看。"
            } else {
                "将对所有账号执行「${bulk.label}」，确认继续？"
            },
            confirmText = "执行",
            onConfirm = {
                pendingBulk = null
                runBulk(bulk)
            },
            onDismiss = { pendingBulk = null },
        )
    }
}

/** 单张账号卡片：昵称/版本/状态 + UID/成功数 + 额度进度 + 冷却信息 + 用量摘要。 */
@Composable
private fun AccountCard(
    account: Account,
    proxySummary: String?,
    selectMode: Boolean,
    checked: Boolean,
    onToggleSelect: () -> Unit,
    onClick: () -> Unit,
    onRelogin: () -> Unit,
) {
    val colors = LocalWbColors.current
    val state = acctState(account)
    val needRelogin = AccountAuth.needsRelogin(account)
    val authSuspect = AccountAuth.isAuthSuspect(account)

    WbCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selectMode) {
                Checkbox(checked = checked, onCheckedChange = { onToggleSelect() })
            }
            Text(
                text = account.nickname.ifBlank { "未命名账号" },
                style = MaterialTheme.typography.titleMedium,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            RealmBadge(account.realm)
            if (account.enterprise) {
                Spacer(Modifier.width(6.dp))
                EnterpriseChip()
            }
            Spacer(Modifier.width(8.dp))
            StatusChip(text = acctStatusLabel(state), tone = acctStatusTone(state))
        }

        if (needRelogin || authSuspect || proxySummary != null || account.proxyBlocked.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    when {
                        needRelogin -> {
                            Text("需重新登录 · 登录态已失效", style = MaterialTheme.typography.bodySmall, color = colors.bad)
                            Text(AccountAuth.shortReason(account), style = MaterialTheme.typography.labelSmall, color = colors.ink3, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        authSuspect -> {
                            Text("鉴权异常预警 · ${AccountAuth.shortReason(account)}", style = MaterialTheme.typography.bodySmall, color = colors.warn, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        account.proxyBlocked.isNotBlank() -> {
                            Text("代理暂停：${account.proxyBlocked}", style = MaterialTheme.typography.bodySmall, color = colors.warn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (proxySummary != null) {
                        Text("代理：$proxySummary", style = MaterialTheme.typography.labelSmall, color = colors.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else if (state == AcctState.Available || state == AcctState.Cooling) {
                        Text("出口：默认线路（未绑代理）", style = MaterialTheme.typography.labelSmall, color = colors.ink3)
                    }
                }
                if (needRelogin && !selectMode) {
                    Spacer(Modifier.width(8.dp))
                    WbButton(
                        text = "重新登录",
                        onClick = onRelogin,
                        primary = true,
                        tone = Tone.Bad,
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mono(shortUid(account.uid), size = 12.sp, color = colors.ink3)
            AcctDot()
            Text(
                text = "${account.successCount} 次成功",
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink2,
            )
            AcctDot()
            Text(
                text = "最近成功 ${agoText(account.lastSuccess)}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "额度",
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink3,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = creditsText(account.credits),
                style = MaterialTheme.typography.labelLarge,
                fontFamily = FontFamily.Monospace,
                color = colors.ink,
            )
            Text(
                text = " / ${if (account.creditsTotal < 0) "不限" else creditsText(account.creditsTotal)}",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                color = colors.ink3,
            )
        }
        Spacer(Modifier.height(6.dp))
        WbProgress(value = acctCreditsRatio(account), tone = acctCreditsTone(account))
        if (account.creditsExpiring > 0) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "临期 ${creditsText(account.creditsExpiring)}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.warn,
            )
        }

        val stateLine: Pair<String, Color>? = when (state) {
            AcctState.Cooling -> "冷却中 · 剩余 ${remainText(account.coolRemainingSec)} · ${acctCoolKindLabel(account.coolKind)}" to colors.warn
            AcctState.Paused -> "已暂停选号" to colors.ink3
            AcctState.Disabled -> "已禁用" to colors.bad
            AcctState.Breaker -> "熔断中 · 剩余 ${remainText(acctBreakerRemaining(account))}" to colors.bad
            AcctState.AuthInvalid -> null // 上面鉴权卡片已展示
            AcctState.Available -> null
        }
        if (stateLine != null) {
            Spacer(Modifier.height(6.dp))
            Text(stateLine.first, style = MaterialTheme.typography.bodySmall, color = stateLine.second)
        }

        account.tokenUsage?.let { usage ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = "请求 ${compactNum(usage.requestCount)} · Tokens ${compactNum(usage.totalTokens)} · " +
                    "延迟 ${msText(usage.lastLatencyMs)} · ${usage.lastModel.ifBlank { "—" }}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 卡片里的分隔圆点。 */
@Composable
private fun AcctDot() {
    Text(
        text = "·",
        style = MaterialTheme.typography.bodySmall,
        color = LocalWbColors.current.ink3,
        modifier = Modifier.padding(horizontal = 5.dp),
    )
}

/** 「企业」小标签（企业版账号额度不限）。 */
@Composable
internal fun EnterpriseChip(modifier: Modifier = Modifier) {
    val colors = LocalWbColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(colors.accentSoft)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text("企业", style = MaterialTheme.typography.labelSmall, color = colors.accent)
    }
}

/** 账号展示状态（按服务端语义归并；需重新登录优先于冷却/暂停/停用展示）。 */
internal enum class AcctState { AuthInvalid, Available, Cooling, Paused, Disabled, Breaker }

/** 熔断剩余秒数（breaker_until 为空或已过期时为 0）。 */
internal fun acctBreakerRemaining(account: Account): Long {
    if (account.breakerUntil.isBlank()) return 0
    val until = com.workbuddy2api.panel.util.parseIso(account.breakerUntil) ?: return 0
    return Duration.between(Instant.now(), until).seconds.coerceAtLeast(0)
}

/** 账号当前状态：需重登 > 停用 > 冷却 > 暂停 > 熔断 > 可用。 */
internal fun acctState(account: Account): AcctState = when {
    AccountAuth.needsRelogin(account) -> AcctState.AuthInvalid
    account.disabled -> AcctState.Disabled
    account.cooling -> AcctState.Cooling
    account.paused -> AcctState.Paused
    acctBreakerRemaining(account) > 0 -> AcctState.Breaker
    else -> AcctState.Available
}

/** 状态标签文案。 */
internal fun acctStatusLabel(state: AcctState): String = when (state) {
    AcctState.AuthInvalid -> AccountAuth.RELOGIN_LABEL
    AcctState.Available -> "可用"
    AcctState.Cooling -> "冷却"
    AcctState.Paused -> "暂停"
    AcctState.Disabled -> "停用"
    AcctState.Breaker -> "熔断"
}

/** 状态语义色：健康绿、冷却黄、禁用/熔断红、暂停灰。 */
internal fun acctStatusTone(state: AcctState): Tone = when (state) {
    AcctState.AuthInvalid -> Tone.Bad
    AcctState.Available -> Tone.Ok
    AcctState.Cooling -> Tone.Warn
    AcctState.Paused -> Tone.Neutral
    AcctState.Disabled -> Tone.Bad
    AcctState.Breaker -> Tone.Bad
}

/** 冷却类型 -> 中文说明；未知类型原样展示。 */
internal fun acctCoolKindLabel(kind: String): String = when (kind.trim().lowercase()) {
    "", "unknown", "none" -> "未知原因"
    "rate_limit", "ratelimit", "rate", "429" -> "限流"
    "quota", "credits", "credit", "insufficient_credits" -> "额度不足"
    "auth", "unauthorized", "401" -> "鉴权失败"
    "error", "failure", "fail", "consecutive_fails" -> "连续失败"
    "model", "model_lock", "model_locked" -> "模型锁定"
    "network", "timeout" -> "网络异常"
    else -> kind
}

/** 额度使用比例（0..1）；企业版不限额度视为满格。 */
internal fun acctCreditsRatio(account: Account): Float {
    if (account.creditsTotal < 0) return 1f
    if (account.creditsTotal <= 0.0) return 0f
    return (account.credits / account.creditsTotal).toFloat().coerceIn(0f, 1f)
}

/** 额度进度条语义色：≥50% 绿、≥20% 黄、其余红。 */
internal fun acctCreditsTone(account: Account): Tone {
    if (account.creditsTotal < 0) return Tone.Ok
    val ratio = acctCreditsRatio(account)
    return when {
        ratio >= 0.5f -> Tone.Ok
        ratio >= 0.2f -> Tone.Warn
        else -> Tone.Bad
    }
}

/** 按搜索词 + 状态筛选账号（filterIndex：0全部 1需重登 2可用 3冷却 4暂停 5停用 6异常）。 */
internal fun filterAccounts(accounts: List<Account>, query: String, filterIndex: Int): List<Account> {
    val q = query.trim().lowercase()
    return accounts.filter { account ->
        val matchQuery = q.isEmpty() ||
            account.nickname.lowercase().contains(q) ||
            account.uid.lowercase().contains(q) ||
            account.note.lowercase().contains(q)
        if (!matchQuery) return@filter false
        when (filterIndex) {
            1 -> AccountAuth.needsRelogin(account)
            2 -> acctState(account) == AcctState.Available
            3 -> acctState(account) == AcctState.Cooling
            4 -> acctState(account) == AcctState.Paused
            5 -> acctState(account) == AcctState.Disabled
            6 -> acctState(account) == AcctState.Breaker || account.consecutiveFails > 0 || AccountAuth.isAuthSuspect(account)
            else -> true
        }
    }
}

/** 多选模式下的悬浮操作栏：批量绑代理 / 批量测活。 */
@Composable
private fun MultiSelectBar(
    totalFiltered: Int,
    selectedCount: Int,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
    onBindProxy: () -> Unit,
    onLiveness: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalWbColors.current
    WbCard(modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("已选 $selectedCount / $totalFiltered", style = MaterialTheme.typography.titleSmall, color = colors.ink, modifier = Modifier.weight(1f))
            WbButton("全选本页", onClick = onSelectAll)
            Spacer(Modifier.width(8.dp))
            WbButton("清空", onClick = onClear)
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WbButton("绑定代理 IP", onClick = onBindProxy, modifier = Modifier.weight(1f), primary = true, enabled = selectedCount > 0)
            WbButton("批量测活", onClick = onLiveness, modifier = Modifier.weight(1f), enabled = selectedCount > 0)
        }
    }
}

/**
 * 添加账号弹层：先选产品与地区。
 *
 * - WorkBuddy：浏览器 OAuth 授权（[WbRepository.loginStart] + [WbRepository.loginPoll]）或 cockpit JSON 导入。
 * - 其他平台：交给 [ProviderAddForm]；MaaS / 豆包直接导入凭证，Trae / Qoder / 小浣熊支持浏览器授权或凭证导入。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddAccountSheet(
    repo: WbRepository,
    defaultTargetIndex: Int = 0,
    onOpenProxies: () -> Unit = {},
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
    onProviderChanged: () -> Unit = onChanged,
) {
    val colors = LocalWbColors.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var targetIndex by rememberSaveable { mutableIntStateOf(defaultTargetIndex.coerceIn(0, PROVIDER_TARGETS.lastIndex)) }
    val target = PROVIDER_TARGETS[targetIndex].id
    val isWorkBuddy = isWorkBuddyTarget(target)
    val realm = if (target == "workbuddy:global") "global" else "cn"
    var mode by remember { mutableIntStateOf(0) }
    var starting by remember { mutableStateOf(false) }
    var loginState by remember { mutableStateOf<String?>(null) }
    var authUrl by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(false) }
    var doneNickname by remember { mutableStateOf<String?>(null) }
    var doneCredits by remember { mutableStateOf<Double?>(null) }
    var loginPool by remember { mutableStateOf("") }
    var importPool by remember { mutableStateOf("") }
    var doneProxyInfo by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(target) {
        mode = 0
        starting = false
        loginState = null
        authUrl = null
        error = null
        done = false
        doneNickname = null
        doneCredits = null
        doneProxyInfo = null
    }

    /** 用系统浏览器打开授权页；没有浏览器时降级为提示。 */
    fun openInBrowser(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar("未找到浏览器，请手动打开授权链接") }
        } catch (e: Exception) {
            scope.launch { snackbar.showSnackbar("无法打开授权链接") }
        }
    }

    /** 创建 WorkBuddy 授权会话并打开浏览器。 */
    fun startLogin() {
        if (starting) return
        starting = true
        error = null
        scope.launch {
            try {
                val start = repo.loginStart(realm, pool = loginPool)
                // 服务端可能用 200 + error 返回失败，或缺少 url/state，这里统一兜底。
                if (start.url.isBlank() || start.state.isBlank()) {
                    error = start.error.ifBlank { "服务端未返回授权链接" }
                    return@launch
                }
                authUrl = start.url
                loginState = start.state
                openInBrowser(start.url)
            } catch (e: Exception) {
                error = acctErrorMessage(e)
            } finally {
                starting = false
            }
        }
    }

    // 轮询 WorkBuddy 授权结果：切到其他产品/导入页签或关闭弹层时自动取消。
    LaunchedEffect(loginState, mode, isWorkBuddy) {
        if (!isWorkBuddy || mode != 0) return@LaunchedEffect
        val state = loginState ?: return@LaunchedEffect
        while (true) {
            delay(3000L)
            try {
                val poll = repo.loginPoll(state)
                if (poll.done) {
                    doneNickname = poll.nickname
                    doneCredits = poll.credits
                    doneProxyInfo = poll.proxy?.let { pv ->
                        when {
                            pv.proxyName.isNotBlank() && pv.exitIp.isNotBlank() -> "分配代理：${pv.proxyName} · 出口 ${pv.exitIp}"
                            pv.proxyName.isNotBlank() -> "分配代理：${pv.proxyName}"
                            pv.waiting -> "已进入代理池等待分配可用代理"
                            else -> null
                        }
                    }
                    done = true
                    onChanged()
                    delay(if (poll.proxy != null || loginPool.isNotBlank()) 2600L else 1500L)
                    onDismiss()
                    break
                }
                // 服务端在 state 过期时也可能用 200 + error 返回，这里一并终止轮询。
                if (poll.error.isNotBlank()) {
                    error = poll.error
                    loginState = null
                    break
                }
            } catch (e: WbHttpException) {
                error = if (e.status == 404) "授权已过期，请重新开始" else e.message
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
            Text("添加账号", style = MaterialTheme.typography.titleLarge, color = colors.ink)
            Spacer(Modifier.height(6.dp))
            Text(
                when {
                    !isWorkBuddy && target == "maas:cn" -> "粘贴 MaaS API Key，直接导入账号。"
                    !isWorkBuddy && target == "doubao:cn" -> "粘贴豆包 Cookie 或会话 JSON，直接导入账号。"
                    !isWorkBuddy -> "浏览器授权或粘贴凭证 JSON；App 会直接调用网关保存账号。"
                    mode == 0 -> "选择版本后在系统浏览器完成授权，App 会自动获取结果。"
                    else -> "选择 cockpit tools 导出的 JSON 文件，批量导入账号。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink3,
            )

            Spacer(Modifier.height(12.dp))
            Text("产品与地区", style = MaterialTheme.typography.labelLarge, color = colors.ink2)
            Spacer(Modifier.height(6.dp))
            FilterChips(
                labels = PROVIDER_TARGETS.map { it.label },
                selectedIndex = targetIndex,
                onSelect = { targetIndex = it },
            )
            Spacer(Modifier.height(14.dp))

            if (!isWorkBuddy) {
                ProviderAddForm(
                    target = target,
                    repo = repo,
                    onDismiss = onDismiss,
                    onChanged = onProviderChanged,
                    onOpenProxies = onOpenProxies,
                )
            } else {
                FilterChips(
                    labels = listOf("浏览器登录", "导入 JSON"),
                    selectedIndex = mode,
                    onSelect = { mode = it },
                )
                if (mode == 1) {
                    Spacer(Modifier.height(14.dp))
                    ProxyPoolSelector(
                        repo = repo,
                        value = importPool,
                        onValueChange = { importPool = it },
                        label = "导入账号的代理池",
                        onOpenProxyManager = {
                            onDismiss()
                            onOpenProxies()
                        },
                    )
                    Spacer(Modifier.height(12.dp))
                    ImportJsonPane(repo = repo, proxyPool = importPool, onDismiss = onDismiss, onChanged = onChanged)
                } else {
                    Spacer(Modifier.height(14.dp))
                    if (loginState == null && !done) {
                        ProxyPoolSelector(
                            repo = repo,
                            value = loginPool,
                            onValueChange = { loginPool = it },
                            label = "登录代理池（授权请求与账号都走该池 IP）",
                            onOpenProxyManager = {
                                onDismiss()
                                onOpenProxies()
                            },
                        )
                        Spacer(Modifier.height(14.dp))
                    }
                    when {
                        done -> {
                            Text("授权成功", style = MaterialTheme.typography.titleMedium, color = colors.ok)
                            Spacer(Modifier.height(4.dp))
                            val creditsSuffix = doneCredits
                                ?.let { if (it >= 0) " · 余额 ${creditsText(it)}" else "" }
                                .orEmpty()
                            Text(
                                text = "已添加 ${doneNickname ?: "新账号"}$creditsSuffix",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.ink2,
                            )
                            doneProxyInfo?.let {
                                Spacer(Modifier.height(4.dp))
                                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.accent)
                            }
                        }

                        loginState != null -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "等待浏览器完成授权…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.ink2,
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "浏览器未自动打开？可点下方按钮重新打开授权页。",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.ink3,
                            )
                            Spacer(Modifier.height(12.dp))
                            WbButton(
                                text = "重新打开授权页",
                                onClick = { authUrl?.let { openInBrowser(it) } },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        else -> {
                            WbButton(
                                text = when {
                                    starting -> "正在创建授权…"
                                    error != null -> "重新授权"
                                    else -> "开始授权"
                                },
                                onClick = { startLogin() },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !starting,
                                primary = true,
                            )
                        }
                    }

                    error?.let { message ->
                        Spacer(Modifier.height(12.dp))
                        Text(message, style = MaterialTheme.typography.bodySmall, color = colors.bad)
                    }
                }
            }
        }
    }
}

/** 单个 JSON 文件体积上限，与服务端 `ParseMultipartForm(32 MiB)` 对齐。 */
private const val IMPORT_JSON_MAX_BYTES = 32 * 1024 * 1024

/**
 * 「导入 JSON」页签：选择账号数组文件，上传给网关批量导入。
 *
 * 服务端兼容 cockpit tools 扁平数组与面板自身导出的嵌套形凭证（单账号对象 /
 * 批量数组）；选中文件后立即上传，结果就地展示（成功/跳过/错误条目），
 * 成功后触发列表刷新。
 */
@Composable
private fun ImportJsonPane(
    repo: WbRepository,
    proxyPool: String = "",
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    val colors = LocalWbColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var importing by remember { mutableStateOf(false) }
    var fileName by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<ImportResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importing = true
        result = null
        error = null
        scope.launch {
            try {
                val (name, bytes) = withContext(Dispatchers.IO) {
                    val resolved = queryDisplayName(context, uri) ?: "accounts.json"
                    val content = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("无法读取该文件")
                    resolved to content
                }
                if (bytes.isEmpty()) throw IllegalStateException("文件为空")
                if (bytes.size > IMPORT_JSON_MAX_BYTES) throw IllegalStateException("文件超过 32 MB，无法导入")
                fileName = name
                val res = repo.importCockpit(name, bytes, proxyPool = proxyPool)
                if (res.ok) {
                    result = res
                    onChanged()
                } else {
                    error = res.error.ifBlank { "导入失败" }
                }
            } catch (e: Exception) {
                error = when {
                    e is WbHttpException && e.status == 404 ->
                        "当前服务器不支持 JSON 导入，请升级网关或改用内置网关"
                    e is WbHttpException && e.message.contains("cannot unmarshal object into Go value of type []panel.cockpitAccount") ->
                        "当前服务器不支持面板导出的凭证格式，请升级网关到 3.11.2+，或改用内置网关"
                    else -> acctErrorMessage(e)
                }
            } finally {
                importing = false
            }
        }
    }

    Text(
        "支持 cockpit tools 导出的账号数组，也支持本面板导出的凭证 JSON（单个账号或批量数组）。",
        style = MaterialTheme.typography.bodySmall,
        color = colors.ink3,
    )

    Spacer(Modifier.height(12.dp))
    WbButton(
        text = if (importing) "正在导入…" else "选择 JSON 文件",
        onClick = {
            picker.launch(arrayOf("application/json", "application/octet-stream", "text/plain"))
        },
        modifier = Modifier.fillMaxWidth(),
        enabled = !importing,
        primary = true,
    )

    if (importing) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = colors.accent,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "正在导入 ${fileName.ifBlank { "JSON 文件" }}…",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.ink2,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "导入时会顺带签到并查询余额，账号多时需要稍等。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.ink3,
        )
    }

    result?.let { r ->
        Spacer(Modifier.height(16.dp))
        Text("导入完成", style = MaterialTheme.typography.titleMedium, color = colors.ok)
        Spacer(Modifier.height(4.dp))
        Text(
            buildString {
                append("成功 ${r.imported} 个")
                if (r.skipped > 0) append("，跳过 ${r.skipped} 个")
                append("（共 ${r.total} 个）")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.ink2,
        )
        if (r.errors.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                r.errors.take(3).joinToString("\n"),
                style = MaterialTheme.typography.bodySmall,
                color = colors.warn,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (r.errors.size > 3) {
                Text(
                    "另有 ${r.errors.size - 3} 条错误未显示",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.ink3,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        WbButton(
            text = "完成",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
            primary = true,
        )
    }

    error?.let { message ->
        Spacer(Modifier.height(12.dp))
        Text("导入失败：$message", style = MaterialTheme.typography.bodySmall, color = colors.bad)
    }

    if (result == null && error == null && !importing) {
        Spacer(Modifier.height(10.dp))
        Text(
            "缺失必填字段的条目会被跳过，不影响其余账号导入。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.ink3,
        )
    }
}

/** 读取系统文件选择器返回的显示名（拿不到时回退为 null）。 */
private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    }
}.getOrNull()?.takeIf { it.isNotBlank() }

/** 把导出内容写进用户通过 SAF 选定的文件；拿不到输出流时报可读错误。 */
internal suspend fun writeExportFile(context: Context, uri: Uri, content: String) =
    withContext(Dispatchers.IO) {
        val out = context.contentResolver.openOutputStream(uri) ?: error("无法写入所选文件")
        out.use { it.write(content.toByteArray(Charsets.UTF_8)) }
    }

/** 导出成功文案：数字 + 文件名 + 凭证敏感性提醒。老网关不回 X-Exported-Count 时不硬报 0 个。 */
internal fun acctExportMessage(result: ExportResult): String {
    val count = if (result.exported > 0) "已导出 ${result.exported} 个账号" else "已导出凭证"
    val skipped = if (result.skipped > 0) "，跳过 ${result.skipped} 个" else ""
    return "$count（${result.fileName}）$skipped，含 token 请妥善保管"
}

/** 导出失败文案：旧网关没有 /export 路由时给一句能照做的提示。 */
internal fun acctExportFailure(error: Throwable): String = when {
    error is WbHttpException && (error.status == 404 || error.status == 501) ->
        "当前服务器不支持凭证导出（HTTP ${error.status}），请升级网关或改用内置网关"
    else -> acctErrorMessage(error)
}
