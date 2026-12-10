package io.qwenpaw.node.data.terminal

import io.qwenpaw.node.R
import io.qwenpaw.node.data.MultiAddressFailure
import io.qwenpaw.node.data.local.SshTunnelSpec
import io.qwenpaw.node.data.remote.ApiException
import io.qwenpaw.node.data.remote.ErrorText
import io.qwenpaw.node.ui.i18n.Texts

/**
 * 地址验证失败的归因。
 *
 * SSH 隧道起来只说明本机监听端口已就绪，`direct-tcpip` 是否被远端接受要到
 * HTTP 请求时才暴露。这种失败在异常类型上就是普通 IO 错误，交给 [ErrorText]
 * 会被报成「网络中断」，与真正断网混在一起。这里按「失败目标是不是隧道本地
 * URL」把这一类单独说出来，并带上远端 host:port。
 */
object TunnelFailureText {

    /** 隧道已建立、远端 QwenPaw 不可达。 */
    fun forTunnel(spec: SshTunnelSpec): String =
        Texts.get(
            R.string.address_ssh_tunnel_qwenpaw_failed,
            "${spec.remoteHost}:${spec.remotePort}",
        )

    /**
     * 验证失败的文案。
     *
     * [tunnelByUrl] 是隧道本地 URL → 隧道规格；[primaryUrl] 是本次主要尝试的
     * 地址。业务错误（[ApiException]，含反代 401）与隧道无关，仍走原文案。
     */
    fun ofVerifyFailure(
        e: Throwable,
        tunnelByUrl: Map<String, SshTunnelSpec>,
        primaryUrl: String?,
        usedHttps: Boolean,
    ): String {
        if (e is ApiException) return ErrorText.ofWithHint(e, usedHttps)
        val directHit = primaryUrl?.let { tunnelByUrl[it] }
        if (directHit != null) return forTunnel(directHit)
        if (e is MultiAddressFailure) {
            val specs = e.failures.mapNotNull { tunnelByUrl[it.url] }
            if (specs.isNotEmpty() && specs.size == e.failures.size) {
                return forTunnel(specs.first())
            }
        }
        return ErrorText.ofWithHint(e, usedHttps)
    }
}
