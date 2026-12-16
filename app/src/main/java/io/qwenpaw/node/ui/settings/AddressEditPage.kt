package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.data.terminal.SshKeyStore
import io.qwenpaw.node.data.terminal.isWildcardTunnelBind
import io.qwenpaw.node.data.terminal.normalizeTunnelBind
import io.qwenpaw.node.ui.common.ChoiceDialog
import io.qwenpaw.node.ui.theme.LocalCaptionColor
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private enum class WildcardAction { SAVE, VERIFY }

private fun normalizedTunnelDraft(entry: AddressEntry): AddressEntry {
    val tunnel = entry.tunnel ?: return entry
    if (entry.type != AddressType.SSH) return entry
    return entry.copy(tunnel = tunnel.copy(localBind = normalizeTunnelBind(tunnel.localBind)))
}

/** 地址条目跨进程重建：草稿里的密码也是临时值，随状态一起恢复。 */
private val AddressEntrySaver: Saver<AddressEntry, String> = Saver(
    save = { Json.encodeToString(it) },
    restore = { raw -> runCatching { Json.decodeFromString<AddressEntry>(raw) }.getOrNull() },
)

/**
 * 地址信息子页。
 *
 * 类型只读：换成另一种类型需要回到列表新增一条。直接退出且草稿有改动时，
 * 由底部保存或弹窗里的「不保存」决定去留。
 */
@Composable
internal fun AddressEditPage(
    initial: AddressEntry,
    index: Int,
    currentKind: String,
    currentSsid: String?,
    onDiscard: (AddressEntry) -> Unit,
    onSave: (AddressEntry) -> Unit,
    onOpenKeyLibrary: () -> Unit,
    /** 退出动画期间为 false：不再响应返回键与顶栏返回。 */
    backEnabled: Boolean = true,
    /** 就地验证当前草稿；为 null 时不显示验证入口。 */
    onVerifyEntry: (suspend (AddressEntry) -> AddressVerifyOutcome)? = null,
) {
    var draft by rememberSaveable(initial, stateSaver = AddressEntrySaver) {
        mutableStateOf(initial)
    }
    var askExit by remember { mutableStateOf(false) }
    var wildcardConfirm by remember { mutableStateOf<WildcardAction?>(null) }
    var verifying by remember { mutableStateOf(false) }
    var verifyOutcome by remember { mutableStateOf<AddressVerifyOutcome?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val keyStore = remember(context) { SshKeyStore(context) }
    val dirty = draft != initial
    val canVerify = entryVerifyReady(draft) && !verifying

    fun requestExit() {
        if (!backEnabled) return
        if (dirty) askExit = true else onDiscard(draft)
    }

    fun needsWildcardConfirm(): Boolean {
        val prepared = normalizedTunnelDraft(draft)
        if (prepared.type != AddressType.SSH) return false
        val tunnel = prepared.tunnel ?: return false
        return isWildcardTunnelBind(tunnel.localBind) && !tunnel.wildcardAcknowledged
    }

    fun verify() {
        val verifyEntry = onVerifyEntry ?: return
        if (!canVerify) return
        verifying = true
        verifyOutcome = null
        val prepared = normalizedTunnelDraft(draft)
        scope.launch {
            verifyOutcome = verifyEntry(prepared)
            verifying = false
        }
    }

    InstanceSubPage(
        subtitle = stringResource(R.string.address_edit_title),
        onBack = { requestExit() },
        applyWindowInsets = false,
        backEnabled = backEnabled,
        bottomBar = {
            PrimaryBarButton(
                text = stringResource(R.string.action_save),
                onClick = {
                    if (needsWildcardConfirm()) {
                        wildcardConfirm = WildcardAction.SAVE
                    } else {
                        onSave(normalizedTunnelDraft(draft))
                    }
                },
            )
        },
    ) {
        AddressFields(
            entry = draft,
            index = index,
            currentKind = currentKind,
            currentSsid = currentSsid,
            keyStore = keyStore,
            onChange = { next, _ ->
                draft = next
                verifyOutcome = null
            },
            onOpenKeyLibrary = if (draft.type == AddressType.SSH) onOpenKeyLibrary else null,
        )
        onVerifyEntry?.let {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FormActionChip(
                    text = if (verifying) {
                        stringResource(R.string.connect_verifying)
                    } else {
                        stringResource(R.string.connect_verify)
                    },
                    enabled = canVerify,
                    color = if (canVerify) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        LocalCaptionColor.current
                    },
                    onClick = {
                        if (needsWildcardConfirm()) {
                            wildcardConfirm = WildcardAction.VERIFY
                        } else {
                            verify()
                        }
                    },
                )
                if (verifying) {
                    Spacer(Modifier.width(8.dp))
                    CircularProgressIndicator(
                        modifier = Modifier.width(13.dp).height(13.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
            verifyOutcome?.let { outcome ->
                Text(
                    text = outcome.message,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (outcome.ok) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }
        }
    }

    if (askExit) {
        ChoiceDialog(
            title = stringResource(R.string.edit_unsaved_title),
            message = stringResource(R.string.edit_unsaved_message),
            choices = listOf(
                stringResource(R.string.action_save),
                stringResource(R.string.action_discard),
            ),
            onPick = { choice ->
                askExit = false
                if (choice == 0) {
                    if (needsWildcardConfirm()) {
                        wildcardConfirm = WildcardAction.SAVE
                    } else {
                        onSave(normalizedTunnelDraft(draft))
                    }
                } else {
                    onDiscard(draft)
                }
            },
            onDismiss = { askExit = false },
        )
    }

    wildcardConfirm?.let { action ->
        WildcardTunnelConfirmDialog(
            onCancel = { wildcardConfirm = null },
            onConfirm = {
                wildcardConfirm = null
                val prepared = normalizedTunnelDraft(draft)
                val acknowledged = prepared.copy(
                    tunnel = prepared.tunnel?.copy(wildcardAcknowledged = true),
                )
                draft = acknowledged
                when (action) {
                    WildcardAction.SAVE -> onSave(acknowledged)
                    WildcardAction.VERIFY -> verify()
                }
            },
        )
    }
}