package io.qwenpaw.node.ui.settings

import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.qr.TokenPair

/** 把配对码条目转成地址模型；配对码只包含直连地址。 */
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
        AddressEntry(
            url = entry.url,
            alias = entry.alias?.takeIf { it.isNotBlank() },
        )
    }
}
