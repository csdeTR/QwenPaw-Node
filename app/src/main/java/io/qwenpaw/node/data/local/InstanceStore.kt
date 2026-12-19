package io.qwenpaw.node.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.security.MessageDigest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 一个连接地址。
 *
 * 同一台服务端常有多个入口：家里走局域网，外出走 EasyTier 之类的隧道。
 * 别名是为了让用户在设置页一眼看出「这条是哪个网络」，而不是靠记 IP。
 */
/** 地址类型：直连或 SSH 隧道。 */
@Serializable
enum class AddressType { DIRECT, SSH }

/** 一条 SSH 隧道的元数据；凭据不在这里。 */
@Serializable
data class SshTunnelSpec(
    val host: String = "",
    val port: Int = 22,
    val user: String = "",
    val auth: io.qwenpaw.node.data.terminal.SshAuthType =
        io.qwenpaw.node.data.terminal.SshAuthType.KEY,
    val keyId: String? = null,
    val remoteHost: String = "127.0.0.1",
    val remotePort: Int = 8088,
    val localBind: String = "127.0.0.1",
    val localPortMin: Int = 18080,
    val localPortMax: Int = 18099,
    val wildcardAcknowledged: Boolean = false,
    /** 密码凭据只在内存里随草稿传递，落盘走 TunnelCredentialStore。 */
    @Transient val password: String? = null,
)

@Serializable
data class AddressEntry(
    val url: String = "",
    val id: String = "",
    val type: AddressType = AddressType.DIRECT,
    /** 用户自定义别名，例如「本地」「EasyTier」。为空时界面显示地址本身。 */
    val alias: String? = null,
    /**
     * 网络偏好：当前网络命中时优先使用此地址。
     *
     * null 表示不参与自动切换，只按列表顺序参与回退。
     */
    val preferOn: NetworkHint? = null,
    /** 仅 SSH 隧道使用；DIRECT 条目为空。 */
    val tunnel: SshTunnelSpec? = null,
) {
    /** 界面展示名：优先别名，否则退回地址。 */
    val label: String get() = alias?.takeIf { it.isNotBlank() } ?: displayAddress

    /** 直连显示 URL，隧道显示 host:port。 */
    val displayAddress: String get() = when (type) {
        AddressType.DIRECT -> url
        AddressType.SSH -> tunnel?.let { "${it.host}:${it.port}" }.orEmpty()
    }

    /** 旧 JSON 没有 id；加载时补齐一次，之后 id 保持不变。 */
    fun ensureId(): AddressEntry = if (id.isNotBlank()) {
        this
    } else {
        copy(id = if (type == AddressType.SSH) tunnelAddressId(tunnel ?: SshTunnelSpec()) else directAddressId(url))
    }
}

/** 直连地址 id：规范化 URL 的 SHA-1 前 16 位，确定性且幂等。 */
fun directAddressId(url: String): String {
    val normalized = url.trim().trimEnd('/').lowercase()
    return "a-" + sha1Hex(normalized).take(16)
}

/** 隧道地址 id：SSH 端点与远端端口的 SHA-1 前 16 位。 */
fun tunnelAddressId(spec: SshTunnelSpec): String {
    val key = listOf(spec.host.trim().lowercase(), spec.port, spec.user.trim(), spec.remoteHost.trim(), spec.remotePort)
        .joinToString("|")
    return "t-" + sha1Hex(key).take(16)
}

private fun sha1Hex(text: String): String =
    MessageDigest.getInstance("SHA-1").digest(text.toByteArray())
        .joinToString("") { "%02x".format(it) }

/**
 * 地址的网络偏好。
 *
 * [kind] 取 `vpn` 或 `wifi`；`wifi` 时再用 [ssid] 限定具体网络。
 * 不区分大小写比较 SSID——用户在不同地方手打同一个名字时写法常不一致。
 */
@Serializable
data class NetworkHint(
    val kind: String,
    /** `kind == "wifi"` 时为网络名称；`kind == "vpn"` 时为空。 */
    val ssid: String? = null,
) {
    /** 当前网络是否命中这条偏好。 */
    fun matches(currentKind: String, currentSsid: String?): Boolean {
        if (!kind.equals(currentKind, ignoreCase = true)) return false
        // VPN 只看类型；WiFi 若指定了 SSID 还要对上名字。
        val want = ssid?.trim()
        if (want.isNullOrBlank()) return true
        return want.equals(currentSsid?.trim(), ignoreCase = true)
    }
}

