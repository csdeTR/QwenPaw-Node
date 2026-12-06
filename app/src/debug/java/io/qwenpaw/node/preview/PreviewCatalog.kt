package io.qwenpaw.node.preview

import io.qwenpaw.node.preview.cases.aclCase
import io.qwenpaw.node.preview.cases.agentCreateCase
import io.qwenpaw.node.preview.cases.agentProfileCase
import io.qwenpaw.node.preview.cases.agentsCase
import io.qwenpaw.node.preview.cases.archivedCase
import io.qwenpaw.node.preview.cases.backupCase
import io.qwenpaw.node.preview.cases.backupCreateCase
import io.qwenpaw.node.preview.cases.channelCase
import io.qwenpaw.node.preview.cases.channelConfigCase
import io.qwenpaw.node.preview.cases.checkpointCase
import io.qwenpaw.node.preview.cases.cronCase
import io.qwenpaw.node.preview.cases.cronEditCase
import io.qwenpaw.node.preview.cases.debugCase
import io.qwenpaw.node.preview.cases.environmentCase
import io.qwenpaw.node.preview.cases.gitCase
import io.qwenpaw.node.preview.cases.heartbeatCase
import io.qwenpaw.node.preview.cases.mcpCase
import io.qwenpaw.node.preview.cases.mcpEditorCase
import io.qwenpaw.node.preview.cases.messageSourceCase
import io.qwenpaw.node.preview.cases.modelDefaultsCase
import io.qwenpaw.node.preview.cases.modelsAdminCase
import io.qwenpaw.node.preview.cases.modelsCase
import io.qwenpaw.node.preview.cases.offloadCase
import io.qwenpaw.node.preview.cases.portabilityImportCase
import io.qwenpaw.node.preview.cases.providerAddCase
import io.qwenpaw.node.preview.cases.proxyAuthCase
import io.qwenpaw.node.preview.cases.remotePathCase
import io.qwenpaw.node.preview.cases.runLogCase
import io.qwenpaw.node.preview.cases.runtimeCase
import io.qwenpaw.node.preview.cases.searchCase
import io.qwenpaw.node.preview.cases.settingsCases
import io.qwenpaw.node.preview.cases.skillConfigCase
import io.qwenpaw.node.preview.cases.skillPoolBuiltinCase
import io.qwenpaw.node.preview.cases.skillPoolCase
import io.qwenpaw.node.preview.cases.skillPoolEditorCase
import io.qwenpaw.node.preview.cases.skillPoolImportCase
import io.qwenpaw.node.preview.cases.skillsCase
import io.qwenpaw.node.preview.cases.skillsEditorCase
import io.qwenpaw.node.preview.cases.sshProfileCase
import io.qwenpaw.node.preview.cases.toolsCase
import io.qwenpaw.node.preview.cases.usageCase
import io.qwenpaw.node.preview.cases.workspaceCase
import io.qwenpaw.node.preview.cases.workspacePreviewCase

/** 预览容器的页面清单。迁移一页就登记一页。 */
object PreviewCatalog {
    val cases: List<PreviewCase> = listOf(
        channelCase,
        channelConfigCase,
        toolsCase,
        environmentCase,
        offloadCase,
        heartbeatCase,
        cronCase,
        cronEditCase,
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
        modelDefaultsCase,
        modelsAdminCase,
        providerAddCase,
        agentProfileCase,
        portabilityImportCase,
        agentCreateCase,
        skillPoolBuiltinCase,
        skillPoolImportCase,
        skillPoolEditorCase,
        skillsEditorCase,
        backupCreateCase,
        gitCase,
        checkpointCase,
        runtimeCase,
        remotePathCase,
        workspaceCase,
        workspacePreviewCase,
        mcpEditorCase,
        proxyAuthCase,
        sshProfileCase,
    ) + settingsCases

    fun byId(id: String?): PreviewCase? = cases.firstOrNull { it.id == id }
}
