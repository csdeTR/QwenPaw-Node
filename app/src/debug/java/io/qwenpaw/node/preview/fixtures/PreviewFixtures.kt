package io.qwenpaw.node.preview.fixtures

import io.qwenpaw.node.data.model.AgentDto
import io.qwenpaw.node.data.model.ToolDto
import io.qwenpaw.node.ui.agents.AgentRow
import io.qwenpaw.node.ui.agents.AgentsUiState
import io.qwenpaw.node.ui.channels.ChannelRow
import io.qwenpaw.node.ui.channels.ChannelUiState
import io.qwenpaw.node.ui.settings.ToolsUiState

/** 预览容器与截图测试共用的假数据。 */
object PreviewFixtures {

    fun channels(): ChannelUiState = ChannelUiState(
        channels = listOf(
            ChannelRow(
                key = "telegram",
                enabled = true,
                qrAvailable = false,
                label = "Telegram",
                availability = "validated",
                repairAction = null,
                pluginId = "telegram",
                repairSource = null,
                diagnostic = null,
            ),
            ChannelRow(
                key = "discord",
                enabled = false,
                qrAvailable = true,
                label = "Discord",
                availability = "disabled",
                repairAction = "enable",
                pluginId = "discord",
                repairSource = null,
                diagnostic = null,
            ),
        ),
        loading = false,
        loaded = true,
    )

    fun tools(): ToolsUiState = ToolsUiState(
        tools = listOf(
            ToolDto(
                name = "shell",
                enabled = true,
                category = "code_execution",
                description = "在服务端执行 shell 命令",
            ),
            ToolDto(
                name = "web_search",
                enabled = false,
                category = "network",
                description = "搜索网页",
            ),
        ),
        loading = false,
        loaded = true,
    )

    fun agents(): AgentsUiState = AgentsUiState(
        rows = listOf(
            AgentRow(
                agent = AgentDto(
                    id = "main",
                    name = "主智能体",
                    description = "默认智能体",
                    pinned = true,
                ),
            ),
            AgentRow(
                agent = AgentDto(
                    id = "research",
                    name = "研究助手",
                    description = "资料整理与检索",
                ),
            ),
        ),
        loaded = true,
        currentAgentId = "main",
    )
}
