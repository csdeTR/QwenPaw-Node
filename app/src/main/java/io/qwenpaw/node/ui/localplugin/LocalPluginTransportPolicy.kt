package io.qwenpaw.node.ui.localplugin

import io.qwenpaw.node.data.InstanceRepository
import io.qwenpaw.node.data.isTrustedHost

/**
 * 插件页是否允许混合内容（明文 ws:// 中继）。
 *
 * 复用「受信任连接」闸门：私网/回环自动可信，公网须用户显式加入受信任集合。
 * 与 SSH 凭据下发、安全提示豁免共用同一集合，不另开豁免口径。
 *
 * 取舍：WebView 无逐请求混合内容钩子，放行只能用 MIXED_CONTENT_ALWAYS_ALLOW，
 * 它会同时放行 http 子资源；但插件自身资源走 https asset loader、fetch 走原生
 * 代理，页内实际混合内容仅 ws://，暴露面可控。
 */
internal fun pluginAllowsMixedContent(baseUrl: String?, trustedHosts: Set<String>): Boolean {
    val raw = baseUrl?.trim().orEmpty()
    // isLocalHost("") 为 true，未连接必须先挡掉，否则误放行。
    if (raw.isEmpty()) return false
    val host = InstanceRepository.hostOf(raw)
    if (host.isEmpty()) return false
    return isTrustedHost(host, trustedHosts) || InstanceRepository.isLocalHost(host)
}