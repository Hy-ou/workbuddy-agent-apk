package com.workbuddy2api.panel.ui.shell

import androidx.activity.compose.BackHandler
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.workbuddy2api.panel.data.AppViewModel
import com.workbuddy2api.panel.data.AccountAuth
import com.workbuddy2api.panel.data.Session
import com.workbuddy2api.panel.data.WbRepository
import com.workbuddy2api.panel.ui.accounts.AccountsScreen
import com.workbuddy2api.panel.dsh.DshManager
import com.workbuddy2api.panel.ui.dsh.DshScreen
import com.workbuddy2api.panel.ui.assistant.AssistantScreen
import com.workbuddy2api.panel.ui.components.LocalSnackbar
import com.workbuddy2api.panel.ui.components.WbButton
import com.workbuddy2api.panel.ui.logs.LogsScreen
import com.workbuddy2api.panel.ui.overview.OverviewScreen
import com.workbuddy2api.panel.ui.proxies.ProxiesScreen
import com.workbuddy2api.panel.ui.settings.ConfigScreen
import com.workbuddy2api.panel.ui.settings.ExtensionsScreen
import com.workbuddy2api.panel.ui.settings.PackagesScreen
import com.workbuddy2api.panel.ui.settings.ProbesScreen
import com.workbuddy2api.panel.ui.settings.SettingsScreen
import com.workbuddy2api.panel.ui.settings.UsageScreen
import com.workbuddy2api.panel.ui.settings.VouchersScreen
import com.workbuddy2api.panel.ui.tasks.TasksScreen
import com.workbuddy2api.panel.ui.theme.LocalWbColors
import com.workbuddy2api.panel.ui.vdisplay.VirtualScreenScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle

private data class TabItem(val label: String, val icon: ImageVector)

private val tabs = listOf(
    TabItem("总览", Icons.Outlined.Dashboard),
    TabItem("账号", Icons.Outlined.Dns),
    TabItem("助手", Icons.Outlined.AutoAwesome),
    TabItem("任务", Icons.Outlined.TaskAlt),
    TabItem("日志", Icons.Outlined.Article),
    TabItem("设置", Icons.Outlined.Settings),
)

/** 二级页面路由（设置里的功能页）。 */
private enum class Route { Main, Config, Usage, Packages, Probes, Vouchers, VirtualScreen, Extensions, Proxies }

