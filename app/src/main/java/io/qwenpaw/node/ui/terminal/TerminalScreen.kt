package io.qwenpaw.node.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.terminal.TerminalConnection
import io.qwenpaw.node.data.terminal.TerminalShell
import io.qwenpaw.node.data.terminal.TerminalSource
import android.widget.Toast
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.theme.QwenIcons
import io.qwenpaw.node.ui.workspace.IconCircle
import org.connectbot.terminal.Terminal
import org.connectbot.terminal.TerminalEmulator
import org.connectbot.terminal.VTermKey

/** 终端页的动作集合。参数很多，打包后 `MainActivity` 只组装一次。 */
data class TerminalActions(
    val open: () -> Unit,
    val chooseLocal: () -> Unit,
    val chooseSsh: () -> Unit,
    val chooseDirect: () -> Unit,
    val switchSource: () -> Unit,
    val dismissSource: () -> Unit,
    val newTab: () -> Unit,
    val selectTab: (String) -> Unit,
    val closeActive: () -> Unit,
    val onLeave: () -> Unit,
    val respondHostKey: (Boolean) -> Unit,
    val clearHostKey: () -> Unit,
    val dismissNotice: () -> Unit,
    val dismissError: () -> Unit,
    val reconnect: () -> Unit,
    val selectShell: (TerminalShell) -> Unit,
    val setAsDefault: (Boolean) -> Unit,
    val setFontSize: (Int) -> Unit,
    val renameTab: (String, String) -> Unit,
)

