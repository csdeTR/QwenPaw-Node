package io.qwenpaw.node.ui.community

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Composable
private fun CommunityShell(content: @Composable () -> Unit) {
    val resources = LocalContext.current.resources
    Texts.installResolver { id, args ->
        if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
    }
    QwenPawTheme(mode = ThemeMode.LIGHT) { content() }
}

private fun actions() = CommunityActions(
    ensureLoaded = {},
    refresh = {},
    loadMore = {},
    setKeyword = {},
    setPostType = {},
    setSort = {},
    openPost = {},
    closePost = {},
    openAccount = {},
    closeAccount = {},
    login = { _, _ -> },
    clearCredentials = {},
    disconnect = {},
    setSync = {},
    loadMoreComments = {},
    setCommentsKind = {},
    consumeNotice = {},
    openUrl = {},
    togglePostLike = {},
    togglePostFavorite = {},
    toggleCommentLike = {},
    toggleCommentAccept = {},
    setCommentDraft = {},
    setCommentKind = {},
    replyTo = { _, _ -> },
    cancelReply = {},
    submitComment = {},
    openEditor = {},
    closeEditor = {},
    openDrafts = {},
    closeDrafts = {},
    openDraft = {},
    refreshDrafts = {},
    deleteDraft = {},
    publishDraft = {},
    editCurrentPost = {},
    deleteCurrentPost = {},
    setEditorTitle = {},
    setEditorContent = {},
    setEditorType = {},
    setEditorGithubLink = {},
    saveDraft = {},
    publishEditor = {},
    uploadEditorMedia = { _, _, _ -> },
    uploadCommentMedia = { _, _, _ -> },
    removeEditorMedia = {},
    removeCommentMedia = {},
)

private fun post(id: String, title: String, summary: String, type: String): JsonObject =
    buildJsonObject {
        put("id", id)
        put("title", title)
        put("summary", summary)
        put("article_type", type)
        put("article_type_label", "问题求助")
        put("author_name", "开发者")
        put("like_count", 12)
        put("favorite_count", 3)
        put("comment_count", 5)
        put("view_count", 128)
    }

private val connected = CommunityConnectionInfo(
    status = "connected",
    configured = true,
    connected = true,
    passwordLoginSupported = true,
    messagesAvailable = true,
    syncEnabled = true,
    savedAccount = "alice",
    passwordSaved = true,
    accountId = "a1",
    accountName = "Alice",
    lastError = null,
)

@PreviewTest
@Preview(name = "CommunityList 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun CommunityListPreview() {
    CommunityShell {
        CommunityScreen(
            state = CommunityUiState(
                posts = JsonArray(
                    listOf(
                        post("p1", "如何让视频里的人物真正向前走？", "固定机位、脚掌贴地，先拆成侧面行走试试。", "question"),
                        post("p2", "一周工作流总结：从灵感到发布", "记录这一周用到的工具与踩过的坑。", "article"),
                    ),
                ),
                total = 2,
                loaded = true,
                connection = connected,
            ),
            actions = actions(),
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "Community empty 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun CommunityEmptyPreview() {
    CommunityShell {
        CommunityScreen(
            state = CommunityUiState(loaded = true, connection = connected),
            actions = actions(),
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "CommunityDetail 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun CommunityDetailPreview() {
    CommunityShell {
        CommunityScreen(
            state = CommunityUiState(
                posts = JsonArray(listOf(post("p1", "示例标题", "示例摘要", "question"))),
                total = 1,
                loaded = true,
                connection = connected,
                detail = buildJsonObject {
                    put("id", "p1")
                    put("title", "如何让视频里的人物真正向前走？")
                    put("article_type", "question")
                    put("article_type_label", "问题求助")
                    put("author_name", "开发者")
                    put("body_text", "最近在用视频模型做人物行走镜头，背景一直往后退。\n\n把镜头跟随删掉、改成固定机位侧面行走后，脚下打滑少了很多。需要的是一段可复用的做法说明。")
                    put("liked", true)
                    put("favorited", true)
                    put("like_count", 13)
                    put("favorite_count", 4)
                    put("comment_count", 2)
                    put("view_count", 128)
                },
                resources = buildJsonArray {
                    add(
                        buildJsonObject {
                            put("id", "skill-a")
                            put("type", "skill")
                            put("name", "视频分镜助手")
                            put("url", "https://platform.agentscope.io/skills/skill-a")
                        },
                    )
                },
                comments = JsonArray(
                    listOf(
                        buildJsonObject {
                            put("id", "c1")
                            put("kind", "answer")
                            put("content", "先别让镜头跟拍，把它拆成固定机位的侧面行走，背景保持静止。")
                            put("author_name", "oc***")
                            put("accepted", true)
                            put("liked", true)
                            put("like_count", 3)
                        },
                        buildJsonObject {
                            put("id", "c2")
                            put("kind", "comment")
                            put("content", "镜头跟随这四个字删掉试试，只写人物往前走。")
                            put("author_name", "wx***")
                            put("accepted", false)
                        },
                    ),
                ),
                commentsTotal = 2,
            ),
            actions = actions(),
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "CommunityEditor 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun CommunityEditorPreview() {
    CommunityShell {
        CommunityScreen(
            state = CommunityUiState(
                loaded = true,
                editorOpen = true,
                editorTitle = "如何让视频里的人物真正向前走？",
                editorContent = "第一段正文，用于检查 Markdown 编辑区的高度与换行。\n\n第二段正文，检查行距与滚动。",
                editorType = "question",
                editorGithubLink = "https://github.com/example/repo",
                editorMedia = listOf(CommunityMediaRef("m1", "cover.png")),
                connection = connected,
            ),
            actions = actions(),
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "CommunityDrafts 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun CommunityDraftsPreview() {
    CommunityShell {
        CommunityScreen(
            state = CommunityUiState(
                loaded = true,
                draftsOpen = true,
                connection = connected,
                drafts = JsonArray(
                    listOf(
                        buildJsonObject {
                            put("id", "d1")
                            put("title", "如何让视频里的人物真正向前走？")
                            put("summary", "固定机位、脚掌贴地，先拆成侧面行走试试。")
                            put("type", "question")
                            put("updated_at", "12-20 18:30")
                        },
                        buildJsonObject {
                            put("id", "d2")
                            put("title", "一周工作流总结")
                            put("type", "article")
                            put("updated_at", "12-18 09:12")
                        },
                    ),
                ),
            ),
            actions = actions(),
            onBack = {},
        )
    }
}

@PreviewTest
@Preview(name = "CommunityAccount 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun CommunityAccountPreview() {
    CommunityShell {
        CommunityScreen(
            state = CommunityUiState(
                loaded = true,
                accountOpen = true,
                connection = CommunityConnectionInfo(
                    status = "disconnected",
                    configured = true,
                    connected = false,
                    passwordLoginSupported = true,
                    messagesAvailable = true,
                    syncEnabled = false,
                    savedAccount = "alice",
                    passwordSaved = false,
                    accountId = null,
                    accountName = null,
                    lastError = null,
                ),
            ),
            actions = actions(),
            onBack = {},
        )
    }
}
