package io.qwenpaw.node.ui.workspace

import android.graphics.Bitmap
import androidx.annotation.StringRes
import io.qwenpaw.node.R
import io.qwenpaw.node.data.NetworkMonitor
import io.qwenpaw.node.data.model.WorkspaceEntryDto
import io.qwenpaw.node.data.remote.ApiException
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.CursorPage
import io.qwenpaw.node.data.remote.DownloadClient
import io.qwenpaw.node.data.remote.ErrorText
import io.qwenpaw.node.data.remote.PageLoad
import io.qwenpaw.node.data.remote.PagedList
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.data.remote.UploadConflictException
import io.qwenpaw.node.data.remote.UploadConflictPolicy
import io.qwenpaw.node.data.remote.WorkspaceRequestScope
import io.qwenpaw.node.ui.i18n.Texts
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStream

/** 工作区的三个根。`param` 直接作为 `root` 查询参数。 */
enum class WorkspaceRoot(val param: String, @StringRes val titleRes: Int) {
    WORKSPACE("workspace", R.string.workspace_root_workspace),
    PROJECT("project", R.string.workspace_root_project),
    MEMORY("memory", R.string.workspace_root_memory),
    PROFILE("workspace", R.string.workspace_root_profile),
    DAILY("daily", R.string.workspace_root_daily),
    DIGEST("digest", R.string.workspace_root_digest),
    TAGS("tags", R.string.workspace_root_tags),
    ;

    /** 只读来源：不参与目录树、上传、下载与编辑。 */
    val isReadOnlyList: Boolean
        get() = this == PROFILE || this == DAILY || this == DIGEST || this == TAGS
}

/** 列表项。`previewKind` 来自服务端，取值为 `directory` / `text` / `binary` / `image`。 */
data class WorkspaceEntry(
    val name: String,
    val path: String,
    val isDir: Boolean,
    val previewKind: String,
    val size: Long?,
    val modifiedAt: String?,
)

sealed interface WorkspacePreview {
    val title: String

    /** 文本预览。`eof=false` 时界面显示「继续加载」。 */
    data class Text(
        override val title: String,
        val content: String = "",
        val nextOffset: Long = 0,
        val eof: Boolean = false,
        val truncated: Boolean = false,
        val etag: String? = null,
        val loading: Boolean = true,
        val loadingMore: Boolean = false,
        val error: String? = null,
    ) : WorkspacePreview

    /** 图片预览。解码失败时 [bitmap] 为 null 并带 [error]。 */
    data class Image(
        override val title: String,
        val bitmap: Bitmap? = null,
        val loading: Boolean = true,
        val error: String? = null,
    ) : WorkspacePreview

    /** 服务端判定为 `binary` 或其他未知类型，只提供下载。 */
    data class Unsupported(
        override val title: String,
        val size: Long?,
    ) : WorkspacePreview
}

/** 目录枚举出的单个文件。[relative] 是相对下载起点的路径，用于在 SAF 目标里重建层级。 */
data class DirectoryFile(val path: String, val relative: String, val size: Long?)

/** 用户确认下载前展示的计划。 */
sealed interface DownloadPlan {
    val title: String
    val subtitle: String
    val warning: String?

    data class Single(
        val entry: WorkspaceEntry,
        override val warning: String?,
    ) : DownloadPlan {
        override val title: String get() = entry.name
        override val subtitle: String
            get() = entry.size?.let {
                Texts.get(R.string.workspace_download_single_size, DownloadPolicy.formatBytes(it))
            } ?: Texts.get(R.string.workspace_download_single_unknown)
    }

    data class Directory(
        val basePath: String,
        val files: List<DirectoryFile>,
        val totalBytes: Long?,
        override val warning: String?,
    ) : DownloadPlan {
        override val title: String get() = Texts.get(R.string.workspace_download_directory_title)
        override val subtitle: String
            get() = if (totalBytes != null) {
                Texts.quantity(
                    R.plurals.workspace_download_directory_count_total,
                    files.size,
                    files.size,
                    DownloadPolicy.formatBytes(totalBytes),
                )
            } else {
                Texts.quantity(
                    R.plurals.workspace_download_directory_count,
                    files.size,
                    files.size,
                )
            }
    }
}

enum class DownloadPhase { RUNNING, DONE, CANCELLED, FAILED }

/** 下载进度。`total` 为 null 表示服务端没给长度，进度条改为不确定态。 */
data class DownloadState(
    val title: String,
    val fileIndex: Int = 1,
    val fileCount: Int = 1,
    val read: Long = 0,
    val total: Long? = null,
    val phase: DownloadPhase = DownloadPhase.RUNNING,
    val message: String? = null,
)

/** 可编辑文本的体积上限（字符数）。超过这个量输入框会明显卡顿，改在服务端编辑。 */
internal const val EDIT_MAX_CHARS = 2 * 1024 * 1024

data class WorkspaceUiState(
    val root: WorkspaceRoot = WorkspaceRoot.WORKSPACE,
    /** 聊天入口：工作区页签按会话项目目录解析（root=project）。 */
    val fromChat: Boolean = false,
    val scopeChatId: String? = null,
    val scopeSessionDir: String? = null,
    /** 导航卡展示的绝对路径与名称。 */
    val scopePath: String = "",
    val scopeName: String = "",
    val path: String = "",
    val entries: List<WorkspaceEntry> = emptyList(),
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val preview: WorkspacePreview? = null,
    val plan: DownloadPlan? = null,
    val preparing: Boolean = false,
    val download: DownloadState? = null,
    val edit: EditState? = null,
    val upload: UploadState? = null,
    val uploadLimitMb: Long? = null,
    /** 项目目录管理的快照；null 表示还没读过。 */
    val projectDirs: kotlinx.serialization.json.JsonObject? = null,
    val projects: kotlinx.serialization.json.JsonArray =
        kotlinx.serialization.json.JsonArray(emptyList()),
    val projectBusy: Boolean = false,
    val projectNotice: String? = null,
    val projectError: String? = null,
    val projectCloning: Boolean = false,
    val projectCloneLog: String? = null,
    /** 记忆运行时与后端状态；null 表示还没读过。 */
    val memoryStatus: kotlinx.serialization.json.JsonObject? = null,
    val memoryRuntime: kotlinx.serialization.json.JsonObject? = null,
    val memoryBackends: kotlinx.serialization.json.JsonArray =
        kotlinx.serialization.json.JsonArray(emptyList()),
    val memoryStatusBusy: Boolean = false,
    val memoryStatusError: String? = null,
    val embeddingTestResult: String? = null,
    val memoryTags: kotlinx.serialization.json.JsonObject? = null,
    val memoryTagFiles: kotlinx.serialization.json.JsonObject? = null,
    val memoryGraph: kotlinx.serialization.json.JsonObject? = null,
    val memoryNotice: String? = null,
    val promptFiles: Set<String> = emptySet(),
    val sourceTags: List<Pair<String, Int>> = emptyList(),
) {
    /** 记忆根是平铺的 Markdown 列表，没有子目录，也没有下载。 */
    val canDownloadDirectory: Boolean
        get() = root != WorkspaceRoot.MEMORY && !root.isReadOnlyList && preview == null &&
            download?.phase != DownloadPhase.RUNNING &&
            upload?.phase != UploadPhase.RUNNING &&
            upload?.phase != UploadPhase.WAITING_CONFLICT

    /**
     * 只有完整读过一遍的文本文件才能编辑。
     *
     * 服务端没有「按区间写入」，保存的是整篇内容；`eof=false` 时本地只有前几块，
     * 写回去会把文件截断。普通工作区还要 `etag` 做乐观锁；记忆根没有 etag，
     * 走独立的写入端点，保存即覆盖。
     */
    val canEdit: Boolean
        get() {
            val text = preview as? WorkspacePreview.Text ?: return false
            val memory = root == WorkspaceRoot.MEMORY
            return text.eof && text.content.length <= EDIT_MAX_CHARS &&
                (memory || text.etag != null)
        }

    /** 上传只在列表页可用；记忆根没有整文件上传，编辑走记忆写入端点。 */
    val canUpload: Boolean        get() = root != WorkspaceRoot.MEMORY && !root.isReadOnlyList && preview == null && !preparing &&
            download?.phase != DownloadPhase.RUNNING &&
            upload?.phase != UploadPhase.RUNNING &&
            upload?.phase != UploadPhase.WAITING_CONFLICT

    /** 作用域变化时用来重启目录监听与重新加载。 */
    val scopeKey: String
        get() = if (!fromChat) {
            "agent"
        } else {
            "chat:${scopeChatId.orEmpty()}:${scopeSessionDir.orEmpty()}"
        }

    /** 编辑入口不可用时的原因，供界面显示。 */
    val editBlockedReason: String?
        get() {
            val text = preview as? WorkspacePreview.Text ?: return null
            return when {
                !text.eof -> Texts.get(R.string.workspace_edit_blocked_incomplete)
                root != WorkspaceRoot.MEMORY && text.etag == null ->
                    Texts.get(R.string.workspace_edit_blocked_no_version)
                text.content.length > EDIT_MAX_CHARS ->
                    Texts.get(R.string.workspace_edit_blocked_too_large)
                else -> null
            }
        }
}

