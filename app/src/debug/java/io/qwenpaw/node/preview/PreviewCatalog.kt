package io.qwenpaw.node.preview

import io.qwenpaw.node.preview.cases.agentsCase
import io.qwenpaw.node.preview.cases.channelCase
import io.qwenpaw.node.preview.cases.toolsCase

/** 预览容器的页面清单。迁移一页就登记一页。 */
object PreviewCatalog {
    val cases: List<PreviewCase> = listOf(
        channelCase,
        toolsCase,
        agentsCase,
    )

    fun byId(id: String?): PreviewCase? = cases.firstOrNull { it.id == id }
}
