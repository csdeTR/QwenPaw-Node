package io.qwenpaw.node.data

import io.qwenpaw.node.R
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.data.local.InstanceConfig
import io.qwenpaw.node.data.local.InstanceIdentity
import io.qwenpaw.node.data.local.InstanceStore
import io.qwenpaw.node.data.model.AgentDto
import io.qwenpaw.node.data.remote.ApiException
import io.qwenpaw.node.data.remote.BasicAuth
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.ErrorText
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.ui.i18n.Texts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.UUID

/** 编辑实例时重新登录的结果。 */
data class CredentialLoginResult(
    val instance: InstanceConfig,
    /** 服务端确实要求登录；false 表示这组凭据未被验证，仅保留原 token。 */
    val authRequired: Boolean,
)

/** 用现成令牌建立实例的结果。 */
data class TokenConnectResult(
    val instance: InstanceConfig,
    /** 服务端承认的令牌所属用户；反代分支或未启用登录时为 null。 */
    val username: String?,
    /** 服务端未启用登录认证，这枚令牌不会被执行链校验。 */
    val authDisabled: Boolean,
)

/** 令牌试探的结论。 */
sealed interface TokenCheck {
    /** 服务端承认这枚令牌；[username] 取服务端响应，可能为 null。 */
    data class Valid(val username: String?) : TokenCheck

    /** 服务端未启用登录认证，令牌无从校验。 */
    data object AuthDisabled : TokenCheck

    /** 令牌不可用，[reason] 是给用户看的原因。 */
    data class Invalid(val reason: String) : TokenCheck

    /** 地址前面挡着反向代理的 HTTP Basic，先填那一层凭据。 */
    data object ProxyAuthRequired : TokenCheck
}

/**
 * 一次地址验证的结果。
 *
 * [baseUrl] 是**实际命中**的地址，可能不是列表里的第一个——这正是回退生效的证据。
 */
data class VerifyResult(
    val baseUrl: String,
    val version: String,
    val needsLogin: Boolean,
    /**
     * 该地址被反向代理的 HTTP Basic 拦住了。
     *
     * 这不是「验证失败」：地址是通的，只是缺一层凭据。界面应当就地展开
     * 「反向代理验证」让它填，而不是把用户送回填地址那一步。
     */
    val proxyAuthRequired: Boolean = false,
    /** 本次验证读到的身份指纹；null 表示没有做比对。 */
    val identity: InstanceIdentity? = null,
    /** 与已保存指纹的比对结论；弱信号不会判成 [IdentityVerdict.DIFFERENT]。 */
    val identityVerdict: IdentityVerdict = IdentityVerdict.INCONCLUSIVE,
    /**
     * 同一地址上配套插件（QwenPaw Node Bridge）的探测结论。
     *
     * 验证阶段还没有登录 token，因此开启了 Web 登录认证的服务端会返回 401，
     * 此时记为 [io.qwenpaw.node.data.plugin.BridgeStatus.Unknown]，
     * 不能据此判断「没有安装」。
     */
    val bridge: io.qwenpaw.node.data.plugin.BridgeStatus =
        io.qwenpaw.node.data.plugin.BridgeStatus.Unknown,
)

/**
 * 单条地址的诊断结果。
 *
 * TCP 与 QwenPaw 分开记录：端口能连上但版本读不到，说明是服务层而不是网络层的问题。
 */
data class AddressProbeResult(
    val url: String,
    val tcp: TcpProbe,
    val version: String? = null,
    val needsLogin: Boolean = false,
    /** 实例带令牌时才有结论；未带令牌为 null。 */
    val tokenValid: Boolean? = null,
    val proxyAuthRequired: Boolean = false,
    val error: String? = null,
    val elapsedMs: Long = 0,
)

/**
 * 托管平台上的 QwenPaw 实例。这类实例不能经本客户端连接。
 *
 * 两种都是平台的演示环境：连接走平台自己的鉴权与转发，客户端按「自建实例」的方式
 * 直连只会得到一堆看不懂的 401/404。与其让用户反复试，不如在填地址这一步就说明白。
 */
internal enum class HostedPlatform(
    /** 匹配用的主机名；子域名一并拦截。 */
    val host: String,
    /** 给用户看的原因与建议。 */
    @androidx.annotation.StringRes val messageRes: Int,
) {
    AGENTSCOPE(
        host = "qwenpaw.platform.agentscope.io",
        messageRes = R.string.drest_hosted_agentscope,
    ),
    MODELSCOPE(
        host = "modelscope.cn",
        messageRes = R.string.drest_hosted_modelscope,
    ),
}

/**
 * 判断主机是否属于某个托管平台。
 *
 * 子域名一并命中：`xxx.modelscope.cn` 同样是创空间实例。
 */
internal fun hostedPlatformOf(host: String): HostedPlatform? {
    val h = host.trim().lowercase().removeSuffix(".")
    if (h.isEmpty()) return null
    return HostedPlatform.entries.firstOrNull { h == it.host || h.endsWith("." + it.host) }
}

/**
 * 多实例仓库：负责实例的增删改查、当前激活实例以及登录。
 *
 * 所有网络操作都在 IO 线程执行，token 只保存在加密偏好与内存配置中。
 */
