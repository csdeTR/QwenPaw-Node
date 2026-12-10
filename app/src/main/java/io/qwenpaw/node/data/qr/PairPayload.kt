package io.qwenpaw.node.data.qr

import androidx.annotation.StringRes
import io.qwenpaw.node.R
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 配对二维码里的一台服务器与一枚访问令牌。
 *
 * [addresses] 按优先级排列，第一条是默认地址，其余在它不可达时依次回退。
 */
data class TokenPair(
    val addresses: List<String>,
    val token: String,
    val version: Int = PairQr.VERSION,
    /** 实例显示名；旧码没有该键时为 null。 */
    val name: String? = null,
    /** 与 [addresses] 同序的别名；缺失或空串表示该条没有别名。 */
    val aliases: List<String?> = emptyList(),
    /** 实例级反向代理 Basic 账号；与 [basicPassword] 成对出现。 */
    val basicUser: String? = null,
    val basicPassword: String? = null,
    /** 新码按类型归并后的完整条目；旧码为空，界面回落到 [addresses]。 */
    val entries: List<PairAddressEntry> = emptyList(),
)

/** 二维码中的一条地址：直连 URL 或 SSH 隧道元数据。 */
data class PairAddressEntry(
    val url: String = "",
    val alias: String? = null,
    val tunnel: PairTunnel? = null,
) {
    val isTunnel: Boolean get() = tunnel != null
}

/** 二维码中的隧道元数据；私钥本体不进二维码。 */
data class PairTunnel(
    val host: String,
    val port: Int = 22,
    val user: String,
    /** `key` 或 `password`。 */
    val auth: String = "key",
    val needsPassphrase: Boolean = false,
    val label: String? = null,
    /** 密码认证的登录密码；随 `tpass` 下发，密钥认证恒为 null。 */
    val password: String? = null,
)

/** 解析结果。除 [Ok] 外都不该拿去建实例。 */
sealed interface PairParse {
    data class Ok(val pair: TokenPair) : PairParse

    /** 不是本应用的配对码（扫到了别的二维码）。 */
    data object NotPairQr : PairParse

    /** 本应用新版本生成的、当前客户端不认识。 */
    data class Unsupported(val version: Int) : PairParse

    /** 是本应用的配对码，但内容不完整或已损坏。 */
    data class Broken(@StringRes val reasonRes: Int) : PairParse
}

/**
 * 配对码的编解码。
 *
 * 格式与配套插件的 `_pair_payload` 一一对应，两个仓库各实现一份，靠协议文档
 * 第 37 节里的同一条样例串互相校准：
 *
 * ```
 * qwenpaw-node://pair?v=1&addr=<pct>&addr=<pct>&token=<pct>
 * ```
 *
 * 用 `java.net.URI` 而不是 `android.net.Uri`：解析逻辑要能在 JVM 单测里跑，
 * 而后者在纯 JVM 测试里只有桩实现。查询串自己按 `&` 与 `=` 拆分，
 * 不用 `URI.getQuery` 的参数解析，避免它对重复键与空值的处理不同。
 */
object PairQr {
    const val VERSION = 1
    const val MAX_LEN = 4096
    /** 地址列表上限：正常配对不会超过几个入口，多出来的只可能是构造的载荷。 */
    const val MAX_ADDRESSES = 8
    /** 名称与别名上限，与插件侧一致。 */
    const val MAX_NAME = 64
    const val MAX_ALIAS = 64
    /** 反代账号与密码上限，与插件侧一致。 */
    const val MAX_BASIC = 128

    /** 配套插件提供配对码生成能力时声明的名字（插件 ≥ 0.4.3，仅令牌码）。 */
    const val CAPABILITY = "pairing"
    /** 完整配对码能力：名称、逐条别名、反代凭据与仅令牌模式（Bridge ≥ 1.0.0）。 */
    const val FULL_CAPABILITY = "pairing_v2"
    /** 地址级 SSH 隧道能力。 */
    const val TUNNEL_CAPABILITY = "pairing_v3"
    const val MAX_TUNNELS = 3