/**
 * App 主壳：底部 6 Tab（总览 / 账号 / 助手 / 任务 / 日志 / 设置）+ 二级页面。
 *
 * 屏幕自身不建 Scaffold，只出内容与顶部栏；这里统一提供 Snackbar 宿主。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppShell(vm: AppViewModel, session: Session, repo: WbRepository, initialTab: Int = 0, initialMode: String = "") {
    val wb = LocalWbColors.current
    val appCtx = LocalContext.current
    // 安装/更新后 manifest 会回到默认黑色图标，按已保存的偏好恢复。
    LaunchedEffect(session.iconStyle) {
        com.workbuddy2api.panel.util.AppIcon.apply(appCtx, session.iconStyle)
    }
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, tabs.size - 1)) }
    // 调试直达：带 tab/mode extra 启动时（如 adb am start --ei tab 2）强制切到目标页，
    // 否则 rememberSaveable 会恢复上一次的 Tab。
    LaunchedEffect(Unit) {
        if (initialTab != 0 || initialMode.isNotBlank()) tab = initialTab.coerceIn(0, tabs.size - 1)
    }
    var route by rememberSaveable { mutableStateOf(Route.Main) }
    var showGatewayLogs by remember { mutableStateOf(false) }

    // 订阅总览鉴权失效账号数与代理拦截数，用于「账号」Tab 角标提醒（后台轮询，界面不可见时暂停）。
    val authRefreshTick by vm.authRefreshTick.collectAsStateWithLifecycle()
    val authBadCount by produceAuthBadCount(repo, authRefreshTick)
    var pendingReloginUid by remember { mutableStateOf<String?>(null) }

    // DSH 页提供两种布局：
    //   1) 标准布局：和以前一样，保留 DSH 顶栏、App 底部导航与系统状态栏；
    //   2) 沉浸全屏：点 DSH 顶栏的「全屏使用」后隐藏上述内容，只留「退出全屏」浮层。
    // 默认进入标准布局，不再自动全屏。
    val engine = initialMode.ifBlank { session.assistantMode }
    val dshActive = tab == 2 && engine == "dsh"
    var dshImmersive by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(engine) {
        // 切换引擎时回到标准布局；全屏只在本次 DSH 会话内由用户主动进入。
        dshImmersive = false
    }
    val hideChrome = dshActive && dshImmersive

    // 键盘状态。底部 6 Tab 在键盘态让位（隐藏），内容则要看「窗口有没有被系统压缩」：
    //  - API 30+：窗口不压缩，imePadding() 消费 ime insets；
    //  - API < 30 标准布局：adjustResize 压窗口，内容已经让开，不能再补 padding；
    //  - API < 30 沉浸全屏：窗口不压缩、insets 拿不到（issue #5），用 ImeState 量出的
    //    被遮挡高度自己补。
    val ime = rememberImeState()
    val imeVisible = ime.visible
    val showBottomBar = route == Route.Main && !hideChrome && !imeVisible
    val imeExtraBottom = with(LocalDensity.current) { ime.bottomShiftPx.toDp() }

    BackHandler(enabled = route != Route.Main) { route = Route.Main }
    // 全屏时先退出全屏，再让系统处理返回（避免一按返回就直接退出 App）。
    BackHandler(enabled = hideChrome) { dshImmersive = false }
    // DSH 是「二级页」：标准布局下侧滑/返回先回总览，别让一次误触把带内核的 App 直接 finish。
    // 注册在本块最后 → 优先级高于上面的 route/hideChrome 两个，二者为 false 时才轮到这里。
    BackHandler(enabled = route == Route.Main && dshActive && !hideChrome) { tab = 0 }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = wb.bg,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = wb.surface, tonalElevation = 0.dp) {
                    tabs.forEachIndexed { index, item ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = {
                                if (index == 1 && authBadCount > 0) {
                                    BadgedBox(
                                        badge = {
                                            Badge(containerColor = wb.bad, contentColor = MaterialTheme.colorScheme.onPrimary) {
                                                Text(if (authBadCount > 99) "99+" else authBadCount.toString(), style = MaterialTheme.typography.labelSmall)
                                            }
                                        },
                                    ) {
                                        Icon(item.icon, contentDescription = item.label)
                                    }
                                } else {
                                    Icon(item.icon, contentDescription = item.label)
                                }
                            },
                            label = { Text(item.label, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = wb.accent,
                                selectedTextColor = wb.accent,
                                indicatorColor = wb.accentSoft,
                                unselectedIconColor = wb.ink3,
                                unselectedTextColor = wb.ink3,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        CompositionLocalProvider(LocalSnackbar provides snackbar) {
            // 内容区底部让位（互斥，不叠加）：
            //   键盘态   → 0，交给 imePadding（此时 Tab 已隐藏，键盘自己盖住导航栏）
            //   沉浸全屏 → 0，页面顶到屏幕底
            //   其它     → Scaffold 给的 padding：有 Tab 时是 Tab 高，二级页时是导航栏 inset
            val contentBottom = if (imeVisible || hideChrome) 0.dp else padding.calculateBottomPadding()
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(bottom = contentBottom)
                    // 两条通道**互斥**，同一时刻只有一条在让位（issue #5 双重避让的根因）：
                    //   API 30+        → imePadding() 消费 ime insets；
                    //   API < 30       → 下面那个 padding，由 ImeState 按「屏幕 − 可视帧」量出来。
                    // 以前两者无条件叠加，Android 10 上就是「补 890 再补 890」，输入区被顶到中上部。
                    .then(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            Modifier.imePadding()
                        } else {
                            Modifier
                        },
                    )
                    .padding(bottom = imeExtraBottom),
            ) {
                when (route) {
                    Route.Main -> when (tab) {
                        0 -> OverviewScreen(
                            repo = repo,
                            onGoAccounts = { tab = 1 },
                            onGoLogs = { tab = 4 },
                            onGoProxies = { route = Route.Proxies },
                            authRefreshTick = authRefreshTick,
                        )
                        1 -> AccountsScreen(
                            repo = repo,
                            authRefreshTick = authRefreshTick,
                            onOpenProxies = { route = Route.Proxies },
                            requestedReloginUid = pendingReloginUid,
                            onReloginRequestConsumed = { pendingReloginUid = null },
                        )
                        2 -> {
                            // 引擎切换放在「设置 → 助手引擎」；intent extra mode 仅用于调试直达。
                            if (engine == "dsh") {
                                val dsh = remember { DshManager.get(vm.getApplication()) }
                                DshScreen(
                                    manager = dsh,
                                    gatewayApiKey = session.apiKey,
                                    immersive = dshImmersive,
                                    onImmersiveChange = { dshImmersive = it },
                                )
                            } else {
                                AssistantBranch(
                                    vm = vm,
                                    onOpenAccounts = { tab = 1 },
                                    onOpenLogs = { tab = 4 },
                                    onOpenGatewayLogs = { showGatewayLogs = true },
                                )
                            }
                        }
                        3 -> TasksScreen(
                            repo = repo,
                            onOpenAccountRelogin = { uid ->
                                pendingReloginUid = uid
                                tab = 1
                            },
                        )
                        4 -> LogsScreen(repo)
                        else -> SettingsScreen(
                            repo = repo,
                            session = session,
                            onOpenConfig = { route = Route.Config },
                            onOpenUsage = { route = Route.Usage },
                            onOpenPackages = { route = Route.Packages },
                            onOpenProbes = { route = Route.Probes },
                            onOpenVouchers = { route = Route.Vouchers },
                            onOpenVirtualScreen = { route = Route.VirtualScreen },
                            onOpenExtensions = { route = Route.Extensions },
                            onOpenProxies = { route = Route.Proxies },
                            onDisconnect = { vm.disconnect() },
                            onThemeChange = { vm.setTheme(it) },
                            onIconStyleChange = { vm.setIconStyle(it) },
                            onRefreshChange = { vm.setRefresh(it) },
                            onAssistantModeChange = { vm.setAssistantMode(it) },
                        )
                    }
                    Route.Config -> ConfigScreen(repo) { route = Route.Main }
                    Route.Usage -> UsageScreen(repo) { route = Route.Main }
                    Route.Packages -> PackagesScreen(repo) { route = Route.Main }
                    Route.Probes -> ProbesScreen(repo) { route = Route.Main }
                    Route.Vouchers -> VouchersScreen(repo) { route = Route.Main }
                    Route.VirtualScreen -> VirtualScreenScreen { route = Route.Main }
                    Route.Extensions -> ExtensionsScreen { route = Route.Main }
                    Route.Proxies -> ProxiesScreen(repo = repo, onBack = { route = Route.Main })
                }
            }
        }
    }

    if (showGatewayLogs) {
        ModalBottomSheet(
            onDismissRequest = { showGatewayLogs = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = wb.surface,
        ) {
            GatewayLogSheet(vm, onClose = { showGatewayLogs = false })
        }
    }
}

/** 轮询 overview 计算「需重新登录」的账号数；同时受 AppViewModel 鉴权巡检信号驱动立即刷新。 */
@Composable
private fun produceAuthBadCount(repo: WbRepository, refreshTick: Long): State<Int> {
    val lifecycleOwner = LocalLifecycleOwner.current
    val count = remember { mutableIntStateOf(0) }
    LaunchedEffect(repo, refreshTick, lifecycleOwner) {
        suspend fun poll() {
            val ov = runCatching { repo.overview() }.getOrNull()
            if (ov != null) count.intValue = ov.accounts.count { AccountAuth.needsRelogin(it) }
        }
        poll()
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                delay(12_000L)
                poll()
            }
        }
    }
    return count
}

