package io.qwenpaw.node.ui.workspace

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.chat.ChatUiState
import io.qwenpaw.node.ui.chat.ChatWorkspaceDir
import io.qwenpaw.node.ui.common.bottomBarInsets
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenStickyActionBar
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.theme.QwenIcons
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val MAX_PICKER_DIRS = 10

/** 智能体配置入口的全屏工作区页。 */
@Composable
fun WorkspacePickerAgentScreen(
    state: WorkspaceUiState,
    remoteStore: RemotePathPickerStore,
    onBack: () -> Unit,
    onLoad: () -> Unit,
    onSetDefault: (String) -> Unit,
    onReset: () -> Unit,
    onCreate: (String) -> Unit,
    onImport: (String) -> Unit,
    onUploadZip: (io.qwenpaw.node.data.remote.SafZipSource) -> Unit,
    onClone: (String) -> Unit,
    onDismissMessage: () -> Unit,
    onOpenRemote: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var createDraft by rememberSaveable { mutableStateOf("") }
    var importDraft by rememberSaveable { mutableStateOf("") }
    var cloneDraft by rememberSaveable { mutableStateOf("") }
    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val source = runCatching {
                io.qwenpaw.node.data.remote.SafZipSource.prepare(context, uri)
            }.getOrNull()
            if (source != null) onUploadZip(source)
        }
    }

    LaunchedEffect(Unit) { onLoad() }
    LaunchedEffect(remoteStore.result) {
        val result = remoteStore.consume() ?: return@LaunchedEffect
        if (result.isDir) onSetDefault(result.path)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.chat_workspace_title),
                subtitle = stringResource(R.string.workspace_subtitle),
                onBack = onBack,
            )
        },
        bottomBar = {
            QwenStickyActionBar(
                modifier = Modifier.windowInsetsPadding(bottomBarInsets()),
                primaryLabel = stringResource(R.string.workspace_project_reset),
                onPrimary = onReset,
                secondaryLabel = stringResource(R.string.chat_workspace_remote_pick),
                onSecondary = onOpenRemote,
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            ProjectDirsCard(state, onSetDefault)
            QwenCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = stringResource(R.string.chat_workspace_projects),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.projects.isEmpty()) {
                        Text(
                            text = stringResource(R.string.chat_workspace_projects_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 6.dp),
                        )
                    } else {
                        state.projects.forEach { element ->
                            val obj = element.jsonObject
                            val path = obj["path"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: path
                            ProjectRow(name, path) {
                                if (path.isNotBlank()) onSetDefault(path)
                            }
                        }
                    }
                }
            }
            QwenCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = stringResource(R.string.workspace_project_create_hint),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = createDraft,
                            onValueChange = { createDraft = it },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            enabled = createDraft.isNotBlank() && !state.projectBusy,
                            onClick = {
                                onCreate(createDraft)
                                createDraft = ""
                            },
                        ) { Text(stringResource(R.string.workspace_project_create_action)) }
                    }
                    Text(
                        text = stringResource(R.string.workspace_project_import_hint),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = importDraft,
                            onValueChange = { importDraft = it },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            enabled = importDraft.isNotBlank() && !state.projectBusy,
                            onClick = {
                                onImport(importDraft)
                                importDraft = ""
                            },
                        ) { Text(stringResource(R.string.workspace_project_import_action)) }
                    }
                    TextButton(
                        enabled = !state.projectBusy,
                        onClick = { zipLauncher.launch("application/zip") },
                    ) { Text(stringResource(R.string.workspace_project_upload_zip)) }
                    Text(
                        text = stringResource(R.string.workspace_project_upload_zip_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.workspace_project_clone_hint),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = cloneDraft,
                            onValueChange = { cloneDraft = it },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            enabled = cloneDraft.isNotBlank() && !state.projectCloning && !state.projectBusy,
                            onClick = { onClone(cloneDraft) },
                        ) {
                            Text(
                                stringResource(
                                    if (state.projectCloning) R.string.workspace_project_cloning
                                    else R.string.workspace_project_clone_action,
                                ),
                            )
                        }
                    }
                    state.projectCloneLog?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    state.projectError?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onDismissMessage),
                        )
                    }
                    state.projectNotice?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onDismissMessage),
                        )
                    }
                }
            }
        }
    }
}

