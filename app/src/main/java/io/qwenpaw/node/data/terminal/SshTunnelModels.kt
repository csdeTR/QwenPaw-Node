package io.qwenpaw.node.data.terminal

/** 隧道的运行期状态；不落盘。 */
sealed interface SshTunnelState {
    data object Disabled : SshTunnelState
    data object Starting : SshTunnelState
    data class Running(
        val localPort: Int,
        val remoteHost: String,
        val remotePort: Int,
        val since: Long,
    ) : SshTunnelState
    data class Failed(val reason: String) : SshTunnelState
    data class NeedHostKey(val host: String, val port: Int, val fingerprint: String) : SshTunnelState
    data object NeedCredential : SshTunnelState
    data object NeedSecurityConfirm : SshTunnelState

    val localUrl: String?
        get() = (this as? Running)?.let { "http://127.0.0.1:${it.localPort}" }
}