    private const val SCHEME = "qwenpaw-node"
    private const val HOST = "pair"
    private const val PREFIX = "$SCHEME://$HOST?"

    private val UNRESERVED =
        ('A'..'Z') + ('a'..'z') + ('0'..'9') + listOf('-', '.', '_', '~')

    fun encode(
        addresses: List<String>,
        token: String,
        name: String? = null,
        aliases: List<String?> = emptyList(),
        basicUser: String? = null,
        basicPassword: String? = null,
    ): String {
        val parts = buildList {
            add("v=$VERSION")
            name?.takeIf { it.isNotBlank() }?.let { add("name=" + pctEncode(it)) }
            addresses.forEach { add("addr=" + pctEncode(it)) }
            // 别名按位置与地址对齐：有别名列表时每条地址都输出一个 alias，
            // 空值也占位，否则后面的别名会错位到别的地址上。
            if (aliases.isNotEmpty()) {
                addresses.indices.forEach { index ->
                    add("alias=" + pctEncode(aliases.getOrNull(index).orEmpty()))
                }
            }
            if (!basicUser.isNullOrBlank() && !basicPassword.isNullOrBlank()) {
                add("buser=" + pctEncode(basicUser))
                add("bpass=" + pctEncode(basicPassword))
            }
            add("token=" + pctEncode(token))
        }
        return PREFIX + parts.joinToString("&")
    }

