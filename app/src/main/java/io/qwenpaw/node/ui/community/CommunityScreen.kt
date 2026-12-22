package io.qwenpaw.node.ui.community

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.navigation.PageOverlay
import io.qwenpaw.node.ui.settings.Chip
import io.qwenpaw.node.ui.theme.QwenIcons
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** 社区页交互集合。保持 Screen 与 ViewModel 解耦，方便截图预览。 */
data class CommunityActions(
    val ensureLoaded: () -> Unit,
    val refresh: () -> Unit,
    val loadMore: () -> Unit,
    val setKeyword: (String) -> Unit,
    val setPostType: (String) -> Unit,
    val setSort: (String) -> Unit,
    val openPost: (String) -> Unit,
    val closePost: () -> Unit,
    val openAccount: () -> Unit,
    val closeAccount: () -> Unit,
    val login: (String, String) -> Unit,
    val clearCredentials: () -> Unit,
    val disconnect: () -> Unit,
    val setSync: (Boolean) -> Unit,
    val loadMoreComments: () -> Unit,
    val setCommentsKind: (String) -> Unit,
    val consumeNotice: () -> Unit,
    val openUrl: (String) -> Unit,
    val togglePostLike: () -> Unit,
    val togglePostFavorite: () -> Unit,
    val toggleCommentLike: (String) -> Unit,
    val toggleCommentAccept: (String) -> Unit,
    val setCommentDraft: (String) -> Unit,
    val setCommentKind: (String) -> Unit,
    val replyTo: (String, String) -> Unit,
    val cancelReply: () -> Unit,
    val submitComment: () -> Unit,
)

private val postTypeOptions = listOf(
    "all" to R.string.community_type_all,
    "question" to R.string.community_type_question,
    "article" to R.string.community_type_article,
    "work_share" to R.string.community_type_work_share,
    "app_case" to R.string.community_type_app_case,
    "beginner_tutorial" to R.string.community_type_beginner_tutorial,
    "discussion" to R.string.community_type_discussion,
    "official_announcement" to R.string.community_type_official_announcement,
)