/** 聊天入口的全屏工作区页。 */
@Composable
fun WorkspacePickerChatScreen(
    state: ChatUiState,
    remoteStore: RemotePathPickerStore,
    onBack: () -> Unit,
    onLoad: suspend () -> Unit,
    onEnsureDraft: () -> Unit,
    onDraftDirs: (List<ChatWorkspaceDir>) -> Unit,
    onDraftSync: (Boolean) -> Unit,
    onAddRemoteDir: (String) -> Unit,
    onApply: suspend (List<ChatWorkspaceDir>, Boolean) -> Boolean,
    onClear: suspend () -> Boolean,
    onApplied: () -> Unit,
    onOpenRemote: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var pathInput by rememberSaveable { mutableStateOf("") }
    val uiError = state.workspacePickerError
    val busy = state.workspacePickerBusy || state.workspacePickerLoading
    val draft = state.workspacePickerDraft

    LaunchedEffect(Unit) { onLoad() }
    LaunchedEffect(state.workspacePickerLoaded) {
        if (state.workspacePickerLoaded) onEnsureDraft()
    }
    LaunchedEffect(remoteStore.result) {
        val result = remoteStore.consume() ?: return@LaunchedEffect
        if (result.isDir) onAddRemoteDir(result.path)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.chat_workspace_title),
                subtitle = stringResource(R.string.workspace_subtitle_from_chat),
                onBack = onBack,
            )
        },
        bottomBar = {
            QwenStickyActionBar(
                modifier = Modifier.windowInsetsPadding(bottomBarInsets()),
                primaryLabel = stringResource(R.string.chat_workspace_apply),
                onPrimary = {
                    scope.launch {
                        if (onApply(draft, state.workspacePickerDraftSync)) onApplied()
                    }
                },
                primaryEnabled = !busy,
                secondaryLabel = stringResource(R.string.chat_workspace_reset),
                onSecondary = {
                    scope.launch {
                        if (onClear()) onApplied()
                    }
                },
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            if (!state.workspacePickerLoaded || state.workspacePickerLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp) }
            }
            QwenCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = pathInput,
                            onValueChange = { pathInput = it },
                            singleLine = true,
                            placeholder = {
                                Text(stringResource(R.string.chat_workspace_path_placeholder))
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        TextButton(
                            enabled = pathInput.isNotBlank() && draft.size < MAX_PICKER_DIRS,
                            onClick = {
                                onDraftDirs(draft + ChatWorkspaceDir(pathInput.trim()))
                                pathInput = ""
                            },
                        ) { Text(stringResource(R.string.chat_workspace_add)) }
                    }
                    TextButton(onClick = onOpenRemote, enabled = !busy) {
                        Text(stringResource(R.string.chat_workspace_remote_pick))
                    }
                    HorizontalDivider()
                    if (draft.isEmpty()) {
                        Text(
                            text = stringResource(R.string.chat_workspace_dirs_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                    draft.forEachIndexed { index, dir ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                QwenIcons.folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dir.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = dir.path,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                    enabled = !busy,
                                    onClick = {
                                        val list = draft.filterNot { it.path == dir.path }
                                            .toMutableList()
                                            .also { it.add(0, dir) }
                                        onDraftDirs(list)
                                    },
                                ) { Text(stringResource(R.string.chat_workspace_set_primary)) }
                            }
                            TextButton(
                                enabled = !busy,
                                onClick = { onDraftDirs(draft.filterNot { it.path == dir.path }) },
                            ) { Text(stringResource(R.string.action_remove)) }
                        }
                    }
                }
            }
            QwenCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = stringResource(R.string.chat_workspace_projects),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.workspaceProjects.isEmpty()) {
                        Text(
                            text = stringResource(R.string.chat_workspace_projects_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 6.dp),
                        )
                    } else {
                        state.workspaceProjects.forEach { project ->
                            ProjectRow(project.name, project.path) {
                                if (busy) return@ProjectRow
                                val list = listOf(ChatWorkspaceDir(project.path)) +
                                    draft.filterNot { it.path == project.path }
                                onDraftDirs(list)
                            }
                        }
                    }
                }
            }
            QwenCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !busy) {
                            onDraftSync(!state.workspacePickerDraftSync)
                        }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = state.workspacePickerDraftSync,
                        onCheckedChange = onDraftSync,
                        enabled = !busy,
                    )
                    Text(
                        text = stringResource(R.string.chat_workspace_sync_default),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            uiError?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun ProjectDirsCard(state: WorkspaceUiState, onSetDefault: (String) -> Unit) {
    val dirs = state.projectDirs?.get("project_dirs")?.jsonArray
        ?.mapNotNull { element ->
            element.jsonObject["path"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        }.orEmpty()
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.workspace_project_current_title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (dirs.isEmpty()) {
                Text(
                    text = stringResource(R.string.workspace_project_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            } else {
                dirs.forEach { path ->
                    ProjectRow(path, path) { onSetDefault(path) }
                }
            }
            Text(
                text = stringResource(R.string.workspace_project_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun ProjectRow(name: String, path: String, onUse: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = if (path == name) Int.MAX_VALUE else 1,
                overflow = if (path == name) TextOverflow.Clip else TextOverflow.Ellipsis,
            )
            if (path != name) {
                Text(
                    text = path,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TextButton(onClick = onUse) {
            Text(stringResource(R.string.workspace_project_use))
        }
    }
}