@Composable
fun TerminalScreen(
    state: TerminalUiState,
    actions: TerminalActions,
    onBack: () -> Unit,
    /** 作为底栏一级页时不显示返回按钮；从控制台等二级入口进入时才显示。 */
    showBack: Boolean = true,
) {
    val activeTab = state.activeTab
    val emulator = activeTab?.emulator
    val connection = activeTab?.connection ?: TerminalConnection.Idle
    val sticky = remember { StickyModifierManager() }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val clipboard = LocalClipboardManager.current
    val density = LocalDensity.current
    // 键盘动画期间冻结 termlib 的行列重排，稳定后一次提交，避免逐行隐藏/显示。
    val imeSettle = rememberImeSettleState()
    val reflowController = remember(activeTab?.id) { TerminalReflowController() }
    val latestFontSize by rememberUpdatedState(state.fontSizeSp)
    val latestActions by rememberUpdatedState(actions)
    val latestReflow by rememberUpdatedState(reflowController)
    // Scaffold 的 padding 已经包含导航栏；IME 高度本身含导航栏，舞台基线只留导航栏，
    // 键盘高度作为舞台内部让位，避免与 IME 重复相加。
    val navigationBarsBottom = WindowInsets.navigationBars.getBottom(density)
    val settledImePx = imeSettle.bottomPx
    // 底栏只预留自身高度；导航栏由舞台基线统一让出。键盘高度已包含导航栏，只留额外部分。
    val stageBaseInsetPx = navigationBarsBottom
    val stageExtraInsetPx = terminalStageExtraInset(settledImePx, navigationBarsBottom)
    val terminalViewport = remember(emulator, sticky, focusRequester, keyboard, clipboard) {
        emulator?.let {
            TerminalViewportState(it, sticky, focusRequester, keyboard, clipboard)
        }
    }
    var confirmClose by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<TerminalTab?>(null) }

    LaunchedEffect(Unit) { actions.open() }
    DisposableEffect(Unit) {
        onDispose { actions.onLeave() }
    }
    LaunchedEffect(state.activeTabId) {
        sticky.clearAll()
        runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(reflowController, emulator, state.fontSizeSp) {
        if (emulator != null) reflowController.applyPending(emulator)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TerminalTopBar(
                state = state,
                showBack = showBack,
                // 离开终端时收起输入法：终端页刚获得焦点，直接 pop 会让键盘
                // 留在来源页上，把对话列表盖住。
                onBack = {
                    keyboard?.hide()
                    onBack()
                },
                onSwitch = actions.switchSource,
                onNew = actions.newTab,
                onClose = {
                    if (connection is TerminalConnection.Exited) {
                        actions.closeActive()
                    } else {
                        confirmClose = true
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (state.tabs.size > 1) {
                TerminalTabs(
                    tabs = state.tabs,
                    activeTabId = state.activeTabId,
                    onSelect = actions.selectTab,
                    onRename = { renameTarget = it },
                )
            }

            state.error?.let { message ->
                NoticeStrip(
                    text = message,
                    isError = true,
                    onDismiss = actions.dismissError,
                    actionLabel = stringResource(R.string.action_retry),
                    onAction = actions.reconnect,
                )
            }
            state.notice?.let { message ->
                NoticeStrip(
                    text = message,
                    isError = false,
                    onDismiss = actions.dismissNotice,
                    actionLabel = null,
                    onAction = {},
                )
            }

            when (val current = connection) {
                is TerminalConnection.Failed -> {
                    // 用资源里的完整句子匹配而不是写死中文：换语言后这条分支仍成立，
                    // 多地址汇总失败时消息里也包含同一句。
                    val hostKeyChanged =
                        current.message.contains(stringResource(R.string.ssh_error_host_key_changed))
                    NoticeStrip(
                        text = current.message,
                        isError = true,
                        onDismiss = null,
                        actionLabel = if (hostKeyChanged) {
                            stringResource(R.string.terminal_action_clear_host_key)
                        } else {
                            stringResource(R.string.terminal_action_reconnect)
                        },
                        onAction = {
                            if (hostKeyChanged) {
                                actions.clearHostKey()
                                actions.reconnect()
                            } else {
                                actions.reconnect()
                            }
                        },
                    )
                }
                is TerminalConnection.Exited -> {
                    val code = current.code
                    NoticeStrip(
                        text = if (code != null) {
                            stringResource(R.string.terminal_exited_with_code, code)
                        } else {
                            stringResource(R.string.terminal_exited)
                        },
                        isError = false,
                        onDismiss = null,
                        actionLabel = stringResource(R.string.terminal_action_reopen),
                        onAction = actions.reconnect,
                    )
                }
                TerminalConnection.Connecting -> Text(
                    text = stringResource(R.string.terminal_connecting),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                )
                else -> Unit
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(bottom = with(density) { stageBaseInsetPx.toDp() })
                    .background(if (emulator != null) Color.Black else Color.Transparent),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = with(density) { stageExtraInsetPx.toDp() }),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .pointerInput(emulator) {
                        val terminal = emulator ?: return@pointerInput
                        awaitEachGesture {
                            awaitFirstDown(
                                requireUnconsumed = false,
                                pass = PointerEventPass.Initial,
                            )
                            var pinching = false
                            var primaryId: PointerId? = null
                            var secondaryId: PointerId? = null
                            var startSpan = 0f
                            var startSize = 0
                            var targetSize = 0
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val pressed = event.changes.filter { it.pressed }
                                if (!pinching && pressed.size >= 2) {
                                    pinching = true
                                    primaryId = pressed[0].id
                                    secondaryId = pressed[1].id
                                    startSpan = (pressed[0].position - pressed[1].position).getDistance()
                                    startSize = latestFontSize
                                    targetSize = startSize
                                }
                                if (pinching) {
                                    val first = event.changes.firstOrNull {
                                        it.id == primaryId && it.pressed
                                    }
                                    val second = event.changes.firstOrNull {
                                        it.id == secondaryId && it.pressed
                                    }
                                    if (first != null && second != null) {
                                        val span = (first.position - second.position).getDistance()
                                        val nextSize = pinchFontSize(startSize, startSpan, span)
                                        if (nextSize != targetSize) {
                                            if (!latestReflow.hasPending()) {
                                                latestReflow.capture(terminal)
                                            }
                                            targetSize = nextSize
                                            latestActions.setFontSize(targetSize)
                                        }
                                    }
                                    // 吞掉多指事件，避免 termlib 进入临时放大或触发选区。
                                    event.changes.forEach { it.consume() }
                                }
                                if (pressed.isEmpty()) break
                            }
                        }
                    },
            ) {
                when {
                    state.loading -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }

                    state.tabs.isEmpty() -> EmptyTerminal(onChoose = actions.switchSource)

                    activeTab != null && terminalViewport != null -> key(
                        activeTab.id,
                        state.fontSizeSp,
                    ) {
                        TerminalViewportHost(
                            viewport = terminalViewport,
                            fontSizeSp = state.fontSizeSp,
                            resizeSuspended = imeSettle.suspended,
                        )
                    }

                    activeTab != null && emulator == null -> Box(
                        modifier = Modifier.fillMaxSize(),
                    )

                    else -> EmptyTerminal(onChoose = actions.switchSource)
                }
            }

                    if (emulator != null) {
                        KeyBarHost(
                            modifiers = sticky,
                            emulator = emulator,
                            canChangeFont = state.fontSizeSp in FONT_MIN..FONT_MAX,
                            onFontDecrease = {
                                if (!reflowController.hasPending()) reflowController.capture(emulator)
                                actions.setFontSize(state.fontSizeSp - 1)
                            },
                            onFontIncrease = {
                                if (!reflowController.hasPending()) reflowController.capture(emulator)
                                actions.setFontSize(state.fontSizeSp + 1)
                            },
                            onPaste = {
                                clipboard.getText()?.text?.let(emulator::pasteText)
                            },
                            settledImePx = settledImePx,
                            navigationBarsPx = navigationBarsBottom,
                        )
                    }
                }
            }
        }
    }

    if (state.sourceDialog) {
        TerminalSourceDialog(state = state, actions = actions)
    }

    renameTarget?.let { tab ->
        var draft by remember(tab.id) { mutableStateOf(tab.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(stringResource(R.string.terminal_rename_title)) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.terminal_rename_label)) },
                )
            },
            confirmButton = {
                TextButton(
                    enabled = draft.isNotBlank(),
                    onClick = {
                        actions.renameTab(tab.id, draft)
                        renameTarget = null
                    },
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    state.hostKeyPrompt?.let { prompt ->
        AlertDialog(
            onDismissRequest = { actions.respondHostKey(false) },
            title = { Text(stringResource(R.string.terminal_host_key_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.terminal_host_key_message))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "${prompt.keyType}  ${prompt.host}:${prompt.port}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        prompt.fingerprint,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(R.string.terminal_host_key_warning),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { actions.respondHostKey(true) }) {
                    Text(stringResource(R.string.terminal_host_key_trust))
                }
            },
            dismissButton = {
                TextButton(onClick = { actions.respondHostKey(false) }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (confirmClose) {
        io.qwenpaw.node.ui.common.DestructiveActionDialog(
            title = stringResource(R.string.terminal_close_title),
            message = if (activeTab?.source == TerminalSource.LOCAL) {
                stringResource(R.string.terminal_close_local_message)
            } else {
                stringResource(R.string.terminal_close_ssh_message)
            },
            impacts = listOf(stringResource(R.string.terminal_close_impact)),
            confirmLabel = stringResource(R.string.action_close),
            undoable = false,
            onConfirm = {
                confirmClose = false
                actions.closeActive()
            },
            onDismiss = { confirmClose = false },
        )
    }
}

/** 传给终端子树的稳定依赖，避免兄弟状态变化连带重组 termlib Canvas。 */
@Stable
private class TerminalViewportState(
    val emulator: TerminalEmulator,
    val sticky: StickyModifierManager,
    val focusRequester: FocusRequester,
    val keyboard: SoftwareKeyboardController?,
    val clipboard: ClipboardManager,
)

@Composable
private fun TerminalViewportHost(
    viewport: TerminalViewportState,
    fontSizeSp: Int,
    resizeSuspended: Boolean,
) {
    val emulator = viewport.emulator
    val onTerminalTap: () -> Unit = remember(viewport) {
        {
            viewport.focusRequester.requestFocus()
            val keyboard = viewport.keyboard
            if (keyboard != null) keyboard.show()
        }
    }
    val onPasteRequest: () -> Unit = remember(viewport) {
        {
            val text = viewport.clipboard.getText()?.text
            if (text != null) emulator.pasteText(text)
        }
    }
    Terminal(
        terminalEmulator = emulator,
        modifier = Modifier.fillMaxSize(),
        initialFontSize = fontSizeSp.sp,
        minFontSize = 9.sp,
        maxFontSize = 24.sp,
        keyboardEnabled = true,
        showSoftKeyboard = true,
        focusRequester = viewport.focusRequester,
        modifierManager = viewport.sticky,
        onTerminalTap = onTerminalTap,
        onPasteRequest = onPasteRequest,
        onPageGesture = null,
        resizeSuspended = resizeSuspended,
    )
}

/**
 * 键栏只在布局放置阶段读实时 IME 高度并位移自身；
 * 终端容器与组合树不随键盘动画逐帧重组或重排。
 */
@Composable
private fun KeyBarHost(
    modifiers: StickyModifierManager,
    emulator: TerminalEmulator,
    canChangeFont: Boolean,
    onFontDecrease: () -> Unit,
    onFontIncrease: () -> Unit,
    onPaste: () -> Unit,
    settledImePx: Int,
    navigationBarsPx: Int,
) {
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .offset {
                IntOffset(
                    x = 0,
                    y = terminalKeyBarOffset(
                        liveImePx = imeInsets.getBottom(density),
                        settledImePx = settledImePx,
                        navigationBarsPx = navigationBarsPx,
                    ),
                )
            }
            .background(MaterialTheme.colorScheme.background),
    ) {
        KeyBar(
            modifiers = modifiers,
            emulator = emulator,
            canChangeFont = canChangeFont,
            onFontDecrease = onFontDecrease,
            onFontIncrease = onFontIncrease,
            onPaste = onPaste,
        )
    }
}

private const val FONT_MIN = 9
private const val FONT_MAX = 24

@Composable
private fun EmptyTerminal(onChoose: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(R.string.terminal_empty_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = onChoose) {
            Text(stringResource(R.string.terminal_choose_source))
        }
    }
}

@Composable
private fun TerminalTopBar(
    state: TerminalUiState,
    showBack: Boolean,
    onBack: () -> Unit,
    onSwitch: () -> Unit,
    onNew: () -> Unit,
    onClose: () -> Unit,
) {
    val defaultTitle = stringResource(R.string.terminal_default_title)
    QwenTopBar(
        title = state.title.ifBlank { defaultTitle },
        subtitle = when (state.source) {
            TerminalSource.LOCAL -> stringResource(R.string.terminal_source_local)
            TerminalSource.SSH_RELAY -> stringResource(R.string.terminal_source_relay)
            TerminalSource.SSH_DIRECT -> stringResource(R.string.terminal_source_direct)
            null -> stringResource(R.string.terminal_source_none)
        },
        onBack = if (showBack) onBack else null,
        actions = {
            io.qwenpaw.node.ui.workspace.IconCircle(
                icon = QwenIcons.plus,
                description = stringResource(R.string.terminal_new_tab),
                onClick = onNew,
                onLongClick = onSwitch,
                enabled = !state.busy && state.canAdd,
            )
            if (state.activeTab != null) {
                io.qwenpaw.node.ui.workspace.IconCircle(
                    icon = QwenIcons.close,
                    description = stringResource(R.string.terminal_close_title),
                    onClick = onClose,
                )
            }
        },
    )
}

@Composable
private fun TerminalTabs(
    tabs: List<TerminalTab>,
    activeTabId: String?,
    onSelect: (String) -> Unit,
    onRename: (TerminalTab) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val defaultTitle = stringResource(R.string.terminal_default_title)
        tabs.forEach { tab ->
            val selected = tab.id == activeTabId
            Text(
                text = tab.title.ifBlank { defaultTitle },
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                    )
                    .combinedClickable(
                        onClick = { onSelect(tab.id) },
                        onLongClick = { onRename(tab) },
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun KeyBar(
    modifiers: StickyModifierManager,
    emulator: TerminalEmulator,
    canChangeFont: Boolean,
    onFontDecrease: () -> Unit,
    onFontIncrease: () -> Unit,
    onPaste: () -> Unit,
) {
    fun sendKey(key: Int) {
        emulator.dispatchKey(modifiers.mask, key)
        modifiers.clearAll()
    }

    fun sendControl(code: Int) {
        emulator.dispatchCharacter(StickyModifierManager.CTRL, code)
        modifiers.clearAll()
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KeyButton("Esc") { sendKey(VTermKey.ESCAPE) }
            KeyButton("Tab") { sendKey(VTermKey.TAB) }
            KeyButton("CTRL", selected = modifiers.ctrl) { modifiers.toggleCtrl() }
            KeyButton("ALT", selected = modifiers.alt) { modifiers.toggleAlt() }
            KeyButton("SHIFT", selected = modifiers.shift) { modifiers.toggleShift() }
            KeyButton("Home") { sendKey(VTermKey.HOME) }
            KeyButton("End") { sendKey(VTermKey.END) }
            KeyButton("PgUp") { sendKey(VTermKey.PAGEUP) }
            KeyButton("PgDn") { sendKey(VTermKey.PAGEDOWN) }
            KeyButton("A-", enabled = canChangeFont, onClick = onFontDecrease)
            KeyButton("A+", enabled = canChangeFont, onClick = onFontIncrease)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KeyButton("Ins") { sendKey(VTermKey.INS) }
            KeyButton("Del") { sendKey(VTermKey.DEL) }
            KeyButton("←") { sendKey(VTermKey.LEFT) }
            KeyButton("↑") { sendKey(VTermKey.UP) }
            KeyButton("↓") { sendKey(VTermKey.DOWN) }
            KeyButton("→") { sendKey(VTermKey.RIGHT) }
            KeyButton("↵") { sendKey(VTermKey.ENTER) }
            KeyButton("⌫") { sendKey(VTermKey.BACKSPACE) }
            KeyButton("Ctrl-C") { sendControl('c'.code) }
            KeyButton("Ctrl-D") { sendControl('d'.code) }
            KeyButton("Ctrl-Z") { sendControl('z'.code) }
            KeyButton(stringResource(R.string.terminal_key_paste), onClick = onPaste)
        }
    }
}

@Composable
private fun KeyButton(
    label: String,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = when {
            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            selected -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surface,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
    )
}

@Composable
private fun TerminalSourceDialog(
    state: TerminalUiState,
    actions: TerminalActions,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = actions.dismissSource,
        title = { Text(stringResource(R.string.terminal_choose_source)) },
        text = {
            Column {
                if (state.shellOptions.size > 1) {
                    Text(
                        stringResource(R.string.terminal_shell_section_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        state.shellOptions.forEach { shell ->
                            FilterChip(
                                selected = state.selectedShell == shell,
                                onClick = {
                                    actions.selectShell(shell)
                                    if (shell == TerminalShell.GIT_BASH) {
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.terminal_git_bash_hint),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                                label = { Text(shellLabel(shell)) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                SourceRow(
                    title = stringResource(R.string.terminal_source_local),
                    description = stringResource(R.string.terminal_source_local_desc),
                    reason = state.localReason,
                    enabled = state.localAvailable,
                    onClick = actions.chooseLocal,
                )
                Spacer(Modifier.height(10.dp))
                SourceRow(
                    title = stringResource(R.string.terminal_source_relay),
                    description = stringResource(R.string.terminal_source_relay_desc),
                    reason = state.sshReason,
                    enabled = state.sshAvailable,
                    onClick = actions.chooseSsh,
                )
                Spacer(Modifier.height(10.dp))
                SourceRow(
                    title = stringResource(R.string.terminal_source_direct),
                    description = stringResource(R.string.terminal_source_direct_desc),
                    reason = state.directReason,
                    hint = state.directHint,
                    enabled = state.directAvailable,
                    onClick = actions.chooseDirect,
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = state.setAsDefault,
                        onCheckedChange = { actions.setAsDefault(it) },
                    )
                    Text(stringResource(R.string.terminal_set_as_default))
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.terminal_credentials_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.terminal_credentials_note_direct),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = actions.dismissSource) {
                Text(
                    if (state.tabs.isNotEmpty()) {
                        stringResource(R.string.action_cancel)
                    } else {
                        stringResource(R.string.action_back)
                    },
                )
            }
        },
    )
}

@Composable
private fun shellLabel(shell: TerminalShell): String = when (shell) {
    TerminalShell.DEFAULT -> stringResource(R.string.terminal_source_local)
    TerminalShell.BASH -> "bash"
    TerminalShell.DASH -> "dash"
    TerminalShell.POWERSHELL -> "PowerShell"
    TerminalShell.CMD -> stringResource(R.string.terminal_shell_cmd)
    TerminalShell.GIT_BASH -> "Bash"
}

@Composable
private fun SourceRow(
    title: String,
    description: String,
    reason: String?,
    hint: String? = null,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (enabled) {
                    MaterialTheme.colorScheme.surface
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(14.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (reason != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = reason,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (hint != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NoticeStrip(
    text: String,
    isError: Boolean,
    onDismiss: (() -> Unit)?,
    actionLabel: String?,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (isError) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (isError) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.weight(1f),
        )
        actionLabel?.let {
            TextButton(onClick = onAction) { Text(it) }
        }
        onDismiss?.let {
            TextButton(onClick = it) { Text(stringResource(R.string.action_close)) }
        }
    }
}
