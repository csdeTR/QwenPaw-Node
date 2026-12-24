package io.qwenpaw.node.ui.agents

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.qwenpaw.node.R
import io.qwenpaw.node.data.remote.BUNDLE_MAX_BYTES
import io.qwenpaw.node.data.remote.CappedByteArrayOutputStream
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.DownloadClient
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.ui.common.ChoiceDialog
import io.qwenpaw.node.avatar.AgentBackgroundFrame
import io.qwenpaw.node.avatar.AvatarIntake
import io.qwenpaw.node.avatar.AvatarStore
import io.qwenpaw.node.avatar.FrameCropMode
import io.qwenpaw.node.avatar.FrameCropResult
import io.qwenpaw.node.avatar.FrameCropScreen
import io.qwenpaw.node.data.model.AgentDto
import io.qwenpaw.node.ui.navigation.PageOverlay
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenChip
import io.qwenpaw.node.ui.design.QwenListRow
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenStickyActionBar
import io.qwenpaw.node.ui.design.QwenSwitchRow
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.home.HomeAgentUi
import io.qwenpaw.node.ui.home.HomeConnectionCard
import io.qwenpaw.node.ui.home.HomeServerUi
import io.qwenpaw.node.ui.ServerLinkState
import io.qwenpaw.node.ui.theme.QwenIcons
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private data class FrameCropRequest(
    val kind: AgentPresentationStore.Kind,
    val bitmap: Bitmap,
    val mode: FrameCropMode,
    val initialFrame: AgentBackgroundFrame,
)

