package io.qwenpaw.node.ui.workspace

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.BrowseDirDto
import io.qwenpaw.node.data.model.BrowseDirsDto
import io.qwenpaw.node.data.model.WorkspaceEntryDto
import io.qwenpaw.node.data.model.WorkspaceTreeDto
import io.qwenpaw.node.data.remote.WorkspaceRequestScope
import io.qwenpaw.node.ui.common.bottomBarInsets
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSegment
import io.qwenpaw.node.ui.design.QwenStickyActionBar
import io.qwenpaw.node.ui.design.QwenTabs
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.theme.QwenIcons
import kotlinx.coroutines.launch

/**
 * 远端文件/目录选择页。
 *
 * 目录可沿服务端绝对路径浏览；文件只列当前工作区根（root=project/workspace）下的条目，
 * 服务端没有任意绝对路径的文件列表接口。
 */
@Composable
fun RemotePathPickerScreen(
    request: RemotePathRequest?,
    onBack: () -> Unit,
    onBrowseDir: suspend (String, Boolean) -> BrowseDirsDto?,
    onLoadTree: suspend (String, String?, WorkspaceRequestScope?) -> WorkspaceTreeDto?,
    onPicked: (RemotePathResult) -> Unit,
) {
    val allowFile = request?.allowFile == true
    val allowDir = request?.allowDir != false
    var tab by rememberSaveable(request) {
        mutableStateOf(if (!allowDir && allowFile) 1 else 0)
    }

    var current by rememberSaveable(request) { mutableStateOf(request?.initialPath.orEmpty()) }
    var parent by remember { mutableStateOf<String?>(null) }
    var dirs by remember { mutableStateOf<List<BrowseDirDto>>(emptyList()) }
    var dirLoading by remember { mutableStateOf(false) }
    var dirFailed by remember { mutableStateOf(false) }
    var showHidden by rememberSaveable { mutableStateOf(true) }
    var pathInput by rememberSaveable(request) { mutableStateOf(request?.initialPath.orEmpty()) }

    var relative by rememberSaveable(request) { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<WorkspaceEntryDto>>(emptyList()) }
    var treeLoading by remember { mutableStateOf(false) }
    var treeFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun loadDirs(path: String) {
        dirLoading = true
        dirFailed = false
        scope.launch {
            val result = onBrowseDir(path, showHidden)
            dirLoading = false
            if (result == null) {
                dirFailed = true
            } else {
                current = result.current
                parent = result.parent
                dirs = result.dirs
                pathInput = result.current
            }
        }
    }

    fun loadTree(path: String) {
        treeLoading = true
        treeFailed = false
        scope.launch {
            val result = onLoadTree(request?.root ?: "project", path, request?.scope)
            treeLoading = false
            if (result == null) {
                treeFailed = true
            } else {
                relative = path
                entries = result.entries
            }
        }
    }

    LaunchedEffect(request) {
        val req = request ?: return@LaunchedEffect
        if (req.allowDir) loadDirs(req.initialPath?.takeIf { it.isNotBlank() } ?: "~")
        if (req.allowFile) loadTree("")
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = stringResource(
                    if (allowFile) R.string.remote_picker_title_files
                    else R.string.remote_picker_title_dirs,
                ),
                subtitle = stringResource(
                    if (allowFile) R.string.remote_picker_subtitle
                    else R.string.remote_picker_subtitle_dirs,
                ),
                onBack = onBack,
            )
        },
        bottomBar = {
            val canPickDir = allowDir && !current.isBlank() &&
                (if (tab == 1) !treeLoading else !dirLoading)
            val canPickFile = false
            if (canPickDir || canPickFile) {
                QwenStickyActionBar(
                    modifier = Modifier.windowInsetsPadding(bottomBarInsets()),
                    primaryLabel = stringResource(
                        if (tab == 1) R.string.remote_picker_use_current else R.string.remote_picker_use_dir,
                    ),
                    onPrimary = {
                        val path = if (tab == 1) {
                            joinAbsolute(request?.rootAbsolutePath.orEmpty(), relative)
                        } else {
                            current
                        }
                        onPicked(RemotePathResult(path, isDir = true))
                    },
                    primaryEnabled = !dirLoading && !treeLoading,
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (allowFile && allowDir) {
                QwenTabs(
                    segments = listOf(
                        QwenSegment("dirs", stringResource(R.string.remote_picker_tab_dirs)),
                        QwenSegment("files", stringResource(R.string.remote_picker_tab_files)),
                    ),
                    selected = if (tab == 0) "dirs" else "files",
                    onSelect = { tab = if (it == "files") 1 else 0 },
                )
                Spacer(Modifier.height(8.dp))
            }

            if (tab == 0) {
                DirectoryPane(
                    current = current,
                    parent = parent,
                    dirs = dirs,
                    loading = dirLoading,
                    failed = dirFailed,
                    showHidden = showHidden,
                    pathInput = pathInput,
                    onPathInput = { pathInput = it },
                    onGo = { loadDirs(pathInput.ifBlank { "~" }) },
                    onUp = { parent?.let(::loadDirs) },
                    onRefresh = { loadDirs(current.ifBlank { "~" }) },
                    onToggleHidden = {
                        showHidden = !showHidden
                        loadDirs(current.ifBlank { "~" })
                    },
                    onEnter = ::loadDirs,
                )
            } else {
                FilePane(
                    rootPath = request?.rootAbsolutePath.orEmpty(),
                    relative = relative,
                    entries = entries,
                    loading = treeLoading,
                    failed = treeFailed,
                    onUp = {
                        val up = relative.substringBeforeLast('/', "")
                        loadTree(up)
                    },
                    onRefresh = { loadTree(relative) },
                    onEnter = { entry ->
                        if (entry.kind == "directory") {
                            loadTree(entry.path)
                        } else {
                            val absolute = joinAbsolute(request?.rootAbsolutePath.orEmpty(), entry.path)
                            onPicked(RemotePathResult(absolute, isDir = false))
                        }
                    },
                )
            }
            Spacer(Modifier.height(72.dp))
        }
    }
}

