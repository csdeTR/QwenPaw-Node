package io.qwenpaw.node.data.remote

/**
 * 日志与错误原文共用的凭据脱敏。
 *
 * 只处理真实出现过的形态：JSON 字段 `token`/`password`/`secret`/`api_key`/
 * `authorization`、`Bearer`/`Basic` 头与 `?token=` 查询参数。不做泛化的
 * 「看起来像密钥」猜测，避免日志失去诊断价值。
 */
object SecretMask {

    fun mask(text: String, maxLength: Int = Int.MAX_VALUE): String {
        var out = SECRET_KEY.replace(text) { match ->
            val prefix = match.groupValues[1]
            val value = match.groupValues[2]
            val quoted = value.length >= 2 && value.startsWith('"') && value.endsWith('"')
            val bare = value.removeSurrounding("\"")
            val authScheme = listOf("Bearer", "Basic").firstOrNull {
                bare.startsWith(it, ignoreCase = true)
            }
            when {
                authScheme != null -> {
                    val quote = if (quoted) "\"" else ""
                    "$prefix$quote$authScheme ***$quote"
                }
                quoted -> "$prefix\"***\""
                else -> "$prefix***"
            }
        }
        out = BEARER.replace(out, "Bearer ***")
        out = QUERY_TOKEN.replace(out) { "${it.groupValues[1]}***" }
        return if (maxLength != Int.MAX_VALUE && out.length > maxLength) {
            out.take(maxLength) + "…"
        } else {
            out
        }
    }

    private val SECRET_KEY = Regex(
        """(?i)("?(?:access_token|token|password|passwd|api_key|apikey|secret|authorization)"?\s*[:=]\s*)("[^"]*"|(?:Bearer|Basic)\s+[A-Za-z0-9._~+/=-]+|[^,}\s&]+)""",
    )
    private val BEARER = Regex("""(?i)Bearer\s+[A-Za-z0-9._~+/=-]+""")
    private val QUERY_TOKEN = Regex("""(?i)([?&](?:access_token|token)=)[^&\s]+""")
}