@Composable
fun AgentProfileScreen(
    agent: AgentDto,
    presentationStore: AgentPresentationStore,
    instanceId: String,
    defaultAgentAvatarFile: java.io.File? = null,
    chats: List<io.qwenpaw.node.data.model.ChatSpecDto> = emptyList(),
    connection: Connection? = null,
    agentDataSupported: Boolean = false,
    instanceName: String = "",
    instanceAddress: String = "",
    instanceAlias: String? = null,
    previewServer: HomeServerUi? = null,
    previewModelLabel: String? = null,
    previewApprovalLevel: String? = null,
    pluginDataStore: io.qwenpaw.node.localplugin.store.PluginDataStore? = null,
    pluginIds: List<String> = emptyList(),
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    fun pluginDataSnapshot(): Map<String, ByteArray> = pluginDataStore?.let { store ->
        pluginIds.associateWith { id -> store.exportJson(id).toByteArray() }
    }.orEmpty()
    val scope = rememberCoroutineScope()
    val presentationVersion by presentationStore.version.collectAsState()
    var presentation by remember(agent.id, instanceId, presentationVersion) {
        mutableStateOf(presentationStore.get(instanceId, agent.id))
    }
    var darkPreview by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingKind by remember { mutableStateOf<AgentPresentationStore.Kind?>(null) }
    var cropRequest by remember { mutableStateOf<FrameCropRequest?>(null) }
    var enterSheet by remember { mutableStateOf(false) }
    var chatSheet by remember { mutableStateOf(false) }
    var pendingOverwrite by remember { mutableStateOf<ByteArray?>(null) }
    var transferBusy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val readFailed = stringResource(R.string.agent_profile_read_failed)
    val invalidBundle = stringResource(R.string.agent_local_data_invalid)
    val exportedMessage = stringResource(R.string.agent_local_data_exported)
    val importedMessage = stringResource(R.string.agent_local_data_imported)
    val uploadedMessage = stringResource(R.string.agent_local_data_uploaded)
    val downloadedMessage = stringResource(R.string.agent_local_data_downloaded)
    val api = remember { QwenPawApi() }
    val downloadClient = remember { DownloadClient(QwenPawApi.defaultClient()) }
    var cropOverlayActive by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(
        enabled = cropRequest == null && !cropOverlayActive,
        onBack = onBack,
    )

    fun setEnterMode(newChat: Boolean, chatId: String?) {
        presentationStore.update(instanceId, agent.id) {
            it.copy(enterNewChat = newChat, enterChatId = chatId)
        }
        presentation = presentationStore.get(instanceId, agent.id)
    }

    suspend fun saveCrop(request: FrameCropRequest, result: FrameCropResult) {
        val isAvatar = request.kind == AgentPresentationStore.Kind.AVATAR
        val bytes = withContext(Dispatchers.IO) {
            runCatching {
                val out = ByteArrayOutputStream()
                if (isAvatar) {
                    val rect = result.sourceRect ?: return@runCatching null
                    val square = Bitmap.createBitmap(
                        request.bitmap,
                        rect[0],
                        rect[1],
                        rect[2],
                        rect[3],
                    )
                    val scaled = Bitmap.createScaledBitmap(
                        square,
                        AvatarStore.OUTPUT_SIZE,
                        AvatarStore.OUTPUT_SIZE,
                        true,
                    )
                    scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
                } else {
                    request.bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
                out.toByteArray()
            }.getOrNull()
        }
        val updated = bytes?.let {
            withContext(Dispatchers.IO) {
                presentationStore.saveImage(
                    instanceId = instanceId,
                    agentId = agent.id,
                    kind = request.kind,
                    bytes = it,
                    frame = if (isAvatar) null else result.frame,
                )
            }
        }
        if (updated == null) {
            error = readFailed
        } else {
            presentation = updated
            error = null
        }
        cropRequest = null
    }

    fun openAdjust(kind: AgentPresentationStore.Kind) {
        val name = when (kind) {
            AgentPresentationStore.Kind.LIGHT_BACKGROUND -> presentation.lightBackgroundFile
            AgentPresentationStore.Kind.DARK_BACKGROUND -> presentation.darkBackgroundFile
            else -> null
        }
        val file = presentationStore.file(name) ?: return
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { file.readBytes() }.getOrNull()
            }
            if (bytes == null) {
                error = readFailed
                return@launch
            }
            val bitmap = withContext(Dispatchers.IO) { AvatarIntake.decode(bytes, 2560) }
            if (bitmap == null) {
                error = readFailed
                return@launch
            }
            cropRequest = FrameCropRequest(
                kind = kind,
                bitmap = bitmap,
                mode = FrameCropMode.BACKGROUND,
                initialFrame = presentationStore.backgroundFrame(
                    instanceId = instanceId,
                    agentId = agent.id,
                    darkTheme = kind == AgentPresentationStore.Kind.DARK_BACKGROUND,
                ),
            )
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val kind = pendingKind
        pendingKind = null
        if (uri == null || kind == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) {
                error = readFailed
                return@launch
            }
            val maxSize = if (kind == AgentPresentationStore.Kind.AVATAR) 1024 else 2560
            val bitmap = withContext(Dispatchers.IO) { AvatarIntake.decode(bytes, maxSize) }
            if (bitmap == null) {
                error = readFailed
                return@launch
            }
            cropRequest = FrameCropRequest(
                kind = kind,
                bitmap = bitmap,
                mode = if (kind == AgentPresentationStore.Kind.AVATAR) {
                    FrameCropMode.AVATAR
                } else {
                    FrameCropMode.BACKGROUND
                },
                initialFrame = AgentBackgroundFrame.DEFAULT,
            )
        }
    }

    fun applyLocalBundle(bytes: ByteArray) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                presentationStore.importBundle(instanceId, agent.id, bytes, pluginDataStore)
            }
            if (ok) {
                presentation = presentationStore.get(instanceId, agent.id)
                error = null
                status = importedMessage
            } else {
                error = invalidBundle
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(presentationStore.exportBundle(instanceId, agent.id, pluginDataSnapshot()))
                    } ?: error("no output stream")
                }.isSuccess
            }
            if (ok) {
                error = null
                status = exportedMessage
            } else {
                error = readFailed
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            when {
                bytes == null -> error = readFailed
                AgentLocalDataCodec.decode(bytes) == null -> error = invalidBundle
                presentationStore.hasLocalBackground(instanceId, agent.id) -> pendingOverwrite = bytes
                else -> applyLocalBundle(bytes)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
        QwenTopBar(
            title = stringResource(R.string.agent_edit_scope_local),
            subtitle = stringResource(R.string.agent_edit_scope_local_hint),
            onBack = { if (!cropOverlayActive) onBack() },
        )
        QwenPage(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 12.dp, bottom = 20.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            val hasCustomAvatar = presentation.avatarFile != null
            ImageSettingRow(
                label = stringResource(R.string.agent_profile_avatar),
                model = presentationStore.file(presentation.avatarFile)
                    ?: defaultAgentAvatarFile,
                circular = true,
                hasCustom = hasCustomAvatar,
                removeLabel = stringResource(R.string.agent_profile_restore),
                onPick = {
                    pendingKind = AgentPresentationStore.Kind.AVATAR
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onRemove = {
                    presentationStore.clearImage(instanceId, agent.id, AgentPresentationStore.Kind.AVATAR)
                    presentation = presentationStore.get(instanceId, agent.id)
                },
            )
            if (!hasCustomAvatar) {
                Text(
                    text = stringResource(R.string.agent_profile_avatar_fallback),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 4.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            ImageSettingRow(
                label = stringResource(R.string.agent_profile_light_bg),
                model = presentationStore.file(presentation.lightBackgroundFile),
                circular = false,
                onAdjust = { openAdjust(AgentPresentationStore.Kind.LIGHT_BACKGROUND) },
                onPick = {
                    pendingKind = AgentPresentationStore.Kind.LIGHT_BACKGROUND
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onRemove = {
                    presentationStore.clearImage(instanceId, agent.id, AgentPresentationStore.Kind.LIGHT_BACKGROUND)
                    presentation = presentationStore.get(instanceId, agent.id)
                },
            )
            Spacer(Modifier.height(8.dp))
            ImageSettingRow(
                label = stringResource(R.string.agent_profile_dark_bg),
                model = presentationStore.file(presentation.darkBackgroundFile),
                circular = false,
                onAdjust = { openAdjust(AgentPresentationStore.Kind.DARK_BACKGROUND) },
                onPick = {
                    pendingKind = AgentPresentationStore.Kind.DARK_BACKGROUND
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onRemove = {
                    presentationStore.clearImage(instanceId, agent.id, AgentPresentationStore.Kind.DARK_BACKGROUND)
                    presentation = presentationStore.get(instanceId, agent.id)
                },
            )

            Spacer(Modifier.height(16.dp))
            QwenSectionHeader(stringResource(R.string.agent_profile_enter_mode_title))
            QwenCard {
                val picked = chats.firstOrNull { it.id == presentation.enterChatId }
                val modeLabel = when {
                    presentation.enterNewChat -> stringResource(R.string.chatlist_new_chat)
                    picked != null -> stringResource(
                        R.string.agent_profile_enter_pick_value,
                        picked.name.ifBlank { picked.id },
                    )
                    else -> stringResource(R.string.agent_profile_enter_ask)
                }
                QwenListRow(
                    title = modeLabel,
                    subtitle = stringResource(R.string.agent_profile_enter_mode_subtitle),
                    onClick = { enterSheet = true },
                ) {
                    Icon(
                        imageVector = QwenIcons.chevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            QwenSectionHeader(stringResource(R.string.agent_local_data_title))
            QwenCard {
                Column {
                    QwenListRow(
                        title = stringResource(R.string.agent_local_data_export),
                        subtitle = stringResource(R.string.agent_local_data_export_hint),
                        onClick = {
                            exportLauncher.launch(
                                AgentExportName.fileName(
                                    alias = instanceAlias,
                                    address = instanceAddress,
                                    instanceName = instanceName,
                                    agentId = agent.id,
                                ),
                            )
                        },
                    ) {
                        Icon(
                            imageVector = QwenIcons.chevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    QwenListRow(
                        title = stringResource(R.string.agent_local_data_import),
                        subtitle = stringResource(R.string.agent_local_data_import_hint),
                        onClick = { importLauncher.launch(arrayOf("application/zip")) },
                    ) {
                        Icon(
                            imageVector = QwenIcons.chevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    if (agentDataSupported && connection != null) {
                        QwenListRow(
                            title = stringResource(R.string.agent_local_data_upload),
                            subtitle = if (transferBusy) {
                                stringResource(R.string.agent_local_data_working)
                            } else {
                                stringResource(R.string.agent_local_data_upload_hint)
                            },
                            onClick = {
                                if (transferBusy) return@QwenListRow
                                scope.launch {
                                    transferBusy = true
                                    error = null
                                    status = null
                                    val ok = withContext(Dispatchers.IO) {
                                        runCatching {
                                            api.uploadBridgeAgentData(
                                                connection,
                                                agent.id,
                                                presentationStore.exportBundle(instanceId, agent.id, pluginDataSnapshot()),
                                            )
                                        }.isSuccess
                                    }
                                    transferBusy = false
                                    if (ok) status = uploadedMessage else error = readFailed
                                }
                            },
                        ) {
                            Icon(
                                imageVector = QwenIcons.chevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        QwenListRow(
                            title = stringResource(R.string.agent_local_data_download),
                            subtitle = if (transferBusy) {
                                stringResource(R.string.agent_local_data_working)
                            } else {
                                stringResource(R.string.agent_local_data_download_hint)
                            },
                            onClick = {
                                if (transferBusy) return@QwenListRow
                                scope.launch {
                                    transferBusy = true
                                    error = null
                                    status = null
                                    val bytes = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val out = CappedByteArrayOutputStream(BUNDLE_MAX_BYTES)
                                            downloadClient.download(
                                                api.bridgeAgentDataRequest(connection, agent.id),
                                                out,
                                            )
                                            out.toByteArray()
                                        }.getOrNull()
                                    }
                                    transferBusy = false
                                    when {
                                        bytes == null -> error = readFailed
                                        AgentLocalDataCodec.decode(bytes) == null -> error = invalidBundle
                                        presentationStore.hasLocalBackground(instanceId, agent.id) ->
                                            pendingOverwrite = bytes
                                        else -> applyLocalBundle(bytes)
                                    }
                                }
                            },
                        ) {
                            Icon(
                                imageVector = QwenIcons.chevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
            status?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(16.dp))
            QwenSectionHeader(stringResource(R.string.agent_profile_preview_title))
            Text(
                text = stringResource(R.string.agent_profile_preview_agent_card),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            ProfilePreview(
                agent = agent,
                instanceId = instanceId,
                presentation = presentation,
                presentationStore = presentationStore,
                defaultAgentAvatarFile = defaultAgentAvatarFile,
                dark = darkPreview,
                name = agent.name,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QwenChip(
                    label = stringResource(R.string.agent_profile_light_bg),
                    selected = !darkPreview,
                    onClick = { darkPreview = false },
                )
                QwenChip(
                    label = stringResource(R.string.agent_profile_dark_bg),
                    selected = darkPreview,
                    onClick = { darkPreview = true },
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.agent_profile_preview_home_card),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            Text(
                text = stringResource(R.string.agent_profile_preview_home_card_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            HomeConnectionPreview(
                agent = agent,
                instanceId = instanceId,
                presentation = presentation,
                presentationStore = presentationStore,
                defaultAgentAvatarFile = defaultAgentAvatarFile,
                dark = darkPreview,
                name = agent.name,
                previewModelLabel = previewModelLabel,
                previewApprovalLevel = previewApprovalLevel,
                server = previewServer ?: HomeServerUi(
                    name = instanceName.ifBlank {
                        stringResource(R.string.agent_profile_preview_home_server)
                    },
                    address = instanceAddress,
                    addressAlias = instanceAlias,
                    version = null,
                    pluginVersion = null,
                    connected = false,
                    link = ServerLinkState.UNKNOWN,
                ),
            )

            Spacer(Modifier.height(16.dp))
            QwenSectionHeader(stringResource(R.string.agent_profile_opacity))
            Slider(
                value = presentation.opacity,
                onValueChange = { value ->
                    val next = presentation.copy(opacity = value).normalized()
                    presentation = next
                    presentationStore.update(instanceId, agent.id) { current -> current.copy(opacity = value) }
                },
                valueRange = 0f..1f,
            )
            Text(
                text = stringResource(R.string.agent_profile_blur) + " " +
                    presentation.blurDp.roundToInt().toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = presentation.blurDp,
                onValueChange = { value ->
                    val next = presentation.copy(blurDp = value).normalized()
                    presentation = next
                    presentationStore.update(instanceId, agent.id) { current -> current.copy(blurDp = value) }
                },
                valueRange = 0f..10f,
            )
            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }

    if (enterSheet) {
        io.qwenpaw.node.ui.design.QwenActionSheet(
            title = stringResource(R.string.agent_profile_enter_mode_title),
            actions = listOf(
                io.qwenpaw.node.ui.design.QwenSheetAction(
                    label = stringResource(R.string.agent_profile_enter_ask),
                    selected = !presentation.enterNewChat && presentation.enterChatId == null,
                    onClick = {
                        setEnterMode(false, null)
                        enterSheet = false
                    },
                ),
                io.qwenpaw.node.ui.design.QwenSheetAction(
                    label = stringResource(R.string.chatlist_new_chat),
                    selected = presentation.enterNewChat,
                    onClick = {
                        setEnterMode(true, null)
                        enterSheet = false
                    },
                ),
                io.qwenpaw.node.ui.design.QwenSheetAction(
                    label = stringResource(R.string.agent_profile_enter_pick),
                    selected = presentation.enterChatId != null,
                    onClick = {
                        enterSheet = false
                        chatSheet = true
                    },
                ),
            ),
            onDismiss = { enterSheet = false },
        )
    }

    if (chatSheet) {
        io.qwenpaw.node.ui.design.QwenActionSheet(
            title = stringResource(R.string.agent_profile_enter_pick),
            actions = chats.map { chat ->
                io.qwenpaw.node.ui.design.QwenSheetAction(
                    label = chat.name.ifBlank { chat.id },
                    icon = QwenIcons.messageSquare,
                    selected = presentation.enterChatId == chat.id,
                    onClick = {
                        setEnterMode(false, chat.id)
                        chatSheet = false
                    },
                )
            },
            onDismiss = { chatSheet = false },
        )
    }

    pendingOverwrite?.let { bytes ->
        ChoiceDialog(
            title = stringResource(R.string.agent_local_data_overwrite_title),
            message = stringResource(R.string.agent_local_data_overwrite_message),
            choices = listOf(stringResource(R.string.agent_local_data_overwrite_confirm)),
            onPick = {
                pendingOverwrite = null
                applyLocalBundle(bytes)
            },
            onDismiss = { pendingOverwrite = null },
        )
    }

    PageOverlay(
        targetState = cropRequest,
        contentKey = { crop -> "${crop.kind}-${crop.mode}-${crop.initialFrame}" },
        label = "agent-profile-crop",
        onActiveChange = { cropOverlayActive = it },
    ) { crop ->
        DisposableEffect(crop) {
            onDispose { crop.bitmap.recycle() }
        }
        val cropImage = remember(crop) { crop.bitmap.asImageBitmap() }
        FrameCropScreen(
            image = cropImage,
            mode = crop.mode,
            title = stringResource(
                if (crop.mode == FrameCropMode.AVATAR) {
                    R.string.avatar_crop_title
                } else {
                    R.string.agent_profile_background_crop_title
                },
            ),
            initialFrame = crop.initialFrame,
            onCancel = { cropRequest = null },
            onConfirm = { result -> saveCrop(crop, result) },
        )
    }
    }
}

@Composable
private fun ProfilePreview(
    agent: AgentDto,
    instanceId: String,
    presentation: AgentPresentation,
    presentationStore: AgentPresentationStore,
    defaultAgentAvatarFile: java.io.File?,
    dark: Boolean,
    name: String,
) {
    val background = presentationStore.backgroundSelection(instanceId, agent.id, dark)
    val avatar = presentationStore.file(presentation.avatarFile) ?: defaultAgentAvatarFile
    val shape = RoundedCornerShape(16.dp)
    val surface = MaterialTheme.colorScheme.surface
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        if (background != null) {
            AgentBackgroundImage(
                file = background.file,
                frame = background.frame,
                opacity = presentation.opacity,
                blurDp = presentation.blurDp,
                modifier = Modifier.matchParentSize(),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (avatar != null) {
                    AsyncImage(
                        model = avatar,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Image(
                        painter = painterResource(R.drawable.agent_default),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            val previewDescription = pureAgentDescription(agent.description)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (previewDescription.isNotBlank()) {
                    Text(
                        text = previewDescription,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeConnectionPreview(
    agent: AgentDto,
    instanceId: String,
    presentation: AgentPresentation,
    presentationStore: AgentPresentationStore,
    defaultAgentAvatarFile: java.io.File?,
    dark: Boolean,
    name: String,
    previewModelLabel: String?,
    previewApprovalLevel: String?,
    server: HomeServerUi,
) {
    val background = presentationStore.backgroundSelection(instanceId, agent.id, dark)
    val avatar = presentationStore.file(presentation.avatarFile) ?: defaultAgentAvatarFile
    val role = when {
        agent.id == "default" || agent.name.equals("Default", ignoreCase = true) ->
            stringResource(R.string.home_default_agent_role)
        else -> pureAgentDescription(agent.description).take(40)
    }
    val approvalLabel = when (previewApprovalLevel?.uppercase()) {
        "STRICT" -> stringResource(R.string.chattop_approval_strict)
        "SMART" -> stringResource(R.string.chattop_approval_smart)
        "JEV" -> stringResource(R.string.chattop_approval_jev)
        "AUTO" -> stringResource(R.string.chattop_approval_auto)
        "OFF" -> stringResource(R.string.chattop_approval_off)
        else -> ""
    }
    HomeConnectionCard(
        server = server,
        agent = HomeAgentUi(
            id = agent.id,
            name = name,
            role = role,
            model = previewModelLabel?.takeIf { it.isNotBlank() }
                ?: agent.activeModel?.model.orEmpty(),
            approvalLabel = approvalLabel,
            thinkingLabel = "",
            avatarFile = avatar,
            backgroundFile = background?.file,
            backgroundFrame = background?.frame ?: AgentBackgroundFrame.DEFAULT,
            opacity = presentation.opacity,
            blurDp = presentation.blurDp,
        ),
        showServer = true,
        showAgent = true,
        hasAgents = false,
        onSwitchServer = {},
        onRefreshLink = {},
        onOpenDiagnostics = {},
        onContinue = {},
        onNewChat = {},
        onSwitchAgent = {},
    )
}

@Composable
private fun ImageSettingRow(
    label: String,
    model: File?,
    circular: Boolean,
    hasCustom: Boolean = model != null,
    removeLabel: String? = null,
    onAdjust: (() -> Unit)? = null,
    onPick: () -> Unit,
    onRemove: () -> Unit,
) {
    QwenCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val shape = if (circular) CircleShape else RoundedCornerShape(10.dp)
            Box(
                modifier = Modifier
                    .size(if (circular) 48.dp else 72.dp)
                    .then(if (circular) Modifier else Modifier.height(48.dp))
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (model != null) {
                    AsyncImage(
                        model = model,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (circular) {
                    Image(
                        painter = painterResource(R.drawable.agent_default),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    androidx.compose.material3.Icon(
                        imageVector = io.qwenpaw.node.ui.theme.QwenIcons.image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            if (hasCustom && onAdjust != null) {
                Icon(
                    imageVector = QwenIcons.settings,
                    contentDescription = stringResource(R.string.agent_profile_adjust_frame),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onAdjust)
                        .padding(7.dp),
                )
                Spacer(Modifier.width(8.dp))
            }
            if (hasCustom) {
                TextButton(onClick = onRemove) {
                    Text(removeLabel ?: stringResource(R.string.agent_profile_remove))
                }
            }
            TextButton(onClick = onPick) {
                Text(stringResource(R.string.agent_profile_pick))
            }
        }
    }
}
