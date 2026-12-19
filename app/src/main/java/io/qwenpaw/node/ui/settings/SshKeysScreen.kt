package io.qwenpaw.node.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.terminal.SshKeyMeta
import io.qwenpaw.node.data.terminal.SshKeyStore
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenFieldHeader
import io.qwenpaw.node.ui.design.QwenOutlineButton
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.theme.LocalCaptionColor
import kotlinx.coroutines.launch

/** 全局 SSH 私钥库：直连与隧道共用，私钥本体只在本机加密存储里。 */
@Composable
fun SshKeysScreen(
    store: SshKeyStore,
    onBack: () -> Unit,
    /** 作为覆盖层打开时，外层已经让开系统栏，这一层不再重复留白。 */
    applyWindowInsets: Boolean = true,
    /** 退出动画期间为 false：不再响应返回键与顶栏返回。 */
    backEnabled: Boolean = true,
) {
    val context = LocalContext.current
    var keys by remember { mutableStateOf(store.list()) }
    var pasteOpen by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<SshKeyMeta?>(null) }
    var labelInput by remember { mutableStateOf("") }
    var keyInput by remember { mutableStateOf("") }
    var passphraseInput by remember { mutableStateOf("") }
    var error by remember {
        mutableStateOf(
            if (store.readFailed) context.getString(R.string.sshkeys_error_read_storage) else null,
        )
    }
    val scope = rememberCoroutineScope()

    fun add(label: String, key: String, passphrase: String?) {
        val saved = store.save(label, key, passphrase)
        if (saved == null) {
            error = context.getString(R.string.sshkeys_error_save)
        } else {
            keys = store.list()
            pasteOpen = false
            labelInput = ""
            keyInput = ""
            passphraseInput = ""
            error = null
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()
                    ?.use { it.readText() }
            }.getOrNull()
            if (text.isNullOrBlank()) {
                error = context.getString(R.string.sshkeys_error_read)
            } else {
                add(
                    label = uri.lastPathSegment.orEmpty(),
                    key = text,
                    passphrase = null,
                )
            }
        }
    }

    InstanceSubPage(
        subtitle = stringResource(R.string.sshkeys_title),
        onBack = { if (backEnabled) onBack() },
        applyWindowInsets = applyWindowInsets,
        backEnabled = backEnabled,
    ) {
        Text(
            stringResource(R.string.sshkeys_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!store.available) {
            Text(
                stringResource(R.string.sshkeys_storage_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        QwenSectionHeader(stringResource(R.string.sshkeys_list_title))
        QwenCard {
            Column {
                if (keys.isEmpty()) {
                    Text(
                        stringResource(R.string.sshkeys_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                    )
                } else {
                    keys.forEachIndexed { index, key ->
                        if (index > 0) Divider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(key.label, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${key.algorithm}  ${key.fingerprint}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocalCaptionColor.current,
                                )
                                if (key.needsPassphrase) {
                                    Text(
                                        stringResource(R.string.sshkeys_needs_passphrase),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LocalCaptionColor.current,
                                    )
                                }
                            }
                            InlineAction(
                                text = stringResource(R.string.sshkeys_delete),
                                accent = false,
                                onClick = { deleteTarget = key },
                            )
                        }
                    }
                }
                Divider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                ) {
                    QwenOutlineButton(
                        text = stringResource(R.string.sshkeys_paste),
                        modifier = Modifier.weight(1f),
                        onClick = { pasteOpen = true },
                    )
                    QwenOutlineButton(
                        text = stringResource(R.string.sshkeys_import_file),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            importLauncher.launch(
                                arrayOf("application/octet-stream", "text/plain", "*/*"),
                            )
                        },
                    )
                }
            }
        }
        error?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }

    if (pasteOpen) {
        AlertDialog(
            onDismissRequest = { pasteOpen = false },
            title = { Text(stringResource(R.string.sshkeys_paste)) },
            text = {
                Column {
                    QwenFieldHeader(
                        label = stringResource(R.string.sshkeys_label),
                        hint = stringResource(R.string.sshkeys_label_hint),
                    )
                    OutlinedTextField(
                        value = labelInput,
                        onValueChange = { labelInput = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    QwenFieldHeader(label = stringResource(R.string.sshkeys_key_body))
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    QwenFieldHeader(
                        label = stringResource(R.string.sshkeys_passphrase),
                        hint = stringResource(R.string.sshkeys_passphrase_hint),
                    )
                    OutlinedTextField(
                        value = passphraseInput,
                        onValueChange = { passphraseInput = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    error?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { add(labelInput, keyInput, passphraseInput.takeIf { it.isNotBlank() }) },
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { pasteOpen = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    deleteTarget?.let { target ->
        io.qwenpaw.node.ui.common.DestructiveActionDialog(
            title = stringResource(R.string.sshkeys_delete_title),
            message = stringResource(R.string.sshkeys_delete_body, target.label),
            impacts = listOf(stringResource(R.string.sshkeys_delete_impact)),
            confirmLabel = stringResource(R.string.sshkeys_delete),
            undoable = false,
            onConfirm = {
                if (store.delete(target.id)) {
                    keys = store.list()
                    error = null
                } else {
                    error = context.getString(R.string.sshkeys_error_delete)
                }
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }
}