package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.NetworkMonitor
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.ui.chat.OptionDialog
import io.qwenpaw.node.ui.chat.OptionItem
import io.qwenpaw.node.data.local.NetworkHint
import io.qwenpaw.node.data.local.SshTunnelSpec
import io.qwenpaw.node.data.terminal.SshAuthType
import io.qwenpaw.node.data.terminal.SshKeyStore
import io.qwenpaw.node.data.terminal.isWildcardTunnelBind
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenDivider
import io.qwenpaw.node.ui.design.QwenFieldHeader
import io.qwenpaw.node.ui.design.QwenOutlineButton
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenTag
import io.qwenpaw.node.ui.theme.LocalCaptionColor

/**
 * 单条地址的全部字段。地址信息子页专用；类型只在 [AddressEntry.type] 处只读展示，
 * 切换到另一种类型需要新增一条地址。
 *
 * 三段而不是五段：类型与连接信息同属「这条地址连到哪里」，登录、密钥与转发
 * 同属「SSH 会话」，各自放在一张卡里，避免一串只有单个字段的孤卡。
 */
@Composable
internal fun AddressFields(
    entry: AddressEntry,
    index: Int,
    currentKind: String,
    currentSsid: String?,
    keyStore: SshKeyStore,
    onChange: (AddressEntry, Boolean) -> Unit,
    /** 编辑子页传入后显示「SSH 私钥库」入口。 */
    onOpenKeyLibrary: (() -> Unit)? = null,
) {
    val tunnel = entry.tunnel ?: SshTunnelSpec()
    var keyPicker by remember(entry.id) { mutableStateOf(false) }
    val hitNow = entry.preferOn?.matches(currentKind, currentSsid) == true

    QwenSectionHeader(stringResource(R.string.address_section_info))
    QwenCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AddressTypeLabel(entry.type)
            OutlinedTextField(
                value = entry.alias.orEmpty(),
                onValueChange = {
                    onChange(entry.copy(alias = it.ifBlank { null }), false)
                },
                label = { Text(stringResource(R.string.address_alias)) },
                placeholder = { Text(stringResource(R.string.address_alias_placeholder)) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            if (entry.type == AddressType.DIRECT) {
                OutlinedTextField(
                    value = entry.url,
                    onValueChange = { raw ->
                        val folded = foldFullWidth(raw)
                        onChange(entry.copy(url = folded), folded != raw)
                    },
                    placeholder = {
                        Text(if (index == 0) "192.168.1.10:8088" else "10.8.0.2:8088")
                    },
                    label = {
                        Text(
                            if (index == 0) {
                                stringResource(R.string.address_default)
                            } else {
                                stringResource(R.string.address_backup, index)
                            },
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.address_https_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            } else {
                OutlinedTextField(
                    value = tunnel.host,
                    onValueChange = {
                        onChange(entry.copy(tunnel = tunnel.copy(host = it.trim())), false)
                    },
                    placeholder = { Text("ssh.example.com") },
                    label = { Text(stringResource(R.string.address_ssh_host)) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = tunnel.port.toString(),
                        onValueChange = { raw ->
                            val port = raw.filter { it.isDigit() }.toIntOrNull()
                                ?.coerceIn(1, 65535) ?: tunnel.port
                            onChange(entry.copy(tunnel = tunnel.copy(port = port)), false)
                        },
                        label = { Text(stringResource(R.string.address_ssh_port)) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(110.dp),
                    )
                    OutlinedTextField(
                        value = tunnel.user,
                        onValueChange = {
                            onChange(entry.copy(tunnel = tunnel.copy(user = it.trim())), false)
                        },
                        label = { Text(stringResource(R.string.address_ssh_user)) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    if (entry.type == AddressType.SSH) {
        QwenSectionHeader(stringResource(R.string.address_section_ssh))
        QwenCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                QwenFieldHeader(label = stringResource(R.string.address_ssh_auth))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SelectPill(
                        text = stringResource(R.string.address_ssh_auth_key),
                        selected = tunnel.auth == SshAuthType.KEY,
                        onClick = {
                            onChange(
                                entry.copy(tunnel = tunnel.copy(auth = SshAuthType.KEY)),
                                false,
                            )
                        },
                    )
                    SelectPill(
                        text = stringResource(R.string.address_ssh_auth_password),
                        selected = tunnel.auth == SshAuthType.PASSWORD,
                        onClick = {
                            onChange(
                                entry.copy(tunnel = tunnel.copy(auth = SshAuthType.PASSWORD)),
                                false,
                            )
                        },
                    )
                }
                if (tunnel.auth == SshAuthType.KEY) {
                    val picked = tunnel.keyId?.let { keyStore.meta(it) }
                    picked?.let {
                        Text(
                            text = stringResource(R.string.address_ssh_key_selected, it.label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QwenOutlineButton(
                            text = stringResource(
                                if (picked == null) {
                                    R.string.address_private_key_pick
                                } else {
                                    R.string.address_private_key_replace
                                },
                            ),
                            modifier = Modifier.weight(1f),
                            onClick = { keyPicker = true },
                        )
                        onOpenKeyLibrary?.let { open ->
                            QwenOutlineButton(
                                text = stringResource(R.string.sshkeys_title),
                                modifier = Modifier.weight(1f),
                                onClick = open,
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = tunnel.password.orEmpty(),
                        onValueChange = {
                            onChange(
                                entry.copy(
                                    tunnel = tunnel.copy(password = it.ifBlank { null }),
                                ),
                                false,
                            )
                        },
                        placeholder = { Text(stringResource(R.string.address_ssh_password_hint)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                QwenDivider()
                QwenFieldHeader(label = stringResource(R.string.address_section_forward))
                OutlinedTextField(
                    value = tunnel.localBind,
                    onValueChange = { raw ->
                        val wildcard = isWildcardTunnelBind(raw)
                        onChange(
                            entry.copy(
                                tunnel = tunnel.copy(
                                    localBind = raw,
                                    wildcardAcknowledged = if (wildcard) {
                                        tunnel.wildcardAcknowledged
                                    } else {
                                        false
                                    },
                                ),
                            ),
                            false,
                        )
                    },
                    label = { Text(stringResource(R.string.address_ssh_local_bind)) },
                    placeholder = { Text("127.0.0.1") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.address_ssh_local_bind_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = tunnel.remoteHost,
                        onValueChange = {
                            onChange(
                                entry.copy(tunnel = tunnel.copy(remoteHost = it.trim())),
                                false,
                            )
                        },
                        label = { Text(stringResource(R.string.address_ssh_remote_host)) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = tunnel.remotePort.toString(),
                        onValueChange = { raw ->
                            val port = raw.filter { it.isDigit() }.toIntOrNull()
                                ?.coerceIn(1, 65535) ?: tunnel.remotePort
                            onChange(
                                entry.copy(tunnel = tunnel.copy(remotePort = port)),
                                false,
                            )
                        },
                        label = { Text(stringResource(R.string.address_ssh_remote_port)) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(110.dp),
                    )
                }
            }
        }
    }

    QwenSectionHeader(stringResource(R.string.address_usage))
    QwenCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SelectPill(
                    text = stringResource(R.string.address_prefer_none),
                    selected = entry.preferOn == null,
                    onClick = { onChange(entry.copy(preferOn = null), false) },
                )
                SelectPill(
                    text = stringResource(R.string.address_prefer_vpn),
                    selected = entry.preferOn?.kind == NetworkMonitor.Snapshot.KIND_VPN,
                    onClick = {
                        onChange(
                            entry.copy(preferOn = NetworkHint(NetworkMonitor.Snapshot.KIND_VPN)),
                            false,
                        )
                    },
                )
                SelectPill(
                    text = if (currentSsid.isNullOrBlank()) {
                        stringResource(R.string.address_prefer_wifi)
                    } else {
                        stringResource(R.string.address_prefer_current_wifi)
                    },
                    selected = entry.preferOn?.kind == NetworkMonitor.Snapshot.KIND_WIFI,
                    onClick = {
                        onChange(
                            entry.copy(
                                preferOn = NetworkHint(
                                    kind = NetworkMonitor.Snapshot.KIND_WIFI,
                                    ssid = currentSsid?.takeIf { it.isNotBlank() },
                                ),
                            ),
                            false,
                        )
                    },
                )
            }
            if (hitNow) {
                Text(
                    text = stringResource(R.string.address_hit_now),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            entry.preferOn?.ssid?.takeIf { it.isNotBlank() }?.let { ssid ->
                Text(
                    text = stringResource(R.string.address_only_on_network, ssid),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalCaptionColor.current,
                )
            }
        }
    }

    if (keyPicker) {
        SshKeyPickerDialog(
            keyStore = keyStore,
            onDismiss = { keyPicker = false },
            onPick = { keyId ->
                onChange(entry.copy(tunnel = tunnel.copy(keyId = keyId)), false)
                keyPicker = false
            },
        )
    }
}

/** 地址类型标签。类型不可在此切换；需要另一种类型时新增一条地址。 */
@Composable
internal fun AddressTypeLabel(type: AddressType) {
    QwenTag(
        text = if (type == AddressType.DIRECT) {
            stringResource(R.string.address_type_direct)
        } else {
            stringResource(R.string.address_type_ssh)
        },
    )
}

@Composable
internal fun SshKeyPickerDialog(
    keyStore: SshKeyStore,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val keys = remember(keyStore) { keyStore.list() }
    OptionDialog(
        title = stringResource(R.string.address_ssh_key_title),
        items = keys.map { key ->
            OptionItem(
                key = key.id,
                label = key.label,
                sublabel = "${key.algorithm}  ${key.fingerprint}",
            )
        },
        onPick = onPick,
        onDismiss = onDismiss,
        emptyHint = stringResource(R.string.address_ssh_key_empty),
    )
}

/** 单选小胶囊。同一屏上的多组选项共用这一种外观。 */
@Composable
internal fun SelectPill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surface,
            )
            .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 最多几个地址。再多只是让回退更慢，实际场景里用不到。 */
const val MAX_ADDRESS_COUNT = 5

/** 最多几条 SSH 隧道；与配对载荷的上限一致。 */
const val MAX_TUNNEL_COUNT = 3

/** 把中文标点折成半角，真机上输入法常把点和冒号打成全角。 */
internal fun foldFullWidth(raw: String): String = raw
    .replace('。', '.')
    .replace('：', ':')
    .replace('／', '/')
    .replace('　', ' ')
    .replace('，', ',')