/** 社区页：列表、详情、评论与账号状态。 */
@Composable
fun CommunityScreen(
    state: CommunityUiState,
    actions: CommunityActions,
    onBack: () -> Unit,
) {
    LaunchedEffect(Unit) { actions.ensureLoaded() }
    val context = LocalContext.current
    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        Toast.makeText(context, notice, Toast.LENGTH_SHORT).show()
        actions.consumeNotice()
    }
    val detailOpen = state.detail != null || state.detailLoading || state.detailError != null
    val snapshot = CommunityDetailSnapshot(
        detail = state.detail,
        loading = state.detailLoading,
        error = state.detailError,
        resources = state.resources,
        comments = state.comments,
        commentsTotal = state.commentsTotal,
        commentsKind = state.commentsKind,
        commentsLoading = state.commentsLoading,
        commentsLoadingMore = state.commentsLoadingMore,
        commentsError = state.commentsError,
    )
    var lastDetail by remember { mutableStateOf<CommunityDetailSnapshot?>(null) }
    LaunchedEffect(snapshot, detailOpen) {
        if (detailOpen) lastDetail = snapshot
    }
    var detailOverlayActive by remember { mutableStateOf(false) }
    var accountOverlayActive by remember { mutableStateOf(false) }
    BackHandler(enabled = state.accountOpen || accountOverlayActive) {
        if (state.accountOpen) actions.closeAccount()
    }
    BackHandler(enabled = detailOpen || detailOverlayActive) {
        if (detailOpen) actions.closePost()
    }

    val openResource: (String) -> Unit = { url ->
        if (url.startsWith("https://")) {
            actions.openUrl(url)
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.community_resource_invalid_url),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = pageContentInsets(),
            topBar = {
                QwenTopBar(
                    title = stringResource(R.string.community_title),
                    onBack = { if (!detailOverlayActive && !accountOverlayActive) onBack() },
                    actions = {
                        IconButton(onClick = actions.openAccount) {
                            Icon(
                                imageVector = QwenIcons.user,
                                contentDescription = stringResource(R.string.community_account_title),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                )
            },
        ) { padding ->
            QwenPage(modifier = Modifier.fillMaxSize().padding(padding)) {
                ListContent(
                    state = state,
                    actions = actions,
                )
            }
        }

        PageOverlay(
            targetState = if (detailOpen) Unit else null,
            contentKey = { Unit },
            label = "community-detail",
            onActiveChange = { detailOverlayActive = it },
        ) {
            val view = if (detailOpen) snapshot else lastDetail ?: return@PageOverlay
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = pageContentInsets(),
                topBar = {
                    QwenTopBar(
                        title = stringResource(R.string.community_title),
                        onBack = { if (detailOpen) actions.closePost() },
                    )
                },
            ) { padding ->
                QwenPage(modifier = Modifier.fillMaxSize().padding(padding)) {
                    when {
                        view.loading -> Center { CircularProgressIndicator() }

                        view.detail != null -> DetailContent(
                            detail = view.detail,
                            resources = view.resources,
                            comments = view.comments,
                            commentsKind = view.commentsKind,
                            commentsLoading = view.commentsLoading,
                            commentsLoadingMore = view.commentsLoadingMore,
                            hasMoreComments = view.comments.size < view.commentsTotal,
                            commentsError = view.commentsError,
                            commentDraft = state.commentDraft,
                            commentKind = state.commentKind,
                            replyToName = state.replyToName,
                            commentSubmitting = state.commentSubmitting,
                            interactionBusyKey = state.interactionBusyKey,
                            actions = actions,
                            onSetCommentsKind = actions.setCommentsKind,
                            onLoadMoreComments = actions.loadMoreComments,
                            onOpenResource = openResource,
                        )

                        view.error != null -> Center {
                            Text(
                                text = view.error,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }

        PageOverlay(
            targetState = if (state.accountOpen) Unit else null,
            contentKey = { Unit },
            label = "community-account",
            onActiveChange = { accountOverlayActive = it },
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = pageContentInsets(),
                topBar = {
                    QwenTopBar(
                        title = stringResource(R.string.community_account_title),
                        onBack = { if (state.accountOpen) actions.closeAccount() },
                    )
                },
            ) { padding ->
                QwenPage(modifier = Modifier.fillMaxSize().padding(padding)) {
                    AccountContent(state = state, actions = actions)
                }
            }
        }
    }
}

private data class CommunityDetailSnapshot(
    val detail: JsonObject?,
    val loading: Boolean,
    val error: String?,
    val resources: JsonArray,
    val comments: JsonArray,
    val commentsTotal: Int,
    val commentsKind: String,
    val commentsLoading: Boolean,
    val commentsLoadingMore: Boolean,
    val commentsError: String?,
)

@Composable
private fun Center(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun ListContent(
    state: CommunityUiState,
    actions: CommunityActions,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = state.keyword,
            onValueChange = actions.setKeyword,
            singleLine = true,
            label = { Text(stringResource(R.string.community_search_hint)) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            postTypeOptions.forEach { (code, label) ->
                Chip(
                    text = stringResource(label),
                    selected = state.postType == code,
                    onClick = { actions.setPostType(code) },
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                "recommended" to R.string.community_sort_recommended,
                "latest" to R.string.community_sort_latest,
                "waiting" to R.string.community_sort_waiting,
            ).forEach { (code, label) ->
                Chip(
                    text = stringResource(label),
                    selected = state.sort == code,
                    onClick = { actions.setSort(code) },
                )
            }
        }
        when {
            state.loading || !state.loaded -> Center { CircularProgressIndicator() }

            state.error != null -> Center {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = state.error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = actions.refresh) {
                        Text(stringResource(R.string.action_retry))
                    }
                }
            }

            state.posts.isEmpty() -> Center {
                Text(
                    text = stringResource(R.string.community_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    top = 6.dp,
                    bottom = 20.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.posts, key = { element ->
                    element.jsonObject["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                }) { element ->
                    val post = element.jsonObject
                    PostCard(post) {
                        post["id"]?.jsonPrimitive?.contentOrNull?.let(actions.openPost)
                    }
                }
                if (state.hasMore) {
                    item {
                        if (state.loadingMore) {
                            Center { CircularProgressIndicator() }
                        } else {
                            TextButton(
                                onClick = actions.loadMore,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.community_load_more))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PostCard(post: JsonObject, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = post.str("title"),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.community_type_label,
                    articleTypeLabel(post),
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            val summary = post.str("summary")
            if (summary.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(
                    R.string.community_stats_full,
                    post.int("like_count"),
                    post.int("favorite_count"),
                    post.int("comment_count"),
                    post.int("view_count"),
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.community_author, post.str("author_name")),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DetailContent(
    detail: JsonObject,
    resources: JsonArray,
    comments: JsonArray,
    commentsKind: String,
    commentsLoading: Boolean,
    commentsLoadingMore: Boolean,
    hasMoreComments: Boolean,
    commentsError: String?,
    commentDraft: String,
    commentKind: String,
    replyToName: String?,
    commentSubmitting: Boolean,
    interactionBusyKey: String?,
    actions: CommunityActions,
    onSetCommentsKind: (String) -> Unit,
    onLoadMoreComments: () -> Unit,
    onOpenResource: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 10.dp),
    ) {
        Text(
            text = detail.str("title"),
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.community_type_label, articleTypeLabel(detail)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(R.string.community_author, detail.str("author_name")),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(
                R.string.community_stats_full,
                detail.int("like_count"),
                detail.int("favorite_count"),
                detail.int("comment_count"),
                detail.int("view_count"),
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val liked = detail.bool("liked")
            val favorited = detail.bool("favorited")
            TextButton(
                onClick = actions.togglePostLike,
                enabled = interactionBusyKey == null,
            ) {
                Text(
                    stringResource(
                        if (liked) R.string.community_liked else R.string.community_like,
                        detail.int("like_count"),
                    ),
                )
            }
            TextButton(
                onClick = actions.togglePostFavorite,
                enabled = interactionBusyKey == null,
            ) {
                Text(
                    stringResource(
                        if (favorited) {
                            R.string.community_favorited
                        } else {
                            R.string.community_favorite
                        },
                        detail.int("favorite_count"),
                    ),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        SelectionContainer {
            Text(
                text = detail.str("body_text").ifBlank { detail.str("summary") },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (resources.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.community_resources),
                style = MaterialTheme.typography.titleSmall,
            )
            Spacer(Modifier.height(6.dp))
            resources.forEach { element ->
                val resource = element.jsonObject
                Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = resource.str("name"),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(
                                    if (resource.str("type") == "skill") {
                                        R.string.community_resource_skill
                                    } else {
                                        R.string.community_resource_plugin
                                    },
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { onOpenResource(resource.str("url")) }) {
                            Text(stringResource(R.string.community_open_resource))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.community_comments_count, detail.int("comment_count")),
            style = MaterialTheme.typography.titleSmall,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                "all" to R.string.community_comments_all,
                "answer" to R.string.community_comments_answer,
                "comment" to R.string.community_comments_comment,
            ).forEach { (code, label) ->
                Chip(
                    text = stringResource(label),
                    selected = commentsKind == code,
                    onClick = { onSetCommentsKind(code) },
                )
            }
        }
        when {
            commentsLoading -> Box(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            commentsError != null -> Text(
                text = commentsError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )

            comments.isEmpty() -> Text(
                text = stringResource(R.string.community_no_comments),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            else -> comments.forEach { element ->
                CommentCard(
                    comment = element.jsonObject,
                    busy = interactionBusyKey != null,
                    actions = actions,
                )
            }
        }
        if (hasMoreComments) {
            TextButton(
                onClick = onLoadMoreComments,
                enabled = !commentsLoadingMore,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (commentsLoadingMore) {
                    CircularProgressIndicator()
                } else {
                    Text(stringResource(R.string.community_comments_more))
                }
            }
        }
        CommentComposer(
            commentDraft = commentDraft,
            commentKind = commentKind,
            replyToName = replyToName,
            submitting = commentSubmitting,
            actions = actions,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CommentCard(
    comment: JsonObject,
    busy: Boolean,
    actions: CommunityActions,
) {
    val id = comment.str("id")
    val accepted = comment.bool("accepted")
    val liked = comment.bool("liked")
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = comment.str("author_name"),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f),
                )
                if (accepted) {
                    Text(
                        text = stringResource(R.string.community_accepted),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = comment.str("content"),
                style = MaterialTheme.typography.bodySmall,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { actions.toggleCommentLike(id) },
                    enabled = !busy && id.isNotBlank(),
                ) {
                    Text(
                        stringResource(
                            if (liked) R.string.community_liked else R.string.community_like,
                            comment.int("like_count"),
                        ),
                    )
                }
                TextButton(
                    onClick = { actions.replyTo(id, comment.str("author_name")) },
                    enabled = !busy && id.isNotBlank(),
                ) {
                    Text(stringResource(R.string.community_reply))
                }
                if (comment.str("kind") == "answer") {
                    TextButton(
                        onClick = { actions.toggleCommentAccept(id) },
                        enabled = !busy && id.isNotBlank(),
                    ) {
                        Text(
                            stringResource(
                                if (accepted) {
                                    R.string.community_unaccept
                                } else {
                                    R.string.community_accept
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentComposer(
    commentDraft: String,
    commentKind: String,
    replyToName: String?,
    submitting: Boolean,
    actions: CommunityActions,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    ) {
        if (replyToName != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.community_reply_to, replyToName),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = actions.cancelReply) {
                    Text(stringResource(R.string.community_cancel_reply))
                }
            }
        }
        OutlinedTextField(
            value = commentDraft,
            onValueChange = actions.setCommentDraft,
            label = { Text(stringResource(R.string.community_comment_hint)) },
            minLines = 3,
            maxLines = 6,
            enabled = !submitting,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                "comment" to R.string.community_comments_comment,
                "answer" to R.string.community_comments_answer,
            ).forEach { (code, label) ->
                Chip(
                    text = stringResource(label),
                    selected = commentKind == code,
                    onClick = { actions.setCommentKind(code) },
                )
            }
        }
        Button(
            onClick = actions.submitComment,
            enabled = !submitting && commentDraft.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (submitting) {
                CircularProgressIndicator()
            } else {
                Text(
                    stringResource(
                        if (commentKind == "answer") {
                            R.string.community_submit_answer
                        } else {
                            R.string.community_submit_comment
                        },
                    ),
                )
            }
        }
    }
}

@Composable
private fun AccountContent(
    state: CommunityUiState,
    actions: CommunityActions,
) {
    val info = state.connection
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.community_account_status),
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(6.dp))
                when {
                    state.connectionLoading && info == null -> CircularProgressIndicator()
                    info == null -> Text(
                        text = state.connectionError
                            ?: stringResource(R.string.community_error_connection_changed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    else -> {
                        Text(
                            text = connectionStatusLabel(info.status),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        info.accountName?.let {
                            Text(
                                text = stringResource(R.string.community_account_name, it),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (info.savedAccount.isNotBlank()) {
                            Text(
                                text = stringResource(
                                    R.string.community_account_saved,
                                    info.savedAccount,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        info.lastError?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }

        if (state.connectionError != null && info != null) {
            Text(
                text = state.connectionError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        if (info != null && !info.configured) {
            Text(
                text = stringResource(R.string.community_not_configured),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (info != null) {
            if (info.passwordLoginSupported && !info.connected) {
                LoginCard(state = state, actions = actions)
            }
            if (info.connected) {
                SyncCard(state = state, info = info, actions = actions)
            }
            if (info.connected || info.passwordSaved) {
                OutlinedButton(
                    onClick = actions.disconnect,
                    enabled = !state.authBusy && info.connected,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.community_disconnect))
                }
            }
            if (info.passwordSaved || info.savedAccount.isNotBlank()) {
                TextButton(
                    onClick = actions.clearCredentials,
                    enabled = !state.authBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.community_clear_credentials))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun LoginCard(
    state: CommunityUiState,
    actions: CommunityActions,
) {
    var account by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            OutlinedTextField(
                value = account,
                onValueChange = { account = it },
                singleLine = true,
                label = { Text(stringResource(R.string.community_login_account)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                singleLine = true,
                label = { Text(stringResource(R.string.community_login_password)) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { actions.login(account, password) },
                enabled = !state.authBusy && account.isNotBlank() && password.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.community_login))
            }
        }
    }
}

@Composable
private fun SyncCard(
    state: CommunityUiState,
    info: CommunityConnectionInfo,
    actions: CommunityActions,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.community_sync),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(R.string.community_sync_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = info.syncEnabled,
                    onCheckedChange = actions.setSync,
                    enabled = info.messagesAvailable && !state.authBusy,
                )
            }
            if (!info.messagesAvailable) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.community_messages_unavailable),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun connectionStatusLabel(status: String): String = stringResource(
    when (status) {
        "not_configured" -> R.string.community_status_not_configured
        "connected" -> R.string.community_status_connected
        "expired" -> R.string.community_status_expired
        "authorizing" -> R.string.community_status_authorizing
        else -> R.string.community_status_disconnected
    },
)

@Composable
private fun articleTypeLabel(post: JsonObject): String {
    val serverLabel = post.str("article_type_label")
    if (serverLabel.isNotBlank()) return serverLabel
    return stringResource(
        when (post.str("article_type")) {
            "question" -> R.string.community_type_question
            "article" -> R.string.community_type_article
            "work_share" -> R.string.community_type_work_share
            "app_case" -> R.string.community_type_app_case
            "beginner_tutorial" -> R.string.community_type_beginner_tutorial
            "discussion" -> R.string.community_type_discussion
            "official_announcement" -> R.string.community_type_official_announcement
            else -> R.string.community_type_all
        },
    )
}

private fun JsonObject.str(key: String): String =
    this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

private fun JsonObject.int(key: String): Int =
    this[key]?.jsonPrimitive?.intOrNull ?: 0

private fun JsonObject.bool(key: String): Boolean =
    this[key]?.jsonPrimitive?.booleanOrNull ?: false
