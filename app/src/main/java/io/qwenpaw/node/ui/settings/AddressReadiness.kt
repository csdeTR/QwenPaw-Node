package io.qwenpaw.node.ui.settings

import io.qwenpaw.node.R
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.data.local.InstanceDraft
import kotlin.math.roundToInt

/**
 * 一条地址是否已经具备尝试连接的完整信息。
 *
 * 直连只看 URL；SSH 隧道要主机、用户，并且密钥或密码至少有一个。
 * 与「隧道是否已经拉起来」无关：这是表单能否点「验证连接」的判据。
 */
internal fun entryVerifiable(entry: AddressEntry): Boolean = when (entry.type) {
    AddressType.DIRECT -> entry.url.isNotBlank()
    AddressType.SSH -> {
        val tunnel = entry.tunnel
        tunnel != null &&
            tunnel.host.isNotBlank() &&
            tunnel.user.isNotBlank() &&
            (tunnel.keyId != null || !tunnel.password.isNullOrBlank())
    }
}

internal fun addressesVerifiable(entries: List<AddressEntry>): Boolean =
    entries.any(::entryVerifiable)

/**
 * 地址子页能否尝试验证。
 *
 * 比 [entryVerifiable] 多放行一种情况：密码认证的 SSH 条目密码不随配置回显，
 * 但地址级凭据库里可能已经存着。此时允许尝试一次，网关会取已保存的密码；
 * 确实没有凭据时由隧道返回失败，比把按钮直接置灰更有信息量。
 */
internal fun entryVerifyReady(entry: AddressEntry): Boolean = when (entry.type) {
    AddressType.DIRECT -> entry.url.isNotBlank()
    AddressType.SSH -> {
        val tunnel = entry.tunnel
        tunnel != null &&
            tunnel.host.isNotBlank() &&
            tunnel.user.isNotBlank() &&
            (tunnel.auth == io.qwenpaw.node.data.terminal.SshAuthType.PASSWORD ||
                tunnel.keyId != null)
    }
}

/** 地址子页「验证连接」的结论：文案已本地化，[ok] 只决定配色。 */
internal data class AddressVerifyOutcome(val ok: Boolean, val message: String)

/**
 * 只验证一条地址条目。
 *
 * 直连直接验证 URL；SSH 先用当前草稿临时拉起这条隧道，再验证本地 URL。
 * 隧道启动会占用网关（同一时刻只保活一条），这是子页验证的已知取舍。
 */
internal suspend fun verifyAddressEntry(
    context: android.content.Context,
    entry: AddressEntry,
    instanceId: String,
    basicAuth: io.qwenpaw.node.data.remote.BasicAuth?,
    onEnsureTunnels: suspend (String, List<AddressEntry>) -> Map<String, String>,
    verify: suspend (
        List<String>,
        io.qwenpaw.node.data.remote.BasicAuth?,
        (VerifyAttempt) -> Unit,
    ) -> io.qwenpaw.node.data.VerifyResult,
): AddressVerifyOutcome {
    if (!entryVerifyReady(entry)) {
        return AddressVerifyOutcome(false, context.getString(R.string.address_not_filled))
    }
    val ready = entry.ensureId()
    val target = when (entry.type) {
        AddressType.DIRECT -> entry.url.trim().takeIf { it.isNotBlank() }
        AddressType.SSH -> runCatching {
            onEnsureTunnels(instanceId, listOf(ready))
        }.getOrNull()?.get(ready.id)?.takeIf { it.isNotBlank() }
    }
    if (target == null) {
        return AddressVerifyOutcome(false, context.getString(R.string.address_ssh_tunnel_failed))
    }
    return runCatching { verify(listOf(target), basicAuth) {} }.fold(
        onSuccess = { result ->
            if (result.proxyAuthRequired) {
                AddressVerifyOutcome(false, context.getString(R.string.connect_proxy_protected))
            } else {
                AddressVerifyOutcome(true, verifyOkText(context, result, target))
            }
        },
        onFailure = { e ->
            val tunnelByUrl = entry.tunnel
                ?.takeIf { entry.type == AddressType.SSH }
                ?.let { mapOf(target to it) }
                .orEmpty()
            AddressVerifyOutcome(
                false,
                io.qwenpaw.node.data.terminal.TunnelFailureText.ofVerifyFailure(
                    e,
                    tunnelByUrl,
                    target,
                    io.qwenpaw.node.data.InstanceRepository.usesHttps(target),
                ),
            )
        },
    )
}

/** 地址是否填过任何内容；空白行在保存与删除判断里都应被忽略。 */
internal fun addressHasContent(entry: AddressEntry): Boolean = when (entry.type) {
    AddressType.DIRECT -> entry.url.isNotBlank()
    AddressType.SSH -> {
        val tunnel = entry.tunnel
        tunnel != null && (
            tunnel.host.isNotBlank() || tunnel.user.isNotBlank() ||
                !tunnel.keyId.isNullOrBlank() || !tunnel.password.isNullOrBlank() ||
                tunnel.remoteHost.isNotBlank() && tunnel.remoteHost != "127.0.0.1" ||
                tunnel.port != 22
            )
    }
}

/** 落库前的统一整理：去空白、补稳定 id、剔除完全空白的行。 */
internal fun normalizedAddresses(entries: List<AddressEntry>): List<AddressEntry> =
    entries.filter(::addressHasContent).map { entry ->
        entry.copy(
            url = entry.url.trim(),
            alias = entry.alias?.trim()?.takeIf { it.isNotBlank() },
        ).ensureId()
    }

/** 编辑表单是否有未保存的改动；地址先归一化，顺序变化也算改动。 */
internal fun formDirty(current: InstanceDraft, initial: InstanceDraft): Boolean =
    current.copy(addresses = normalizedAddresses(current.addresses)) !=
        initial.copy(addresses = normalizedAddresses(initial.addresses))

/** 把一条地址从 [from] 挪到 [to]；越界时保持原顺序。 */
internal fun moveAddress(
    entries: List<AddressEntry>,
    from: Int,
    to: Int,
): List<AddressEntry> {
    if (from !in entries.indices || to !in entries.indices || from == to) return entries
    return entries.toMutableList().also {
        val item = it.removeAt(from)
        it.add(to.coerceIn(0, it.size), item)
    }
}

/** 拖拽位移对应的目标序号；不足半行停在原位。 */
internal fun dragTargetIndex(from: Int, dragPx: Float, rowPx: Float, size: Int): Int {
    if (size <= 0) return 0
    if (rowPx <= 0f) return from.coerceIn(0, size - 1)
    return (from + (dragPx / rowPx).roundToInt()).coerceIn(0, size - 1)
}