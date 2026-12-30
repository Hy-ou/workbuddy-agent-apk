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
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.workbuddy2api.panel.data.ProviderImportItem
import com.workbuddy2api.panel.data.ProviderLogin
import com.workbuddy2api.panel.data.WbHttpException
import com.workbuddy2api.panel.data.WbRepository
import com.workbuddy2api.panel.data.parseProviderImportItems
import com.workbuddy2api.panel.data.providerSupportsBrowserLogin
import com.workbuddy2api.panel.data.providerTargetLabel
import com.workbuddy2api.panel.ui.proxies.ProviderProxySelector
import com.workbuddy2api.panel.ui.components.FilterChips
import com.workbuddy2api.panel.ui.components.WbButton
import com.workbuddy2api.panel.ui.components.WbTextField
import com.workbuddy2api.panel.ui.theme.LocalWbColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 非 WorkBuddy 渠道的原生添加表单。
 *
 * MaaS / 豆包走凭证导入；Trae / Qoder / 商汤小浣熊支持浏览器授权与凭证导入。
 * 豆包的本机客户端一键导入与 Chrome/Edge CDP 登录依赖桌面浏览器，Android 原生端不提供。
 */
@Composable
fun ProviderAddForm(
    target: String,
    repo: WbRepository,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
    onOpenProxies: () -> Unit = {},
) {
    // 不同产品之间切换时重置已选代理，防止误把为 MaaS 选的代理带到 Trae
    var proxyId by remember(target) { mutableStateOf("") }
    when (target) {
        "maas:cn" -> MaaSImportPane(repo, proxyId, { proxyId = it }, onDismiss, onChanged)
        "doubao:cn" -> DoubaoImportPane(repo, proxyId, { proxyId = it }, onDismiss, onChanged)
        else -> {
            var mode by remember(target) { mutableIntStateOf(0) }
            Column(Modifier.fillMaxWidth()) {
                ProviderProxySelector(
                    repo = repo,
                    proxyId = proxyId,
                    onProxyChange = { proxyId = it },
                )
                Spacer(Modifier.height(10.dp))
                FilterChips(
                    labels = listOf("浏览器登录", "导入凭证"),
                    selectedIndex = mode,
                    onSelect = { mode = it },
                )
                Spacer(Modifier.height(14.dp))
                if (mode == 0 && providerSupportsBrowserLogin(target)) {
                    ProviderBrowserLoginPane(target, proxyId, repo, onDismiss, onChanged)
                } else {
                    ProviderCredentialImportPane(target, proxyId, repo, onDismiss, onChanged)
                }
            }
        }
    }
}

private data class ImportOutcome(val okCount: Int, val errors: List<String>)

private suspend fun importProviderItems(
    repo: WbRepository,
    items: List<ProviderImportItem>,
    fallbackProxyId: String = "",
): ImportOutcome {
    var ok = 0
    val errors = mutableListOf<String>()
    for ((index, item) in items.withIndex()) {
        try {
            repo.providerImport(
                item.target,
                item.name,
                item.credential,
                item.proxyId.ifBlank { fallbackProxyId },
            )
            ok++
        } catch (e: Exception) {
            errors += "第 ${index + 1} 项：${e.message ?: "导入失败"}"
        }
    }
    return ImportOutcome(ok, errors)
}

