package com.workbuddy2api.panel.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.workbuddy2api.panel.ui.components.WbTopBar
import com.workbuddy2api.panel.ui.theme.WbDimens

/**
 * 「扩展与工具」二级页面：把原先堆在设置首页里的工具链安装、CLI 工具、
 * 社区插件、DSH 插件开关、安全模式、备份与补丁集中到独立页面。
 */
@Composable
fun ExtensionsScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        WbTopBar(
            title = "扩展与工具",
            subtitle = "工具链、插件、通知与 DSH 维护",
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = WbDimens.screenPadding),
        ) {
            Spacer(Modifier.height(4.dp))
            ExtensionsCard()
            Spacer(Modifier.height(WbDimens.gap))
            DshToolsCard()
            Spacer(Modifier.height(24.dp))
        }
    }
}
