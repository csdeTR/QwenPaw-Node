package io.qwenpaw.node.ui.community

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private fun post(
    id: String,
    title: String,
    summary: String,
    author: String,
    likes: Int,
    comments: Int,
    views: Int,
) = buildJsonObject {
    put("id", id)
    put("title", title)
    put("summary", summary)
    put("author_name", author)
    put("like_count", likes)
    put("comment_count", comments)
    put("view_count", views)
}

private val previewPosts = JsonArray(
    listOf(
        post(
            id = "p1",
            title = "服务端启动失败时如何快速定位配置项",
            summary = "整理了最近一次排查的过程，重点在启动日志与端口占用。",
            author = "小林",
            likes = 12,
            comments = 3,
            views = 148,
        ),
        post(
            id = "p2",
            title = "分享一个轻量的会话归档流程",
            summary = "按周归档能减少列表噪音，同时保留检索入口。",
            author = "阿远",
            likes = 8,
            comments = 1,
            views = 96,
        ),
    ),
)

private val previewDetail: JsonObject = buildJsonObject {
    put("title", "服务端启动失败时如何快速定位配置项")
    put("author_name", "小林")
    put("like_count", 12)
    put("comment_count", 2)
    put("view_count", 148)
    put(
        "body_text",
        "先确认端口是否被占用，再对照启动日志里的第一条错误。" +
            "如果日志里出现插件加载失败，优先检查插件依赖与权限。",
    )
}

private val previewComments = JsonArray(
    listOf(
        buildJsonObject {
            put("author_name", "阿远")
            put("content", "补充一点：Linux 下可以用 ss 命令确认监听状态。")
            put("accepted", "true")
        },
        buildJsonObject {
            put("author_name", "小林")
            put("content", "收到，我下次把这一步也写进检查清单。")
        },
    ),
)

@Composable
private fun PreviewShell(content: @Composable () -> Unit) {
    QwenPawTheme(mode = ThemeMode.LIGHT) { content() }
}

@Composable
private fun PreviewCommunity(state: CommunityUiState) {
    CommunityScreen(
        state = state,
        onBack = {},
        onEnsureLoaded = {},
        onRefresh = {},
        onLoadMore = {},
        onKeyword = {},
        onPostType = {},
        onSort = {},
        onOpenPost = {},
        onClosePost = {},
    )
}

@PreviewTest
@Preview(name = "Community 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun CommunityPreview() {
    PreviewShell {
        PreviewCommunity(CommunityUiState(posts = previewPosts, total = 2, loaded = true))
    }
}

@PreviewTest
@Preview(name = "Community empty 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun CommunityEmptyPreview() {
    PreviewShell {
        PreviewCommunity(CommunityUiState(loaded = true))
    }
}

@PreviewTest
@Preview(name = "Community detail 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun CommunityDetailPreview() {
    PreviewShell {
        PreviewCommunity(
            CommunityUiState(
                loaded = true,
                detail = previewDetail,
                comments = previewComments,
            ),
        )
    }
}
