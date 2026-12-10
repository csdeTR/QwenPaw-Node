package io.qwenpaw.node.ui.settings

import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.data.local.SshTunnelSpec
import io.qwenpaw.node.data.qr.TokenPair
import io.qwenpaw.node.data.terminal.SshAuthType

/** 把配对码条目转成地址模型；旧码没有条目时按纯地址列表兼容。 */
internal fun pairAddressEntries(pair: TokenPair): List<AddressEntry> {
    if (pair.entries.isEmpty()) {
        return pair.addresses.mapIndexed { index, url ->
            AddressEntry(
                url = url,
                alias = pair.aliases.getOrNull(index)?.takeIf { it.isNotBlank() },
            )
        }
    }
    return pair.entries.map { entry ->
        val tunnel = entry.tunnel?.let { spec ->
            SshTunnelSpec(
                host = spec.host,
                port = spec.port,
                user = spec.user,
                auth = if (spec.auth == "password") SshAuthType.PASSWORD else SshAuthType.KEY,
                password = spec.password
                    ?.takeIf { spec.auth == "password" && it.isNotBlank() },
            )
        }
        AddressEntry(
            url = entry.url,
            type = if (tunnel == null) AddressType.DIRECT else AddressType.SSH,
            alias = entry.alias?.takeIf { it.isNotBlank() },
            tunnel = tunnel,
        )
    }
}