package io.qwenpaw.node.ui.workspace

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.BrowseDirsDto
import io.qwenpaw.node.ui.chat.ChatWorkspaceDir
import io.qwenpaw.node.ui.chat.ChatWorkspaceProject
import io.qwenpaw.node.ui.design.qwenSheetMaxHeight
import io.qwenpaw.node.ui.theme.QwenIcons
import kotlinx.coroutines.launch

/** 聊天文件页与工作区弹层之间的动作集合。 */
data class ChatWorkspaceUi(
    val hasChat: Boolean,
    val sessionDirs: List<ChatWorkspaceDir>,
    val agentDirs: List<ChatWorkspaceDir>,
    val pendingDirs: List<ChatWorkspaceDir>,
    val projects: List<ChatWorkspaceProject>,
    val loading: Boolean,
    val loaded: Boolean,
    val busy: Boolean,
    val error: String?,
    val onLoad: suspend () -> Unit,
    val onBrowse: suspend (String, Boolean) -> BrowseDirsDto?,
    val onApply: suspend (List<ChatWorkspaceDir>, Boolean) -> Boolean,
    val onClear: suspend () -> Boolean,
)

private const val MAX_SELECTABLE_DIRS = 10

/** 聊天入口的「智能体工作区」弹层。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatWorkspaceSheet(
    ui: ChatWorkspaceUi,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        ChatWorkspaceSheetContent(
            ui = ui,
            onDismiss = onDismiss,
            modifier = Modifier.qwenSheetMaxHeight(),
        )
    }
}

@Composable
fun ChatWorkspaceSheetContent(
    ui: ChatWorkspaceUi,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(ui.sessionDirs.ifEmpty { ui.pendingDirs }) }
    var initialized by remember { mutableStateOf(false) }
    var syncToAgent by remember { mutableStateOf(false) }
    var pathInput by remember { mutableStateOf("") }
    var browse by remember { mutableStateOf<BrowseDirsDto?>(null) }
    var browseLoading by remember { mutableStateOf(false) }
    var browseFailed by remember { mutableStateOf(false) }
    var showHidden by remember { mutableStateOf(true) }

    fun loadBrowse(path: String) {
        browseLoading = true
        browseFailed = false
        scope.launch {
            val result = ui.onBrowse(path, showHidden)
            browseLoading = false
            if (result == null) browseFailed = true else browse = result
        }
    }

    fun upsert(path: String, label: String? = null, primary: Boolean = false) {
        val clean = path.trim()
        if (clean.isBlank()) return
        val next = draft.filterNot { it.path == clean }.toMutableList()
        val entry = ChatWorkspaceDir(clean, label)
        if (primary) next.add(0, entry) else next.add(entry)
        draft = next.take(MAX_SELECTABLE_DIRS)
    }

    LaunchedEffect(Unit) { ui.onLoad() }
    LaunchedEffect(ui.loaded, ui.sessionDirs, ui.agentDirs, ui.pendingDirs) {
        if (ui.loaded && !initialized) {
            draft = ui.sessionDirs.ifEmpty {
                ui.pendingDirs.ifEmpty { ui.agentDirs }
            }
            initialized = true
            val start = draft.firstOrNull()?.path
                ?: ui.agentDirs.firstOrNull()?.path
                ?: "~"
            browse = BrowseDirsDto(current = start)
            loadBrowse(start)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = QwenIcons.folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.chat_workspace_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.chat_workspace_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = QwenIcons.close,
                    contentDescription = stringResource(R.string.action_close),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = pathInput,
                onValueChange = { pathInput = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.chat_workspace_path_placeholder)) },
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            TextButton(
                enabled = pathInput.isNotBlank() && draft.size < MAX_SELECTABLE_DIRS,
                onClick = {
                    upsert(pathInput)
                    pathInput = ""
                },
            ) {
                Text(stringResource(R.string.chat_workspace_add))
            }
        }

        if (!ui.hasChat) {
            Text(
                text = stringResource(R.string.chat_workspace_pending_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 220.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            if (draft.isEmpty()) {
                Text(
                    text = stringResource(R.string.chat_workspace_dirs_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            draft.forEachIndexed { index, dir ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .padding(start = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = QwenIcons.folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = dir.name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = dir.path,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (index == 0) {
                        Text(
                            text = stringResource(R.string.chat_workspace_primary),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    } else {
                        TextButton(
                            enabled = !ui.busy,
                            onClick = {
                                draft = draft.filterNot { it.path == dir.path }
                                    .toMutableList()
                                    .also { it.add(0, dir) }
                            },
                        ) {
                            Text(stringResource(R.string.chat_workspace_set_primary))
                        }
                    }
                    IconButton(
                        enabled = !ui.busy,
                        onClick = {
                            draft = draft.filterNot { it.path == dir.path }
                        },
                    ) {
                        Icon(
                            imageVector = QwenIcons.close,
                            contentDescription = stringResource(R.string.action_remove),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        SectionHeader(
            title = stringResource(R.string.chat_workspace_projects),
            tail = ui.projects.size.toString(),
        )
        if (ui.projects.isEmpty()) {
            Text(
                text = stringResource(R.string.chat_workspace_projects_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                ui.projects.forEach { project ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !ui.busy) { upsert(project.path, primary = true) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = QwenIcons.folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = project.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = project.path,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = stringResource(R.string.chat_workspace_use_project),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider()
        SectionHeader(title = stringResource(R.string.chat_workspace_browse))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = browse?.current ?: "~",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                enabled = !browseLoading && browse?.parent != null,
                onClick = { browse?.parent?.let(::loadBrowse) },
            ) {
                Icon(QwenIcons.arrowUp, contentDescription = stringResource(R.string.chatdir_parent))
            }
            IconButton(
                enabled = !browseLoading,
                onClick = { loadBrowse(browse?.current ?: "~") },
            ) {
                Icon(QwenIcons.refresh, contentDescription = stringResource(R.string.action_refresh))
            }
            IconButton(
                enabled = !browseLoading,
                onClick = {
                    showHidden = !showHidden
                    loadBrowse(browse?.current ?: "~")
                },
            ) {
                Icon(
                    imageVector = if (showHidden) QwenIcons.eye else QwenIcons.eyeOff,
                    contentDescription = stringResource(R.string.chat_workspace_toggle_hidden),
                    tint = if (showHidden) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp),
        ) {
            when {
                browseLoading -> CircularProgressIndicator(
                    modifier = Modifier
                        .size(22.dp)
                        .align(Alignment.Center),
                    strokeWidth = 2.dp,
                )

                browseFailed -> Text(
                    text = stringResource(R.string.chatdir_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.align(Alignment.Center),
                )

                browse?.dirs.isNullOrEmpty() -> Text(
                    text = stringResource(R.string.chatdir_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )

                else -> LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(browse?.dirs.orEmpty(), key = { it.path }) { dir ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { loadBrowse(dir.path) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = QwenIcons.folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = dir.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        browse?.current?.takeIf { it.isNotBlank() }?.let { current ->
            TextButton(
                enabled = !browseLoading && draft.size < MAX_SELECTABLE_DIRS,
                onClick = { upsert(current) },
            ) {
                Text(stringResource(R.string.chat_workspace_use_current))
            }
        }

        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !ui.busy) { syncToAgent = !syncToAgent }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = syncToAgent,
                onCheckedChange = { syncToAgent = it },
                enabled = !ui.busy,
            )
            Text(
                text = stringResource(R.string.chat_workspace_sync_default),
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        ui.error?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(vertical = 6.dp),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(
                enabled = !ui.busy,
                onClick = {
                    scope.launch {
                        if (ui.onClear()) onDismiss()
                    }
                },
            ) {
                Text(stringResource(R.string.chat_workspace_reset))
            }
            Button(
                enabled = !ui.busy && !ui.loading && draft.size <= MAX_SELECTABLE_DIRS,
                onClick = {
                    scope.launch {
                        if (ui.onApply(draft, syncToAgent)) onDismiss()
                    }
                },
            ) {
                Text(stringResource(R.string.chat_workspace_apply))
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, tail: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        tail?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .padding(start = 6.dp)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
            )
        }
    }
}