    fun parse(raw: String): PairParse {
        val text = sanitize(raw)
        if (text.length > MAX_LEN) return PairParse.Broken(R.string.pair_qr_too_long)
        if (!text.startsWith(PREFIX, ignoreCase = true)) return PairParse.NotPairQr

        val query = text.substring(PREFIX.length)
        var version = 0
        val addresses = mutableListOf<String>()
        // 别名按出现顺序收集，解析完再与地址按位置对齐。
        val aliases = mutableListOf<String?>()
        var name: String? = null
        var basicUser: String? = null
        var basicPassword: String? = null
        var token: String? = null
        val directIndexes = mutableListOf<Int>()
        val tunnels = mutableListOf<Pair<Int, PairTunnel>>()
        // 隧道密码按 tun 出现顺序收集；旧码没有 tpass，保持为空。
        val tunnelPasswords = mutableListOf<String?>()
        // 未知参数忽略，给后续版本留扩展余地。
        for (segment in query.split('&')) {
            if (segment.isEmpty()) continue
            val eq = segment.indexOf('=')
            // 没有等号的段没有意义；不当作错误，跳过即可。
            if (eq <= 0) continue
            val key = segment.substring(0, eq)
            val value = pctDecode(segment.substring(eq + 1))
                ?: return PairParse.Broken(R.string.pair_qr_malformed)
            when (key) {
                "v" -> version = value.trim().toIntOrNull()
                    ?: return PairParse.Broken(R.string.pair_qr_malformed)

                "addr" -> {
                    val address = value.trim()
                    if (address.isEmpty()) continue
                    if (addresses.size >= MAX_ADDRESSES || !isValidAddress(address)) {
                        return PairParse.Broken(R.string.pair_qr_bad_address)
                    }
                    addresses.add(address)
                }

                "alias" -> {
                    val alias = value.trim()
                    if (alias.length > MAX_ALIAS) {
                        return PairParse.Broken(R.string.pair_qr_field_too_long)
                    }
                    aliases.add(alias.takeIf { it.isNotEmpty() })
                }

                "name" -> {
                    val trimmed = value.trim()
                    if (trimmed.length > MAX_NAME) {
                        return PairParse.Broken(R.string.pair_qr_field_too_long)
                    }
                    name = trimmed.takeIf { it.isNotEmpty() }
                }

                "buser" -> {
                    val trimmed = value.trim()
                    if (trimmed.length > MAX_BASIC) {
                        return PairParse.Broken(R.string.pair_qr_field_too_long)
                    }
                    basicUser = trimmed.takeIf { it.isNotEmpty() }
                }

                "bpass" -> {
                    val trimmed = value.trim()
                    if (trimmed.length > MAX_BASIC) {
                        return PairParse.Broken(R.string.pair_qr_field_too_long)
                    }
                    basicPassword = trimmed.takeIf { it.isNotEmpty() }
                }

                "ai" -> {
                    val index = value.trim().toIntOrNull()
                        ?: return PairParse.Broken(R.string.pair_qr_malformed)
                    if (index !in 0 until MAX_ADDRESSES) {
                        return PairParse.Broken(R.string.pair_qr_bad_address)
                    }
                    directIndexes.add(index)
                }

                "tun" -> {
                    val parsed = parseTunnel(value)
                        ?: return PairParse.Broken(R.string.pair_qr_malformed)
                    if (tunnels.size >= MAX_TUNNELS) {
                        return PairParse.Broken(R.string.pair_qr_bad_address)
                    }
                    tunnels.add(parsed)
                }

                "tpass" -> {
                    if (value.length > MAX_BASIC) {
                        return PairParse.Broken(R.string.pair_qr_field_too_long)
                    }
                    tunnelPasswords.add(value.takeIf { it.isNotEmpty() })
                }

                "token" -> token = value.trim()
            }
        }

        if (version <= 0) return PairParse.Broken(R.string.pair_qr_malformed)
        if (version > VERSION) return PairParse.Unsupported(version)
        if (token.isNullOrBlank()) return PairParse.Broken(R.string.pair_qr_no_token)
        // 纯令牌二维码没有地址：允许解析通过，由表单/向导提示用户补充服务器地址。
        // 别名比地址多时按地址截断，少时补 null；不因为数量不一致拒绝整张码。
        val alignedAliases = addresses.indices.map { index -> aliases.getOrNull(index) }
        // 反代凭据必须成对；只来一半时当作未配置，避免半套凭据发出去又得到 401。
        val basicPair = if (!basicUser.isNullOrBlank() && !basicPassword.isNullOrBlank()) {
            basicUser to basicPassword
        } else {
            null
        }
        val entries = buildEntries(
            addresses = addresses,
            aliases = alignedAliases,
            directIndexes = directIndexes,
            tunnels = tunnels.mapIndexed { order, pair ->
                val tunnel = pair.second
                pair.first to tunnel.copy(
                    password = tunnelPasswords.getOrNull(order)
                        ?.takeIf { tunnel.auth == "password" },
                )
            },
        ) ?: return PairParse.Broken(R.string.pair_qr_bad_address)
        return PairParse.Ok(
            TokenPair(
                addresses = addresses,
                token = token!!,
                name = name,
                aliases = alignedAliases,
                basicUser = basicPair?.first,
                basicPassword = basicPair?.second,
                entries = entries,
            ),
        )
    }