@Composable
private fun MaaSImportPane(
    repo: WbRepository,
    proxyId: String,
    onProxyChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    val colors = LocalWbColors.current
    val scope = rememberCoroutineScope()
    var apiKeys by remember { mutableStateOf("") }
    var consoleCookie by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    Text(
        "蚂蚁数科 MaaS（DTMaaS）使用推理 API Key（sk-...）鉴权，支持 OpenAI 兼容对话、工具与图片输入。",
        style = MaterialTheme.typography.bodySmall,
        color = colors.ink3,
    )
    Spacer(Modifier.height(12.dp))
    WbTextField(
        value = apiKeys,
        onValueChange = { apiKeys = it },
        label = "MaaS API Key",
        placeholder = "粘贴 sk-...；每行一个可批量导入",
        singleLine = false,
        password = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    WbTextField(
        value = consoleCookie,
        onValueChange = { consoleCookie = it },
        label = "控制台登录 Cookie（查额度，可选）",
        placeholder = "在浏览器登录 maas.antdigital.com 后复制 Cookie",
        singleLine = false,
        password = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    WbTextField(
        value = name,
        onValueChange = { name = it },
        label = "备注名称（可选）",
        placeholder = "默认自动命名 MaaS xxxxxx",
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    ProviderProxySelector(repo = repo, proxyId = proxyId, onProxyChange = onProxyChange)
    Spacer(Modifier.height(12.dp))
    WbButton(
        text = if (busy) "正在导入…" else "导入 MaaS 账号",
        onClick = {
            if (busy) return@WbButton
            busy = true
            error = null
            result = null
            scope.launch {
                try {
                    val lines = apiKeys.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                    if (lines.isEmpty()) throw IllegalArgumentException("请填写 MaaS API Key")
                    val base = name.ifBlank { "MaaS" }
                    val items = lines.mapIndexed { index, key ->
                        ProviderImportItem(
                            target = "maas:cn",
                            name = if (lines.size > 1) "$base-${index + 1}" else name,
                            credential = buildJsonObject {
                                put("api_key", key)
                                if (consoleCookie.isNotBlank()) put("console_cookie", consoleCookie.trim())
                            },
                        )
                    }
                    val out = importProviderItems(repo, items, proxyId)
                    if (out.okCount > 0) onChanged()
                    result = buildString {
                        append("成功导入 ${out.okCount} 个 MaaS 账号")
                        if (out.errors.isNotEmpty()) {
                            append("，${out.errors.size} 个失败：")
                            append(out.errors.take(3).joinToString("；"))
                        }
                    }
                    if (out.okCount > 0) apiKeys = ""
                } catch (e: Exception) {
                    error = e.message ?: "导入失败"
                } finally {
                    busy = false
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
        enabled = !busy && apiKeys.isNotBlank(),
        primary = true,
    )
    if (busy) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.accent)
            Spacer(Modifier.size(8.dp))
            Text("正在校验并保存…", style = MaterialTheme.typography.bodySmall, color = colors.ink3)
        }
    }
    result?.let {
        Spacer(Modifier.height(10.dp))
        Text(it, style = MaterialTheme.typography.bodySmall, color = colors.ok)
        Spacer(Modifier.height(10.dp))
        WbButton("完成", onClick = onDismiss, modifier = Modifier.fillMaxWidth(), primary = true)
    }
    error?.let {
        Spacer(Modifier.height(10.dp))
        Text("导入失败：$it", style = MaterialTheme.typography.bodySmall, color = colors.bad)
    }
}

@Composable
private fun DoubaoImportPane(
    repo: WbRepository,
    proxyId: String,
    onProxyChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    val colors = LocalWbColors.current
    val scope = rememberCoroutineScope()
    var cookie by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    Text(
        "豆包使用 Cookie 会话接入官方客户端/网页额度，支持豆包自研模型及已开通的 DeepSeek、GLM、Kimi、Qwen 等托管模型。" +
            "Android 内置网关请直接粘贴 Cookie（本机客户端一键导入与 Chrome 扫码登录仅桌面网关可用）。",
        style = MaterialTheme.typography.bodySmall,
        color = colors.ink3,
    )
    Spacer(Modifier.height(12.dp))
    WbTextField(
        value = cookie,
        onValueChange = { cookie = it },
        label = "豆包 Cookie 或会话 JSON",
        placeholder = "sessionid=...; sid_tt=...; uid_tt=...; msToken=...",
        singleLine = false,
        password = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    WbTextField(
        value = name,
        onValueChange = { name = it },
        label = "备注名称（可选）",
        placeholder = "例如：豆包主力号",
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    ProviderProxySelector(repo = repo, proxyId = proxyId, onProxyChange = onProxyChange)
    Spacer(Modifier.height(12.dp))
    WbButton(
        text = if (busy) "正在导入…" else "导入豆包账号",
        onClick = {
            if (busy) return@WbButton
            busy = true
            error = null
            result = null
            scope.launch {
                try {
                    val items = parseProviderImportItems("doubao:cn", name.trim(), cookie)
                    val out = importProviderItems(repo, items, proxyId)
                    if (out.okCount > 0) onChanged()
                    result = buildString {
                        append("成功导入 ${out.okCount} 个豆包账号")
                        if (out.errors.isNotEmpty()) append("；" + out.errors.take(3).joinToString("；"))
                    }
                    if (out.okCount > 0) cookie = ""
                } catch (e: Exception) {
                    error = e.message ?: "导入失败"
                } finally {
                    busy = false
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
        enabled = !busy && cookie.isNotBlank(),
        primary = true,
    )
    Text(
        "签到说明：为避免豆包上游在 Cookie 会话下误扣当日额度，网关只做只读签到状态查询，请到豆包客户端手动签到领取。",
        style = MaterialTheme.typography.bodySmall,
        color = colors.ink3,
    )
    result?.let {
        Spacer(Modifier.height(10.dp))
        Text(it, style = MaterialTheme.typography.bodySmall, color = colors.ok)
        Spacer(Modifier.height(10.dp))
        WbButton("完成", onClick = onDismiss, modifier = Modifier.fillMaxWidth(), primary = true)
    }
    error?.let {
        Spacer(Modifier.height(10.dp))
        Text("导入失败：$it", style = MaterialTheme.typography.bodySmall, color = colors.bad)
    }
}

@Composable
private fun ProviderCredentialImportPane(
    target: String,
    proxyId: String,
    repo: WbRepository,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    val colors = LocalWbColors.current
    val scope = rememberCoroutineScope()
    var credential by remember(target) { mutableStateOf("") }
    var name by remember(target) { mutableStateOf("") }
    var busy by remember(target) { mutableStateOf(false) }
    var result by remember(target) { mutableStateOf<String?>(null) }
    var error by remember(target) { mutableStateOf<String?>(null) }

    val hint = when {
        target.startsWith("qoder:") -> "粘贴 Qoder PAT（纯文本），或完整凭证 JSON；也支持面板导出的账号数组。"
        target.startsWith("raccoon:") -> "粘贴商汤小浣熊凭证 JSON（兼容官方 auth.json / desktop-device-identity.json 字段）。"
        else -> "粘贴 Trae 完整凭证 JSON（access_token、refresh_token、uid、expires_at、device_id、machine_id、device_key 等）。"
    }
    val placeholder = when {
        target.startsWith("qoder:") -> "粘贴 PAT 或 JSON"
        target.startsWith("raccoon:") -> "{\"access_token\":\"…\",\"refresh_token\":\"…\",\"device_id\":\"…\"}"
        else -> "{\"access_token\":\"…\",\"refresh_token\":\"…\",\"uid\":\"…\"}"
    }
    Text(hint, style = MaterialTheme.typography.bodySmall, color = colors.ink3)
    Spacer(Modifier.height(12.dp))
    WbTextField(
        value = name,
        onValueChange = { name = it },
        label = "备注名称（可选）",
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    WbTextField(
        value = credential,
        onValueChange = { credential = it },
        label = providerTargetLabel(target) + " 凭证",
        placeholder = placeholder,
        singleLine = false,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(12.dp))
    WbButton(
        text = if (busy) "正在导入…" else "导入账号",
        onClick = {
            if (busy) return@WbButton
            busy = true
            error = null
            result = null
            scope.launch {
                try {
                    val items = parseProviderImportItems(target, name.trim(), credential)
                    val out = importProviderItems(repo, items, proxyId)
                    if (out.okCount > 0) onChanged()
                    result = buildString {
                        append("成功导入 ${out.okCount} 个通道")
                        if (out.errors.isNotEmpty()) append("；" + out.errors.take(3).joinToString("；"))
                    }
                    if (out.okCount > 0) credential = ""
                } catch (e: Exception) {
                    error = e.message ?: "导入失败"
                } finally {
                    busy = false
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
        enabled = !busy && credential.isNotBlank(),
        primary = true,
    )
    result?.let {
        Spacer(Modifier.height(10.dp))
        Text(it, style = MaterialTheme.typography.bodySmall, color = colors.ok)
        Spacer(Modifier.height(10.dp))
        WbButton("完成", onClick = onDismiss, modifier = Modifier.fillMaxWidth(), primary = true)
    }
    error?.let {
        Spacer(Modifier.height(10.dp))
        Text("导入失败：$it", style = MaterialTheme.typography.bodySmall, color = colors.bad)
    }
}

@Composable
private fun ProviderBrowserLoginPane(
    target: String,
    proxyId: String,
    repo: WbRepository,
    onDismiss: () -> Unit,
    onChanged: () -> Unit,
) {
    val colors = LocalWbColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var login by remember(target) { mutableStateOf<ProviderLogin?>(null) }
    var callback by remember(target) { mutableStateOf("") }
    var deviceId by remember(target) { mutableStateOf("") }
    var busy by remember(target) { mutableStateOf(false) }
    var error by remember(target) { mutableStateOf<String?>(null) }
    var doneMessage by remember(target) { mutableStateOf<String?>(null) }

    fun openBrowser(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            error = "未找到浏览器，请复制授权链接手动打开"
        } catch (_: Exception) {
            error = "无法打开授权链接，请复制后手动打开"
        }
    }

    fun finish(result: ProviderLogin) {
        doneMessage = buildString {
            append("授权成功，账号已保存")
            result.desktopReward?.takeIf { it.status == "granted" && it.points > 0 }?.let {
                append("，已自动领取桌面端登录奖励 +${it.points} 积分")
            }
        }
        login = null
        callback = ""
        onChanged()
    }

    fun complete(cb: String) {
        val current = login ?: return
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                val res = repo.providerLoginComplete(current.state, cb)
                if (res.pending) {
                    error = if (target.startsWith("qoder:")) "授权尚未完成，请在浏览器完成登录后重试"
                    else "授权尚未完成，请完成登录或粘贴完整回调地址后重试"
                } else {
                    finish(res)
                    delay(900)
                    onDismiss()
                }
            } catch (e: Exception) {
                error = e.message ?: "检查授权失败"
            } finally {
                busy = false
            }
        }
    }

    fun start() {
        if (busy) return
        busy = true
        error = null
        doneMessage = null
        scope.launch {
            try {
                val res = repo.providerLogin(
                    target = target,
                    mode = if (target.startsWith("raccoon:")) "loopback" else "",
                    deviceId = if (target.startsWith("trae")) deviceId.trim() else "",
                    proxyId = proxyId,
                )
                login = res
                if (res.url.isNotBlank()) openBrowser(res.url)
            } catch (e: Exception) {
                error = e.message ?: "发起授权失败"
            } finally {
                busy = false
            }
        }
    }

    val current = login
    // Qoder 由网关轮询上游；Trae / 小浣熊只有网关本地回调服务可用时才自动检查。
    LaunchedEffect(current?.state, current?.pending, current?.localCallback) {
        val session = current ?: return@LaunchedEffect
        if (!session.pending) return@LaunchedEffect
        val autoPoll = session.target.startsWith("qoder:") || session.localCallback
        if (!autoPoll) return@LaunchedEffect
        while (isActive) {
            delay(2500L)
            try {
                val res = repo.providerLoginComplete(session.state, "")
                if (!res.pending) {
                    finish(res)
                    scope.launch {
                        delay(900L)
                        onDismiss()
                    }
                    break
                }
            } catch (e: WbHttpException) {
                val msg = e.message.orEmpty()
                if (msg.contains("已过期") || msg.contains("不存在") || msg.contains("已取消")) {
                    error = msg
                    login = null
                    break
                }
            } catch (_: Exception) {
                // 网络/代理抖动时保留会话，下一轮继续检查。
            }
        }
    }

    doneMessage?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.ok)
        Spacer(Modifier.height(10.dp))
        WbButton("完成", onClick = onDismiss, modifier = Modifier.fillMaxWidth(), primary = true)
    }

    if (doneMessage == null) {
        if (target.startsWith("trae")) {
            WbTextField(
                value = deviceId,
                onValueChange = { deviceId = it },
                label = "Trae 设备 ID（did，可选）",
                placeholder = "留空自动生成；可粘贴 storage.json 或 iCubeAuthInfo://icube-dc:<did>",
                singleLine = false,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
        Text(
            when {
                target.startsWith("qoder:") -> "在浏览器打开 Qoder 官方授权页并完成登录，App 会自动检查并保存授权。"
                target.startsWith("raccoon:") -> "在浏览器打开商汤小浣熊官方授权页并完成登录；回调页无法打开时，把地址栏完整地址粘贴到下方。"
                else -> "在浏览器打开 Trae 官方授权页并完成登录；回调页无法打开时，把地址栏完整地址粘贴到下方。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.ink3,
        )
        Spacer(Modifier.height(10.dp))
        WbButton(
            text = when {
                busy && current == null -> "正在创建授权…"
                current == null -> "开始授权"
                else -> "重新开始授权"
            },
            onClick = { start() },
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            primary = current == null,
        )
        current?.let { session ->
            Spacer(Modifier.height(12.dp))
            Text("授权链接", style = MaterialTheme.typography.labelMedium, color = colors.ink3)
            Spacer(Modifier.height(2.dp))
            Text(
                session.url,
                style = MaterialTheme.typography.bodySmall,
                color = colors.accent,
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WbButton(
                    text = "打开授权页",
                    onClick = { if (session.url.isNotBlank()) openBrowser(session.url) },
                    modifier = Modifier.weight(1f),
                    enabled = session.url.isNotBlank(),
                )
                WbButton(
                    text = "复制链接",
                    onClick = {
                        clipboard.setText(AnnotatedString(session.url))
                    },
                    modifier = Modifier.weight(1f),
                    enabled = session.url.isNotBlank(),
                )
            }
            if (!session.target.startsWith("qoder:")) {
                Spacer(Modifier.height(10.dp))
                WbTextField(
                    value = callback,
                    onValueChange = { callback = it },
                    label = "完成授权后的回调地址",
                    placeholder = if (session.target.startsWith("raccoon:")) {
                        "复制浏览器地址栏中的完整 127.0.0.1:18999/auth/callback 地址"
                    } else {
                        "复制浏览器地址栏中的完整 127.0.0.1:1024/authorize 地址"
                    },
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.accent)
                    Spacer(Modifier.size(8.dp))
                }
                WbButton(
                    text = if (busy) "正在检查…" else if (session.target.startsWith("qoder:")) "检查授权" else "检查并保存授权",
                    onClick = { complete(if (session.target.startsWith("qoder:")) "" else callback) },
                    modifier = Modifier.weight(1f),
                    enabled = !busy,
                    primary = true,
                )
            }
            if (session.target.startsWith("qoder:") || session.localCallback) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "App 正在自动检查授权状态；也可以点上方按钮立即检查。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.ink3,
                )
            }
        }
    }
    error?.let {
        Spacer(Modifier.height(10.dp))
        Text(it, style = MaterialTheme.typography.bodySmall, color = colors.bad)
    }
}
