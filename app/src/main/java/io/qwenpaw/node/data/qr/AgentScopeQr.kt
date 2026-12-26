package io.qwenpaw.node.data.qr

/**
 * 二维码内容是否来自 AgentScope Platform（QwenPaw 控制台「添加到手机」）。
 *
 * 这类二维码登录的是平台账号，不是 QwenPaw Node 的配对码，客户端不能处理。
 * 只认 `agentscope.io` 与其子域，同前缀或把它当子域的域名（`notagentscope.io`、
 * `agentscope.io.evil.com`）都不算。
 */
internal fun isAgentScopeQrContent(text: String): Boolean =
    AGENTSCOPE_HOST.containsMatchIn(text)

private val AGENTSCOPE_HOST =
    Regex("""(?i)(?:^|[^a-z0-9.-])(?:[a-z0-9-]+\.)*agentscope\.io(?=$|[^a-z0-9.-])""")
