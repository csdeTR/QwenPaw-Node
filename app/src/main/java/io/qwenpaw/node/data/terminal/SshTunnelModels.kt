package io.qwenpaw.node.data.terminal

/** 隧道的运行期状态；不落盘。 */
sealed interface SshTunnelState {
    data object Disabled : SshTunnelState
    data object Starting : SshTunnelState
    data class Running(
        val localBind: String,
        val localPort: Int,
        val sshHost: String,
        val sshPort: Int,
        val remoteHost: String,
        val remotePort: Int,
        val since: Long,
        val sshResolvedHost: String? = null,
    ) : SshTunnelState
    data class Failed(val reason: String) : SshTunnelState
    data class NeedHostKey(val host: String, val port: Int, val fingerprint: String) : SshTunnelState
    data object NeedCredential : SshTunnelState
    data object NeedSecurityConfirm : SshTunnelState

    val localUrl: String?
        get() = (this as? Running)?.let { "http://${localUrlHost(it.localBind)}:${it.localPort}" }
}

internal const val TUNNEL_DEFAULT_BIND = "127.0.0.1"

internal fun normalizeTunnelBind(raw: String): String {
    val bind = raw.trim().ifBlank { TUNNEL_DEFAULT_BIND }
    return if (bind == "[::]" || bind == "::0") "::" else bind
}

internal fun isWildcardTunnelBind(raw: String): Boolean {
    val bind = normalizeTunnelBind(raw)
    return bind == "0.0.0.0" || bind == "::"
}

/** 把监听地址转成可用于 HTTP 请求的主机；通配地址回落到回环。 */
internal fun localUrlHost(bind: String): String {
    val normalized = normalizeTunnelBind(bind)
    return when (normalized) {
        "0.0.0.0" -> "127.0.0.1"
        "::" -> "[::1]"
        else -> endpointHost(normalized)
    }
}

private fun endpointHost(host: String): String =
    if (host.contains(':') && !host.startsWith("[")) "[$host]" else host

/** 通知与诊断使用的运行端点：`[SSH信息]本机监听→远端监听`。 */
internal fun formatTunnelEndpoint(
    localBind: String,
    localPort: Int,
    remoteHost: String,
    remotePort: Int,
    sshHost: String,
    sshPort: Int,
    sshResolvedHost: String? = null,
): String {
    val bind = normalizeTunnelBind(localBind)
    val host = sshHost.trim().ifBlank { "?" }
    val resolved = sshResolvedHost?.trim()?.takeIf {
        it.isNotBlank() && !it.equals(host, ignoreCase = true)
    }
    val sshInfo = buildString {
        if (resolved != null) {
            append(endpointHost(resolved)).append(':').append(sshPort).append('/')
        }
        append(endpointHost(host)).append(':').append(sshPort)
    }
    return "[$sshInfo]${endpointHost(bind)}:$localPort→${endpointHost(remoteHost)}:$remotePort"
}

internal fun formatTunnelEndpoint(state: SshTunnelState.Running): String =
    formatTunnelEndpoint(
        localBind = state.localBind,
        localPort = state.localPort,
        remoteHost = state.remoteHost,
        remotePort = state.remotePort,
        sshHost = state.sshHost,
        sshPort = state.sshPort,
        sshResolvedHost = state.sshResolvedHost,
    )
