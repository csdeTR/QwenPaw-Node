package io.qwenpaw.node.data

import io.qwenpaw.node.R
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.ui.i18n.Texts

/** 隧道解析端口；仓库层用它把纯逻辑与 Android 网关隔开，单测可传假实现。 */
internal interface AddressTunnelPort {
    fun runningUrl(instanceId: String, entry: AddressEntry): String?
    suspend fun ensureStarted(instanceId: String, entry: AddressEntry): String?
}

/**
 * 地址条目链的回退规则。
 *
 * 与 [AddressFallback] 的差别只在候选来源：直连直接给 URL，SSH 隧道先查是否已运行，
 * 未运行且允许启动时再拉起；拉起失败或未就绪就跳过，继续下一条。同时只保活一条隧道。
 */
internal object AddressChain {

    fun usable(entries: List<AddressEntry>): List<AddressEntry> =
        entries.map { it.ensureId() }.filter {
            when (it.type) {
                AddressType.DIRECT -> it.url.isNotBlank()
                AddressType.SSH ->
                    !it.tunnel?.host.isNullOrBlank() && !it.tunnel?.user.isNullOrBlank()
            }
        }

    suspend fun <T> firstReachable(
        instanceId: String,
        entries: List<AddressEntry>,
        tunnel: AddressTunnelPort?,
        onAttempt: (index: Int, total: Int, url: String) -> Unit = { _, _, _ -> },
        block: suspend (String) -> T,
    ): Pair<String, T> {
        val list = usable(entries)
        if (list.isEmpty()) {
            throw IllegalArgumentException(Texts.get(R.string.drest_need_server_address))
        }
        var lastError: Throwable? = null
        var attempted = 0
        for ((index, entry) in list.withIndex()) {
            val url = when (entry.type) {
                AddressType.DIRECT -> entry.url.trim().takeIf { it.isNotBlank() }
                AddressType.SSH ->
                    tunnel?.runningUrl(instanceId, entry) ?: tunnel?.ensureStarted(instanceId, entry)
            }
            if (url.isNullOrBlank()) continue
            attempted += 1
            onAttempt(index + 1, list.size, url)
            try {
                return url to block(url)
            } catch (e: Exception) {
                if (!AddressFallback.isConnectionFailure(e)) throw e
                io.qwenpaw.node.log.RunLog.e(
                    io.qwenpaw.node.log.LogKind.NETWORK,
                    "AddressChain",
                    e,
                    Texts.get(R.string.drest_address_unreachable, index + 1, list.size, url),
                )
                lastError = e
            }
        }
        if (attempted == 0) {
            // 有条目但一条都启动不了：缺凭据或隧道起不来，不是「没填地址」。
            throw IllegalStateException(Texts.get(R.string.drest_all_addresses_failed))
        }
        throw lastError ?: IllegalStateException(Texts.get(R.string.drest_all_addresses_failed))
    }
}