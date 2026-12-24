package io.qwenpaw.node.data

import java.net.URI

private val LOOPBACK_HOSTS = setOf("localhost", "127.0.0.1", "0.0.0.0", "::1", "[::1]")

private fun parseUri(value: String?): URI? =
    value?.trim()?.takeIf { it.isNotEmpty() }?.let { runCatching { URI(it) }.getOrNull() }

private fun hostOf(uri: URI): String =
    uri.host.orEmpty().lowercase().removeSurrounding("[", "]")

private fun effectivePort(uri: URI): Int = when {
    uri.port >= 0 -> uri.port
    uri.scheme.equals("https", ignoreCase = true) -> 443
    else -> 80
}

private fun isLoopback(host: String): Boolean = host in LOOPBACK_HOSTS

/**
 * 将 PawApp 的 iframe 地址规范成 WebView 可以直接加载的地址。
 *
 * 服务端可能返回相对路径、协议相对地址，或在反向代理后返回 localhost。
 */
fun resolvePawAppTargetUrl(baseUrl: String, appId: String, iframeUrl: String?): String {
    val base = baseUrl.trim().trimEnd('/')
    val fallback = "$base/apps/$appId"
    val raw = iframeUrl?.trim().orEmpty()
    if (raw.isEmpty()) return fallback

    if (base.isEmpty()) return raw
    if (raw.startsWith("//")) {
        val scheme = parseUri(base)?.scheme ?: "https"
        return "$scheme:$raw"
    }
    if (raw.startsWith("/")) return base + raw

    val uri = parseUri(raw) ?: return fallback
    if (!uri.isAbsolute) return "$base/$raw"
    val scheme = uri.scheme.lowercase()
    if (scheme != "http" && scheme != "https") return fallback

    val baseUri = parseUri(base) ?: return raw
    val targetHost = hostOf(uri)
    val baseHost = hostOf(baseUri)
    if (isLoopback(targetHost) && !isLoopback(baseHost) && baseHost.isNotBlank()) {
        val authority = baseUri.rawAuthority ?: baseHost
        return buildString {
            append(baseUri.scheme)
            append("://")
            append(authority)
            append(uri.rawPath.orEmpty())
            uri.rawQuery?.let { append('?').append(it) }
            uri.rawFragment?.let { append('#').append(it) }
        }
    }
    return raw
}

/** 同源判断：scheme、host 与有效端口一致，忽略路径、查询与片段。 */
fun isSameOriginUrl(left: String?, right: String?): Boolean {
    val a = parseUri(left) ?: return false
    val b = parseUri(right) ?: return false
    if (!a.scheme.equals(b.scheme, ignoreCase = true)) return false
    val aHost = hostOf(a)
    val bHost = hostOf(b)
    if (aHost.isBlank() || bHost.isBlank() || !aHost.equals(bHost, ignoreCase = true)) return false
    return effectivePort(a) == effectivePort(b)
}
