package io.qwenpaw.node.preview

import io.qwenpaw.node.preview.cases.aclCase
import io.qwenpaw.node.preview.cases.agentsCase
import io.qwenpaw.node.preview.cases.archivedCase
import io.qwenpaw.node.preview.cases.backupCase
import io.qwenpaw.node.preview.cases.channelCase
import io.qwenpaw.node.preview.cases.channelConfigCase
import io.qwenpaw.node.preview.cases.debugCase
import io.qwenpaw.node.preview.cases.mcpCase
import io.qwenpaw.node.preview.cases.messageSourceCase
import io.qwenpaw.node.preview.cases.modelsCase
import io.qwenpaw.node.preview.cases.runLogCase
import io.qwenpaw.node.preview.cases.searchCase
import io.qwenpaw.node.preview.cases.skillConfigCase
import io.qwenpaw.node.preview.cases.skillPoolCase
import io.qwenpaw.node.preview.cases.skillsCase
import io.qwenpaw.node.preview.cases.toolsCase
import io.qwenpaw.node.preview.cases.usageCase

/** 预览容器的页面清单。迁移一页就登记一页。 */
object PreviewCatalog {
    val cases: List<PreviewCase> = listOf(
        channelCase,
        channelConfigCase,
        toolsCase,
        agentsCase,
        skillsCase,
        skillConfigCase,
        skillPoolCase,
        mcpCase,
        backupCase,
        usageCase,
        debugCase,
        runLogCase,
        archivedCase,
        searchCase,
        messageSourceCase,
        aclCase,
        modelsCase,
    )

    fun byId(id: String?): PreviewCase? = cases.firstOrNull { it.id == id }
}
