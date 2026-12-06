package io.qwenpaw.node.preview.cases

import io.qwenpaw.node.preview.PreviewCase
import io.qwenpaw.node.preview.fixtures.PreviewFixtures
import io.qwenpaw.node.ui.agents.AgentsScreen
import io.qwenpaw.node.ui.channels.ChannelScreen
import io.qwenpaw.node.ui.console.ToolsScreen

val channelCase = PreviewCase(
    id = "channels/list",
    group = "频道",
    title = "频道列表",
) { log ->
    ChannelScreen(
        state = PreviewFixtures.channels(),
        onBack = { log.event("返回") },
        onEnsureLoaded = {},
        onRefresh = { log.event("刷新频道") },
        onRepairChannel = { log.event("修复频道 $it") },
        onOpenConfig = { key, _ -> log.event("打开配置 $key") },
        onOpenDetail = { key, _ -> log.event("打开详情 $key") },
        onConsumeNotice = {},
        showWebNotice = false,
    )
}

val toolsCase = PreviewCase(
    id = "console/tools",
    group = "控制台",
    title = "工具",
) { log ->
    ToolsScreen(
        state = PreviewFixtures.tools(),
        onBack = { log.event("返回") },
        onEnsureLoaded = {},
        onToggleTool = { log.event("切换工具 $it") },
        onToolAsync = { name, value -> log.event("异步工具 $name=$value") },
        onSaveToolConfig = { name, values -> log.event("保存工具 $name（${values.size} 项）") },
        onBulkToggle = { log.event("批量切换 $it") },
    )
}

val agentsCase = PreviewCase(
    id = "agents/list",
    group = "智能体",
    title = "智能体列表",
) { log ->
    AgentsScreen(
        state = PreviewFixtures.agents(),
        exportState = null,
        portabilityReady = false,
        onBack = null,
        onOpenManage = { log.event("管理智能体") },
        onEnsureLoaded = {},
        onOpenCreate = { log.event("新建智能体") },
        onCopy = { _, _, _, _, done ->
            done(false)
            log.event("复制智能体")
        },
        onRename = { _, _, _, done ->
            done(false)
            log.event("重命名智能体")
        },
        onSetEnabled = { id, enabled -> log.event("启停 $id=$enabled") },
        onSetPinned = { id, pinned -> log.event("置顶 $id=$pinned") },
        onMove = { id, delta -> log.event("移动 $id $delta") },
        onDelete = { log.event("删除 $it") },
        onUseAsCurrent = { log.event("设为当前 $it") },
        onOpenConfig = { log.event("打开配置 $it") },
        onOpenProfile = { log.event("打开资料 $it") },
        onExport = { _, _ -> log.event("导出智能体") },
        onDismissExport = {},
        onOpenPortability = { log.event("导入数据 $it") },
        onDismissNotice = {},
    )
}
