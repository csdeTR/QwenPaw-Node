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
import io.qwenpaw.node.avatar.AgentBackgroundFrame
import io.qwenpaw.node.avatar.AvatarIntake
import io.qwenpaw.node.avatar.AvatarStore
import io.qwenpaw.node.avatar.FrameCropMode
import io.qwenpaw.node.avatar.FrameCropResult
import io.qwenpaw.node.avatar.FrameCropScreen
import io.qwenpaw.node.data.model.AgentDto
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenChip
import io.qwenpaw.node.ui.design.QwenListRow
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenStickyActionBar
import io.qwenpaw.node.ui.design.QwenSwitchRow
import io.qwenpaw.node.ui.design.QwenTopBar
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
    defaultAgentAvatarFile: java.io.File? = null,
    chats: List<io.qwenpaw.node.data.model.ChatSpecDto> = emptyList(),
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val presentationVersion by presentationStore.version.collectAsState()
    var presentation by remember(agent.id, presentationVersion) {
        mutableStateOf(presentationStore.get(agent.id))
    }
    var darkPreview by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingKind by remember { mutableStateOf<AgentPresentationStore.Kind?>(null) }
    var cropRequest by remember { mutableStateOf<FrameCropRequest?>(null) }
    var enterSheet by remember { mutableStateOf(false) }
    var chatSheet by remember { mutableStateOf(false) }
    val readFailed = stringResource(R.string.agent_profile_read_failed)
    androidx.activity.compose.BackHandler(enabled = cropRequest == null, onBack = onBack)

    fun setEnterMode(newChat: Boolean, chatId: String?) {
        presentationStore.update(agent.id) {
            it.copy(enterNewChat = newChat, enterChatId = chatId)
        }
        presentation = presentationStore.get(agent.id)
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
        request.bitmap.recycle()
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

    val crop = cropRequest
    if (crop != null) {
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
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        QwenTopBar(
            title = stringResource(R.string.agent_edit_scope_local),
            subtitle = stringResource(R.string.agent_edit_scope_local_hint),
            onBack = onBack,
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
                    presentationStore.clearImage(agent.id, AgentPresentationStore.Kind.AVATAR)
                    presentation = presentationStore.get(agent.id)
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
                    presentationStore.clearImage(agent.id, AgentPresentationStore.Kind.LIGHT_BACKGROUND)
                    presentation = presentationStore.get(agent.id)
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
                    presentationStore.clearImage(agent.id, AgentPresentationStore.Kind.DARK_BACKGROUND)
                    presentation = presentationStore.get(agent.id)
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
            ProfilePreview(
                agent = agent,
                presentation = presentation,
                presentationStore = presentationStore,
                defaultAgentAvatarFile = defaultAgentAvatarFile,
                dark = darkPreview,
                name = agent.name.ifBlank { agent.id },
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

            Spacer(Modifier.height(16.dp))
            QwenSectionHeader(stringResource(R.string.agent_profile_opacity))
            Slider(
                value = presentation.opacity,
                onValueChange = { value ->
                    val next = presentation.copy(opacity = value).normalized()
                    presentation = next
                    presentationStore.update(agent.id) { current -> current.copy(opacity = value) }
                },
                valueRange = 0f..1f,
            )
            QwenSwitchRow(
                title = stringResource(R.string.agent_profile_background_scrim),
                subtitle = stringResource(R.string.agent_profile_background_scrim_hint),
                checked = presentation.backgroundScrim,
                onCheckedChange = { checked ->
                    val next = presentation.copy(backgroundScrim = checked).normalized()
                    presentation = next
                    presentationStore.update(agent.id) { current ->
                        current.copy(backgroundScrim = checked)
                    }
                },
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
                    presentationStore.update(agent.id) { current -> current.copy(blurDp = value) }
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
}

@Composable
private fun ProfilePreview(
    agent: AgentDto,
    presentation: AgentPresentation,
    presentationStore: AgentPresentationStore,
    defaultAgentAvatarFile: java.io.File?,
    dark: Boolean,
    name: String,
) {
    val background = presentationStore.backgroundSelection(agent.id, dark)
    val avatar = presentationStore.file(presentation.avatarFile) ?: defaultAgentAvatarFile
    val shape = RoundedCornerShape(16.dp)
    val surface = MaterialTheme.colorScheme.surface
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(MaterialTheme.colorScheme.secondaryContainer, surface),
                ),
            )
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
        if (background != null && presentation.backgroundScrim) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(surface.copy(alpha = 0.92f), surface.copy(alpha = 0.55f)),
                        ),
                    ),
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
            val previewDescription = if (" | " in agent.description) {
                agent.description.substringBefore(" | ")
            } else {
                agent.description
            }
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