/** 编辑态。`savedText` 是服务端已确认的版本，`dirty = draft != savedText`。 */
data class EditState(
    val title: String,
    val rootParam: String,
    val path: String,
    val draft: String,
    val savedText: String,
    val etag: String,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val conflict: Boolean = false,
    val error: String? = null,
) {
    val dirty: Boolean get() = draft != savedText
}

enum class UploadPhase { RUNNING, WAITING_CONFLICT, DONE, CANCELLED, FAILED }

/** 上传进度。`index` / `count` 是当前批次内的序号，冲突重试时只数重试的文件。 */
data class UploadState(
    val index: Int = 0,
    val count: Int = 0,
    val name: String = "",
    val phase: UploadPhase = UploadPhase.RUNNING,
    val succeeded: Int = 0,
    val failed: Int = 0,
    val skipped: Int = 0,
    val conflicts: List<String> = emptyList(),
    val message: String? = null,
)

/** 已落到 `cacheDir` 的上传源。界面负责生成，ViewModel 负责上传与删除。 */
data class StagedUpload(val name: String, val file: java.io.File)

/** 单文件落盘入口。由界面用 SAF 实现，ViewModel 不碰 `Context` 与 `Uri`。 */
interface DownloadSink {
    /** 返回 null 表示所选位置不可写。 */
    suspend fun open(): OutputStream?

    /** 取消或失败时删除半成品。 */
    suspend fun discard()
}

/** 目录落盘入口。 */
interface DirectorySink {
    /** 按相对路径创建文件并返回输出流；返回 null 表示该文件无法创建。 */
    suspend fun openFile(relativePath: String): OutputStream?

    /** 取消或失败时删除半成品。 */
    suspend fun discardFile(relativePath: String)
}

/**
 * 工作区文件浏览与下载。
 *
 * 设计取舍：
 * - 预览类型以服务端的 `preview_kind` 为准。实测 `history.db` 的 `file-content`
 *   会返回带 NUL 的字符串，按扩展名猜会把数据库当文本渲染。
 * - 文本按 `next_offset` 续读，不自己加 `limit`：服务端会把偏移落到 UTF-8 边界，
 *   返回长度可能略大于请求值。
 * - 下载目标由界面注入 [DownloadSink] / [DirectorySink]，ViewModel 只负责编排、
 *   进度与取消，因此这些逻辑可以在 JVM 单测里用内存流覆盖。
 */
