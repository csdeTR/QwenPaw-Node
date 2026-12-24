package io.qwenpaw.node.ui.extensions

import io.qwenpaw.node.data.model.SkillImportResultDto

enum class ExtensionsTab { APPS, PLUGINS, SKILLS }

enum class AppsTab { INSTALLED, OFFICIAL, MARKET }

enum class AppMarketFilter { ALL, FEATURED, TRENDING }

enum class PluginsTab { INSTALLED, OFFICIAL, MARKET }

enum class PluginViewMode { CARD, LIST }

enum class MarketSort(val wire: String) {
    DOWNLOADS("downloads"),
    UPDATED("updated_time"),
    FAVORITES("fauvarate"),
}

enum class SkillInstallTarget { AGENT, POOL }

data class SkillInstallTaskUi(
    val id: String,
    val label: String,
    val target: SkillInstallTarget,
    val bundleUrl: String = "",
    val providerKey: String? = null,
    val version: String = "",
    val stage: String = "queued",
    val status: String = "pending",
    val error: String? = null,
    val result: SkillImportResultDto? = null,
) {
    val isTerminal: Boolean
        get() = stage == "done" || stage == "failed" || stage == "cancelled"

    val busy: Boolean
        get() = !isTerminal
}