/**
 * 服务端身份指纹，用于判断「这个地址还是不是原来那台实例」。
 *
 * [workspaces] 是强信号：同一实例的 workspace_dir 固定，不同安装不会相同。
 * [agentIds] 与 [avatarHash] 只作弱信号，单独变化不足以得出结论。
 */
@Serializable
data class InstanceIdentity(
    val agentIds: List<String> = emptyList(),
    val workspaces: Map<String, String> = emptyMap(),
    val avatarHash: String? = null,
)

/** 一个已保存的 QwenPaw 实例配置。 */
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
@Serializable
data class InstanceConfig(
    val id: String,
    val name: String,
    val agentId: String,
    /**
     * 旧版的单地址字段，只用于读取历史配置。
     *
     * 早期版本把地址存在 `baseUrl` 里。为了不让老用户的实例在升级后丢地址，
     * 这个字段继续参与反序列化，但**写盘时绝不输出**（`NEVER`）——
     * 存储用的是 `encodeDefaults = true`，不加这个标记会把 `"baseUrl": null`
     * 一起写进去，下次读出来又是一堆无意义的空字段。
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    @SerialName("baseUrl") val legacyBaseUrl: String? = null,
    /**
     * 旧版的纯地址列表，只用于迁移。
     *
     * 上一版把地址存成 `List<String>`；现在需要别名与网络偏好，
     * 因此升级为 [addresses]。同样只在读入时参与，写盘时不输出。
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val baseUrls: List<String> = emptyList(),
    /**
     * 连接地址，按用户设定的顺序逐个尝试。
     *
     * 第一个是默认地址。某个地址不可达时自动换下一个，用户不必手动切换实例。
     */
    val addresses: List<AddressEntry> = emptyList(),
    /**
     * 用户手动指定的地址。
     *
     * 非空时优先于列表顺序，但**不排他**：指定地址不可达仍然继续回退，
     * 否则一次手动选择会让实例在地址故障时彻底不可用。
     */
    val preferredBaseUrl: String? = null,
    val serverVersion: String? = null,
    /** 仅在内存与加密存储中使用，不进入日志。 */
    val token: String? = null,
    val username: String? = null,
    /**
     * 反向代理（nginx / openresty）的 HTTP Basic 账号。
     *
     * 与 [username] 是两套身份：[username] 是 QwenPaw 实例的登录账号，
     * 这一对只用来通过反代那一层。两者都为空表示该地址没开反代验证。
     */
    val basicUser: String? = null,
    /** 反向代理的 HTTP Basic 密码。与 [token] 一样只存在于加密存储与内存。 */
    val basicPassword: String? = null,
    /** 上次成功连接时记录的身份指纹；没有指纹时不做一致性判断。 */
    val identity: InstanceIdentity? = null,
    /**
     * 上一次是用哪套凭据登录的：`"password"` 或 `"token"`。
     *
     * 只影响界面与提示语：令牌过期时要引导用户去网页控制台重新生成，
     * 而不是「重新输入账号密码」——那个入口在令牌模式下根本不存在。
     * 旧版本写入的 JSON 没有这个键，读到默认值即按密码方式处理。
     */
    val credentialMode: String = CREDENTIAL_MODE_PASSWORD,
) {
    /**
     * 反代凭据；两个字段都非空才生效。
     *
     * 只填账号不填密码视为未配置：缺一半的凭据发出去只会得到又一次 401，
     * 不如按「没开反代验证」处理，让请求直接打到服务端。
     */
    val basicAuth: io.qwenpaw.node.data.remote.BasicAuth?
        get() {
            val user = basicUser?.takeIf { it.isNotBlank() } ?: return null
            val password = basicPassword?.takeIf { it.isNotBlank() } ?: return null
            return io.qwenpaw.node.data.remote.BasicAuth(user, password)
        }

    /** 默认地址。列表为空时返回空串，调用方据空串判断配置是否可用。 */
    val primaryBaseUrl: String
        get() = addresses.firstOrNull { it.type == AddressType.DIRECT }?.url.orEmpty()

    /** 备用地址个数，用于设置页显示「+N 个备用」。 */
    val backupCount: Int
        get() = (addresses.size - 1).coerceAtLeast(0)

    /** 按地址查别名，用于设置页卡片与当前使用提示。 */
    fun labelOf(url: String): String =
        addresses.firstOrNull { it.url == url }?.label ?: url

    /**
     * 顶栏末尾要显示的服务器名；空串表示「用户没有起名字」。
     *
     * 有两种情况都算没起名字：
     * - `name` 本身是空白；
     * - `name` 只是表单留空时由 [InstanceDraft.resolvedName] 回落出来的地址。
     *
     * 第二种必须显式判掉。否则顶栏会显示成
     * 「已通过「EasyTier」连接至「10.0.2.9:8088」」——同一个地址在句子里出现两次，
     * 而且当实际绑定的是另一条地址时，回落值还指错了地方。
     *
     * 比较时忽略协议前缀与结尾斜杠：回落值存的是用户当时填的原文（可能没有 `http://`），
     * 而 [addresses] 里的是规范化后的结果。
     */
    val serverDisplayName: String
        get() {
            val label = name.trim()
            if (label.isEmpty()) return ""
            fun canon(raw: String): String =
                raw.trim().lowercase()
                    .removePrefix("https://").removePrefix("http://")
                    .trimEnd('/')
            val normalized = canon(label)
            val looksLikeAddress = addresses.any { canon(it.url) == normalized }
            return if (looksLikeAddress) "" else label
        }

    /**
     * 把旧字段迁移进 [addresses]，并清掉两个兼容字段。
     *
     * 迁移顺序：已有新版列表就直接用；否则从 `baseUrls` 转；再否则从
     * `legacyBaseUrl` 转。三者都空时保持原样。
     */
    fun migrated(): InstanceConfig {
        if (addresses.isNotEmpty()) {
            return if (legacyBaseUrl == null && baseUrls.isEmpty()) this
            else copy(legacyBaseUrl = null, baseUrls = emptyList())
        }
        val fromList = baseUrls.filter { it.isNotBlank() }.map { AddressEntry(url = it) }
        if (fromList.isNotEmpty()) {
            return copy(addresses = fromList, legacyBaseUrl = null, baseUrls = emptyList())
        }
        if (!legacyBaseUrl.isNullOrBlank()) {
            return copy(
                addresses = listOf(AddressEntry(url = legacyBaseUrl)),
                legacyBaseUrl = null,
                baseUrls = emptyList(),
            )
        }
        return this
    }

    /** 是否用令牌登录。未知值按密码处理，与旧配置的默认一致。 */
    val usesTokenCredential: Boolean
        get() = credentialMode == CREDENTIAL_MODE_TOKEN

    companion object {
        const val CREDENTIAL_MODE_PASSWORD = "password"
        const val CREDENTIAL_MODE_TOKEN = "token"
    }
}