class WorkspaceViewModel(
    private val api: QwenPawApi,
    private val connection: () -> Connection?,
    private val downloadClient: DownloadClient,
    private val network: NetworkMonitor? = null,
    private val decodeImage: (ByteArray) -> Bitmap? = ::decodeWorkspaceImage,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(WorkspaceUiState())
    val state: StateFlow<WorkspaceUiState> = _state.asStateFlow()

    private var paged: PagedList<WorkspaceEntry>? = null
    private var generation = 0
    private var previewJob: Job? = null
    private var downloadJob: Job? = null
    private var editJob: Job? = null
    private var uploadJob: Job? = null
    private var limitJob: Job? = null
    private var watchJob: Job? = null
    private var watchRoot: String? = null
    private var scopeMetaJob: Job? = null

    /** 冲突挂起时等待用户决定的文件；重试时只发这些。 */
    private var pendingConflicts: List<StagedUpload> = emptyList()

    /** 当前上传的目标目录，与浏览位置解耦：用户中途换目录不改变目标。 */
    private var uploadTarget: Pair<WorkspaceRoot, String>? = null

    /** 本轮上传涉及的临时文件，用于取消与清理。 */
    private var uploadStaged: List<StagedUpload> = emptyList()

    /** 首次进入时自动加载；已经加载过就不重复请求。 */
    fun ensureLoaded() {
        ensureUploadLimit()
        if (_state.value.loaded || _state.value.loading) return
        refresh()
    }

    /** 智能体配置入口：工作区根使用 `root=workspace`。 */
    fun enterAgentScope() {
        enterScope(fromChat = false, chatId = null, sessionDir = null)
    }

    /** 聊天入口：工作区根使用 `root=project`，并带会话作用域。 */
    fun enterChatScope(chatId: String?, sessionDir: String?, force: Boolean = false) {
        enterScope(fromChat = true, chatId = chatId, sessionDir = sessionDir, force = force)
    }

    private fun enterScope(
        fromChat: Boolean,
        chatId: String?,
        sessionDir: String?,
        force: Boolean = false,
    ) {
        val nextKey = if (!fromChat) {
            "agent"
        } else {
            "chat:${chatId.orEmpty()}:${sessionDir.orEmpty()}"
        }
        if (!force && _state.value.scopeKey == nextKey && _state.value.loaded) return
        ensureUploadLimit()
        generation++
        paged = null
        previewJob?.cancel()
        downloadJob?.cancel()
        editJob?.cancel()
        uploadJob?.cancel()
        scopeMetaJob?.cancel()
        watchJob?.cancel()
        watchRoot = null
        _state.update {
            it.copy(
                fromChat = fromChat,
                scopeChatId = chatId,
                scopeSessionDir = sessionDir,
                scopePath = sessionDir.orEmpty(),
                scopeName = sessionDir.orEmpty().substringAfterLast('/'),
                root = WorkspaceRoot.WORKSPACE,
                path = "",
                entries = emptyList(),
                loading = false,
                loadingMore = false,
                loaded = false,
                hasMore = true,
                error = null,
                preview = null,
                plan = null,
                preparing = false,
                download = null,
                edit = null,
                upload = null,
                sourceTags = emptyList(),
            )
        }
        refresh()
        loadScopeMeta()
    }

    private fun loadScopeMeta() {
        val conn = connection() ?: return
        val chatId = _state.value.scopeChatId
        val pending = _state.value.scopeSessionDir
        scopeMetaJob?.cancel()
        scopeMetaJob = scope.launch {
            val path = when {
                !pending.isNullOrBlank() -> pending
                _state.value.fromChat && !chatId.isNullOrBlank() -> {
                    val session = withContext(Dispatchers.IO) {
                        runCatching { api.chatProjectDirs(conn, chatId) }.getOrNull()
                    }
                    val sessionPath = if (
                        session?.get("source")?.jsonPrimitive?.contentOrNull == "session"
                    ) {
                        (session["project_dirs"] as? kotlinx.serialization.json.JsonArray)
                            ?.firstOrNull()
                            ?.jsonObject
                            ?.get("path")
                            ?.jsonPrimitive
                            ?.contentOrNull
                    } else {
                        null
                    }
                    sessionPath ?: projectDirectoryPath(conn)
                }
                else -> workspaceDirectoryPath(conn)
            }
            if (path.isNullOrBlank()) return@launch
            _state.update {
                it.copy(
                    scopePath = path,
                    scopeName = path.substringAfterLast('/').ifBlank { path },
                )
            }
        }
    }

    private suspend fun projectDirectoryPath(conn: Connection): String? {
        val dir = withContext(Dispatchers.IO) {
            runCatching { api.projectDirectory(conn) }.getOrNull()
        } ?: return null
        return dir.path.takeIf { it.isNotBlank() } ?: dir.workspaceDir
    }

    private suspend fun workspaceDirectoryPath(conn: Connection): String? {
        val dir = withContext(Dispatchers.IO) {
            runCatching { api.projectDirectory(conn) }.getOrNull()
        } ?: return null
        return dir.workspaceDir?.takeIf { it.isNotBlank() } ?: dir.path
    }

    private fun rootParam(root: WorkspaceRoot): String =
        if (_state.value.fromChat && root == WorkspaceRoot.WORKSPACE) "project" else root.param

    private fun fileScope(root: WorkspaceRoot): WorkspaceRequestScope? {
        if (!_state.value.fromChat) return null
        if (root != WorkspaceRoot.WORKSPACE && root != WorkspaceRoot.PROJECT) return null
        return WorkspaceRequestScope(
            chatId = _state.value.scopeChatId,
            sessionDir = _state.value.scopeSessionDir,
        ).takeIf { it.active }
    }

    /**
     * 取一次服务端的上传上限。
     *
     * 值可能从 null 变成具体数字，因此每次进入页面都重新取；失败时保持 null
     * （不拦截上传），错误也不打扰用户——上限只是提示性护栏。
     */
    /** 读取二进制文件原始字节，供系统应用打开；失败返回 null。 */
    suspend fun binaryFile(entry: WorkspaceEntry): ByteArray? {
        val conn = connection() ?: return null
        return runCatching {
            withContext(Dispatchers.IO) {
                api.workspaceBinaryFile(conn, entry.path, fileScope(_state.value.root))
            }
        }.getOrNull()
    }

    private fun ensureUploadLimit() {
        if (limitJob?.isActive == true) return
        val conn = connection() ?: return
        limitJob = scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.workspaceUploadLimit(conn) } }
                .onSuccess { limit -> _state.update { it.copy(uploadLimitMb = limit) } }
        }
    }

    // ---------------- 项目目录管理 ----------------

    fun loadProjectAdmin() {
        val conn = connection() ?: return
        _state.update { it.copy(projectBusy = true, projectError = null, projectNotice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.projectDirs(conn) to api.listProjects(conn)
                }
            }.onSuccess { (dirs, list) ->
                _state.update {
                    it.copy(projectDirs = dirs, projects = list, projectBusy = false)
                }
            }.onFailure { e ->
                _state.update { it.copy(projectBusy = false, projectError = workspaceError(e)) }
            }
        }
    }

    /** 把某个项目目录设为当前（智能体默认）。 */
    fun setDefaultProject(path: String) {
        val conn = connection() ?: return
        _state.update { it.copy(projectBusy = true, projectError = null, projectNotice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    api.setProjectDirs(conn, listOf(path to null))
                }
            }.onSuccess { dirs ->
                _state.update {
                    it.copy(
                        projectDirs = dirs,
                        projectBusy = false,
                        projectNotice = Texts.get(R.string.workspace_project_saved),
                    )
                }
                refresh()
            }.onFailure { e ->
                _state.update { it.copy(projectBusy = false, projectError = workspaceError(e)) }
            }
        }
    }

    /** 恢复工作区默认目录。 */
    fun resetProjectDirs() {
        val conn = connection() ?: return
        _state.update { it.copy(projectBusy = true, projectError = null, projectNotice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.resetProjectDirs(conn) }
            }.onSuccess { dirs ->
                _state.update {
                    it.copy(
                        projectDirs = dirs,
                        projectBusy = false,
                        projectNotice = Texts.get(R.string.workspace_project_reset_done),
                    )
                }
                refresh()
            }.onFailure { e ->
                _state.update { it.copy(projectBusy = false, projectError = workspaceError(e)) }
            }
        }
    }

    fun createProject(name: String) {
        val conn = connection() ?: return
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        _state.update { it.copy(projectBusy = true, projectError = null, projectNotice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.createProject(conn, trimmed) }
            }.onSuccess {
                _state.update {
                    it.copy(
                        projectBusy = false,
                        projectNotice = Texts.get(R.string.workspace_project_created),
                    )
                }
                loadProjectAdmin()
            }.onFailure { e ->
                _state.update { it.copy(projectBusy = false, projectError = workspaceError(e)) }
            }
        }
    }

    fun importLocalProject(path: String) {
        val conn = connection() ?: return
        val trimmed = path.trim()
        if (trimmed.isEmpty()) return
        _state.update { it.copy(projectBusy = true, projectError = null, projectNotice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.importLocalProject(conn, trimmed) }
            }.onSuccess {
                _state.update {
                    it.copy(
                        projectBusy = false,
                        projectNotice = Texts.get(R.string.workspace_project_imported),
                    )
                }
                loadProjectAdmin()
            }.onFailure { e ->
                _state.update { it.copy(projectBusy = false, projectError = workspaceError(e)) }
            }
        }
    }

    /** 上传 zip 到 coding_projects；目标目录名取压缩包文件名去掉 .zip。 */
    fun uploadProjectZip(source: io.qwenpaw.node.data.remote.SafZipSource) {        val conn = connection() ?: return
        val name = source.fileName.removeSuffix(".zip").removeSuffix(".ZIP").trim()
        if (name.isEmpty()) return
        _state.update { it.copy(projectBusy = true, projectError = null, projectNotice = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.uploadProjectZip(conn, name, source) }
            }.onSuccess {
                _state.update {
                    it.copy(
                        projectBusy = false,
                        projectNotice = Texts.get(R.string.workspace_project_uploaded),
                    )
                }
                loadProjectAdmin()
            }.onFailure { e ->
                _state.update { it.copy(projectBusy = false, projectError = workspaceError(e)) }
            }
            source.cleanup()
        }
    }

    /** 克隆公开仓库到 coding_projects；日志流式追加。 */
    fun cloneProject(url: String) {
        val conn = connection() ?: return
        val trimmed = url.trim()
        if (trimmed.isEmpty() || _state.value.projectCloning) return
        _state.update {
            it.copy(
                projectCloning = true,
                projectCloneLog = "",
                projectError = null,
                projectNotice = null,
            )
        }
        scope.launch {
            try {
                api.cloneProjectFrames(conn, trimmed).collect { frame ->
                    val obj = runCatching {
                        kotlinx.serialization.json.Json.parseToJsonElement(frame).jsonObject
                    }.getOrNull() ?: return@collect
                    when (obj["type"]?.jsonPrimitive?.contentOrNull) {
                        "log" -> {
                            val line = obj["line"]?.jsonPrimitive?.contentOrNull ?: return@collect
                            _state.update { current ->
                                current.copy(
                                    projectCloneLog = (
                                        (current.projectCloneLog ?: "") + line + "\n"
                                        ).takeLast(4000),
                                )
                            }
                        }

                        "done" -> {
                            val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            _state.update {
                                it.copy(
                                    projectCloning = false,
                                    projectNotice = Texts.get(
                                        R.string.workspace_project_cloned,
                                        name,
                                    ),
                                )
                            }
                            loadProjectAdmin()
                        }

                        "error" -> {
                            val detail = obj["detail"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            _state.update {
                                it.copy(
                                    projectCloning = false,
                                    projectError = Texts.get(
                                        R.string.workspace_project_clone_failed,
                                        detail,
                                    ),
                                )
                            }
                        }
                    }
                }
            } finally {
                _state.update { it.copy(projectCloning = false) }
            }
        }
    }

    fun dismissProjectMessage() {
        _state.update { it.copy(projectError = null, projectNotice = null) }
    }

    /** 订阅工作区文件变化；只在列表页自动刷新，预览与编辑时不打断用户。 */
    fun startWatching() {
        val conn = connection() ?: return
        val root = rootParam(_state.value.root)
        val requestScope = fileScope(_state.value.root)
        val key = "${_state.value.scopeKey}|$root"
        if (watchJob?.isActive == true && watchRoot == key) return
        watchJob?.cancel()
        watchRoot = key
        watchJob = scope.launch {
            api.workspaceWatchFrames(conn, root, requestScope).collect { frame ->
                if (!frame.contains("\"file_change\"")) return@collect
                if (_state.value.preview == null && _state.value.edit == null) {
                    kotlinx.coroutines.delay(600)
                    refresh()
                }
            }
        }
    }

    fun stopWatching() {
        watchJob?.cancel()
        watchJob = null
        watchRoot = null
    }

    /** 读取记忆运行时状态与后端列表；失败只影响这个面板。 */
    fun loadMemoryStatus() {
        val conn = connection() ?: return
        _state.update { it.copy(memoryStatusBusy = true, memoryStatusError = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    Triple(
                        api.memoryStatus(conn),
                        runCatching { api.memoryRuntimeStatus(conn) }.getOrNull(),
                        runCatching { api.memoryBackends(conn) }
                            .getOrDefault(kotlinx.serialization.json.JsonArray(emptyList())),
                    )
                }
            }.onSuccess { (status, runtime, backends) ->
                _state.update {
                    it.copy(
                        memoryStatus = status,
                        memoryRuntime = runtime,
                        memoryBackends = backends,
                        memoryStatusBusy = false,
                    )
                }
            }.onFailure { e ->
                _state.update {
                    it.copy(memoryStatusBusy = false, memoryStatusError = workspaceError(e))
                }
            }
        }
    }

    /** 用运行配置里的嵌入模型配置做一次真实请求。 */
    fun testMemoryEmbedding() {
        val conn = connection() ?: return
        _state.update {
            it.copy(memoryStatusBusy = true, memoryStatusError = null, embeddingTestResult = null)
        }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val running = api.runningConfig(conn)
                    val embedding = running["reme_light_memory_config"]
                        ?.let { it as? kotlinx.serialization.json.JsonObject }
                        ?.get("embedding_model_config")
                        ?.let { it as? kotlinx.serialization.json.JsonObject }
                        ?: error(Texts.get(R.string.workspace_memory_embedding_missing))
                    api.testEmbedding(conn, embedding)
                }
            }.onSuccess { result ->
                val message = result["message"]
                    ?.let { it as? kotlinx.serialization.json.JsonPrimitive }
                    ?.content
                    ?: result.toString()
                _state.update {
                    it.copy(memoryStatusBusy = false, embeddingTestResult = message)
                }
            }.onFailure { e ->
                _state.update {
                    it.copy(
                        memoryStatusBusy = false,
                        memoryStatusError = if (e is IllegalStateException) {
                            e.message
                        } else {
                            workspaceError(e)
                        },
                    )
                }
            }
        }
    }

    fun dismissMemoryStatusMessage() {
        _state.update { it.copy(memoryStatusError = null, embeddingTestResult = null, memoryNotice = null) }
    }

    /** 重建记忆索引；kind 为 all/bm25/embedding。 */
    fun reindexMemory(kind: String = "all") {
        val conn = connection() ?: return
        _state.update {
            it.copy(memoryStatusBusy = true, memoryStatusError = null, memoryNotice = null)
        }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.reindexMemory(conn, kind) }
            }.onSuccess {
                _state.update {
                    it.copy(
                        memoryStatusBusy = false,
                        memoryNotice = Texts.get(R.string.workspace_memory_reindex_done),
                    )
                }
                loadMemoryStatus()
            }.onFailure { e ->
                _state.update { it.copy(memoryStatusBusy = false, memoryStatusError = workspaceError(e)) }
            }
        }
    }

    /** 撤销待重建的嵌入配置。 */
    fun undoMemoryReindex() {
        val conn = connection() ?: return
        _state.update {
            it.copy(memoryStatusBusy = true, memoryStatusError = null, memoryNotice = null)
        }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.undoMemoryReindex(conn) }
            }.onSuccess {
                _state.update {
                    it.copy(
                        memoryStatusBusy = false,
                        memoryNotice = Texts.get(R.string.workspace_memory_reindex_undo_done),
                    )
                }
            }.onFailure { e ->
                _state.update { it.copy(memoryStatusBusy = false, memoryStatusError = workspaceError(e)) }
            }
        }
    }

    fun loadMemoryTags() {
        val conn = connection() ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.memoryTags(conn) } }
                .onSuccess { tags -> _state.update { it.copy(memoryTags = tags) } }
                .onFailure { e -> _state.update { it.copy(memoryStatusError = workspaceError(e)) } }
        }
    }

    fun loadMemoryTagFiles(tag: String) {
        val conn = connection() ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.memoryTagFiles(conn, tag) } }
                .onSuccess { files -> _state.update { it.copy(memoryTagFiles = files) } }
                .onFailure { e -> _state.update { it.copy(memoryStatusError = workspaceError(e)) } }
        }
    }

    fun loadMemoryGraph() {
        val conn = connection() ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { api.memoryGraph(conn) } }
                .onSuccess { graph -> _state.update { it.copy(memoryGraph = graph) } }
                .onFailure { e -> _state.update { it.copy(memoryStatusError = workspaceError(e)) } }
        }
    }

    /** 手动刷新：清空当前列表重来。 */
    fun refresh() {
        val conn = connection() ?: run {
            _state.update {
                it.copy(
                    loading = false,
                    loaded = true,
                    error = Texts.get(R.string.workspace_not_connected),
                )
            }
            return
        }
        val gen = ++generation
        previewJob?.cancel()
        closeEdit()
        _state.update {
            it.copy(
                entries = emptyList(),
                loading = true,
                loadingMore = false,
                loaded = false,
                error = null,
                hasMore = true,
                preview = null,
            )
        }
        if (_state.value.root == WorkspaceRoot.MEMORY) {
            loadMemory(conn, gen)
            return
        }
        if (_state.value.root.isReadOnlyList) {
            loadSource(conn, gen)
            return
        }
        val root = _state.value.root
        val path = _state.value.path
        val param = rootParam(root)
        val requestScope = fileScope(root)
        val list = PagedList.ofCursor<WorkspaceEntry> { cursor ->
            val page = withContext(Dispatchers.IO) {
                api.workspaceTree(conn, param, path.ifBlank { null }, cursor, PAGE_SIZE, requestScope)
            }
            CursorPage(page.entries.map { it.toEntry() }, page.hasMore, page.nextCursor)
        }
        paged = list
        scope.launch {
            try {
                val result = list.refresh()
                if (gen != generation) return@launch
                _state.update {
                    it.copy(
                        entries = list.items,
                        hasMore = result == PageLoad.Appended,
                        loading = false,
                        loaded = true,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen != generation) return@launch
                _state.update { it.copy(loading = false, loaded = true, error = workspaceError(e)) }
            }
        }
    }

    /** 档案、日记、知识库与标签：只读列表，打开走各自的文本端点。 */
    private fun loadSource(conn: Connection, gen: Int) {
        val root = _state.value.root
        scope.launch {
            try {
                if (root == WorkspaceRoot.TAGS) {
                    val tags = withContext(Dispatchers.IO) {
                        api.memoryTags(conn, page = 1, pageSize = 100)
                    }
                    if (gen != generation) return@launch
                    _state.update {
                        it.copy(
                            entries = emptyList(),
                            sourceTags = parseTags(tags),
                            loading = false,
                            loaded = true,
                            hasMore = false,
                        )
                    }
                    return@launch
                }
                if (root == WorkspaceRoot.PROFILE) {
                    val files = withContext(Dispatchers.IO) { api.workspaceWorkingFiles(conn) }
                    val prompts = withContext(Dispatchers.IO) { api.systemPromptFiles(conn) }
                    if (gen != generation) return@launch
                    _state.update {
                        it.copy(
                            entries = files.map { file ->
                                WorkspaceEntry(
                                    name = file.filename,
                                    path = file.filename,
                                    isDir = false,
                                    previewKind = "text",
                                    size = file.size,
                                    modifiedAt = file.modifiedTime,
                                )
                            },
                            promptFiles = prompts.toSet(),
                            loading = false,
                            loaded = true,
                            hasMore = false,
                        )
                    }
                    return@launch
                }
                val section = if (root == WorkspaceRoot.DAILY) "daily" else "digest"
                val files = withContext(Dispatchers.IO) { api.workspaceMemorySection(conn, section) }
                if (gen != generation) return@launch
                _state.update {
                    it.copy(
                        entries = files.map { file ->
                            WorkspaceEntry(
                                name = file.filename,
                                path = file.filename,
                                isDir = false,
                                previewKind = "text",
                                size = file.size,
                                modifiedAt = file.modifiedTime,
                            )
                        },
                        loading = false,
                        loaded = true,
                        hasMore = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen != generation) return@launch
                _state.update { it.copy(loading = false, loaded = true, error = workspaceError(e)) }
            }
        }
    }

    /** 档案页的 Prompt 开关：先改本地勾选集，保存失败时回滚。 */
    fun togglePromptFile(name: String, enabled: Boolean) {
        val conn = connection() ?: return
        val before = _state.value.promptFiles
        val next = if (enabled) before + name else before - name
        _state.update { it.copy(promptFiles = next) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.setSystemPromptFiles(conn, next.toList()) }
            }.onSuccess { saved ->
                _state.update { it.copy(promptFiles = saved.toSet(), error = null) }
            }.onFailure { e ->
                _state.update { it.copy(promptFiles = before, error = workspaceError(e)) }
            }
        }
    }

    /** 标签下的文件；[tag] 为空时回到标签列表。 */
    fun openTag(tag: String) {
        val conn = connection() ?: return
        generation += 1
        val gen = generation
        if (tag.isBlank()) {
            refresh()
            return
        }
        _state.update { it.copy(loading = true, loaded = false, error = null) }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { api.memoryTagFiles(conn, tag, page = 1, pageSize = 100) }
            }.onSuccess { payload ->
                if (gen != generation) return@onSuccess
                val items = payload["items"] as? kotlinx.serialization.json.JsonArray
                    ?: kotlinx.serialization.json.JsonArray(emptyList())
                val entries = items.mapNotNull { element ->
                    val obj = element as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
                    val name = listOf("filename", "md_path", "name", "path")
                        .firstNotNullOfOrNull { key ->
                            (obj[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                        } ?: return@mapNotNull null
                    WorkspaceEntry(
                        name = name,
                        path = name,
                        isDir = false,
                        previewKind = "text",
                        size = (obj["size"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                            ?.toLongOrNull(),
                        modifiedAt = (obj["modified_time"] as? kotlinx.serialization.json.JsonPrimitive)
                            ?.contentOrNull,
                    )
                }
                _state.update {
                    it.copy(entries = entries, loading = false, loaded = true, hasMore = false)
                }
            }.onFailure { e ->
                if (gen != generation) return@onFailure
                _state.update { it.copy(loading = false, loaded = true, error = workspaceError(e)) }
            }
        }
    }

    private fun parseTags(payload: kotlinx.serialization.json.JsonObject): List<Pair<String, Int>> {
        val items = payload["items"] as? kotlinx.serialization.json.JsonArray
            ?: return emptyList()
        return items.mapNotNull { element ->
            val obj = element as? kotlinx.serialization.json.JsonObject ?: return@mapNotNull null
            val name = (obj["tag"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                ?: return@mapNotNull null
            val count = listOf("count", "file_count", "files")
                .firstNotNullOfOrNull { key ->
                    (obj[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.toIntOrNull()
                } ?: 0
            name to count
        }
    }

    private fun loadMemory(conn: Connection, gen: Int) {
        scope.launch {
            try {
                val files = withContext(Dispatchers.IO) { api.workspaceMemory(conn) }
                if (gen != generation) return@launch
                _state.update {
                    it.copy(
                        entries = files.map { file ->
                            WorkspaceEntry(
                                name = file.filename,
                                path = file.filename,
                                isDir = false,
                                previewKind = "text",
                                size = file.size,
                                modifiedAt = file.modifiedTime,
                            )
                        },
                        loading = false,
                        loaded = true,
                        hasMore = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen != generation) return@launch
                _state.update { it.copy(loading = false, loaded = true, error = workspaceError(e)) }
            }
        }
    }

    /** 触底翻页。记忆根一次性返回，不参与分页。 */
    fun loadMore() {
        val list = paged ?: return
        val current = _state.value
        if (current.root == WorkspaceRoot.MEMORY || current.root.isReadOnlyList ||
            !current.hasMore || current.loadingMore
        ) {
            return
        }
        val gen = generation
        _state.update { it.copy(loadingMore = true) }
        scope.launch {
            try {
                val result = list.loadNext()
                if (gen != generation) {
                    _state.update { it.copy(loadingMore = false) }
                    return@launch
                }
                _state.update {
                    it.copy(
                        entries = list.items,
                        hasMore = result == PageLoad.Appended,
                        loadingMore = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen != generation) {
                    _state.update { it.copy(loadingMore = false) }
                    return@launch
                }
                _state.update { it.copy(loadingMore = false, error = workspaceError(e)) }
            }
        }
    }

    /** 切换根。记忆根与目录根的状态完全分开，切换即重载。 */
    fun openRoot(root: WorkspaceRoot) {
        if (_state.value.root == root && _state.value.loaded) return
        generation++
        paged = null
        previewJob?.cancel()
        _state.update {
            it.copy(
                root = root,
                path = "",
                entries = emptyList(),
                loading = false,
                loadingMore = false,
                loaded = false,
                hasMore = true,
                error = null,
                preview = null,
                plan = null,
                preparing = false,
            )
        }
        refresh()
    }

    /** 进入子目录。 */
    fun enter(entry: WorkspaceEntry) {
        if (!entry.isDir) return
        _state.update { it.copy(path = entry.path, preview = null) }
        refresh()
    }

    /** 返回上一级。已经在根层时不做任何事，交给系统返回键退出页面。 */
    fun up() {
        val path = _state.value.path
        if (path.isBlank()) return
        val parent = path.substringBeforeLast('/', "")
        _state.update { it.copy(path = parent, preview = null) }
        refresh()
    }

    /** 打开文件。文本与图片进入预览，其余类型只给下载入口。 */
    fun openFile(entry: WorkspaceEntry) {
        if (entry.isDir) return
        closeEdit()
        previewJob?.cancel()
        when (entry.previewKind) {
            "text" -> {
                _state.update { it.copy(preview = WorkspacePreview.Text(entry.name)) }
                loadText(entry, reset = true)
            }

            "image" -> {
                _state.update { it.copy(preview = WorkspacePreview.Image(entry.name)) }
                loadImage(entry)
            }

            else -> _state.update {
                it.copy(preview = WorkspacePreview.Unsupported(entry.name, entry.size))
            }
        }
    }

    /** 关闭预览，回到目录。预览的协程随即取消，避免后台继续读大文件。 */
    fun closePreview() {
        closeEdit()
        previewJob?.cancel()
        previewJob = null
        _state.update { it.copy(preview = null) }
    }

    /** 文本预览「继续加载」。一次追加约 512 KB，直到 EOF。 */
    fun loadMoreContent() {
        val preview = _state.value.preview as? WorkspacePreview.Text ?: return
        if (preview.eof || preview.loadingMore || preview.loading) return
        val entry = findEntry(preview.title) ?: return
        loadText(entry, reset = false)
    }

    private fun loadText(entry: WorkspaceEntry, reset: Boolean) {
        val conn = connection() ?: return
        previewJob?.cancel()
        val gen = generation
        previewJob = scope.launch {
            val current = _state.value.preview as? WorkspacePreview.Text ?: return@launch
            if (reset) {
                _state.update {
                    it.copy(preview = WorkspacePreview.Text(entry.name, loading = true))
                }
            } else {
                _state.update {
                    it.copy(preview = (it.preview as? WorkspacePreview.Text)?.copy(loadingMore = true) ?: it.preview)
                }
            }
            try {
                if (_state.value.root == WorkspaceRoot.PROFILE ||
                    _state.value.root == WorkspaceRoot.DIGEST
                ) {
                    // 档案在工作区根目录，知识库在 digest/ 子目录，都走工作区文件端点。
                    val path = if (_state.value.root == WorkspaceRoot.DIGEST) {
                        "digest/${entry.path}"
                    } else {
                        entry.path
                    }
                    val page = withContext(Dispatchers.IO) {
                        api.workspaceFileContent(conn, "workspace", path, 0)
                    }
                    if (gen != generation) return@launch
                    _state.update {
                        it.copy(
                            preview = WorkspacePreview.Text(
                                title = entry.name,
                                content = page.content,
                                nextOffset = page.nextOffset,
                                eof = page.eof,
                                etag = page.etag,
                                loading = false,
                            ),
                        )
                    }
                    return@launch
                }
                if (_state.value.root == WorkspaceRoot.MEMORY || _state.value.root.isReadOnlyList) {
                    val text = withContext(Dispatchers.IO) { api.workspaceMemoryFile(conn, entry.path) }
                    if (gen != generation) return@launch
                    _state.update {
                        it.copy(
                            preview = WorkspacePreview.Text(
                                title = entry.name,
                                content = text,
                                nextOffset = text.length.toLong(),
                                eof = true,
                                loading = false,
                            ),
                        )
                    }
                    return@launch
                }
                val startOffset = if (reset) 0L else current.nextOffset
                val builder = StringBuilder(if (reset) "" else current.content)
                var offset = startOffset
                var etag = if (reset) null else current.etag
                var eof = false
                var truncated = false
                val target = if (reset) AUTO_PREVIEW_BYTES else offset + CONTINUE_PREVIEW_BYTES
                val rootParam = rootParam(_state.value.root)
                val requestScope = fileScope(_state.value.root)
                while (!eof && offset < target) {
                    currentCoroutineContext().ensureActive()
                    val chunk = withContext(Dispatchers.IO) {
                        api.workspaceFileContent(
                            conn,
                            rootParam,
                            entry.path,
                            offset,
                            CONTENT_CHUNK,
                            requestScope,
                        )
                    }
                    if (gen != generation) return@launch
                    builder.append(chunk.content)
                    etag = chunk.etag ?: etag
                    eof = chunk.eof
                    truncated = chunk.truncated
                    val next = chunk.nextOffset
                    if (next <= offset) {
                        // 服务端没有前进：当作到底，避免死循环重复追加同一段。
                        eof = true
                        break
                    }
                    offset = next
                    _state.update {
                        it.copy(
                            preview = WorkspacePreview.Text(
                                title = entry.name,
                                content = builder.toString(),
                                nextOffset = offset,
                                eof = eof,
                                truncated = truncated,
                                etag = etag,
                                loading = false,
                                loadingMore = !eof,
                            ),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen != generation) return@launch
                _state.update {
                    it.copy(
                        preview = (it.preview as? WorkspacePreview.Text)?.copy(
                            loading = false,
                            loadingMore = false,
                            error = workspaceError(e),
                        ) ?: it.preview,
                    )
                }
            }
        }
    }

    private fun loadImage(entry: WorkspaceEntry) {
        val conn = connection() ?: return
        previewJob?.cancel()
        val gen = generation
        previewJob = scope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    val out = CappedByteArrayOutputStream(IMAGE_MAX_BYTES)
                    downloadClient.download(
                        api.workspaceFileDownloadRequest(
                            conn,
                            rootParam(_state.value.root),
                            entry.path,
                            fileScope(_state.value.root),
                        ),
                        out,
                    )
                    out.toByteArray()
                }
                val bitmap = withContext(Dispatchers.Default) { decodeImage(bytes) }
                if (gen != generation) return@launch
                _state.update {
                    it.copy(
                        preview = WorkspacePreview.Image(
                            title = entry.name,
                            bitmap = bitmap,
                            loading = false,
                            error = if (bitmap == null) {
                                Texts.get(R.string.workspace_error_image_decode)
                            } else {
                                null
                            },
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: ImageTooLargeException) {
                if (gen != generation) return@launch
                _state.update {
                    it.copy(
                        preview = WorkspacePreview.Image(
                            title = entry.name,
                            loading = false,
                            error = Texts.get(R.string.workspace_error_image_too_large),
                        ),
                    )
                }
            } catch (e: Exception) {
                if (gen != generation) return@launch
                _state.update {
                    it.copy(
                        preview = (it.preview as? WorkspacePreview.Image)?.copy(
                            loading = false,
                            error = workspaceError(e),
                        ) ?: it.preview,
                    )
                }
            }
        }
    }

    // ---------------- 编辑 ----------------

    /** 进入编辑态。只有 [WorkspaceUiState.canEdit] 为真时生效。 */
    fun beginEdit() {
        val state = _state.value
        if (!state.canEdit) return
        val text = state.preview as? WorkspacePreview.Text ?: return
        val entry = findEntry(text.title) ?: return
        val etag = text.etag.orEmpty()
        editJob?.cancel()
        _state.update {
            it.copy(
                edit = EditState(
                    title = text.title,
                    rootParam = rootParam(state.root),
                    path = entry.path,
                    draft = text.content,
                    savedText = text.content,
                    etag = etag,
                ),
            )
        }
    }

    fun updateDraft(text: String) {
        _state.update { state ->
            val edit = state.edit ?: return@update state
            if (edit.saving) return@update state
            state.copy(edit = edit.copy(draft = text, saved = false))
        }
    }

    /** 保存当前草稿，带 `If-Match`。 */
    fun saveEdit() = saveEditWith(_state.value.edit?.etag)

    /**
     * 强制覆盖：不带 `If-Match`。
     *
     * 服务端在缺少这个头时跳过并发校验，直接覆盖并自动建父目录，因此只需要一次请求。
     */
    fun forceOverwrite() = saveEditWith(null)

    private fun saveEditWith(etag: String?) {
        val edit = _state.value.edit ?: return
        if (edit.saving) return
        val conn = connection() ?: return
        if (isDownloading()) {
            _state.update {
                it.copy(
                    edit = it.edit?.copy(error = Texts.get(R.string.workspace_error_download_busy)),
                )
            }
            return
        }
        editJob?.cancel()
        _state.update { state ->
            state.edit?.let { state.copy(edit = it.copy(saving = true, error = null, conflict = false)) }
                ?: state
        }
        editJob = scope.launch {
            try {
                if (edit.rootParam == WorkspaceRoot.MEMORY.param) {
                    withContext(Dispatchers.IO) {
                        api.workspaceWriteMemory(conn, edit.path, edit.draft)
                    }
                    _state.update { state ->
                        val current = state.edit ?: return@update state
                        state.copy(
                            edit = current.copy(
                                savedText = edit.draft,
                                saving = false,
                                saved = current.draft == edit.draft,
                                conflict = false,
                                error = null,
                            ),
                            preview = savedPreview(
                                state.preview,
                                edit.title,
                                edit.draft,
                                current.etag,
                            ),
                        )
                    }
                    return@launch
                }
                val result = withContext(Dispatchers.IO) {
                    api.workspaceSaveFileContent(
                        conn,
                        edit.rootParam,
                        edit.path,
                        edit.draft,
                        etag,
                        if (edit.rootParam == "project") fileScope(_state.value.root) else null,
                    )
                }
                _state.update { state ->
                    val current = state.edit ?: return@update state
                    val nextEtag = result.etag.ifBlank { current.etag }
                    state.copy(
                        edit = current.copy(
                            savedText = edit.draft,
                            etag = nextEtag,
                            saving = false,
                            saved = current.draft == edit.draft,
                            conflict = false,
                            error = null,
                        ),
                        preview = savedPreview(state.preview, edit.title, edit.draft, nextEtag),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                _state.update { state ->
                    val current = state.edit ?: return@update state
                    if (e.code == 409) {
                        state.copy(edit = current.copy(saving = false, conflict = true, error = null))
                    } else {
                        state.copy(edit = current.copy(saving = false, error = workspaceError(e)))
                    }
                }
            } catch (e: Exception) {
                _state.update { state ->
                    state.edit?.let { current ->
                        state.copy(edit = current.copy(saving = false, error = workspaceError(e)))
                    } ?: state
                }
            }
        }
    }

    /** 冲突后重新加载：整文件重读，用服务端内容替换草稿与 etag。 */
    fun reloadAfterConflict() {
        val edit = _state.value.edit ?: return
        val conn = connection() ?: return
        editJob?.cancel()
        _state.update { state ->
            state.edit?.let { state.copy(edit = it.copy(saving = true, conflict = false, error = null)) }
                ?: state
        }
        editJob = scope.launch {
            try {
                val (text, etag) = withContext(Dispatchers.IO) {
                    readWholeText(
                        conn,
                        edit.rootParam,
                        edit.path,
                        if (edit.rootParam == "project") fileScope(_state.value.root) else null,
                    )
                }
                if (etag.isNullOrBlank()) {
                    throw IOException(Texts.get(R.string.workspace_error_version_missing))
                }
                _state.update { state ->
                    val current = state.edit ?: return@update state
                    state.copy(
                        edit = current.copy(
                            draft = text,
                            savedText = text,
                            etag = etag,
                            saving = false,
                            saved = false,
                            conflict = false,
                            error = null,
                        ),
                        preview = savedPreview(state.preview, edit.title, text, etag),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { state ->
                    val current = state.edit ?: return@update state
                    state.copy(
                        edit = current.copy(
                            saving = false,
                            conflict = false,
                            error = workspaceError(e),
                        ),
                    )
                }
            }
        }
    }

    /** 放弃草稿。界面对未保存改动先做一次确认。 */
    fun cancelEdit() = closeEdit()

    fun dismissConflict() {
        _state.update { state ->
            state.edit?.let { state.copy(edit = it.copy(conflict = false)) } ?: state
        }
    }

    private fun closeEdit() {
        editJob?.cancel()
        editJob = null
        if (_state.value.edit != null) _state.update { it.copy(edit = null) }
    }

    /** 读到 `eof` 为止，用来在冲突后取回整篇内容。 */
    private suspend fun readWholeText(
        conn: Connection,
        rootParam: String,
        path: String,
        scope: WorkspaceRequestScope? = null,
    ): Pair<String, String?> {
        val builder = StringBuilder()
        var offset = 0L
        var etag: String? = null
        while (true) {
            val chunk = api.workspaceFileContent(conn, rootParam, path, offset, CONTENT_CHUNK, scope)
            builder.append(chunk.content)
            etag = chunk.etag ?: etag
            if (chunk.eof) break
            val next = chunk.nextOffset
            if (next <= offset) break
            offset = next
        }
        return builder.toString() to etag
    }

    private fun savedPreview(
        preview: WorkspacePreview?,
        title: String,
        content: String,
        etag: String,
    ): WorkspacePreview? {
        val text = preview as? WorkspacePreview.Text ?: return preview
        if (text.title != title) return preview
        return text.copy(
            content = content,
            nextOffset = content.toByteArray(Charsets.UTF_8).size.toLong(),
            eof = true,
            truncated = false,
            etag = etag,
            loading = false,
            loadingMore = false,
            error = null,
        )
    }

    // ---------------- 上传 ----------------

    /** 只做前置校验；选择器与暂存由界面负责。 */
    fun beginUpload() {
        if (!_state.value.canUpload || isDownloading()) return
        _state.update { it.copy(upload = null, error = null) }
    }

    /** 界面把选中文件落到 `cacheDir` 后调用。 */
    fun upload(staged: List<StagedUpload>) {
        if (staged.isEmpty()) return
        if (uploadJob?.isActive == true || isDownloading()) {
            deleteStaged(staged)
            return
        }
        val state = _state.value
        val target = state.root to state.path
        uploadTarget = target
        uploadStaged = staged
        pendingConflicts = emptyList()
        val initial = UploadState(count = staged.size)
        _state.update { it.copy(upload = initial, error = null) }
        uploadJob = scope.launch {
            runUpload(target.first, target.second, staged, conflict = null, initial = initial)
        }
    }

    /** 用户在冲突框里选了覆盖或跳过：只重发冲突文件。 */
    fun resolveUploadConflict(policy: UploadConflictPolicy) {
        val pending = pendingConflicts
        if (pending.isEmpty()) return
        val target = uploadTarget ?: return
        val previous = _state.value.upload ?: return
        // 挂起时上一批的协程可能还在收尾（状态已到 WAITING_CONFLICT），不能因此拒绝重试。
        if (previous.phase != UploadPhase.WAITING_CONFLICT && uploadJob?.isActive == true) return
        uploadJob?.cancel()
        pendingConflicts = emptyList()
        uploadStaged = pending
        val initial = previous.copy(
            index = 0,
            count = pending.size,
            conflicts = emptyList(),
            phase = UploadPhase.RUNNING,
            message = null,
        )
        _state.update { it.copy(upload = initial) }
        uploadJob = scope.launch {
            runUpload(target.first, target.second, pending, policy, initial)
        }
    }

    fun cancelUpload() {
        val phase = _state.value.upload?.phase
        if (phase == UploadPhase.WAITING_CONFLICT) {
            deleteStaged(pendingConflicts)
            pendingConflicts = emptyList()
            uploadStaged = emptyList()
            uploadTarget = null
            _state.update { state ->
                state.upload?.let {
                    state.copy(
                        upload = it.copy(
                            phase = UploadPhase.CANCELLED,
                            message = Texts.get(R.string.workspace_upload_cancelled),
                        ),
                    )
                } ?: state
            }
            return
        }
        uploadJob?.cancel()
    }

    /** 关闭完成/取消/失败的卡片。运行中与等待冲突时不能直接关闭。 */
    fun dismissUpload() {
        val phase = _state.value.upload?.phase ?: return
        if (phase == UploadPhase.RUNNING || phase == UploadPhase.WAITING_CONFLICT) return
        _state.update { it.copy(upload = null) }
    }

    private suspend fun runUpload(
        root: WorkspaceRoot,
        targetPath: String,
        files: List<StagedUpload>,
        conflict: UploadConflictPolicy?,
        initial: UploadState,
    ) {
        val conn = connection()
        if (conn == null) {
            deleteStaged(files)
            _state.update { state ->
                state.upload?.let {
                    state.copy(
                        upload = it.copy(
                            phase = UploadPhase.FAILED,
                            message = Texts.get(R.string.workspace_not_connected),
                        ),
                    )
                } ?: state
            }
            return
        }
        val limit = _state.value.uploadLimitMb
        var succeeded = initial.succeeded
        var failed = initial.failed
        var skipped = initial.skipped
        var lastError: String? = null
        val conflicts = mutableListOf<StagedUpload>()
        var cancelled = false
        try {
            files.forEachIndexed { i, staged ->
                currentCoroutineContext().ensureActive()
                updateUpload {
                    it.copy(
                        index = i + 1,
                        count = files.size,
                        name = staged.name,
                        phase = UploadPhase.RUNNING,
                    )
                }
                if (exceedsLimit(staged.file.length(), limit)) {
                    skipped++
                    updateUpload { it.copy(succeeded = succeeded, failed = failed, skipped = skipped) }
                    return@forEachIndexed
                }
                try {
                    val result = withContext(Dispatchers.IO) {
                        api.workspaceFileUpload(
                            conn,
                            rootParam(root),
                            targetPath,
                            staged.file,
                            staged.name,
                            conflict,
                            fileScope(root),
                        )
                    }
                    if (result.files.firstOrNull()?.status == "skipped") skipped++ else succeeded++
                } catch (e: UploadConflictException) {
                    conflicts += staged
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed++
                    lastError = if (e is ApiException && e.code == 404) {
                        Texts.get(R.string.workspace_error_upload_target_missing)
                    } else {
                        workspaceError(e)
                    }
                }
                updateUpload { it.copy(succeeded = succeeded, failed = failed, skipped = skipped) }
            }
        } catch (e: CancellationException) {
            cancelled = true
            throw e
        } finally {
            // 先删临时文件再发终态：调用方看到 DONE / CANCELLED 时，cacheDir 已经干净。
            withContext(NonCancellable) {
                deleteStaged(files.filter { file -> conflicts.none { it === file } })
                if (cancelled) {
                    updateUpload {
                        it.copy(
                            phase = UploadPhase.CANCELLED,
                            message = Texts.get(R.string.workspace_upload_cancelled),
                        )
                    }
                }
            }
        }
        if (conflicts.isNotEmpty()) {
            pendingConflicts = conflicts
            uploadStaged = conflicts
            updateUpload {
                it.copy(
                    phase = UploadPhase.WAITING_CONFLICT,
                    conflicts = conflicts.map { file -> file.name },
                    message = Texts.quantity(
                        R.plurals.workspace_upload_conflicts_pending,
                        conflicts.size,
                        conflicts.size,
                    ),
                )
            }
            return
        }
        finishUpload(root, targetPath, succeeded, failed, skipped, lastError)
    }

    private fun finishUpload(
        root: WorkspaceRoot,
        targetPath: String,
        succeeded: Int,
        failed: Int,
        skipped: Int,
        lastError: String?,
    ) {
        val message = buildString {
            append(Texts.quantity(R.plurals.workspace_upload_done, succeeded, succeeded))
            if (failed > 0) {
                append(Texts.quantity(R.plurals.workspace_upload_failed_part, failed, failed))
            }
            if (skipped > 0) {
                append(Texts.quantity(R.plurals.workspace_upload_skipped_part, skipped, skipped))
            }
            if (succeeded == 0 && failed > 0 && lastError != null) {
                append(Texts.get(R.string.workspace_upload_error_part, lastError))
            }
        }
        val phase = if (succeeded == 0 && skipped == 0 && failed > 0) {
            UploadPhase.FAILED
        } else {
            UploadPhase.DONE
        }
        updateUpload {
            it.copy(
                phase = phase,
                succeeded = succeeded,
                failed = failed,
                skipped = skipped,
                message = message,
            )
        }
        uploadStaged = emptyList()
        uploadTarget = null
        // 用户可能已换到别的目录；只有仍停在目标目录时才刷新列表。
        if (root == _state.value.root && targetPath == _state.value.path) refresh()
    }

    private fun isUploading(): Boolean =
        uploadJob?.isActive == true ||
            _state.value.upload?.phase == UploadPhase.RUNNING ||
            _state.value.upload?.phase == UploadPhase.WAITING_CONFLICT

    private inline fun updateUpload(crossinline block: (UploadState) -> UploadState) {
        _state.update { state ->
            state.upload?.let { state.copy(upload = block(it)) } ?: state
        }
    }

    private fun deleteStaged(files: List<StagedUpload>) {
        files.forEach { runCatching { it.file.delete() } }
    }

    // ---------------- 下载 ----------------

    /** 单文件下载：先出确认卡，体积超过 100 MB 或网络计费时带提示。 */
    fun requestDownload(entry: WorkspaceEntry) {
        if (entry.isDir || isDownloading() || isUploading() || _state.value.preparing) return
        val warning = DownloadPolicy.warning(
            sizeBytes = entry.size,
            fileCount = null,
            metered = isMetered(),
            vpn = isVpn(),
        )
        _state.update { it.copy(plan = DownloadPlan.Single(entry, warning)) }
    }

    /**
     * 目录下载：先递归枚举，再出确认卡。
     *
     * 枚举只取元数据，不读文件内容；体积合计用于触发 100 MB 提示。
     * 超过 [MAX_DIRECTORY_FILES] 个文件时拒绝开始，避免一次下载把设备拖死。
     */
    fun requestDirectoryDownload() {
        val conn = connection() ?: return
        if (isDownloading() || isUploading() || _state.value.preparing) return
        val root = _state.value.root
        val basePath = _state.value.path
        if (root == WorkspaceRoot.MEMORY) return
        _state.update { it.copy(preparing = true, error = null) }
        scope.launch {
            try {
                val files = withContext(Dispatchers.IO) {
                    collectFiles(conn, rootParam(root), basePath, fileScope(root))
                }
                if (files.isEmpty()) {
                    _state.update {
                        it.copy(
                            preparing = false,
                            error = Texts.get(R.string.workspace_error_directory_empty),
                        )
                    }
                    return@launch
                }
                val total = files.mapNotNull { it.size }.takeIf { it.size == files.size }?.sum()
                val warning = DownloadPolicy.warning(
                    sizeBytes = total,
                    fileCount = files.size,
                    metered = isMetered(),
                    vpn = isVpn(),
                )
                _state.update {
                    it.copy(
                        preparing = false,
                        plan = DownloadPlan.Directory(basePath, files, total, warning),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(preparing = false, error = workspaceError(e)) }
            }
        }
    }

    fun cancelPlan() = _state.update { it.copy(plan = null) }

    /** 用户在 SAF 选择器返回后调用；消费当前计划并开始传输。 */
    fun startDownload(sink: DownloadSink) {
        val plan = _state.value.plan as? DownloadPlan.Single ?: return
        _state.update { it.copy(plan = null) }
        downloadJob = scope.launch { runSingleDownload(plan, sink) }
    }

    fun startDirectoryDownload(sink: DirectorySink) {
        val plan = _state.value.plan as? DownloadPlan.Directory ?: return
        _state.update { it.copy(plan = null) }
        downloadJob = scope.launch { runDirectoryDownload(plan, sink) }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
    }

    /** 关闭完成/失败/取消的卡片。运行中的下载只能取消，不能直接关闭。 */
    fun dismissDownload() {
        if (_state.value.download?.phase == DownloadPhase.RUNNING) return
        _state.update { it.copy(download = null) }
    }

    private fun isDownloading(): Boolean =
        _state.value.download?.phase == DownloadPhase.RUNNING || downloadJob?.isActive == true

    private suspend fun runSingleDownload(plan: DownloadPlan.Single, sink: DownloadSink) {
        val conn = connection() ?: return
        val gen = generation
        _state.update {
            it.copy(
                download = DownloadState(
                    title = plan.entry.name,
                    fileCount = 1,
                    fileIndex = 1,
                    total = plan.entry.size,
                ),
            )
        }
        val out = try {
            sink.open()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            updateDownload(gen) {
                it.copy(
                    phase = DownloadPhase.FAILED,
                    message = Texts.get(R.string.workspace_error_write_target, workspaceError(e)),
                )
            }
            return
        }
        if (out == null) {
            updateDownload(gen) {
                it.copy(
                    phase = DownloadPhase.FAILED,
                    message = Texts.get(R.string.workspace_error_write_target_hint),
                )
            }
            return
        }
        try {
            out.use { stream ->
                downloadClient.download(
                    api.workspaceFileDownloadRequest(
                        conn,
                        rootParam(_state.value.root),
                        plan.entry.path,
                        fileScope(_state.value.root),
                    ),
                    stream,
                ) { read, total ->
                    updateDownload(gen) {
                        it.copy(read = read, total = total ?: it.total)
                    }
                }
            }
            updateDownload(gen) {
                it.copy(
                    phase = DownloadPhase.DONE,
                    message = Texts.get(R.string.workspace_download_saved),
                )
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) { runCatching { sink.discard() } }
            updateDownload(gen) {
                it.copy(
                    phase = DownloadPhase.CANCELLED,
                    message = Texts.get(R.string.workspace_download_cancelled),
                )
            }
        } catch (e: Exception) {
            withContext(NonCancellable) { runCatching { sink.discard() } }
            updateDownload(gen) {
                it.copy(phase = DownloadPhase.FAILED, message = workspaceError(e))
            }
        }
    }

    private suspend fun runDirectoryDownload(plan: DownloadPlan.Directory, sink: DirectorySink) {
        val conn = connection() ?: return
        val gen = generation
        var doneBytes = 0L
        var failures = 0
        var index = 0
        _state.update {
            it.copy(
                download = DownloadState(
                    title = Texts.get(R.string.workspace_download_directory_title),
                    fileIndex = 0,
                    fileCount = plan.files.size,
                    total = plan.totalBytes,
                ),
            )
        }
        for (file in plan.files) {
            currentCoroutineContext().ensureActive()
            index++
            val out = try {
                sink.openFile(file.relative)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (out == null) {
                failures++
                continue
            }
            try {
                val written = out.use { stream ->
                    downloadClient.download(
                        api.workspaceFileDownloadRequest(
                            conn,
                            rootParam(_state.value.root),
                            file.path,
                            fileScope(_state.value.root),
                        ),
                        stream,
                    ) { read, total ->
                        updateDownload(gen) {
                            it.copy(
                                fileIndex = index,
                                read = doneBytes + read,
                                total = plan.totalBytes ?: total,
                            )
                        }
                    }
                }
                doneBytes += written
                updateDownload(gen) { it.copy(fileIndex = index, read = doneBytes) }
            } catch (e: CancellationException) {
                withContext(NonCancellable) { runCatching { sink.discardFile(file.relative) } }
                updateDownload(gen) {
                    it.copy(
                        phase = DownloadPhase.CANCELLED,
                        message = Texts.get(R.string.workspace_download_cancelled_partial),
                    )
                }
                return
            } catch (_: Exception) {
                failures++
                withContext(NonCancellable) { runCatching { sink.discardFile(file.relative) } }
            }
        }
        updateDownload(gen) {
            it.copy(
                phase = DownloadPhase.DONE,
                fileIndex = plan.files.size,
                message = if (failures == 0) {
                    Texts.quantity(
                        R.plurals.workspace_download_saved_count,
                        plan.files.size,
                        plan.files.size,
                    )
                } else {
                    Texts.quantity(
                        R.plurals.workspace_download_partial_count,
                        plan.files.size - failures,
                        plan.files.size - failures,
                        failures,
                    )
                },
            )
        }
    }

    /**
     * 递归枚举目录。只取元数据；`has_more` 为真但 `next_cursor` 没前进时停止，
     * 避免服务端异常导致死循环。
     */
    private suspend fun collectFiles(
        conn: Connection,
        root: String,
        basePath: String,
        scope: WorkspaceRequestScope? = null,
    ): List<DirectoryFile> {
        val result = mutableListOf<DirectoryFile>()
        val visited = mutableSetOf<String>()
        val stack = ArrayDeque<String>().apply { add(basePath) }
        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            if (!visited.add(dir)) continue
            var cursor: String? = null
            while (true) {
                val page = api.workspaceTree(
                    conn,
                    root,
                    dir.ifBlank { null },
                    cursor,
                    PAGE_SIZE,
                    scope,
                )
                page.entries.forEach { entry ->
                    when {
                        entry.kind == "directory" -> stack.add(entry.path)
                        entry.kind == "file" -> {
                            if (result.size >= MAX_DIRECTORY_FILES) {
                                throw IOException(Texts.get(R.string.workspace_error_too_many_files))
                            }
                            result += DirectoryFile(
                                path = entry.path,
                                relative = relativePath(basePath, entry.path),
                                size = entry.size,
                            )
                        }
                    }
                }
                val next = page.nextCursor
                if (!page.hasMore || next == null || next == cursor) break
                cursor = next
            }
        }
        return result
    }

    private fun WorkspaceEntryDto.toEntry() = WorkspaceEntry(
        name = name,
        path = path,
        isDir = kind == "directory",
        previewKind = previewKind.orEmpty(),
        size = size,
        modifiedAt = modifiedAt,
    )

    private fun findEntry(title: String): WorkspaceEntry? =
        _state.value.entries.firstOrNull { it.name == title && !it.isDir }

    private fun isMetered(): Boolean = network?.isMetered() ?: false

    private fun isVpn(): Boolean = network?.current?.value?.kind == NetworkMonitor.Snapshot.KIND_VPN

    private inline fun updateDownload(gen: Int, crossinline block: (DownloadState) -> DownloadState) {
        if (gen != generation) return
        _state.update { state ->
            val download = state.download ?: return@update state
            state.copy(download = block(download))
        }
    }

    private fun workspaceError(e: Throwable): String = when {
        e is ApiException && e.code == 404 -> Texts.get(R.string.workspace_error_not_found)
        e is ApiException && e.code == 403 ->
            e.detail?.takeIf { it.isNotBlank() } ?: Texts.get(R.string.workspace_error_forbidden)
        e is ApiException && e.code == 400 ->
            e.detail?.takeIf { it.isNotBlank() } ?: Texts.get(R.string.workspace_error_bad_request)
        else -> ErrorText.of(e)
    }

    /** 换实例或换智能体时清空：工作区归属上一个智能体，留着会误导。 */
    fun clear() {
        generation++
        paged = null
        previewJob?.cancel()
        downloadJob?.cancel()
        editJob?.cancel()
        uploadJob?.cancel()
        limitJob?.cancel()
        previewJob = null
        downloadJob = null
        editJob = null
        uploadJob = null
        limitJob = null
        deleteStaged(uploadStaged + pendingConflicts)
        uploadStaged = emptyList()
        pendingConflicts = emptyList()
        uploadTarget = null
        _state.value = WorkspaceUiState()
    }

    private companion object {
        const val PAGE_SIZE = 200
        const val CONTENT_CHUNK = 64 * 1024
        const val AUTO_PREVIEW_BYTES = 1024 * 1024L
        const val CONTINUE_PREVIEW_BYTES = 512 * 1024L
        const val IMAGE_MAX_BYTES = 20 * 1024 * 1024
        const val MAX_DIRECTORY_FILES = 5000

        /** `basePath` 为空时保持原路径；否则去掉前缀，供 SAF 目标重建层级。 */
        fun relativePath(basePath: String, path: String): String {
            if (basePath.isBlank()) return path
            val prefix = "$basePath/"
            return if (path.startsWith(prefix)) path.removePrefix(prefix) else path
        }
    }
}
