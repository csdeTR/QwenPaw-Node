package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.chat.OptionDialog
import io.qwenpaw.node.ui.chat.OptionItem
import io.qwenpaw.node.ui.design.QwenFieldHeader
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.data.terminal.SshAddress
import io.qwenpaw.node.data.terminal.SshAuthType
import io.qwenpaw.node.data.terminal.SshConnectionTester
import io.qwenpaw.node.data.terminal.SshHostKeys
import io.qwenpaw.node.data.terminal.SshKeyStore
import io.qwenpaw.node.data.terminal.SshPendingHostKey
import io.qwenpaw.node.data.terminal.SshProfile
import io.qwenpaw.node.data.terminal.SshProfileStore
import io.qwenpaw.node.data.terminal.SshSecret
import io.qwenpaw.node.data.terminal.ShellBootstrap
import io.qwenpaw.node.data.terminal.TerminalPlatform
import io.qwenpaw.node.data.terminal.TerminalShell
import io.qwenpaw.node.ui.common.SecretVisibilityTrailingIcon
import io.qwenpaw.node.ui.common.rememberSecretVisibility
import io.qwenpaw.node.ui.theme.LocalCaptionColor
import java.util.UUID
import kotlinx.coroutines.launch
import android.widget.Toast

/** 一个实例的 SSH 直连配置：地址、认证方式、同机与平台。 */
@Composable
fun SshProfileScreen(
    store: SshProfileStore,
    keyStore: SshKeyStore,
    instanceId: String,
    onBack: () -> Unit,
    backEnabled: Boolean = true,
) {
    val context = LocalContext.current
    var profile by remember(instanceId) { mutableStateOf(store.load(instanceId) ?: SshProfile()) }
    var keyInput by remember { mutableStateOf("") }
    var passphraseInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var showKeyPicker by remember { mutableStateOf(false) }
    var hasKey by remember(instanceId, profile.auth, profile.keyId) {
        val keyId = profile.keyId
        mutableStateOf(
            store.hasCredentials(instanceId, SshAuthType.KEY) ||
                (keyId != null && keyStore.secret(keyId) != null),
        )
    }
    var hasPassword by remember(instanceId, profile.auth) {
        mutableStateOf(store.hasCredentials(instanceId, SshAuthType.PASSWORD))
    }
    var editing by remember { mutableStateOf<SshAddress?>(null) }
    var adding by remember { mutableStateOf(false) }
    var message by remember {
        val failedOnRead = store.readFailed || keyStore.readFailed
        mutableStateOf(
            if (failedOnRead) context.getString(R.string.sshprofile_storage_read_failed) else null,
        )
    }
    var messageError by remember {
        mutableStateOf(store.readFailed || keyStore.readFailed)
    }
    var testing by remember { mutableStateOf(false) }
    var testNote by remember { mutableStateOf<String?>(null) }
    var pendingHostKey by remember { mutableStateOf<SshPendingHostKey?>(null) }
    var changedHostKey by remember { mutableStateOf<SshPendingHostKey?>(null) }
    val hostKeys = remember(context) { SshHostKeys(context) }
    val testScope = rememberCoroutineScope()
    // 地址改动后旧的待确认指纹立即失效，避免把新地址按旧确认放行。
    LaunchedEffect(profile.addresses) {
        pendingHostKey = null
        changedHostKey = null
    }
    val passphraseVisibility = rememberSecretVisibility()
    val passwordVisibility = rememberSecretVisibility()

    /**
     * 本次可用的凭据：新输入优先，留空时回落到已保存的那一项。
     *
     * 保存与「测试连接」共用这一份组装结果。保存时回落的仍是原本已存的同一批值，
     * 写回的内容不变，因此「留空保留现有凭据」的含义保持原样。
     */
    fun draftSecret(): SshSecret? {
        val stored = store.secret(instanceId)
        return when (profile.auth) {
            SshAuthType.KEY -> {
                val keyId = profile.keyId
                val library = keyId?.let { keyStore.secret(it) }
                val key = keyInput.takeIf { it.isNotBlank() }
                    ?: library?.privateKey()
                    ?: stored.privateKey()
                if (key.isNullOrBlank()) {
                    null
                } else {
                    SshSecret(
                        privateKey = key,
                        passphrase = passphraseInput.takeIf { it.isNotBlank() }
                            ?: library?.passphrase()
                            ?: stored.passphrase(),
                        keyId = keyId,
                    )
                }
            }
            SshAuthType.PASSWORD -> {
                val password = passwordInput.takeIf { it.isNotBlank() } ?: stored.password()
                if (password.isNullOrBlank()) null else SshSecret(password = password)
            }
        }
    }

    fun portOf(address: SshAddress): Int = address.port.takeIf { it in 1..65535 } ?: 22

    /** 测试连接：未确认指纹时只读取并展示，确认后才发送凭据。 */
    fun runTestWithDraft() {
        val secret = draftSecret()
        if (secret == null) {
            message = context.getString(R.string.ssh_test_error_no_credential)
            messageError = true
            testNote = null
            pendingHostKey = null
            changedHostKey = null
            return
        }
        testing = true
        testNote = null
        pendingHostKey = null
        changedHostKey = null
        testScope.launch {
            val result = SshConnectionTester.test(profile, secret, instanceId, hostKeys)
            testing = false
            message = result.message
            messageError = !result.succeeded && result.pending == null
            testNote = result.note
            pendingHostKey = result.pending
            changedHostKey = result.changed
        }
    }

    fun save() {
        if (!store.available) {
            message = context.getString(R.string.sshprofile_storage_unavailable)
            messageError = true
            return
        }
        if (profile.addresses.isEmpty()) {
            message = context.getString(R.string.sshprofile_need_address)
            messageError = true
            return
        }
        if (profile.addresses.none { it.default }) {
            profile = profile.copy(addresses = profile.addresses.mapIndexed { index, item ->
                if (index == 0) item.copy(default = true) else item
            })
        }
        if (profile.auth == SshAuthType.KEY && keyInput.isNotBlank()) {
            val imported = keyStore.save(
                label = profile.addresses.firstOrNull()?.let {
                    it.alias.ifBlank { "${it.user}@${it.host}" }
                } ?: "SSH",
                privateKey = keyInput,
                passphrase = passphraseInput.takeIf { it.isNotBlank() },
            )
            if (imported == null) {
                message = context.getString(R.string.sshprofile_key_save_failed)
                messageError = true
                return
            }
            profile = profile.copy(keyId = imported.id)
        }
        val secret = draftSecret()
        if (secret == null) {
            message = context.getString(
                if (profile.auth == SshAuthType.KEY) {
                    R.string.sshprofile_need_key
                } else {
                    R.string.sshprofile_need_password
                },
            )
            messageError = true
            return
        }
        if (!store.save(instanceId, profile, secret)) {
            message = context.getString(R.string.sshprofile_save_unavailable)
            messageError = true
            return
        }
        hasKey = store.hasCredentials(instanceId, SshAuthType.KEY)
        hasPassword = store.hasCredentials(instanceId, SshAuthType.PASSWORD)
        keyInput = ""
        passphraseInput = ""
        passwordInput = ""
        testNote = null
        message = context.getString(R.string.sshprofile_saved)
        messageError = false
    }

    InstanceSubPage(
        subtitle = stringResource(R.string.sshprofile_title),
        onBack = onBack,
        backEnabled = backEnabled,
    ) {
        Text(
            stringResource(R.string.sshprofile_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        QwenSectionHeader(stringResource(R.string.sshprofile_addresses_title))
        if (profile.addresses.isEmpty()) {
            Text(
                stringResource(R.string.sshprofile_addresses_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        profile.addresses.forEachIndexed { index, address ->
            if (index > 0) Divider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        address.alias.ifBlank { "${address.user}@${address.host}" },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        "${address.user}@${address.host}:${address.port}" +
                            (if (address.default) {
                                stringResource(R.string.sshprofile_address_default_suffix)
                            } else {
                                ""
                            }) +
                            (if (address.preferOnVpn) {
                                stringResource(R.string.sshprofile_address_vpn_suffix)
                            } else {
                                ""
                            }),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalCaptionColor.current,
                    )
                }
                // 次要动作与上一页的「删除」同级：小号文字，不用 Material 按钮，
                // 免得一行里出现三个有描边的盒子。
                InlineAction(
                    text = stringResource(R.string.action_edit),
                    onClick = { editing = address },
                )
                Spacer(Modifier.width(4.dp))
                InlineAction(
                    text = stringResource(R.string.action_delete),
                    onClick = {
                        val remaining = profile.addresses.filterNot { it.id == address.id }
                        val normalized = if (remaining.none { it.default } && remaining.isNotEmpty()) {
                            remaining.mapIndexed { i, item ->
                                if (i == 0) item.copy(default = true) else item
                            }
                        } else {
                            remaining
                        }
                        profile = profile.copy(addresses = normalized)
                    },
                )
            }
        }
        InlineAction(
            text = stringResource(R.string.sshprofile_add_address),
            accent = true,
            onClick = { adding = true },
        )

        Divider()
        QwenSectionHeader(stringResource(R.string.sshprofile_auth_title))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SelectPill(
                text = stringResource(R.string.sshprofile_auth_key),
                selected = profile.auth == SshAuthType.KEY,
                onClick = { profile = profile.copy(auth = SshAuthType.KEY) },
            )
            SelectPill(
                text = stringResource(R.string.sshprofile_auth_password),
                selected = profile.auth == SshAuthType.PASSWORD,
                onClick = { profile = profile.copy(auth = SshAuthType.PASSWORD) },
            )
        }
        if (profile.auth == SshAuthType.KEY) {
            QwenFieldHeader(
                label = stringResource(R.string.sshprofile_key_title),
                hint = stringResource(
                    if (hasKey) R.string.sshprofile_key_state_saved
                    else R.string.sshprofile_key_state_missing,
                ),
            )
            OutlinedTextField(
                value = keyInput,
                onValueChange = { keyInput = it },
                placeholder = { Text(stringResource(R.string.sshprofile_key_label)) },
                minLines = 3,
                maxLines = 6,
                visualTransformation = if (showKey) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            InlineAction(
                text = stringResource(
                    if (showKey) R.string.sshprofile_key_hide else R.string.sshprofile_key_show,
                ),
                accent = true,
                onClick = { showKey = !showKey },
            )
            InlineAction(
                text = profile.keyId?.let {
                    keyStore.meta(it)?.label ?: stringResource(R.string.sshprofile_key_store_pick)
                } ?: stringResource(R.string.sshprofile_key_store_pick),
                accent = true,
                onClick = { showKeyPicker = true },
            )
            if (store.hasCredentials(instanceId, SshAuthType.KEY)) {
                InlineAction(
                    text = stringResource(R.string.sshprofile_key_store_import_legacy),
                    accent = true,
                    onClick = {
                        val legacy = store.secret(instanceId).privateKey()?.takeIf { it.isNotBlank() }
                        val saved = legacy?.let {
                            keyStore.save(
                                label = profile.addresses.firstOrNull()?.let { address ->
                                    address.alias.ifBlank { "${address.user}@${address.host}" }
                                } ?: "SSH",
                                privateKey = it,
                                passphrase = store.secret(instanceId).passphrase(),
                            )
                        }
                        if (saved != null) {
                            profile = profile.copy(keyId = saved.id)
                            message = context.getString(R.string.sshprofile_key_store_imported)
                            messageError = false
                        } else {
                            message = context.getString(R.string.sshprofile_key_save_failed)
                            messageError = true
                        }
                    },
                )
            }
            QwenFieldHeader(
                label = stringResource(R.string.sshprofile_passphrase_label),
                hint = stringResource(R.string.connect_optional),
            )
            OutlinedTextField(
                value = passphraseInput,
                onValueChange = { passphraseInput = it },
                placeholder = { Text(stringResource(R.string.sshprofile_passphrase_placeholder)) },
                singleLine = true,
                visualTransformation = if (passphraseVisibility.visible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    SecretVisibilityTrailingIcon(
                        visible = passphraseVisibility.visible,
                        onToggle = passphraseVisibility.toggle,
                    )
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            QwenFieldHeader(
                label = stringResource(R.string.sshprofile_password_label),
                hint = stringResource(
                    if (hasPassword) R.string.sshprofile_password_state_saved
                    else R.string.sshprofile_password_state_missing,
                ),
            )
            OutlinedTextField(
                value = passwordInput,
                onValueChange = { passwordInput = it },
                singleLine = true,
                visualTransformation = if (passwordVisibility.visible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    SecretVisibilityTrailingIcon(
                        visible = passwordVisibility.visible,
                        onToggle = passwordVisibility.toggle,
                    )
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (showKeyPicker) {
            val keys = keyStore.list()
            OptionDialog(
                title = stringResource(R.string.sshprofile_key_store_title),
                items = keys.map { key ->
                    OptionItem(
                        key = key.id,
                        label = key.label,
                        sublabel = "${key.algorithm}  ${key.fingerprint}",
                    )
                },
                onPick = { keyId ->
                    profile = profile.copy(keyId = keyId)
                    keyInput = ""
                    passphraseInput = ""
                    showKeyPicker = false
                },
                onDismiss = { showKeyPicker = false },
                emptyHint = stringResource(R.string.sshprofile_key_store_empty),
            )
        }
        Text(
            stringResource(R.string.sshprofile_fingerprint_hint),
            style = MaterialTheme.typography.labelSmall,
            color = LocalCaptionColor.current,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            InlineAction(
                text = stringResource(
                    if (pendingHostKey != null) {
                        R.string.ssh_test_confirm_action
                    } else {
                        R.string.sshprofile_test_action
                    },
                ),
                accent = true,
                enabled = !testing,
                onClick = {
                    pendingHostKey?.let { pending ->
                        hostKeys.remember(
                            instanceId,
                            pending.address.host.trim(),
                            portOf(pending.address),
                            pending.fingerprint,
                        )
                        pendingHostKey = null
                    }
                    runTestWithDraft()
                },
            )
            if (testing) {
                Spacer(Modifier.width(8.dp))
                CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.sshprofile_test_running),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalCaptionColor.current,
                )
            }
        }
        changedHostKey?.let { changed ->
            InlineAction(
                text = stringResource(R.string.ssh_test_action_clear_retry),
                enabled = !testing,
                onClick = {
                    hostKeys.forget(
                        instanceId,
                        changed.address.host.trim(),
                        portOf(changed.address),
                    )
                    changedHostKey = null
                    pendingHostKey = null
                    runTestWithDraft()
                },
            )
        }

        Divider()
        QwenSectionHeader(stringResource(R.string.sshprofile_behavior_title))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.sshprofile_same_host_title))
                Text(
                    stringResource(R.string.sshprofile_same_host_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalCaptionColor.current,
                )
            }
            Switch(
                checked = profile.sameHost,
                onCheckedChange = { profile = profile.copy(sameHost = it) },
            )
        }
        QwenFieldHeader(stringResource(R.string.sshprofile_platform_title))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                TerminalPlatform.AUTO to stringResource(R.string.sshprofile_platform_auto),
                TerminalPlatform.WINDOWS to "Windows",
                TerminalPlatform.POSIX to "Linux/Unix",
            ).forEach { (platform, label) ->
                SelectPill(
                    text = label,
                    selected = profile.platform == platform,
                    onClick = { profile = profile.copy(platform = platform) },
                )
            }
        }
        val targetPlatform = ShellBootstrap.resolve(profile.platform, null)
        QwenFieldHeader(stringResource(R.string.sshprofile_shell_title))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ShellBootstrap.options(targetPlatform).forEach { shell ->
                SelectPill(
                    text = ShellBootstrap.label(shell),
                    selected = profile.shell == shell,
                    onClick = {
                        if (shell == TerminalShell.GIT_BASH) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.sshprofile_git_bash_hint),
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                        profile = profile.copy(shell = shell)
                    },
                )
            }
        }

        val shown = message
        if (shown != null) {
            Text(
                shown,
                style = MaterialTheme.typography.bodySmall,
                color = if (messageError) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
            testNote?.let { note ->
                Text(
                    note,
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalCaptionColor.current,
                )
            }
        }
        PrimaryBarButton(text = stringResource(R.string.action_save), onClick = { save() })
        InlineAction(
            text = stringResource(R.string.action_cancel),
            centered = true,
            onClick = {
                // 取消只丢弃本页未保存的输入，已保存的主机与凭据保持原样。
                onBack()
            },
        )
        Text(
            stringResource(R.string.sshprofile_footer_hint),
            style = MaterialTheme.typography.labelSmall,
            color = LocalCaptionColor.current,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (adding || editing != null) {
        val initial = editing
        AddressDialog(
            initial = initial,
            first = profile.addresses.isEmpty(),
            onDismiss = { adding = false; editing = null },
            onSave = { address ->
                val without = profile.addresses.filterNot { it.id == address.id }
                val withNew = without + address
                val normalized = if (address.default) {
                    withNew.map { if (it.id == address.id) it else it.copy(default = false) }
                } else if (withNew.none { it.default }) {
                    withNew.mapIndexed { index, item ->
                        if (index == 0) item.copy(default = true) else item
                    }
                } else {
                    withNew
                }
                profile = profile.copy(addresses = normalized)
                adding = false
                editing = null
            },
        )
    }
}

/** 行内文字动作。不用 Material 按钮，避免和输入框的描边堆在一起。 */
@Composable
internal fun InlineAction(
    text: String,
    accent: Boolean = false,
    centered: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val modifier = Modifier
        .then(if (centered) Modifier.fillMaxWidth() else Modifier)
        .clip(RoundedCornerShape(6.dp))
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 8.dp, vertical = 10.dp)
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = when {
            !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            accent -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = modifier,
        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
    )
}