@Composable
private fun AssistantBranch(
    vm: AppViewModel,
    onOpenAccounts: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenGatewayLogs: () -> Unit,
) {
    // 只在这一支订阅：网关状态/客户端变化原先把整个 AppShell（连同 DSH 的 WebView）
    // 一起重组，是切页后偶发掉帧的来源之一。
    val agentClient by vm.agentClient.collectAsStateWithLifecycle()
    val gatewayStatus by vm.gatewayStatus.collectAsStateWithLifecycle()
    AssistantScreen(
        client = agentClient,
        store = vm.agentStore,
        gatewayStatus = gatewayStatus,
        onStartGateway = { vm.startLocalGateway() },
        onRestartGateway = { vm.restartLocalGateway() },
        onOpenAccounts = onOpenAccounts,
        onOpenLogs = onOpenLogs,
        onOpenGatewayLogs = onOpenGatewayLogs,
    )
}

@Composable
private fun GatewayLogSheet(vm: AppViewModel, onClose: () -> Unit) {
    val wb = LocalWbColors.current
    var text by remember { mutableStateOf(vm.gatewayLogTail()) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Text("网关日志", style = MaterialTheme.typography.titleMedium, color = wb.ink)
        Text(
            "内置网关的标准输出与错误（最近 120 行）",
            style = MaterialTheme.typography.bodySmall,
            color = wb.ink3,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 10.dp),
        ) {
            Text(
                text.ifBlank { "暂无日志" },
                style = MaterialTheme.typography.bodySmall,
                color = wb.ink2,
                fontFamily = FontFamily.Monospace,
            )
        }
        RowActions(
            onRefresh = { text = vm.gatewayLogTail() },
            onRestart = { vm.restartLocalGateway(); onClose() },
            onClose = onClose,
        )
    }
}

@Composable
private fun RowActions(onRefresh: () -> Unit, onRestart: () -> Unit, onClose: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        WbButton("刷新", onRefresh, Modifier.weight(1f))
        WbButton("重启网关", onRestart, Modifier.weight(1f), primary = true)
        WbButton("关闭", onClose, Modifier.weight(1f))
    }
}
