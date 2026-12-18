package io.qwenpaw.node.ui.agents

import java.net.URI
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 本地数据导出的默认文件名，格式与实例地址、智能体 id 和时间对应。 */
internal object AgentExportName {
    private val timeFormat = DateTimeFormatter.ofPattern("yyyy_MM_dd-HH_mm_ss")
    private val invalidChars = Regex("[\\\\/*?\"<>|\\p{Cntrl}]")

    fun fileName(
        alias: String?,
        address: String?,
        instanceName: String?,
        agentId: String,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val hostPort = addressLabel(address)
        val rawAddress = address?.trim().orEmpty()
        val plainAddress = rawAddress.removePrefix("https://").removePrefix("http://").trimEnd('/')
        val customName = instanceName?.trim().orEmpty().takeIf {
            it.isNotBlank() && it != hostPort && it != rawAddress && it != plainAddress
        }
        val label = sanitize(
            customName ?: alias?.trim().orEmpty().ifBlank { hostPort }.ifBlank { "instance" },
            fallback = "instance",
        )
        val agent = sanitize(agentId.trim(), fallback = "agent")
        val stamp = timeFormat.format(now.atZone(zone))
        return "[qpnode]${label}-$agent-$stamp.zip"
    }

    fun addressLabel(address: String?): String {
        val raw = address?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        val withScheme = if ("://" in raw) raw else "http://$raw"
        return runCatching {
            val uri = URI(withScheme)
            val host = uri.host?.removePrefix("[")?.removeSuffix("]").orEmpty()
            if (host.isEmpty()) return@runCatching raw
            val port = when {
                uri.port > 0 -> uri.port
                uri.scheme.equals("https", ignoreCase = true) -> 443
                else -> 80
            }
            val shownHost = if (":" in host) "[$host]" else host
            "$shownHost:$port"
        }.getOrDefault(raw)
    }

    private fun sanitize(value: String, fallback: String): String {
        val cleaned = value
            .replace(invalidChars, "_")
            .replace(Regex("_+"), "_")
            .trim(' ', '.', '_')
            .take(96)
        return cleaned.ifBlank { fallback }
    }
}