@Composable
private fun AddressDialog(
    initial: SshAddress?,
    first: Boolean,
    onDismiss: () -> Unit,
    onSave: (SshAddress) -> Unit,
) {
    var alias by remember(initial) { mutableStateOf(initial?.alias.orEmpty()) }
    var host by remember(initial) { mutableStateOf(initial?.host.orEmpty()) }
    var port by remember(initial) { mutableStateOf((initial?.port ?: 22).toString()) }
    var user by remember(initial) { mutableStateOf(initial?.user.orEmpty()) }
    var isDefault by remember(initial) { mutableStateOf(initial?.default ?: first) }
    var preferVpn by remember(initial) { mutableStateOf(initial?.preferOnVpn ?: false) }
    var error by remember { mutableStateOf<String?>(null) }

    val errorHostUser = stringResource(R.string.sshprofile_error_host_user)
    val errorPort = stringResource(R.string.sshprofile_error_port)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) {
                    stringResource(R.string.sshprofile_dialog_add_title)
                } else {
                    stringResource(R.string.sshprofile_dialog_edit_title)
                },
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = alias,
                    onValueChange = { alias = it },
                    label = { Text(stringResource(R.string.sshprofile_field_alias)) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text(stringResource(R.string.sshprofile_field_host)) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = port,
                    onValueChange = { port = it },
                    label = { Text(stringResource(R.string.sshprofile_field_port)) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text(stringResource(R.string.sshprofile_field_user)) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = isDefault, onCheckedChange = { isDefault = it })
                    Text(stringResource(R.string.sshprofile_switch_default))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = preferVpn, onCheckedChange = { preferVpn = it })
                    Text(stringResource(R.string.sshprofile_switch_vpn))
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsedPort = port.trim().toIntOrNull()
                if (host.isBlank() || user.isBlank()) {
                    error = errorHostUser
                } else if (parsedPort == null || parsedPort !in 1..65535) {
                    error = errorPort
                } else {
                    onSave(
                        SshAddress(
                            id = initial?.id ?: UUID.randomUUID().toString(),
                            alias = alias.trim(),
                            host = host.trim(),
                            port = parsedPort,
                            user = user.trim(),
                            default = isDefault,
                            preferOnVpn = preferVpn,
                        ),
                    )
                }
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}