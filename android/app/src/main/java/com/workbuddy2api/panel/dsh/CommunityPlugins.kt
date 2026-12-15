package com.workbuddy2api.panel.dsh

/**
 * 精选社区插件清单（来源：Soodok/Deepseek-Harness-Local-Android）。
 *
 * 2026-12 适配 DSH 0.3.0-rc.2：每条都钉到“最新且兼容 0.3.0-rc.2”的精确版本（安装器接受 `pkg@version`）。
 * 兼容性按内核规则核对（engines.dsh 存在时只看它，否则校验全部 @deepseek-ai/dsh* peerDependencies，
 * prerelease 参与范围匹配）：
 *  - dsh-free-search 1.2.0 / dsh-rewind-plugin 0.28.0 / dshmarket 1.88.2 已支持 0.3.0；
 *  - dsh-cost-meter 1.9.114、dsh-whale-widget 0.4.2、dsh-mcp-connector 0.2.129、@xmanrui/dsh-im 5.14.0、
 *    @openviking/dsh-memory-plugin 1.0.5、dsh-vision-router 3.6.2、dsh-pet 0.4.14、
 *    @michengai/dsh-skills-manager 1.5.12 兼容；
 *  - @changfenhuang/dsh-genui（最新 0.18.0 仅支持 <0.2.3）与 dsh-dream-skin（最新 11.29.0 仅支持 <0.3.0）
 *    暂无兼容版本，先移出清单，待上游适配后再加回。
 */
object CommunityPlugins {

    data class Entry(val id: String, val packageName: String, val desc: String)

    val CATALOG: List<Entry> = listOf(
        Entry("market", "dshmarket@1.88.2", "社区插件市场：浏览、安装、更新社区插件"),
        Entry("cost-meter", "dsh-cost-meter@1.9.114", "会话费用统计：本会话成本、当日费用、历史记录"),
        Entry("free-search", "dsh-free-search@1.2.0", "免费网页搜索：24 个搜索引擎，无需 API Key"),
        Entry("whale-widget", "dsh-whale-widget@0.4.2", "余额小鲸鱼挂件：余额/今日已用/峰谷定价"),
        Entry("mcp-connector", "dsh-mcp-connector@0.2.129", "MCP 连接器：接入 Model Context Protocol 服务器"),
        Entry("im", "@xmanrui/dsh-im@5.14.0", "把微信、飞书、企微、钉钉、QQ、Telegram 接入 DSH"),
        Entry("memory", "@openviking/dsh-memory-plugin@1.0.5", "记忆与上下文管理：跨会话记忆"),
        Entry("vision-router", "dsh-vision-router@3.6.2", "视觉路由：给纯文本 Agent 加图像理解"),
        Entry("rewind", "dsh-rewind-plugin@0.28.0", "会话回滚：回退对话并还原工作区文件"),
        Entry("pet", "dsh-pet@0.4.14", "桌面宠物：赖在 DSH 里不走了"),
        Entry("skills-manager", "@michengai/dsh-skills-manager@1.5.12", "Skills 统一加载与安全管理"),
    )
}
