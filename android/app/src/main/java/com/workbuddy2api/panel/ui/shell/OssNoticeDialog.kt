package com.workbuddy2api.panel.ui.shell

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.workbuddy2api.panel.R
import com.workbuddy2api.panel.ui.components.WbButton
import com.workbuddy2api.panel.ui.components.WbCard
import com.workbuddy2api.panel.ui.theme.LocalWbColors
import com.workbuddy2api.panel.util.UpdateChecker

const val PROJECT_URL: String = "https://github.com/" + UpdateChecker.REPO
const val RELEASES_URL: String = PROJECT_URL + "/releases"
const val GITHUB_PROFILE_URL: String = "https://github.com/Hy-ou"
const val BILIBILI_URL: String = "https://space.bilibili.com/279939848"
private const val BILIBILI_NAME = "小吖么小飞飞"
private const val BILIBILI_UID = "279939848"

private const val PREFS = "wb_notice"
private const val KEY_SEEN_VERSION = "notice_seen_version"

private fun currentVersionCode(context: Context): Long = runCatching {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else {
        @Suppress("DEPRECATION") info.versionCode.toLong()
    }
}.getOrDefault(0L)

/** 首次安装或版本更新后显示；同一版本只显示一次。 */
fun ossNoticeSeen(context: Context): Boolean {
    val current = currentVersionCode(context)
    if (current <= 0L) return false
    return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getLong(KEY_SEEN_VERSION, 0L) == current
}

fun markOssNoticeSeen(context: Context) {
    val current = currentVersionCode(context)
    runCatching {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putLong(KEY_SEEN_VERSION, current).apply()
    }
}

/**
 * 首次打开/更新后的官方渠道提示，融合原有的「开源免费、别花钱买」防骗说明。
 */
@Composable
fun OfficialNoticeScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val c = LocalWbColors.current
    BackHandler(enabled = true) { }

    Surface(modifier = Modifier.fillMaxSize(), color = c.bg) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(c.accentSoft.copy(alpha = 0.55f), c.bg),
                        endY = 900f,
                    ),
                ),
        ) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                ) {
                    Spacer(Modifier.height(24.dp))
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(c.warnSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GppMaybe,
                            contentDescription = null,
                            tint = c.warn,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = "认准官方下载渠道",
                        style = MaterialTheme.typography.headlineMedium,
                        color = c.ink,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "近期出现冒充 Workbuddy Agent 的盗版网站和改版安装包，存在投毒风险。" +
                            "本项目开源免费，作者不收费售卖，也没有授权任何第三方代售；" +
                            "如果你是花钱买的，请立刻找卖家退款。请仅通过下方官方渠道获取。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.ink2,
                    )
                    Spacer(Modifier.height(24.dp))

                    Text(
                        text = "唯一官方渠道",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.ink3,
                    )
                    Spacer(Modifier.height(8.dp))
                    WbCard {
                        NoticeLinkRow(
                            iconRes = R.drawable.ic_github,
                            iconTint = c.ink,
                            title = "GitHub 仓库",
                            subtitle = "github.com/Hy-ou/workbuddy-agent-apk",
                            onClick = { openUrl(ctx, PROJECT_URL) },
                        )
                        HorizontalDivider(color = c.lineSoft)
                        NoticeLinkRow(
                            iconRes = R.drawable.ic_github,
                            iconTint = c.ink,
                            title = "GitHub 主页",
                            subtitle = "github.com/Hy-ou",
                            onClick = { openUrl(ctx, GITHUB_PROFILE_URL) },
                        )
                    }
                    Spacer(Modifier.height(22.dp))

                    Text(
                        text = "作者主页 · Hy-ou",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.ink3,
                    )
                    Spacer(Modifier.height(8.dp))
                    WbCard {
                        NoticeLinkRow(
                            iconRes = R.drawable.ic_bilibili,
                            iconTint = Color(0xFFFB7299),
                            title = "哔哩哔哩",
                            subtitle = BILIBILI_NAME,
                            onClick = { openBilibili(ctx) },
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                }

                Box(modifier = Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    WbButton(
                        text = "我已了解，继续",
                        onClick = onClose,
                        primary = true,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun NoticeLinkRow(
    iconRes: Int,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val c = LocalWbColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.surface2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = c.ink,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = c.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Outlined.OpenInNew,
            contentDescription = null,
            tint = c.ink3,
            modifier = Modifier.size(18.dp),
        )
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

private fun openBilibili(context: Context) {
    val space = Uri.parse("bilibili://space/$BILIBILI_UID")
    val web = Uri.parse(BILIBILI_URL)
    for (pkg in listOf("tv.danmaku.bili", "com.bilibili.app.in")) {
        for (uri in listOf(space, web)) {
            val ok = runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, uri)
                        .setPackage(pkg)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                true
            }.getOrDefault(false)
            if (ok) return
        }
    }
    openUrl(context, BILIBILI_URL)
}
