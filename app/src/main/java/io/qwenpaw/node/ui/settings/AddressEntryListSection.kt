package io.qwenpaw.node.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.data.local.SshTunnelSpec
import io.qwenpaw.node.data.terminal.SshKeyStore
import io.qwenpaw.node.ui.design.QwenOutlineButton
import io.qwenpaw.node.ui.navigation.AppTransitions

/** 地址条目区的覆盖层状态：新增/编辑条目、私钥库是否打开。 */
@Stable
internal class AddressEntrySectionState {
    var editingIndex by mutableStateOf<Int?>(null)
    var editingIsNew by mutableStateOf(false)
    var showKeyLibrary by mutableStateOf(false)

    val subPageOpen: Boolean get() = editingIndex != null || showKeyLibrary

    fun openNew(index: Int) {
        editingIndex = index
        editingIsNew = true
    }

    fun openExisting(index: Int) {
        editingIndex = index
        editingIsNew = false
    }

    fun closeEdit() {
        editingIndex = null
        editingIsNew = false
    }

    fun openKeyLibrary() {
        showKeyLibrary = true
    }

    fun closeKeyLibrary() {
        showKeyLibrary = false
    }
}

@Composable
internal fun rememberAddressEntrySectionState(): AddressEntrySectionState =
    remember { AddressEntrySectionState() }

/**
 * 地址条目列表与添加入口。三处场景（引导式添加、填表添加、编辑实例）共用。
 *
 * 覆盖层不在这里渲染：它必须铺满整屏，由宿主在根 `Box` 里调用
 * [AddressEntryOverlays]。
 */
@Composable
internal fun AddressEntryListSection(
    entries: List<AddressEntry>,
    onChange: (List<AddressEntry>) -> Unit,
    state: AddressEntrySectionState,
) {
    AddressSummaryList(
        entries = entries,
        onOpen = state::openExisting,
        onMove = { from, to -> onChange(moveAddress(entries, from, to)) },
        onDelete = { index -> onChange(entries.filterIndexed { i, _ -> i != index }) },
    )
    Spacer(Modifier.height(4.dp))
    // 两个入口始终占位：到上限时置灰，列表不会因为少一个按钮而跳动。
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        QwenOutlineButton(
            text = stringResource(R.string.address_add),
            enabled = entries.size < MAX_ADDRESS_COUNT,
            modifier = Modifier.weight(1f),
            onClick = {
                val next = entries + AddressEntry(url = "")
                onChange(next)
                state.openNew(next.lastIndex)
            },
        )
        QwenOutlineButton(
            text = stringResource(R.string.address_add_ssh),
            enabled = entries.size < MAX_ADDRESS_COUNT &&
                entries.count { it.type == AddressType.SSH } < MAX_TUNNEL_COUNT,
            modifier = Modifier.weight(1f),
            onClick = {
                val next = entries + AddressEntry(
                    type = AddressType.SSH,
                    tunnel = SshTunnelSpec(),
                )
                onChange(next)
                state.openNew(next.lastIndex)
            },
        )
    }
    Text(
        text = stringResource(R.string.address_fallback_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

/** 编辑层捕获的条目：退出动画期间条目可能已从列表移除，必须保留快照。 */
private data class AddressEditTarget(
    val index: Int,
    val entry: AddressEntry,
    val isNew: Boolean,
)

/**
 * 地址子页与私钥库覆盖层。必须在宿主根 `Box` 内调用。
 *
 * 新条目「不保存」直接移除；已有条目「不保存」保持原值。保存时内容为空的
 * 条目也一并移除，避免列表里留下一条点不开的空行。
 *
 * 两层都是单层覆盖：下层地址列表保持不动，只有覆盖层横向进出。私钥库必须
 * 与编辑页分开组合，否则切换目标会销毁编辑页，未保存的草稿随之丢失。
 */
@Composable
internal fun AddressEntryOverlays(
    entries: List<AddressEntry>,
    onChange: (List<AddressEntry>) -> Unit,
    state: AddressEntrySectionState,
    currentKind: String,
    currentSsid: String?,
    onSubPageOpenChange: (Boolean) -> Unit = {},
    onVerifyEntry: (suspend (AddressEntry) -> AddressVerifyOutcome)? = null,
) {
    val context = LocalContext.current
    val keyStore = remember(context) { SshKeyStore(context) }
    val currentSubPageOpenChange by androidx.compose.runtime.rememberUpdatedState(onSubPageOpenChange)
    val overlayActiveCounter = remember {
        io.qwenpaw.node.ui.navigation.OverlayActiveCounter { active ->
            currentSubPageOpenChange(active)
        }
    }

    val index = state.editingIndex
    val editing = index?.let(entries::getOrNull)
    if (index != null && editing == null) {
        // 地址在子页打开期间被外部改写（例如扫码替换）；直接关闭，避免空指针。
        LaunchedEffect(index) { state.closeEdit() }
    }
    val editTarget = if (index != null && editing != null) {
        AddressEditTarget(index, editing, state.editingIsNew)
    } else {
        null
    }

    AnimatedContent(
        targetState = editTarget,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            val transform = if (targetState != null) {
                AppTransitions.pushEnter() togetherWith ExitTransition.None
            } else {
                EnterTransition.None togetherWith AppTransitions.popExit()
            }
            // 目标为空时不能让默认 SizeTransform 把整屏压到 0，滑动会被裁掉。
            transform.using(null)
        },
        contentKey = { it?.index },
        label = "address-edit",
    ) { page ->
        if (page != null) {
            DisposableEffect(page) {
                overlayActiveCounter.enter()
                onDispose { overlayActiveCounter.exit() }
            }
            // 退出时 editingIndex 已清空；仍在滑出的旧页不再抢返回事件。
            val current = state.editingIndex == page.index
            AddressEditPage(
                initial = page.entry,
                index = page.index,
                currentKind = currentKind,
                currentSsid = currentSsid,
                backEnabled = current,
                onDiscard = {
                    state.closeEdit()
                    if (page.isNew) {
                        onChange(entries.filterIndexed { i, _ -> i != page.index })
                    }
                },
                onSave = { next ->
                    state.closeEdit()
                    onChange(
                        if (addressHasContent(next)) {
                            entries.mapIndexed { i, item ->
                                if (i == page.index) next else item
                            }
                        } else {
                            entries.filterIndexed { i, _ -> i != page.index }
                        },
                    )
                },
                onOpenKeyLibrary = state::openKeyLibrary,
                onVerifyEntry = onVerifyEntry,
            )
        }
    }

    AnimatedVisibility(
        visible = state.showKeyLibrary,
        modifier = Modifier.fillMaxSize(),
        enter = AppTransitions.pushEnter(),
        exit = AppTransitions.popExit(),
        label = "ssh-keys",
    ) {
        DisposableEffect(Unit) {
            overlayActiveCounter.enter()
            onDispose { overlayActiveCounter.exit() }
        }
        SshKeysScreen(
            store = keyStore,
            onBack = state::closeKeyLibrary,
            applyWindowInsets = false,
            backEnabled = state.showKeyLibrary,
        )
    }
}