/**
 * 实例配置的持久化接缝。
 *
 * 抽成接口只为可测：真正的实现要 Android Keystore，JVM 单测里造不出来，
 * 而仓库的登录路径必须能断言「保存了什么」。
 */
interface InstanceStorage {
    /** false 表示 Keystore 不可用、已降级为普通存储；此时不得持久化任何凭据。 */
    val secureStorage: Boolean get() = true

    /**
     * 加密存储读写失败后进入降级态：此时不覆盖原文件，等用户显式 [reset]。
     */
    val degraded: Boolean get() = false

    fun load(): List<InstanceConfig>
    fun save(instances: List<InstanceConfig>)
    fun activeId(): String?
    fun setActiveId(id: String?)

    /** 用户确认重置损坏的本机实例存储；未降级的实现无需处理。 */
    fun reset() {}
}

/**
 * 多实例凭据存储。
 *
 * token 写入 EncryptedSharedPreferences（由 Android Keystore 派生主密钥），
 * 明文只存在于内存中的 [InstanceConfig]。
 */
class InstanceStore internal constructor(
    initialPrefs: SharedPreferences?,
    secure: Boolean,
    private val appContext: Context? = null,
) : InstanceStorage {

    @Volatile
    private var prefs: SharedPreferences? = initialPrefs

    @Volatile
    private var secureStorageState: Boolean = secure

    private constructor(opened: Pair<SharedPreferences?, Boolean>, context: Context) :
        this(opened.first, opened.second, context)

    constructor(context: Context) : this(openWithFallback(context), context.applicationContext)

    @Volatile
    private var degradedState: Boolean = false

    override val secureStorage: Boolean get() = secureStorageState

    override val degraded: Boolean get() = degradedState

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun markDegraded() {
        degradedState = true
    }

    override fun load(): List<InstanceConfig> {
        val store = prefs ?: run {
            markDegraded()
            return emptyList()
        }
        if (degradedState) return emptyList()
        val raw = runCatching { store.getString(KEY_INSTANCES, null) }.getOrElse {
            markDegraded()
            return emptyList()
        } ?: return emptyList()
        val parsed = runCatching { json.decodeFromString<List<InstanceConfig>>(raw) }.getOrElse {
            markDegraded()
            return emptyList()
        }
        // 读出后立刻迁移旧字段，之后内存与磁盘都只有 baseUrls 一种形态。
        val migrated = parsed.map { it.migrated() }
        val safe = if (secureStorage) migrated else stripSecrets(migrated)
        if (safe != parsed) save(safe)
        return safe
    }

    override fun save(instances: List<InstanceConfig>) {
        val store = prefs ?: run {
            markDegraded()
            return
        }
        if (degradedState) return
        // 落盘前统一清掉旧字段：新版本只写 baseUrls。
        val clean = instances.map { it.migrated() }
        val safe = if (secureStorage) clean else stripSecrets(clean)
        runCatching {
            store.edit().putString(KEY_INSTANCES, json.encodeToString(safe)).apply()
        }.onFailure { markDegraded() }
    }

    override fun activeId(): String? {
        val store = prefs ?: run {
            markDegraded()
            return null
        }
        if (degradedState) return null
        return runCatching { store.getString(KEY_ACTIVE, null) }.getOrElse {
            markDegraded()
            null
        }
    }

    override fun setActiveId(id: String?) {
        val store = prefs ?: run {
            markDegraded()
            return
        }
        if (degradedState) return
        runCatching {
            store.edit().apply {
                if (id == null) remove(KEY_ACTIVE) else putString(KEY_ACTIVE, id)
            }.apply()
        }.onFailure { markDegraded() }
    }

    override fun reset() {
        val cleared = runCatching {
            val context = appContext
            if (context != null) {
                // 加密偏好的 clear() 在密文损坏时可能仍尝试解密；直接删文件后重新建空库。
                context.deleteSharedPreferences(PREFS_ENCRYPTED)
                context.deleteSharedPreferences(PREFS_FALLBACK)
                val opened = openWithFallback(context)
                prefs = opened.first
                secureStorageState = opened.second
            } else {
                prefs?.edit()?.clear()?.apply()
            }
        }.isSuccess
        if (cleared) degradedState = false else markDegraded()
    }

    companion object {
        private const val KEY_INSTANCES = "instances_json"
        private const val KEY_ACTIVE = "active_instance"
        private const val PREFS_ENCRYPTED = "qwenpaw_instances"
        private const val PREFS_FALLBACK = "qwenpaw_instances_fallback"

        private fun openWithFallback(context: Context): Pair<SharedPreferences?, Boolean> {
            val encrypted = runCatching {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                val prefs = EncryptedSharedPreferences.create(
                    context,
                    PREFS_ENCRYPTED,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                ) as SharedPreferences
                prefs to true
            }.getOrNull()
            if (encrypted != null) return encrypted
            // 极少数机型 Keystore 异常时降级到普通存储，保证应用可用。
            // 但凭据不能跟着降级：明文落盘的 token/反代密码等于把实例交出去。
            return runCatching {
                context.getSharedPreferences(PREFS_FALLBACK, Context.MODE_PRIVATE) to false
            }.getOrNull() ?: (null to false)
        }

        /**
         * 普通存储只保留非敏感字段。
         *
         * `username` 与 `basicUser` 是账号名，不是口令，保留下来让用户只需重填
         * token/密码；`token` 与 `basicPassword` 必须清掉。
         */
        internal fun stripSecrets(instances: List<InstanceConfig>): List<InstanceConfig> =
            instances.map { it.copy(token = null, basicPassword = null) }
    }
}