class InstanceRepository(
    private val store: io.qwenpaw.node.data.local.InstanceStorage,
    private val api: QwenPawApi,
    private val network: NetworkMonitor? = null,
) {
    /** 地址级隧道网关；由应用层注入。 */
    var tunnelGateway: io.qwenpaw.node.data.terminal.AddressTunnelGateway? = null

    private val tunnelPort = object : AddressTunnelPort {
        override fun runningUrl(instanceId: String, entry: AddressEntry): String? =
            tunnelGateway?.runningUrl(instanceId, entry.id)

        override suspend fun ensureStarted(instanceId: String, entry: AddressEntry): String? =
            tunnelGateway?.ensureStarted(instanceId, entry)
    }

    /** Keystore 不可用时为 false；此时凭据不会落盘，界面应提示重新输入。 */
    val secureCredentialStorage: Boolean get() = store.secureStorage

    private val _instances = MutableStateFlow(store.load())
    val instances: StateFlow<List<InstanceConfig>> = _instances.asStateFlow()

    private val _activeId = MutableStateFlow(store.activeId())
    val activeId: StateFlow<String?> = _activeId.asStateFlow()

    /**
     * 加密实例存储是否已降级（创建、读取或写入失败）。
     *
     * 降级期间不把空列表写回磁盘，原文件保留；用户需在提示中确认重置后再重新添加实例。
     */
    private val _storageDegraded = MutableStateFlow(store.degraded)
    val storageDegraded: StateFlow<Boolean> = _storageDegraded.asStateFlow()

    /** 重置损坏的本机实例存储，并重新读取为空列表。仅在用户显式确认后调用。 */
    fun resetStorage() {
        store.reset()
        _instances.value = store.load()
        _activeId.value = store.activeId()
        _storageDegraded.value = store.degraded
    }

    fun active(): InstanceConfig? =
        _instances.value.firstOrNull { it.id == _activeId.value } ?: _instances.value.firstOrNull()

    /**
     * 本次运行中每个实例实际连通的地址。
     *
     * **只存在内存里，不落盘。** 用户明确要求「不记忆」，即下次启动仍按设定顺序尝试；
     * 但同一次运行里已经探明的问题地址没必要每发一条消息就再试一遍，
     * 所以这里留一个运行期缓存。
     *
     * **按网络类型分桶**（键形如 `id@vpn`）。不分的后果很具体：在家连上局域网后
     * 缓存记下 `192.168.x.x`，出门 VPN 上线时缓存仍指向那个地址，
     * 于是每条请求都要先等一遍连接超时才回退——这正是「备用地址不生效」的观感来源。
     * 网络一变，桶就换，缓存自然失效。
     */
    private val runtimeHit = mutableMapOf<String, String>()

    /**
     * 本次运行手动指定的地址。键为实例 id，**不落盘**，进程结束即失效。
     *
     * 与 [InstanceConfig.preferredBaseUrl] 是两件事：那个是用户长期偏好，要写进配置；
     * 这个是「我现在就想走这条」，只影响本次打开。
     */
    private val sessionPick = mutableMapOf<String, String>()

    private fun bucketKey(instanceId: String): String =
        instanceId + "@" + (network?.current?.value?.kind ?: "other")

    /**
     * 解析出一次请求应当使用的地址顺序。
     *
     * 优先级：
     * 1. 本次运行手动指定的地址（[sessionPick]，仅本次打开有效）
     * 2. 当前网络命中某条地址的 `preferOn`（例如「检测到 VPN 时用 EasyTier」）
     * 3. 用户长期指定的 [InstanceConfig.preferredBaseUrl]
     * 4. 本次运行在该网络下已探明的可用地址
     * 5. 用户设定的原始顺序
     *
     * 前四种都只是**提到最前**，不去重也不排他：指定地址坏了仍然能回退，
     * 否则一次手动选择会让实例在地址故障时彻底不可用。
     */
    fun resolveOrder(instance: InstanceConfig): List<String> {
        val entries = instance.addresses.map { it.ensureId() }
        fun urlOf(entry: AddressEntry): String? = when (entry.type) {
            io.qwenpaw.node.data.local.AddressType.DIRECT -> entry.url
            io.qwenpaw.node.data.local.AddressType.SSH ->
                tunnelGateway?.runningUrl(instance.id, entry.id)
        }
        val urls = entries.mapNotNull(::urlOf)
        val base = resolveOrderPure(
            addresses = urls,
            // 手动指定必须排第一：用户点了「本次使用」，却仍走别的地址，等于没生效。
            sessionPick = sessionPick[instance.id],
            preferUrl = network?.let { monitor ->
                val kind = monitor.current.value.kind
                val ssid = monitor.current.value.ssid
                entries.firstOrNull { it.preferOn?.matches(kind, ssid) == true }?.let(::urlOf)
            },
            preferredBaseUrl = instance.preferredBaseUrl,
            runtimeHit = runtimeHit[bucketKey(instance.id)],
        )
        return base
    }

    private fun persistTunnelCredentials(instanceId: String, entries: List<AddressEntry>) {
        entries.forEach { entry ->
            if (entry.type == io.qwenpaw.node.data.local.AddressType.SSH) {
                tunnelGateway?.persistCredentials(instanceId, entry.ensureId())
            }
        }
    }

    /** 本次运行手动指定的地址；未指定时为 null。 */
    fun sessionAddress(instanceId: String): String? = sessionPick[instanceId]

    /**
     * 服务端是否要求登录。
     *
     * 判定式与 [probeAgents]、[connect] 保持一致：`enabled && has_users`。
     * 只开 `enabled` 却没有用户时，登录接口无从登录，按「不需要登录」处理。
     */
    suspend fun authRequired(baseUrl: String): Boolean {
        val normalized = runCatching { normalizeBaseUrl(baseUrl) }.getOrNull() ?: return false
        val status = runCatching { api.authStatus(normalized) }.getOrNull() ?: return false
        return loginRequired(status)
    }

    /**
     * 目标服务端是否要求登录；所有候选地址都无法给出结论时返回 null。
     *
     * 与 [authRequired] 不同，这里不把「探测失败」当成「不需要登录」：
     * 编辑保存据此决定能否跳过登录凭据校验，只有服务端明确答复未启用认证才放宽。
     */
    suspend fun authRequiredOrNull(
        instance: InstanceConfig,
        basicAuth: BasicAuth? = null,
    ): Boolean? {
        val urls = resolveOrder(instance).ifEmpty { listOf(instance.primaryBaseUrl) }
        for (raw in urls) {
            val normalized = runCatching { normalizeBaseUrl(raw) }.getOrNull() ?: continue
            val status = withContext(Dispatchers.IO) {
                runCatching {
                    api.authStatus(normalized, basicAuth, QwenPawApi.probeClient())
                }.getOrNull()
            } ?: continue
            return loginRequired(status)
        }
        return null
    }

    /**
     * 用这组账号试登录一次，只回答「能不能登录」。
     *
     * 返回 null 表示通过，非 null 是给界面显示的原因。
     *
     * 引导页第 2 步在点「下一步」时调用：先前要等到第 3 步读智能体才登录，
     * 账号写错的人会在第 3 步看到一个与账号无关的报错，还要退回去重填。
     *
     * 会顺带吊销这次登录换来的 token：token 由第 4 步的 [connect] 重新申请，
     * 这里只做校验，不该在服务端留下一批用不到的凭据。
     */
    suspend fun checkLogin(
        baseUrl: String,
        username: String,
        password: String,
        basicAuth: BasicAuth? = null,
    ): String? {
        val normalized = runCatching { normalizeBaseUrl(baseUrl) }.getOrNull()
            ?: return Texts.get(R.string.instance_error_address_invalid)
        return runCatching {
            val status = api.authStatus(normalized, basicAuth)
            if (!loginRequired(status)) return@runCatching
            val token = api.login(
                normalized,
                username,
                password,
                permanent = false,
                basicAuth = basicAuth,
            ).token
            // 吊销失败不影响结论：账号确实是对的，留下一个会话 token 也不算错误。
            runCatching { api.revokeToken(Connection(normalized, token, "default", basicAuth), token) }
        }.exceptionOrNull()?.let { ErrorText.of(it) }
    }

    /**
     * 指定本次运行使用的地址。传 null 或列表外的地址都表示恢复自动。
     *
     * 不落盘：用户要的是「仅在本次打开生效」。
     */
    fun chooseSessionAddress(instanceId: String, baseUrl: String?) {
        val instance = _instances.value.firstOrNull { it.id == instanceId } ?: return
        val valid = baseUrl?.takeIf { url ->
            url.isNotBlank() && instance.addresses.any { it.url == url }
        }
        if (valid == null) sessionPick.remove(instanceId) else sessionPick[instanceId] = valid
    }

    /** 当前实例的可用地址：取解析顺序的第一个。 */
    fun resolvedBaseUrl(instance: InstanceConfig): String =
        resolveOrder(instance).firstOrNull() ?: instance.primaryBaseUrl

    /**
     * 当前实际使用的地址条目。
     *
     * 首页据此显示别名与「直连 / SSH 隧道」标签。用 [resolvedBaseUrl] 反查，
     * 而不是取列表第一条：回退或临时指定后，生效的可能不是用户排在最前的那条。
     * SSH 条目只有正在运行时才有本地 URL，停止后自然回落到实际生效的直连地址。
     */
    fun activeEntry(instance: InstanceConfig? = active()): AddressEntry? {
        instance ?: return null
        val target = resolvedBaseUrl(instance)
        return instance.addresses.map { it.ensureId() }.firstOrNull { entry ->
            when (entry.type) {
                AddressType.DIRECT -> entry.url == target
                AddressType.SSH ->
                    tunnelGateway?.runningUrl(instance.id, entry.id) == target
            }
        }
    }

    /**
     * 按解析顺序探测，返回第一个可达的地址；全部不可达时返回 null。
     *
     * 为什么需要它：`resolvedBaseUrl` 只是「按优先级排序后的第一个」，
     * 并不保证可达。冷启动（或重装）时运行期缓存是空的，若用户把局域网地址排在
     * 第一位而此刻在外网，界面会直接报连接失败——备用地址形同不存在。
     *
     * 用 [QwenPawApi.probeClient] 的短超时，全部失败最坏也就每个地址 8 秒。
     */
    suspend fun probeReachable(instance: InstanceConfig): String? {
        val hit = runCatching {
            AddressChain.firstReachable(instance.id, orderedEntries(instance), tunnelPort) { url ->
                api.versionWith(url, QwenPawApi.probeClient(), instance.basicAuth)
            }
        }.getOrNull() ?: return null
        runtimeHit[bucketKey(instance.id)] = hit.first
        updateServerVersion(instance.id, hit.second.version)
        return hit.first
    }

    /** 当前网络类型，供界面显示「当前网络：VPN」。 */
    fun networkKind(): String = network?.current?.value?.kind ?: NetworkMonitor.Snapshot.KIND_OTHER

    fun networkSsid(): String? = network?.current?.value?.ssid

    fun connection(instance: InstanceConfig? = active()): Connection? =
        instance?.let {
            Connection(resolvedBaseUrl(it), it.token, it.agentId, it.basicAuth)
        }

    /**
     * 按地址顺序尝试，命中的地址原样返回。
     *
     * 只对**连接类**失败换地址：HTTP 业务错误（4xx/5xx）说明地址是通的，
     * 换下一个地址既解决不了问题，还会掩盖真实原因。
     *
     * 成功地址**不改写列表顺序**。用户把局域网地址放在前面是有意的，
     * 隧道地址可能更慢；安静地调整顺序会让下次连接变慢且难以解释。
     */
    suspend fun <T> withFallback(
        baseUrls: List<String>,
        token: String?,
        agentId: String,
        /** 实例 id 用于记录本次运行命中的地址；不需要记忆时传 null。 */
        instanceId: String? = null,
        /** 反代凭据；非空时随每个候选地址一起带上。 */
        basicAuth: BasicAuth? = null,
        /** 每次尝试前回调，用于展示「正在验证 1/2」。 */
        onAttempt: (index: Int, total: Int, url: String) -> Unit = { _, _, _ -> },
        block: suspend (Connection) -> T,
    ): Pair<Connection, T> {
        val (url, result) = AddressFallback.firstReachable(baseUrls, onAttempt) { url ->
            block(Connection(url, token, agentId, basicAuth))
        }
        if (instanceId != null) runtimeHit[bucketKey(instanceId)] = url
        return Connection(url, token, agentId, basicAuth) to result
    }

    /**
     * 按地址条目回退：直连直接试，SSH 条目先启动隧道再试；失败继续下一条。
     *
     * 与 [withFallback] 的区别是候选是「条目」而不是现成 URL——隧道必须在轮到它时
     * 才启动，否则多条隧道会被依次启动又互相踢掉，只剩最后一条可用。
     */
    suspend fun <T> withFallbackEntries(
        instanceId: String,
        entries: List<AddressEntry>,
        token: String?,
        agentId: String,
        basicAuth: BasicAuth? = null,
        onAttempt: (index: Int, total: Int, url: String) -> Unit = { _, _, _ -> },
        block: suspend (Connection) -> T,
    ): Pair<Connection, T> {
        val (url, result) = AddressChain.firstReachable(
            instanceId = instanceId,
            entries = entries,
            tunnel = tunnelPort,
            onAttempt = onAttempt,
        ) { url ->
            block(Connection(url, token, agentId, basicAuth))
        }
        runtimeHit[bucketKey(instanceId)] = url
        return Connection(url, token, agentId, basicAuth) to result
    }

    /** 已保存实例的条目顺序：偏好与运行期命中提到最前，其余保持用户原顺序。 */
    fun orderedEntries(instance: InstanceConfig): List<AddressEntry> {
        val entries = instance.addresses.map { it.ensureId() }
        fun urlOf(entry: AddressEntry): String? = when (entry.type) {
            io.qwenpaw.node.data.local.AddressType.DIRECT -> entry.url
            io.qwenpaw.node.data.local.AddressType.SSH ->
                tunnelGateway?.runningUrl(instance.id, entry.id)
        }
        val preferMatched = network?.let { monitor ->
            val kind = monitor.current.value.kind
            val ssid = monitor.current.value.ssid
            entries.firstOrNull { it.preferOn?.matches(kind, ssid) == true }?.let(::urlOf)
        }
        val keys = listOfNotNull(
            sessionPick[instance.id],
            preferMatched,
            instance.preferredBaseUrl,
            runtimeHit[bucketKey(instance.id)],
        ).distinct()
        val front = keys.mapNotNull { key ->
            entries.firstOrNull { urlOf(it) == key }
        }
        return (front + entries.filter { it !in front }).distinct()
    }

    /**
     * 轻量验证一组地址是否可用。
     *
     * 只发 **一个** `GET /api/version`，并用专用的 [QwenPawApi.probeClient]：
     * 主客户端的读超时是 10 分钟，遇上「连上但对端不回包」（隧道或 VPN 半开连接）
     * 会让用户干等十几秒甚至更久。探测只需要回答「这个地址现在通不通」。
     *
     * 拿到版本后顺带查一次 `GET /api/auth/status`：那个端点是公开的，成本很低，
     * 却能让界面在验证阶段就提示「下一步要填账号」，而不是等用户点了提交才被 401 拦住。
     *
     * 传 [instanceId] 时，命中的地址会写进运行期缓存——否则用户在验证里看到
     * 「已回退到 X」，随后真正连接时仍要从列表第一条重新试起。
     */
    suspend fun verify(
        baseUrls: List<String>,
        onAttempt: (index: Int, total: Int, url: String) -> Unit = { _, _, _ -> },
        instanceId: String? = null,
        /** 反代凭据。给了就能验证到「反代之后」的真实状态。 */
        basicAuth: BasicAuth? = null,
        /**
         * 已保存实例的 token。
         *
         * 开着登录的服务端只有带 token 才能读到配套插件版本；为 null 时
         * 插件探测会得到 401，结果记「未能确认」。
         */
        token: String? = null,
    ): VerifyResult {
        val normalized = normalize(baseUrls)
        val ordered = prioritizeRuntimeHit(normalized, instanceId)
        // 反代拦下时不能按「地址不可达」处理：地址是通的，换下一个地址
        // 同样会被拦。因此这里先单独探一次，把「缺凭据」与「连不上」分开。
        val (conn, result) = try {
            // 验证走并行：坏地址不再按顺序把总时长累加。普通请求仍走
            // withFallback 串行，避免每条消息都同时打向所有地址。
            val (hit, value) = AddressFallback.firstReachableParallel(
                ordered,
                onAttempt = onAttempt,
            ) { url ->
                probeVersion(Connection(url, token, "default", basicAuth))
            }
            if (instanceId != null) runtimeHit[bucketKey(instanceId)] = hit
            Connection(hit, token, "default", basicAuth) to value
        } catch (e: ApiException) {
            if (e.code == 401 &&
                ErrorText.classify401(e.detail ?: e.message, e.wwwAuthenticate) ==
                ErrorText.AuthFailure.PROXY_BASIC
            ) {
                // 已经填了反代凭据却仍被拦，说明这组账号密码不对。
                // 此时「需要填写反向代理账号与密码」是错的——用户已经填了，
                // 要说的是「填的不对」，否则他会去检查一个本来就填对了的字段。
                if (basicAuth != null) {
                    throw ApiException(
                        code = 401,
                        message = e.message,
                        userHint = Texts.get(R.string.instance_error_proxy_auth_rejected),
                        detail = e.detail,
                        wwwAuthenticate = e.wwwAuthenticate,
                        tokenSent = false,
                    )
                }
                // 没填凭据：这不是「连不上」，也不需要换地址（同一台机器的反代配置相同）。
                // 返回一个专门的标记，界面据此就地展开凭据输入，而不是报「验证失败」。
                return VerifyResult(
                    baseUrl = normalized.first(),
                    version = "",
                    needsLogin = false,
                    proxyAuthRequired = true,
                )
            }
            throw e
        }
        // 只有已保存实例、已有指纹且这次带了 token 才做比对：
        // 新实例没有可比的基准，无 token 时两次请求都会 401。
        val saved = instanceId?.let { id -> _instances.value.firstOrNull { it.id == id } }
        val currentIdentity = if (saved?.identity != null && token != null) {
            runCatching { fetchIdentity(conn) }.getOrNull()
        } else {
            null
        }
        return result.copy(
            baseUrl = conn.baseUrl,
            identity = currentIdentity,
            identityVerdict = compareIdentity(saved?.identity, currentIdentity),
        )
    }

    /**
     * 诊断页的单条地址探测：先判 TCP 端口，再判 QwenPaw 版本与登录状态。
     *
     * 与 [verify] 的区别是不换地址、不抛异常，每个地址各自给出结论，界面才能逐行展示。
     */
    suspend fun probeAddress(instance: InstanceConfig, url: String): AddressProbeResult {
        val normalized = runCatching { normalizeBaseUrl(url) }.getOrNull() ?: url
        val tcp = NetworkProbe.tcp(normalized)
        if (!tcp.reachable) {
            return AddressProbeResult(url = normalized, tcp = tcp, error = tcp.error)
        }
        val startedAt = System.currentTimeMillis()
        return try {
            val version = withContext(Dispatchers.IO) {
                api.versionWith(normalized, QwenPawApi.probeClient(), instance.basicAuth).version
            }
            val status = runCatching {
                withContext(Dispatchers.IO) {
                    api.authStatus(normalized, instance.basicAuth, QwenPawApi.probeClient())
                }
            }.getOrNull()
            val tokenValid = instance.token?.takeIf { it.isNotBlank() }?.let { token ->
                runCatching {
                    withContext(Dispatchers.IO) {
                        api.verifyTokenDetail(
                            Connection(normalized, token, instance.agentId, instance.basicAuth),
                        )
                    }
                }.fold(onSuccess = { it.valid }, onFailure = { false })
            }
            AddressProbeResult(
                url = normalized,
                tcp = tcp,
                version = version,
                needsLogin = status?.let { loginRequired(it) } ?: false,
                tokenValid = tokenValid,
                elapsedMs = System.currentTimeMillis() - startedAt,
            )
        } catch (e: ApiException) {
            val proxy = e.code == 401 &&
                ErrorText.classify401(e.detail ?: e.message, e.wwwAuthenticate) ==
                ErrorText.AuthFailure.PROXY_BASIC
            AddressProbeResult(
                url = normalized,
                tcp = tcp,
                proxyAuthRequired = proxy,
                error = if (proxy) {
                    Texts.get(R.string.diag_proxy_auth_required)
                } else {
                    ErrorText.of(e)
                },
                elapsedMs = System.currentTimeMillis() - startedAt,
            )
        } catch (e: Exception) {
            AddressProbeResult(
                url = normalized,
                tcp = tcp,
                error = ErrorText.of(e),
                elapsedMs = System.currentTimeMillis() - startedAt,
            )
        }
    }

    /** 读身份指纹：agent 的 id/workspace 是强信号，头像只作弱信号保存。 */
    private suspend fun fetchIdentity(conn: Connection): InstanceIdentity =
        identityOf(
            conn = conn,
            agents = withContext(Dispatchers.IO) { api.agents(conn) },
        )

    private suspend fun identityOf(conn: Connection, agents: List<AgentDto>): InstanceIdentity {
        val avatarHash = runCatching {
            withContext(Dispatchers.IO) { api.avatarProfile(conn) }
        }.getOrNull()?.let { profile ->
            (listOfNotNull(profile.selected) + profile.history.map { it.id })
                .sorted()
                .joinToString(",")
        }
        return InstanceIdentity(
            agentIds = agents.map { it.id },
            workspaces = agents.mapNotNull { agent ->
                agent.workspaceDir.takeIf { it.isNotBlank() }?.let { agent.id to it }
            }.toMap(),
            avatarHash = avatarHash,
        )
    }

    /** 用该地址所属网络档位的短超时，并行探版本、登录状态与插件。 */
    private suspend fun probeVersion(probe: Connection): VerifyResult = coroutineScope {
        val http = QwenPawApi.probeClient(AddressProbePlan.policyOf(probe.baseUrl))
        val version = withContext(Dispatchers.IO) {
            api.versionWith(probe.baseUrl, http, probe.basicAuth).version
        }
        // 鉴权状态查不到不算失败：验证的核心结论是「地址通不通」，
        // 拿不到 status 只影响「这一步之后是否要填账号」的预判。
        val login = async(Dispatchers.IO) {
            runCatching {
                loginRequired(api.authStatus(probe.baseUrl, probe.basicAuth, http))
            }.getOrDefault(false)
        }
        // 配套插件顺带探一次：用户在同一屏就能确认「服务端通了、插件装没装」。
        // 带 token 时能读到真实版本；新增实例这一阶段还没有 token，401 只能记为「待确认」。
        val bridge = async(Dispatchers.IO) {
            runCatching {
                api.pluginBridgeInfo(probe, http)?.let {
                    io.qwenpaw.node.data.plugin.BridgeStatus.Ready(it)
                } ?: io.qwenpaw.node.data.plugin.BridgeStatus.Absent
            }.getOrElse { e ->
                if (e is ApiException && (e.code == 401 || e.code == 403)) {
                    io.qwenpaw.node.data.plugin.BridgeStatus.Unknown
                } else {
                    io.qwenpaw.node.data.plugin.BridgeStatus.Absent
                }
            }
        }
        VerifyResult(
            baseUrl = probe.baseUrl,
            version = version,
            needsLogin = login.await(),
            bridge = bridge.await(),
        )
    }

    /** 本次运行命中的地址排到最前；它已不在列表里时保持原顺序。 */
    private fun prioritizeRuntimeHit(urls: List<String>, instanceId: String?): List<String> {
        if (instanceId == null) return urls
        val hit = runtimeHit[bucketKey(instanceId)] ?: return urls
        if (hit !in urls) return urls
        return listOf(hit) + urls.filter { it != hit }
    }

    /** 只探测地址是否可用并列出智能体，不写盘。连接页选智能体时用。 */
    suspend fun probeAgents(
        baseUrls: List<String>,
        username: String?,
        password: String?,
        basicAuth: BasicAuth? = null,
    ): List<AgentDto> {
        val normalized = normalize(baseUrls)
        val (_, agents) = withFallback(normalized, null, "default", basicAuth = basicAuth) { probe ->
            val status = api.authStatus(probe.baseUrl, probe.basicAuth)
            var token: String? = null
            if (loginRequired(status)) {
                if (username.isNullOrBlank() || password.isNullOrBlank()) {
                    // userHint 必须一起给：只写 message 的话，[ErrorText.of] 会落到
                    // 401 的默认分支，把「还没填账号」说成「登录已失效」。
                    val msg = Texts.get(R.string.instance_error_login_required)
                    throw ApiException(401, msg, msg, tokenSent = false)
                }
                token = api.login(
                    probe.baseUrl,
                    username,
                    password,
                    permanent = true,
                    basicAuth = probe.basicAuth,
                ).token
            }
            api.agents(Connection(probe.baseUrl, token, "default", probe.basicAuth))
        }
        return agents.filter { it.availableInChat }
    }

    /**
     * 用访问令牌探测地址并列出智能体，不写盘。
     *
     * 扫码登录在首连引导第 3 步要用它：此时还没有实例，也没有账号密码。
     * 令牌是否有效由服务端回答（反代实例经业务端点校验）。
     */
    suspend fun probeAgentsWithToken(
        baseUrls: List<String>,
        token: String,
        basicAuth: BasicAuth? = null,
    ): List<AgentDto> {
        val normalized = normalize(baseUrls)
        val (_, agents) = withFallback(normalized, null, "default", basicAuth = basicAuth) { probe ->
            val conn = Connection(probe.baseUrl, token, "default", probe.basicAuth)
            api.verifyTokenDetail(conn)
            api.agents(conn)
        }
        return agents.filter { it.availableInChat }
    }

    /**
     * 编辑实例时验证并更新登录凭据。
     *
     * **先登录成功再落盘**：失败时旧 token 与旧用户名保持不变，用户不会因为
     * 打错一次密码而丢掉本来还能用的连接。服务端未要求登录时不覆盖已有 token。
     */
    suspend fun loginAndUpdate(
        instance: InstanceConfig,
        username: String,
        password: String,
        basicAuth: BasicAuth?,
    ): CredentialLoginResult {
        var token: String? = null
        var resolvedUser: String? = null
        var authRequired = false
        withFallbackEntries(
            instanceId = instance.id,
            entries = orderedEntries(instance),
            token = null,
            agentId = instance.agentId,
            basicAuth = basicAuth,
        ) { probe ->
            val status = api.authStatus(probe.baseUrl, probe.basicAuth)
            if (loginRequired(status)) {
                authRequired = true
                val auth = api.login(
                    probe.baseUrl,
                    username,
                    password,
                    permanent = true,
                    basicAuth = probe.basicAuth,
                )
                token = auth.token
                resolvedUser = auth.username ?: username
            }
        }
        val updated = instance.copy(
            token = token ?: instance.token,
            username = resolvedUser ?: instance.username,
            basicUser = basicAuth?.user,
            basicPassword = basicAuth?.password,
        )
        val list = _instances.value.toMutableList()
        val index = list.indexOfFirst { it.id == updated.id }
        if (index >= 0) list[index] = updated else list += updated
        persist(list)
        return CredentialLoginResult(updated, authRequired)
    }

    /**
     * 用已保存实例的凭据列智能体。
     *
     * 实例若已有 token 就直接复用；没有 token 但服务端开着登录时，
     * 拿不到凭据就只能靠调用方处理（这里会抛出 401）。
     */
    suspend fun agentsFor(instance: InstanceConfig): List<AgentDto> {
        val (_, agents) = withFallbackEntries(
            instanceId = instance.id,
            entries = orderedEntries(instance),
            token = instance.token,
            agentId = instance.agentId,
            basicAuth = instance.basicAuth,
        ) { conn ->
            api.agents(conn)
        }
        return agents.filter { it.availableInChat }
    }

    /**
     * 新增或更新一个实例。
     *
     * 鉴权说明：QwenPaw 默认只监听 127.0.0.1 且本地请求免鉴权；
     * 当 `--host 0.0.0.0` 暴露到局域网且开启了 Web 登录时，才需要用户名密码。
     *
     * [baseUrls] 按用户设定的顺序保存，命中的地址不会因此被提到前面。
     */
    suspend fun connect(
        name: String,
        addresses: List<AddressEntry>,
        username: String?,
        password: String?,
        agentId: String,
        existingId: String? = null,
        /** 反向代理的 HTTP Basic 凭据；两个字段都非空才带。 */
        basicAuth: BasicAuth? = null,
    ): InstanceConfig {
        val entries = normalizeEntries(addresses)
        // 先确定实例 id 再启动隧道：隧道的凭据与主机指纹域都带实例 id，
        // 若先用 "new" 起隧道、落盘时再换随机 id，之后的解析会认不出这条会话。
        val instanceId = existingId ?: java.util.UUID.randomUUID().toString()
        var resolvedToken: String? = null
        var resolvedUser: String? = null
        var version: String? = null

        val (hit, agents) = withFallbackEntries(
            instanceId = instanceId,
            entries = entries,
            token = null,
            agentId = agentId,
            basicAuth = basicAuth,
        ) { probe ->
            val status = api.authStatus(probe.baseUrl, probe.basicAuth)
            if (loginRequired(status)) {
                if (username.isNullOrBlank() || password.isNullOrBlank()) {
                    // 与 probeAgents 同一处理：userHint 里放同一句，否则会被映射成
                    // 「登录已失效」——用户此时根本还没登录过。
                    val msg = Texts.get(R.string.instance_error_login_required)
                    throw ApiException(401, msg, msg, tokenSent = false)
                }
                val auth = api.login(
                    probe.baseUrl,
                    username,
                    password,
                    permanent = true,
                    basicAuth = probe.basicAuth,
                )
                resolvedToken = auth.token
                resolvedUser = auth.username ?: username
            }
            version = runCatching {
                api.version(probe.baseUrl, probe.basicAuth).version
            }.getOrNull()
            // 校验 token 与 agent 是否可用，顺便拿到智能体列表。
            api.agents(Connection(probe.baseUrl, resolvedToken, agentId, probe.basicAuth))
        }
        val selectable = agents.filter { it.availableInChat }
        val resolvedAgent = when {
            selectable.any { it.id == agentId } -> agentId
            selectable.isNotEmpty() -> selectable.first().id
            else -> agentId
        }

        // 连接成功时记录一次身份指纹，后续改地址/验证才有比对基准。
        val identity = runCatching {
            identityOf(
                conn = Connection(hit.baseUrl, resolvedToken, resolvedAgent, basicAuth),
                agents = agents,
            )
        }.getOrNull()
        return persistConnection(
            existingId = instanceId,
            name = name,
            entries = entries,
            agentId = resolvedAgent,
            hitUrl = hit.baseUrl,
            token = resolvedToken,
            username = resolvedUser,
            version = version,
            basicAuth = basicAuth,
            identity = identity,
            credentialMode = InstanceConfig.CREDENTIAL_MODE_PASSWORD,
        )
    }

    /**
     * 直接用一枚现成的访问令牌建立实例。
     *
     * 与 [connect] 的差别只有一处：令牌不是换来的，而是用户粘贴或扫码得到的，
     * 因此没有 `login` 那一步。令牌本身仍需由服务端校验，校验不通过就不落盘——
     * 否则用户会带着一枚假令牌进主界面，每一条消息都 401。
     *
     * 服务端未启用登录时令牌不会被执行链校验，这里照样保存并返回
     * [authDisabled] 为 true，由界面说明这一点；直接拒绝会让「先存实例再开登录」
     * 这种顺序变得无法操作。
     */
    suspend fun connectWithToken(
        name: String,
        addresses: List<AddressEntry>,
        token: String,
        agentId: String,
        existingId: String? = null,
        basicAuth: BasicAuth? = null,
    ): TokenConnectResult {
        val entries = normalizeEntries(addresses)
        val instanceId = existingId ?: java.util.UUID.randomUUID().toString()
        var version: String? = null
        var username: String? = null
        var authDisabled = false

        val (hit, agents) = withFallbackEntries(
            instanceId = instanceId,
            entries = entries,
            token = token,
            agentId = agentId,
            basicAuth = basicAuth,
        ) { probe ->
            val status = api.authStatus(probe.baseUrl, probe.basicAuth)
            if (!loginRequired(status)) authDisabled = true
            val conn = Connection(probe.baseUrl, token, agentId, probe.basicAuth)
            // 反代开启时 `/api/auth/verify` 读不到 `?token=`，校验改由业务端点完成。
            val check = api.verifyTokenDetail(conn)
            username = check.username?.takeIf { it.isNotBlank() }
            version = runCatching { api.version(probe.baseUrl, probe.basicAuth).version }.getOrNull()
            api.agents(conn)
        }
        val selectable = agents.filter { it.availableInChat }
        val resolvedAgent = when {
            selectable.any { it.id == agentId } -> agentId
            selectable.isNotEmpty() -> selectable.first().id
            else -> agentId
        }
        val identity = runCatching {
            identityOf(
                conn = Connection(hit.baseUrl, token, resolvedAgent, basicAuth),
                agents = agents,
            )
        }.getOrNull()
        val config = persistConnection(
            existingId = instanceId,
            name = name,
            entries = entries,
            agentId = resolvedAgent,
            hitUrl = hit.baseUrl,
            token = token,
            username = username,
            version = version,
            basicAuth = basicAuth,
            identity = identity,
            credentialMode = InstanceConfig.CREDENTIAL_MODE_TOKEN,
        )
        return TokenConnectResult(config, username, authDisabled)
    }

    /** 连接成功后的落盘与旧值合并。两种登录方式只在上游取令牌那一步不同。 */
    private fun persistConnection(
        existingId: String?,
        name: String,
        entries: List<AddressEntry>,
        agentId: String,
        hitUrl: String,
        token: String?,
        username: String?,
        version: String?,
        basicAuth: BasicAuth?,
        identity: InstanceIdentity?,
        credentialMode: String,
    ): InstanceConfig {
        val config = InstanceConfig(
            id = existingId ?: UUID.randomUUID().toString(),
            name = name.ifBlank { hitUrl },
            addresses = entries,
            agentId = agentId,
            serverVersion = version,
            token = token,
            username = username,
            basicUser = basicAuth?.user,
            basicPassword = basicAuth?.password,
            identity = identity,
            credentialMode = credentialMode,
        )
        persistTunnelCredentials(config.id, entries)
        val list = _instances.value.toMutableList()
        val index = list.indexOfFirst { it.id == config.id }
        // 更新已有实例时保留用户已经设好的别名与网络偏好：连接流程不认识这些字段，
        // 若整体覆盖，用户每次重连都会丢失别名。
        val merged = if (index >= 0) {
            val old = list[index]
            config.copy(
                addresses = config.addresses.map { fresh ->
                    val previous = old.addresses.firstOrNull { it.id == fresh.id }
                        ?: old.addresses.firstOrNull { it.url == fresh.url }
                    // 本次表单里填的别名/偏好优先，没填才回落到旧值。
                    fresh.copy(
                        alias = fresh.alias?.takeIf { it.isNotBlank() } ?: previous?.alias,
                        preferOn = fresh.preferOn ?: previous?.preferOn,
                        tunnel = fresh.tunnel ?: previous?.tunnel,
                    )
                },
                preferredBaseUrl = old.preferredBaseUrl?.takeIf { it in config.addresses.map { a -> a.url } },
                // 新指纹读不到时保留旧指纹，避免下一次验证失去比对基准。
                identity = config.identity ?: old.identity,
            )
        } else {
            config
        }
        if (index >= 0) list[index] = merged else list += merged
        // 记住本次运行实际命中的地址（仅内存），后续请求直接用这条，避免每条消息都重试坏地址。
        runtimeHit[bucketKey(merged.id)] = hitUrl
        persist(list)
        setActive(merged.id)
        return merged
    }

    /**
     * 试探一枚令牌在这组地址上是否可用，不写盘。
     *
     * 编辑实例时表单要回答「这枚令牌能不能用」，但用户还没点保存，
     * 不能动已有配置。
     */
    suspend fun checkToken(
        baseUrls: List<String>,
        token: String,
        basicAuth: BasicAuth? = null,
    ): TokenCheck {
        val normalized = runCatching { normalize(baseUrls) }.getOrElse { return TokenCheck.Invalid(ErrorText.of(it)) }
        return try {
            val (_, result) = withFallback(normalized, null, "default", basicAuth = basicAuth) { probe ->
                val status = api.authStatus(probe.baseUrl, probe.basicAuth)
                if (!loginRequired(status)) {
                    TokenCheck.AuthDisabled
                } else {
                    val check = api.verifyTokenDetail(
                        Connection(probe.baseUrl, token, "default", probe.basicAuth),
                    )
                    TokenCheck.Valid(check.username?.takeIf { it.isNotBlank() })
                }
            }
            result
        } catch (e: ApiException) {
            if (e.code == 401 &&
                ErrorText.classify401(e.detail ?: e.message, e.wwwAuthenticate, true) ==
                ErrorText.AuthFailure.PROXY_BASIC
            ) {
                TokenCheck.ProxyAuthRequired
            } else if (e.code == 401) {
                // 这里的 401 与「登录已失效」不是一回事：用户手里这枚令牌可能从未生效。
                // 通用文案会把他引去「退出登录」，那个动作在令牌模式下没有意义。
                TokenCheck.Invalid(Texts.get(R.string.drest_bad_token))
            } else {
                TokenCheck.Invalid(ErrorText.of(e))
            }
        } catch (e: Exception) {
            TokenCheck.Invalid(ErrorText.of(e))
        }
    }

    /**
     * 规范化地址列表：折全角、补协议、去重，并保持用户设定顺序。
     *
     * 去重放在规范化之后：`192.168.1.10:8088` 与 `http://192.168.1.10:8088`
     * 是同一个地址，只是写法不同。
     */
    internal fun normalize(baseUrls: List<String>): List<String> {
        val cleaned = baseUrls.map { it.trim() }.filter { it.isNotBlank() }
        if (cleaned.isEmpty()) throw IllegalArgumentException(Texts.get(R.string.drest_need_server_address))
        return cleaned.map { normalizeBaseUrl(it) }.distinct()
    }

    /**
     * 规范化带元信息的地址列表。
     *
     * 与 [normalize] 同样是「折全角、补协议、去重」，但保留别名与网络偏好。
     * 去重时以首次出现的条目为准：用户复制粘贴两遍同一个地址时，
     * 保留先写的那份别名，后一份只是重复。
     */
    internal fun normalizeEntries(entries: List<AddressEntry>): List<AddressEntry> =
        normalizeEntriesPure(entries, ::normalizeBaseUrl)

    fun setActive(id: String) {
        _activeId.value = id
        store.setActiveId(id)
        _storageDegraded.value = store.degraded
    }

    /** 让隧道与当前实际使用的连接路径保持一致；直接地址或其他实例不再保留隧道。 */
    fun reconcileTunnel(instanceId: String, expectedUrl: String?) {
        tunnelGateway?.stopUnlessActive(instanceId, expectedUrl)
    }

    fun remove(id: String) {
        tunnelGateway?.stopForInstance(id)
        val list = _instances.value.filterNot { it.id == id }
        // 命中缓存按 `id@网络类型` 分桶，删除实例要把该实例的所有桶一起清掉。
        runtimeHit.keys.filter { it.startsWith("$id@") }.forEach { runtimeHit.remove(it) }
        sessionPick.remove(id)
        persist(list)
        if (_activeId.value == id) {
            setActive(list.firstOrNull()?.id.orEmpty())
        }
    }

    /** 手动指定该实例优先使用的地址；传 null 或空串恢复自动顺序。 */
    fun chooseAddress(instanceId: String, baseUrl: String?) {
        val list = _instances.value.map { instance ->
            if (instance.id != instanceId) {
                instance
            } else {
                val valid = baseUrl?.takeIf { url ->
                    url.isNotBlank() && instance.addresses.any { it.url == url }
                }
                instance.copy(preferredBaseUrl = valid)
            }
        }
        persist(list)
    }

    fun updateAgent(instanceId: String, agentId: String) {
        val list = _instances.value.map {
            if (it.id == instanceId) it.copy(agentId = agentId) else it
        }
        persist(list)
    }

    /** 探测或插件自述读到的新版本号只回填实例，不重建连接、不改地址与凭据。 */
    @Synchronized
    fun updateServerVersion(instanceId: String, version: String?) {
        val normalized = version?.trim().orEmpty()
        if (normalized.isEmpty()) return
        val list = _instances.value.map { instance ->
            if (instance.id == instanceId && instance.serverVersion != normalized) {
                instance.copy(serverVersion = normalized)
            } else {
                instance
            }
        }
        if (list == _instances.value) return
        persist(list)
    }

    /** 就地修改一条实例配置，改完如果是当前实例需要重新连接。 */
    @Synchronized
    fun update(instance: InstanceConfig) {
        val current = _instances.value.firstOrNull { it.id == instance.id }
        val merged = instance.copy(
            serverVersion = current?.serverVersion ?: instance.serverVersion,
        )
        val list = _instances.value.map { if (it.id == merged.id) merged else it }
        persist(list)
    }

    /** 退出登录：清掉 token，但仍保留实例条目方便再次登录。 */
    fun logout(id: String) {
        val list = _instances.value.map {
            if (it.id == id) it.copy(token = null, username = null) else it
        }
        persist(list)
    }

    private fun persist(list: List<InstanceConfig>) {
        _instances.value = list
        store.save(list)
        _storageDegraded.value = store.degraded
    }

    companion object {
        /**
         * 该服务端是否要求登录。
         *
         * 判据是 `enabled && has_users`，四处判定必须一致（验证预判、引导页第 2 步、
         * 探测智能体、真正连接）。只开 `enabled` 却没有用户时登录接口无从登录，
         * 按「不需要登录」处理；漏掉 `hasUsers` 会让人卡在一个填不了账号的页面。
         */
        internal fun loginRequired(status: io.qwenpaw.node.data.model.AuthStatusDto): Boolean =
            status.enabled && status.hasUsers

        /**
         * [resolveOrder] 的纯函数形态。
         *
         * 抽出来是为了让五级优先级能在 JVM 单测里验证：真实 `resolveOrder` 依赖
         * 网络监听与运行期缓存，那些都属于设备行为。这里只关心「谁排第一」。
         */
        internal fun resolveOrderPure(
            addresses: List<String>,
            sessionPick: String? = null,
            preferUrl: String? = null,
            preferredBaseUrl: String? = null,
            runtimeHit: String? = null,
        ): List<String> {
            val all = addresses.filter { it.isNotBlank() }
            if (all.isEmpty()) return emptyList()
            val preferred = listOfNotNull(
                sessionPick?.takeIf { it.isNotBlank() && it in all },
                preferUrl?.takeIf { it.isNotBlank() && it in all },
                preferredBaseUrl?.takeIf { it.isNotBlank() && it in all },
                runtimeHit?.takeIf { it.isNotBlank() && it in all },
            )
            // 只提到最前，不排他：指定地址坏了仍然能回退。
            return (preferred + all).distinct()
        }

        /**
         * 用户可能只填 `192.168.1.10:8088` 或 `chat.example.com`，补齐协议并去掉尾部斜杠。
         *
         * 中文输入法会把 `.` `:` `/` 打成全角（`。` `：` `/`），地址看起来是对的却解析失败，
         * 这里统一折成半角再处理。
         *
         * **默认协议按主机判断，不再一律 `http://`。** 公网域名多数只开 https，
         * 把 `chat.example.com` 补成 `http://` 会被反代 301 到 https；
         * OkHttp 跟随 301 时会把 POST 改写成 GET 并丢掉请求体，
         * `POST /api/auth/login` 于是变成 `GET /api/auth/login` 并返回 404。
         * 用户看到的却是「会话不存在或已被删除」，与真实原因完全对不上。
         */
        fun normalizeBaseUrl(raw: String): String {
            val ascii = raw
                .replace('。', '.')
                .replace('：', ':')
                .replace('／', '/')
                .replace('　', ' ')
            val trimmed = ascii.trim().trimEnd('/')
            if (trimmed.isEmpty()) throw IllegalArgumentException(Texts.get(R.string.drest_need_server_address))
            val host = hostOf(trimmed)
            // 托管平台的实例不能按自建实例直连：验证与连接都要先过这一关。
            hostedPlatformOf(host)?.let { throw IllegalArgumentException(Texts.get(it.messageRes)) }
            val withScheme = if (trimmed.contains("://")) {
                trimmed
            } else {
                defaultSchemeFor(host) + "://" + trimmed
            }
            val url = QwenPawApi.resolve(withScheme, "/")
            // 端口回填必须按协议取默认值：https 未写端口时回填 80 会得到
            // `https://example.com:80`，请求直接连不上。
            val defaultPort = if (url.scheme == "https") 443 else 80
            return "${url.scheme}://${url.host}:${if (url.port == -1) defaultPort else url.port}"
        }

        /**
         * 用户没写协议时该用哪个。
         *
         * 规则：内网地址用 http（它们本来就是明文直连），其余一律 https。
         * 显式写了协议的地址不会走到这里——用户的意思优先。
         */
        internal fun defaultSchemeFor(host: String): String {
            val h = host.trim().lowercase().removeSurrounding("[", "]")
            if (h.isEmpty()) return "http"
            if (isLocalHost(h)) return "http"
            return "https"
        }

        /**
         * 这个主机名是不是「不会被公网访问到」。
         *
         * 三个来源合并成一处，是因为安全提示与协议默认值必须用同一套判据：
         * 两边各写一份，一处加了网段另一处没加，就会出现「按 http 连内网、
         * 同时又提示它暴露在广域网」这种自相矛盾的界面。
         *
         * 覆盖范围：localhost、回环地址、私有 IPv4 段、链路本地段、CGNAT
         * （easytier / tailscale 常用），以及 `.local` `.lan` `.internal` `.home`
         * 这类只在内网解析的后缀。空串按内网处理——没填地址时不该弹安全提示。
         */
        internal fun isLocalHost(rawHost: String): Boolean {
            val h = rawHost.trim().lowercase().removeSurrounding("[", "]")
            if (h.isEmpty()) return true
            if (h == "localhost" || h == "::1") return true
            if (h.startsWith("127.")) return true
            if (isPrivateIpv4(h)) return true
            if (PRIVATE_SUFFIXES.any { h.endsWith(it) }) return true
            return false
        }

        /**
         * 这个地址最终会以 https 访问吗。
         *
         * 供失败提示使用：同样的错误在 http 与 https 下的可能原因不同，
         * 提示要按实际用的协议给，不能猜。地址无法解析时返回 false（异常由调用方另行处理）。
         */
        fun usesHttps(raw: String): Boolean =
            runCatching { normalizeBaseUrl(raw) }.getOrNull()?.startsWith("https://") == true

        /** 从 `host[:port][/path]` 取出主机名，去掉协议、用户信息、端口与路径。 */
        internal fun hostOf(raw: String): String {
            val s = raw.trim()
                .substringAfter("://")
                .substringAfterLast('@')
                .substringBefore('/')
            // IPv6 带方括号：`[::1]:8088`，方括号内可能还有冒号，不能按冒号切。
            if (s.startsWith("[")) return s.substringAfter('[').substringBefore(']')
            return s.substringBefore(':')
        }

        private fun isPrivateIpv4(host: String): Boolean {
            val parts = host.split('.').map { it.toIntOrNull() ?: return false }
            if (parts.size != 4 || parts.any { it !in 0..255 }) return false
            val a = parts[0]
            val b = parts[1]
            return a == 10 ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 169 && b == 254) ||
                (a == 100 && b in 64..127)
        }

        private val PRIVATE_SUFFIXES = listOf(".local", ".lan", ".internal", ".home")

        /**
         * [normalizeEntries] 的实现，规范化函数作为参数传入。
         *
         * 之所以单独抽出来：`QwenPawApi.resolve` 依赖 OkHttp 的地址解析，
         * 单测里可以传一个假的规范化函数来验证「去重、保留首个、清空别名」这些规则，
         * 不必让测试也依赖网络栈。
         */
        internal fun normalizeEntriesPure(
            entries: List<AddressEntry>,
            normalize: (String) -> String,
        ): List<AddressEntry> {
            val cleaned = entries.map { it.ensureId() }.filter {
                when (it.type) {
                    io.qwenpaw.node.data.local.AddressType.DIRECT -> it.url.isNotBlank()
                    io.qwenpaw.node.data.local.AddressType.SSH ->
                        !it.tunnel?.host.isNullOrBlank() && !it.tunnel?.user.isNullOrBlank()
                }
            }
            if (cleaned.isEmpty()) throw IllegalArgumentException(Texts.get(R.string.drest_need_server_address))
            val seen = mutableSetOf<String>()
            return cleaned.mapNotNull { entry ->
                val isDirect = entry.type == io.qwenpaw.node.data.local.AddressType.DIRECT
                val url = if (isDirect) normalize(entry.url.trim()) else entry.url
                val dedupeKey = if (isDirect) url else entry.id
                if (!seen.add(dedupeKey)) {
                    null
                } else {
                    entry.copy(
                        url = url,
                        alias = entry.alias?.trim()?.takeIf { it.isNotBlank() },
                    )
                }
            }
        }
    }
}
