package io.qwenpaw.node.ui.search

/** 最近会话在搜索结果里的最小字段。时间键用可比较的字符串，避免时区依赖。 */
data class GlobalChatHit(
    val id: String,
    val name: String,
    val preview: String,
    val timeKey: String,
    val archived: Boolean,
)

/** 一组结果：标题由调用方按 kind 取字符串。 */
data class GlobalSearchGroup(
    val kind: GlobalSearchKind,
    val items: List<GlobalSearchItem>,
)

/** 搜索结果。`moreChats` 为真时在会话组末尾追加「浏览全部对话」。 */
data class GlobalSearchResult(
    val groups: List<GlobalSearchGroup>,
    val moreChats: Boolean = false,
)

/**
 * 全局搜索匹配。
 *
 * 空查询展示默认内容：全部快捷动作 + 最近 5 条会话；功能入口与设置不铺开，
 * 否则一进页面就是几十行，跟控制台首页没有区别。
 * 非空查询对标题与副标题做大小写不敏感的子串匹配，功能入口、设置、动作三组
 * 保持目录原序，会话按时间倒序取前 5 条。
 */
object GlobalSearchMatcher {

    private const val CHAT_LIMIT = 5

    fun match(
        query: String,
        chats: List<GlobalChatHit>,
        catalog: List<GlobalSearchItem> = GlobalSearchCatalog.all,
        titleOf: (GlobalSearchItem) -> String = { it.titleOverride.orEmpty() },
        subtitleOf: (GlobalSearchItem) -> String = { it.subtitleOverride.orEmpty() },
    ): GlobalSearchResult {
        val keyword = query.trim()
        val visibleChats = chats.filterNot { it.archived }.sortedByDescending { it.timeKey }

        if (keyword.isEmpty()) {
            val actions = catalog.filter { it.kind == GlobalSearchKind.ACTION }
            val recent = visibleChats.take(CHAT_LIMIT).map { it.toItem() }
            return GlobalSearchResult(
                groups = listOfNotNull(
                    actions.takeIf { it.isNotEmpty() }?.let {
                        GlobalSearchGroup(GlobalSearchKind.ACTION, it)
                    },
                    recent.takeIf { it.isNotEmpty() }?.let {
                        GlobalSearchGroup(GlobalSearchKind.CHAT, it)
                    },
                ),
            )
        }

        val matched = catalog.filter { item ->
            titleOf(item).contains(keyword, ignoreCase = true) ||
                subtitleOf(item).contains(keyword, ignoreCase = true)
        }
        val matchedChats = visibleChats
            .filter { it.name.contains(keyword, ignoreCase = true) || it.preview.contains(keyword, ignoreCase = true) }
        return GlobalSearchResult(
            groups = GlobalSearchKind.entries.mapNotNull { kind ->
                val items = if (kind == GlobalSearchKind.CHAT) {
                    matchedChats.take(CHAT_LIMIT).map { it.toItem() }
                } else {
                    matched.filter { it.kind == kind }
                }
                items.takeIf { it.isNotEmpty() }?.let { GlobalSearchGroup(kind, it) }
            },
            moreChats = matchedChats.size > CHAT_LIMIT,
        )
    }

    private fun GlobalChatHit.toItem() = GlobalSearchItem(
        kind = GlobalSearchKind.CHAT,
        id = "chat:$id",
        titleRes = 0,
        titleOverride = name,
        subtitleOverride = preview,
        route = "chat:$id",
    )
}
