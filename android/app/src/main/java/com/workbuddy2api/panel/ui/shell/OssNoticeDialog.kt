package com.workbuddy2api.panel.ui.shell

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.workbuddy2api.panel.util.UpdateChecker

/** 项目主页（与更新检查用同一个仓库常量，避免两处地址漂移）。 */
const val PROJECT_URL: String = "https://github.com/" + UpdateChecker.REPO

/** 发布页：更新说明与安装包只从这里发。 */
const val RELEASES_URL: String = PROJECT_URL + "/releases"

private const val PREFS = "wb_notice"
private const val KEY_OSS_V1 = "oss_notice_v1"

/**
 * 首次启动是否还需要弹「开源免费」提示。
 *
 * 只认「这台设备上这份安装被打开过一次」——升级/重启都不再弹，避免每次都要点一下。
 * 换 key（`oss_notice_v1` → `v2`）可以在重大版本重新提示一次。
 */
fun ossNoticeSeen(context: Context): Boolean =
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_OSS_V1, false)

fun markOssNoticeSeen(context: Context) {
    runCatching {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_OSS_V1, true).apply()
    }
}

/**
 * 首次启动提示：**本程序开源免费；若你是花钱买的，立刻找卖家退款**，并给出发布地址。
 *
 * 为什么必须放在第一次打开：这个 APK 自带完整网关 + 内核，可以被任何人二次打包后挂在
 * 网盘/闲鱼上收「激活费」「会员费」。用户在没有原始发布地址的情况下，唯一的自证渠道就是
 * 这一屏 —— 所以它出现在任何连接/配置界面之前，且不能从「下次再说」绕过去。
 */
@Composable
fun OssNoticeDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Text(
                "开源免费 · 请勿付费购买",
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column {
                Text(
                    "本程序（WorkBuddy）是 MIT 许可的开源免费软件：作者不以任何形式收费售卖，" +
                        "也从未授权任何第三方代售、代理或「打包机」。",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "如果你是付费购买拿到的（不管对方叫「激活码」「永久会员」「代购打包」还是" +
                        "「一对一部署」），请立即联系卖家要求退款，并把订单/聊天记录发给作者举报。",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "后续版本、更新说明与安装包只发布在下面这个地址，其它来源都不代表本项目：",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    RELEASES_URL,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                runCatching {
                    ctx.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(RELEASES_URL))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                onClose()
            }) { Text("打开发布页") }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text("我已知晓（开源免费）") }
        },
    )
}