@Composable
private fun DirectoryPane(
    current: String,
    parent: String?,
    dirs: List<BrowseDirDto>,
    loading: Boolean,
    failed: Boolean,
    showHidden: Boolean,
    pathInput: String,
    onPathInput: (String) -> Unit,
    onGo: () -> Unit,
    onUp: () -> Unit,
    onRefresh: () -> Unit,
    onToggleHidden: () -> Unit,
    onEnter: (String) -> Unit,
) {
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = current.ifBlank { "~" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = pathInput,
                    onValueChange = onPathInput,
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.remote_picker_path_placeholder)) },
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onGo) { Text(stringResource(R.string.remote_picker_go)) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.remote_picker_browse),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                IconButton(enabled = !loading && parent != null, onClick = onUp) {
                    Icon(QwenIcons.arrowUp, contentDescription = stringResource(R.string.chatdir_parent))
                }
                IconButton(enabled = !loading, onClick = onRefresh) {
                    Icon(QwenIcons.refresh, contentDescription = stringResource(R.string.action_refresh))
                }
                IconButton(enabled = !loading, onClick = onToggleHidden) {
                    Icon(
                        imageVector = if (showHidden) QwenIcons.eye else QwenIcons.eyeOff,
                        contentDescription = stringResource(R.string.chat_workspace_toggle_hidden),
                        tint = if (showHidden) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 220.dp, max = 420.dp),
            ) {
                when {
                    loading -> CircularProgressIndicator(
                        modifier = Modifier
                            .size(22.dp)
                            .align(Alignment.Center),
                        strokeWidth = 2.dp,
                    )

                    failed -> Text(
                        text = stringResource(R.string.chatdir_error),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.Center),
                    )

                    dirs.isEmpty() -> Text(
                        text = stringResource(R.string.chatdir_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center),
                    )

                    else -> LazyColumn(modifier = Modifier.fillMaxWidth()) {
                        items(dirs, key = { it.path }) { dir ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onEnter(dir.path) }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    QwenIcons.folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp),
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
        }
    }
}

@Composable
private fun FilePane(
    rootPath: String,
    relative: String,
    entries: List<WorkspaceEntryDto>,
    loading: Boolean,
    failed: Boolean,
    onUp: () -> Unit,
    onRefresh: () -> Unit,
    onEnter: (WorkspaceEntryDto) -> Unit,
) {
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = joinAbsolute(rootPath, relative),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.remote_picker_file_scope_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.remote_picker_browse),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                IconButton(enabled = !loading && relative.isNotBlank(), onClick = onUp) {
                    Icon(QwenIcons.arrowUp, contentDescription = stringResource(R.string.chatdir_parent))
                }
                IconButton(enabled = !loading, onClick = onRefresh) {
                    Icon(QwenIcons.refresh, contentDescription = stringResource(R.string.action_refresh))
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 220.dp, max = 420.dp),
            ) {
                when {
                    loading -> CircularProgressIndicator(
                        modifier = Modifier
                            .size(22.dp)
                            .align(Alignment.Center),
                        strokeWidth = 2.dp,
                    )

                    failed -> Text(
                        text = stringResource(R.string.chatdir_error),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.Center),
                    )

                    entries.isEmpty() -> Text(
                        text = stringResource(R.string.workspace_empty_directory),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center),
                    )

                    else -> LazyColumn(modifier = Modifier.fillMaxWidth()) {
                        items(entries, key = { it.path }) { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onEnter(entry) }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (entry.kind == "directory") QwenIcons.folder
                                    else QwenIcons.fileText,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (entry.kind != "directory") {
                                    Text(
                                        text = stringResource(R.string.remote_picker_use_file),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun joinAbsolute(base: String, relative: String): String = when {
    base.isBlank() -> relative
    relative.isBlank() -> base
    else -> base.trimEnd('/') + "/" + relative.trimStart('/')
}