    /**
     * 配对地址必须是可用的 http(s) 地址。
     *
     * 拒绝控制字符、内嵌空白、userinfo 与 fragment：前两者会破坏地址解析，
     * 后两者既可能在界面上伪装主机，也容易被当成额外凭据。path/query 保留，
     * 兼容反向代理子路径与现有样例。
     */
    internal fun isValidAddress(raw: String): Boolean {
        if (raw.isEmpty()) return false
        if (raw.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7f }) return false
        val url = raw.toHttpUrlOrNull() ?: return false
        if (url.scheme != "http" && url.scheme != "https") return false
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return false
        if (url.fragment != null) return false
        return url.host.isNotBlank()
    }

    /**
     * 去掉从聊天软件复制时常见的外壳：首尾空白、成对引号。
     *
     * `+` **不**当空格：编码端会把 `+` 写成 `%2B`，解码时见到的裸 `+` 只可能来自
     * 外部生成器；地址或令牌里真的出现 `+` 时改写成空格会静默破坏凭据。
     */
    /** `tun=<idx>|<host>|<port>|<user>|<key|password>|<needsPass 0|1>|<label>` */
    private fun parseTunnel(raw: String): Pair<Int, PairTunnel>? {        val parts = raw.split('|', limit = 7)
        if (parts.size != 7) return null
        val index = parts[0].trim().toIntOrNull() ?: return null
        if (index !in 0 until MAX_ADDRESSES) return null
        val host = parts[1].trim()
        val port = parts[2].trim().toIntOrNull() ?: return null
        val user = parts[3].trim()
        val auth = parts[4].trim().lowercase()
        val needsPass = parts[5].trim()
        val label = parts[6].trim()
        if (host.isEmpty() || user.isEmpty()) return null
        if (port !in 1..65535) return null
        if (auth != "key" && auth != "password") return null
        if (needsPass != "0" && needsPass != "1") return null
        if (label.length > MAX_ALIAS) return null
        return index to PairTunnel(
            host = host,
            port = port,
            user = user,
            auth = auth,
            needsPassphrase = needsPass == "1",
            label = label.takeIf { it.isNotEmpty() },
        )
    }

    /**
     * 把地址、直连位置与隧道归并成按原顺序排列的条目。
     * 旧码没有 `ai` 时直接按地址顺序生成直连条目。
     */
    private fun buildEntries(
        addresses: List<String>,
        aliases: List<String?>,
        directIndexes: List<Int>,
        tunnels: List<Pair<Int, PairTunnel>>,
    ): List<PairAddressEntry>? {
        if (directIndexes.isEmpty() && tunnels.isEmpty()) {
            return addresses.indices.map { index ->
                PairAddressEntry(url = addresses[index], alias = aliases.getOrNull(index))
            }
        }
        if (directIndexes.isNotEmpty() && directIndexes.size != addresses.size) return null
        val slots = mutableMapOf<Int, PairAddressEntry>()
        if (directIndexes.isEmpty()) {
            // 只有隧道时没有 ai；隧道 idx 已代表位置。
        } else {
            directIndexes.forEachIndexed { order, index ->
                if (slots.put(index, PairAddressEntry(
                        url = addresses[order],
                        alias = aliases.getOrNull(order),
                    )) != null
                ) {
                    return null
                }
            }
        }
        tunnels.forEach { (index, tunnel) ->
            if (slots.put(index, PairAddressEntry(tunnel = tunnel)) != null) return null
        }
        val max = slots.keys.maxOrNull() ?: return emptyList()
        if (max >= MAX_ADDRESSES) return null
        return (0..max).map { slots[it] ?: return null }
    }

    private fun sanitize(raw: String): String = raw
        .trim()
        .trim('"', '\'', '“', '”', '‘', '’')
        .trim()

    internal fun pctEncode(value: String): String = buildString {
        for (byte in value.toByteArray(Charsets.UTF_8)) {
            val ch = (byte.toInt() and 0xFF).toChar()
            if (ch in UNRESERVED) {
                append(ch)
            } else {
                append('%')
                append(HEX[(byte.toInt() shr 4) and 0xF])
                append(HEX[byte.toInt() and 0xF])
            }
        }
    }

    /** 百分号解码；遇到不合法的 `%XX` 返回 null。 */
    internal fun pctDecode(value: String): String? {
        val out = java.io.ByteArrayOutputStream()
        var index = 0
        while (index < value.length) {
            val ch = value[index]
            when {
                ch == '%' -> {
                    if (index + 2 >= value.length + 0) return null
                    val hi = Character.digit(value[index + 1], 16)
                    val lo = Character.digit(value[index + 2], 16)
                    if (hi < 0 || lo < 0) return null
                    out.write((hi shl 4) or lo)
                    index += 3
                }

                ch == '+' -> {
                    out.write('+'.code)
                    index += 1
                }

                else -> {
                    out.writeBytes(ch.toString().toByteArray(Charsets.UTF_8))
                    index += 1
                }
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private val HEX = "0123456789ABCDEF".toCharArray()
}