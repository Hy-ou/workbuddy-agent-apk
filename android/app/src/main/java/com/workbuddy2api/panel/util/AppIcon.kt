package com.workbuddy2api.panel.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/** 桌面图标样式：通过两个 launcher alias 切换，默认黑色。 */
object AppIcon {
    const val BLACK = "black"
    const val WHITE = "white"

    fun normalize(style: String?): String = if (style == WHITE) WHITE else BLACK

    fun apply(context: Context, style: String?) {
        val pm = context.packageManager
        val pkg = context.packageName
        val black = ComponentName(pkg, "$pkg.LauncherBlack")
        val white = ComponentName(pkg, "$pkg.LauncherWhite")
        val wantWhite = normalize(style) == WHITE
        // 先启用目标，再禁用旧图标，避免桌面短暂找不到入口。
        setEnabled(pm, if (wantWhite) white else black, true)
        setEnabled(pm, if (wantWhite) black else white, false)
    }

    private fun setEnabled(pm: PackageManager, name: ComponentName, enabled: Boolean) {
        runCatching {
            pm.setComponentEnabledSetting(
                name,
                if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}
