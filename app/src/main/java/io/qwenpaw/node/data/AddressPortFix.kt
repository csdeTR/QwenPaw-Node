package io.qwenpaw.node.data

/**
 * 实例地址的 8088 端口补全。
 *
 * 用户从文档或设备信息里抄地址时经常只写 IP，不带端口；服务端默认在 8088，
 * 连接自然失败。这里只处理 IPv4 与方括号 IPv6：域名可能走 443/反向代理，
 * 不能擅自改成 8088。
 */
internal object AddressPortFix {

    const val DEFAULT_PORT = 8088

    private val IPV4 = Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""")
    private val SCHEME = Regex("""^[A-Za-z][A-Za-z0-9+.-]*://""")

    /** 只判断主机部分，不判断地址是否可达。 */
    internal fun isIpHost(host: String): Boolean {
        val h = host.trim()
        if (h.startsWith("[") && h.endsWith("]")) {
            return h.substring(1, h.length - 1).contains(':')
        }
        return IPV4.matches(h)
    }

    /** 显式端口；未写返回 null。非法端口也按未写处理。 */
    internal fun explicitPort(raw: String): Int? = parse(raw)?.port

    /** 需要提示的地址：IP 主机且没有显式端口或端口不是 8088。 */
    internal fun needsPortFix(raw: String): Boolean {
        val parsed = parse(raw) ?: return false
        if (!isIpHost(parsed.host)) return false
        return parsed.port != DEFAULT_PORT
    }

    /** 把 IP 地址的端口改成 8088，保留协议、用户信息、路径与查询。 */
    internal fun withDefaultPort(raw: String, port: Int = DEFAULT_PORT): String {
        val parsed = parse(raw) ?: return raw
        if (!isIpHost(parsed.host) || parsed.port == port) return raw
        return buildString {
            append(parsed.scheme)
            append(parsed.userInfo)
            append(parsed.host)
            append(':')
            append(port)
            append(parsed.suffix)
        }
    }

    private data class Parsed(
        val scheme: String,
        val userInfo: String,
        val host: String,
        val port: Int?,
        val suffix: String,
    )

    private fun parse(raw: String): Parsed? {
        val ascii = raw.trim()
            .replace('。', '.')
            .replace('：', ':')
            .replace('／', '/')
        if (ascii.isEmpty()) return null
        val scheme = SCHEME.find(ascii)?.value.orEmpty()
        val rest = ascii.removePrefix(scheme)
        val suffixAt = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
        val authority = if (suffixAt >= 0) rest.substring(0, suffixAt) else rest
        val suffix = if (suffixAt >= 0) rest.substring(suffixAt) else ""
        if (authority.isBlank()) return null

        val userInfo = if ('@' in authority) authority.substringBeforeLast('@') + "@" else ""
        val hostPort = authority.substringAfterLast('@')

        val host: String
        val portText: String?
        if (hostPort.startsWith("[")) {
            val close = hostPort.indexOf(']')
            if (close < 0) return null
            host = hostPort.substring(0, close + 1)
            val tail = hostPort.substring(close + 1)
            portText = tail.removePrefix(":").takeIf { tail.startsWith(":") }
        } else {
            val colon = hostPort.lastIndexOf(':')
            if (colon >= 0 && hostPort.indexOf(':') == colon) {
                host = hostPort.substring(0, colon)
                portText = hostPort.substring(colon + 1)
            } else {
                host = hostPort
                portText = null
            }
        }
        if (host.isBlank()) return null
        val port = portText?.takeIf { it.isNotEmpty() }?.toIntOrNull()
        return Parsed(scheme, userInfo, host, port, suffix)
    }
}