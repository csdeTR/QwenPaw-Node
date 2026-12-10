package io.qwenpaw.node.data

import io.qwenpaw.node.R
import io.qwenpaw.node.ui.i18n.Texts
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 一次 TCP 端口连通性探测的结果。 */
data class TcpProbe(
    val reachable: Boolean,
    val resolvedIp: String? = null,
    val latencyMs: Long? = null,
    val error: String? = null,
)

/** 从 URL 推导出的 TCP 目标。 */
data class TcpTarget(val host: String, val port: Int)

/**
 * 网络层探测。
 *
 * Android 无 root 时 ICMP 并不可靠（`InetAddress.isReachable` 走 raw socket 会被拒，
 * 退回 TCP 7 号端口通常也连不上），因此「IP 连通性」统一按 TCP 端口握手判断：
 * 能连上说明主机与端口可达，连不上再按超时、拒绝、解析失败分类。
 */
object NetworkProbe {

    /**
     * 从 URL 推导主机与端口。
     *
     * 解析失败或主机为空返回 null；端口按现有习惯：
     * URI 明确端口 > `https` 443 > 其余 80。
     */
    fun tcpTarget(baseUrl: String): TcpTarget? {
        val target = runCatching { URI(baseUrl) }.getOrNull() ?: return null
        val rawHost = target.host?.trim()?.removePrefix("[")?.removeSuffix("]")
        if (rawHost.isNullOrBlank()) return null
        val port = when {
            target.port > 0 -> target.port
            target.scheme.equals("https", ignoreCase = true) -> 443
            else -> 80
        }
        return TcpTarget(rawHost, port)
    }

    suspend fun tcp(baseUrl: String, timeoutMs: Int = 4_000): TcpProbe {
        val target = tcpTarget(baseUrl)
            ?: return TcpProbe(false, error = Texts.get(R.string.diag_error_host))
        return tcpHostPort(target.host, target.port, timeoutMs)
    }

    /** 直接探测一个主机端口；SSH 隧道条目用它测 SSH 服务器本身。 */
    suspend fun tcpHostPort(host: String, port: Int, timeoutMs: Int = 4_000): TcpProbe =
        withContext(Dispatchers.IO) {
            val rawHost = host.trim().removePrefix("[").removeSuffix("]")
            if (rawHost.isBlank()) {
                return@withContext TcpProbe(
                    reachable = false,
                    error = Texts.get(R.string.diag_error_host),
                )
            }
            if (port !in 1..65535) {
                return@withContext TcpProbe(
                    reachable = false,
                    error = Texts.get(R.string.diag_tcp_unknown, "-"),
                )
            }
            val ip = try {
                InetAddress.getByName(rawHost).hostAddress
            } catch (e: UnknownHostException) {
                return@withContext TcpProbe(
                    reachable = false,
                    error = Texts.get(R.string.diag_dns_failed),
                )
            }
            val startedAt = System.currentTimeMillis()
            runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(ip, port), timeoutMs)
                }
            }.fold(
                onSuccess = {
                    TcpProbe(
                        reachable = true,
                        resolvedIp = ip,
                        latencyMs = System.currentTimeMillis() - startedAt,
                    )
                },
                onFailure = { e ->
                    val reason = when (e) {
                        is SocketTimeoutException -> Texts.get(R.string.diag_tcp_timeout)
                        is ConnectException -> Texts.get(R.string.diag_tcp_refused)
                        else -> Texts.get(
                            R.string.diag_tcp_unknown,
                            e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName,
                        )
                    }
                    TcpProbe(reachable = false, resolvedIp = ip, error = reason)
                },
            )
        }
}
