package io.qwenpaw.node.data.terminal

import android.content.Context
import android.util.Base64
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import io.qwenpaw.node.R
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.data.local.tunnelAddressId
import io.qwenpaw.node.notify.SshTunnelNotifier
import io.qwenpaw.node.ui.i18n.Texts
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** 等待用户确认主机指纹的时限；超时视为拒绝，避免连接协程无限挂起。 */
private const val HOSTKEY_WAIT_MS = 300_000L

/** 连接路径已改变时旧隧道是否应当断开。 */
internal fun shouldStopStaleTunnel(
    activeInstanceId: String,
    activeUrl: String?,
    desiredInstanceId: String,
    desiredUrl: String?,
): Boolean = activeUrl.isNullOrBlank() ||
    activeInstanceId != desiredInstanceId ||
    desiredUrl.isNullOrBlank() ||
    activeUrl != desiredUrl

/** 隧道启动结果：已就绪、等待指纹确认、或无法启动。 */
private sealed interface StartOutcome {
    data class Ready(val url: String) : StartOutcome
    data class AwaitConfirm(val decision: CompletableDeferred<Boolean>) : StartOutcome
    data object Failed : StartOutcome
}

/**
 * 地址级 SSH 隧道。
 *
 * 一条隧道只对应一条 [AddressEntry]，同时只保活一条会话；选中另一条隧道时先断开旧的。
 * 私钥来自全局私钥库，密码来自 [TunnelCredentialStore]，终端直连凭据不参与。
 */
class AddressTunnelGateway(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val keyStore = SshKeyStore(context)
    private val credentialStore = TunnelCredentialStore(context)
    private val hostKeys = SshHostKeys(context)

    private val _state = MutableStateFlow<SshTunnelState>(SshTunnelState.Disabled)
    val state: StateFlow<SshTunnelState> = _state.asStateFlow()

    private val mutex = Mutex()
    private var active: ActiveTunnel? = null
    private var session: Session? = null
    private var monitor: Job? = null
    private var pendingHostKey: PendingHostKey? = null
    private var pendingConfirmation: CompletableDeferred<Boolean>? = null

    private data class ActiveTunnel(
        val instanceId: String,
        val addressId: String,
        val host: String,
        val port: Int,
        val user: String,
        val remoteHost: String,
        val remotePort: Int,
        val localBind: String,
        val localPortMin: Int,
        val localPortMax: Int,
        val hostKeyScope: String,
        val auth: SshAuth,
        val password: String?,
        val wildcardAcknowledged: Boolean,
    )

    private data class PendingHostKey(
        val target: ActiveTunnel,
        val host: String,
        val port: Int,
        val fingerprint: String,
    )

    fun runningUrl(instanceId: String, addressId: String): String? {
        val current = active ?: return null
        if (current.instanceId != instanceId || current.addressId != addressId) return null
        return _state.value.localUrl
    }

    suspend fun ensureStarted(instanceId: String, entry: AddressEntry): String? {
        if (entry.type != AddressType.SSH) return entry.url.takeIf { it.isNotBlank() }
        val spec = entry.tunnel ?: return null
        val addressId = entry.id.takeIf { it.isNotBlank() } ?: tunnelAddressId(spec)
        // 第一次尝试可能停在「等待确认主机指纹」。确认后重试一轮，让同一次连接
        // 继续走完；直接返回 null 会让地址链立刻判失败，用户点「信任并继续」也无处恢复。
        repeat(2) {
            when (val outcome = mutex.withLock { startLocked(instanceId, addressId, entry) }) {
                is StartOutcome.Ready -> return outcome.url
                StartOutcome.Failed -> return null
                is StartOutcome.AwaitConfirm -> {
                    val confirmed = withTimeoutOrNull(HOSTKEY_WAIT_MS) {
                        outcome.decision.await()
                    } ?: false
                    if (!confirmed) {
                        mutex.withLock {
                            if (pendingConfirmation === outcome.decision) {
                                pendingConfirmation = null
                            }
                            stopLocked()
                            _state.value = SshTunnelState.Failed(
                                Texts.get(R.string.tunnel_error_hostkey_wait),
                            )
                        }
                        return null
                    }
                }
            }
        }
        return null
    }

    /** 在持有 [mutex] 时尝试一次：复用、重建，或停在待确认指纹。 */
    private suspend fun startLocked(
        instanceId: String,
        addressId: String,
        entry: AddressEntry,
    ): StartOutcome {
        val current = active
        if (current != null && current.instanceId == instanceId && current.addressId == addressId) {
            if (!matchesTarget(current, entry)) {
                stopLocked()
            } else {
                _state.value.localUrl?.let { return StartOutcome.Ready(it) }
                if (tunnelNeedsHostKeyWait(_state.value, pendingHostKey != null)) {
                    return StartOutcome.AwaitConfirm(ensurePendingLocked())
                }
            }
        }
        stopLocked()
        val target = buildTarget(instanceId, addressId, entry) ?: run {
            _state.value = if (credentialStore.readFailed) {
                SshTunnelState.Failed(Texts.get(R.string.tunnel_error_credential_read))
            } else {
                SshTunnelState.NeedCredential
            }
            return StartOutcome.Failed
        }
        active = target
        SshTunnelNotifier.start(context)
        _state.value = SshTunnelState.Starting
        val ok = withContext(Dispatchers.IO) { connectInternal(target) }
        if (ok) {
            startMonitor(target)
            val url = _state.value.localUrl ?: return StartOutcome.Failed
            return StartOutcome.Ready(url)
        }
        if (_state.value is SshTunnelState.NeedHostKey) {
            return StartOutcome.AwaitConfirm(ensurePendingLocked())
        }
        return StartOutcome.Failed
    }

    private fun ensurePendingLocked(): CompletableDeferred<Boolean> {
        val existing = pendingConfirmation
        if (existing != null && !existing.isCompleted) return existing
        return CompletableDeferred<Boolean>().also { pendingConfirmation = it }
    }

    fun retry() {
        // 有协程正在等指纹确认时由它重连，避免这里再起一条会话。
        if (pendingConfirmation != null) return
        val target = active ?: return
        monitor?.cancel()
        monitor = null
        _state.value = SshTunnelState.Starting
        monitor = scope.launch(Dispatchers.IO) {
            if (!connectInternal(target)) {
                delay(2_000)
            }
            startMonitorLoop(target)
        }
    }

    fun confirmHostKey() {
        val pending = pendingHostKey ?: return
        hostKeys.remember(pending.target.hostKeyScope, pending.host, pending.port, pending.fingerprint)
        pendingHostKey = null
        val waiter = pendingConfirmation
        pendingConfirmation = null
        if (waiter != null) {
            waiter.complete(true)
        } else {
            retry()
        }
    }

    fun acknowledgeWildcard() {
        val target = active ?: return
        active = target.copy(wildcardAcknowledged = true)
        retry()
    }

    fun stop() {
        scope.launch { mutex.withLock { stopLocked() } }
    }

    /** 当前连接已不再使用这条隧道时断开，并停止后台重连。 */
    fun stopUnlessActive(instanceId: String, expectedUrl: String?) {
        scope.launch {
            mutex.withLock {
                val current = active ?: return@withLock
                if (shouldStopStaleTunnel(
                        current.instanceId,
                        _state.value.localUrl,
                        instanceId,
                        expectedUrl,
                    )
                ) {
                    stopLocked()
                }
            }
        }
    }

    /** 删除实例或切换实例时停掉该实例的隧道。 */
    fun stopForInstance(instanceId: String) {
        scope.launch {
            mutex.withLock {
                if (active?.instanceId == instanceId) stopLocked()
            }
        }
    }

    private fun stopLocked() {
        // 等待指纹的协程以「未确认」结束，否则退出表单或取消对话框会一直挂着。
        pendingConfirmation?.let { if (!it.isCompleted) it.complete(false) }
        pendingConfirmation = null
        monitor?.cancel()
        monitor = null
        runCatching { session?.disconnect() }
        session = null
        active = null
        pendingHostKey = null
        _state.value = SshTunnelState.Disabled
        SshTunnelNotifier.stop(context)
    }

    private fun matchesTarget(current: ActiveTunnel, entry: AddressEntry): Boolean {
        val spec = entry.tunnel ?: return false
        return current.host == spec.host.trim() &&
            current.port == (spec.port.takeIf { it in 1..65535 } ?: 22) &&
            current.user == spec.user.trim() &&
            current.remoteHost == spec.remoteHost.trim().ifBlank { "127.0.0.1" } &&
            current.remotePort == (spec.remotePort.takeIf { it in 1..65535 } ?: 8088) &&
            current.localBind == normalizeTunnelBind(spec.localBind) &&
            current.localPortMin == (spec.localPortMin.takeIf { it in 1..65535 } ?: 18080) &&
            current.localPortMax == (spec.localPortMax.takeIf { it in 1..65535 } ?: 18099) &&
            current.wildcardAcknowledged == spec.wildcardAcknowledged
    }

    private fun buildTarget(instanceId: String, addressId: String, entry: AddressEntry): ActiveTunnel? {
        val spec = entry.tunnel ?: return null
        val stored = credentialStore.load(instanceId, addressId)
        val keyId = spec.keyId ?: stored?.keyId
        val auth = when (spec.auth) {
            SshAuthType.KEY -> {
                val key = keyId?.let { keyStore.secret(it) } ?: return null
                SshAuth.Key(
                    key.privateKey(),
                    key.passphrase() ?: stored?.passphrase,
                )
            }
            SshAuthType.PASSWORD -> {
                val password = spec.password?.takeIf { it.isNotBlank() }
                    ?: stored?.password?.takeIf { it.isNotBlank() }
                    ?: return null
                SshAuth.Password(password)
            }
        }
        return ActiveTunnel(
            instanceId = instanceId,
            addressId = addressId,
            host = spec.host.trim(),
            port = spec.port.takeIf { it in 1..65535 } ?: 22,
            user = spec.user.trim(),
            remoteHost = spec.remoteHost.trim().ifBlank { "127.0.0.1" },
            remotePort = spec.remotePort.takeIf { it in 1..65535 } ?: 8088,
            localBind = normalizeTunnelBind(spec.localBind),
            localPortMin = spec.localPortMin.takeIf { it in 1..65535 } ?: 18080,
            localPortMax = spec.localPortMax.takeIf { it in 1..65535 } ?: 18099,
            hostKeyScope = "tunnel|$instanceId|$addressId",
            auth = auth,
            password = spec.password,
            wildcardAcknowledged = spec.wildcardAcknowledged,
        )
    }

    /** 记住密码凭据；连接成功后由仓储调用，私钥不在此复制。返回 false 表示本机安全存储写入失败。 */
    fun persistCredentials(instanceId: String, entry: AddressEntry): Boolean {
        val spec = entry.tunnel ?: return true
        val password = spec.password?.takeIf { it.isNotBlank() } ?: return true
        return credentialStore.save(
            instanceId,
            entry.id.takeIf { it.isNotBlank() } ?: tunnelAddressId(spec),
            TunnelCredential(auth = spec.auth, keyId = spec.keyId, password = password),
        )
    }

    private fun startMonitor(target: ActiveTunnel) {
        monitor?.cancel()
        monitor = scope.launch(Dispatchers.IO) { startMonitorLoop(target) }
    }

    private suspend fun startMonitorLoop(target: ActiveTunnel) {
        var backoff = 2_000L
        while (scope.isActive && active == target) {
            delay(2_000)
            if (active != target) return
            if (session?.isConnected == true) {
                backoff = 2_000L
                continue
            }
            _state.value = SshTunnelState.Starting
            if (connectInternal(target)) {
                backoff = 2_000L
            } else {
                delay(backoff)
                backoff = (backoff * 2).coerceAtMost(30_000L)
            }
        }
    }

    private fun connectInternal(target: ActiveTunnel): Boolean {
        if (isWildcardTunnelBind(target.localBind) && !target.wildcardAcknowledged) {
            _state.value = SshTunnelState.NeedSecurityConfirm
            return false
        }
        val saved = hostKeys.fingerprint(target.hostKeyScope, target.host, target.port)
        if (saved == null) {
            val fingerprint = probeFingerprint(target)
            if (fingerprint == null) {
                _state.value = SshTunnelState.Failed(Texts.get(R.string.tunnel_error_probe_hostkey))
                return false
            }
            pendingHostKey = PendingHostKey(target, target.host, target.port, fingerprint)
            _state.value = SshTunnelState.NeedHostKey(target.host, target.port, fingerprint)
            return false
        }
        val localPort = TunnelPortPicker.pick(
            min = target.localPortMin,
            max = target.localPortMax,
            isFree = { bindable(target.localBind, it) },
        )
        if (localPort == null) {
            _state.value = SshTunnelState.Failed(Texts.get(R.string.tunnel_error_no_free_port))
            return false
        }
        val jsch = JSch()
        if (target.auth is SshAuth.Key) {
            jsch.addIdentity(
                "qwenpaw-tunnel",
                target.auth.privateKey.toByteArray(Charsets.UTF_8),
                null,
                target.auth.passphrase?.toByteArray(Charsets.UTF_8),
            )
        }
        val created = jsch.getSession(target.user, target.host, target.port)
        created.hostKeyRepository = FingerprintRepository(
            hostKeys,
            target.hostKeyScope,
            target.host,
            target.port,
            saved,
        )
        created.userInfo = GatewayUserInfo(target.auth)
        created.setConfig("StrictHostKeyChecking", "ask")
        created.setServerAliveInterval(30_000)
        when (val auth = target.auth) {
            is SshAuth.Password -> {
                created.setPassword(auth.password)
                created.setConfig("PreferredAuthentications", "password,keyboard-interactive")
            }
            is SshAuth.Key -> created.setConfig("PreferredAuthentications", "publickey")
        }
        return try {
            created.connect(30_000)
            val forwarded = created.setPortForwardingL(
                target.localBind,
                localPort,
                target.remoteHost,
                target.remotePort,
            )
            if (forwarded <= 0) {
                created.disconnect()
                _state.value = SshTunnelState.Failed(Texts.get(R.string.tunnel_error_forward_failed))
                return false
            }
            runCatching { session?.disconnect() }
            session = created
            _state.value = SshTunnelState.Running(
                localBind = target.localBind,
                localPort = localPort,
                sshHost = target.host,
                sshPort = target.port,
                remoteHost = target.remoteHost,
                remotePort = target.remotePort,
                since = System.currentTimeMillis(),
                sshResolvedHost = resolveHost(target.host),
            )
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (_state.value is SshTunnelState.NeedHostKey) return false
            _state.value = SshTunnelState.Failed(describe(e))
            false
        }
    }

    private fun probeFingerprint(target: ActiveTunnel): String? {
        val jsch = JSch()
        if (target.auth is SshAuth.Key) {
            jsch.addIdentity(
                "qwenpaw-probe",
                target.auth.privateKey.toByteArray(Charsets.UTF_8),
                null,
                target.auth.passphrase?.toByteArray(Charsets.UTF_8),
            )
        }
        val probe = jsch.getSession(target.user, target.host, target.port)
        return try {
            probe.setConfig("StrictHostKeyChecking", "no")
            probe.userInfo = GatewayUserInfo(target.auth)
            probe.timeout = 15_000
            probe.connect(15_000)
            probe.getHostKey()?.let { Base64.decode(it.key, Base64.NO_WRAP).let(::fingerprint) }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { probe.disconnect() }
        }
    }

    private fun bindable(bind: String, port: Int): Boolean = runCatching {
        ServerSocket().use { socket ->
            socket.reuseAddress = true
            socket.bind(InetSocketAddress(bind, port))
        }
        true
    }.getOrDefault(false)

    private fun resolveHost(host: String): String? = runCatching {
        val addresses = InetAddress.getAllByName(host)
        (addresses.firstOrNull { it is Inet4Address } ?: addresses.firstOrNull())?.hostAddress
    }.getOrNull()

    private fun describe(e: Throwable): String {
        val message = e.message.orEmpty()
        val lower = message.lowercase()
        return when {
            lower.contains("auth fail") || lower.contains("auth cancel") ->
                Texts.get(R.string.tunnel_error_auth)
            lower.contains("timed out") || lower.contains("timeout") ->
                Texts.get(R.string.tunnel_error_timeout)
            lower.contains("host key") -> Texts.get(R.string.tunnel_error_hostkey_changed)
            else -> message.ifBlank { e.javaClass.simpleName }
        }
    }

    private fun SshAuth.passable(): Boolean = when (this) {
        is SshAuth.Key -> privateKey.isNotBlank()
        is SshAuth.Password -> password.isNotBlank()
    }

    private class GatewayUserInfo(private val auth: SshAuth) : com.jcraft.jsch.UserInfo,
        com.jcraft.jsch.UIKeyboardInteractive {
        override fun getPassphrase(): String = (auth as? SshAuth.Key)?.passphrase.orEmpty()
        override fun getPassword(): String = (auth as? SshAuth.Password)?.password.orEmpty()
        override fun promptPassword(message: String?): Boolean = auth is SshAuth.Password
        override fun promptPassphrase(message: String?): Boolean = auth is SshAuth.Key
        override fun promptYesNo(message: String?): Boolean = false
        override fun showMessage(message: String?) = Unit
        override fun promptKeyboardInteractive(
            destination: String?,
            name: String?,
            instruction: String?,
            prompt: Array<out String>?,
            echo: BooleanArray?,
        ): Array<String>? {
            val password = (auth as? SshAuth.Password)?.password ?: return null
            return Array(prompt?.size ?: 1) { password }
        }
    }
}

/** 等待指纹确认的条件：状态已停在确认页，且确实存在一份待回复的决定。 */
internal fun tunnelNeedsHostKeyWait(state: SshTunnelState, hasPending: Boolean): Boolean =
    state is SshTunnelState.NeedHostKey && hasPending

/** 与旧隧道共用同一套指纹格式。 */
private fun fingerprint(key: ByteArray): String {    val digest = MessageDigest.getInstance("SHA-256").digest(key)
    return "SHA256:" + Base64.encodeToString(digest, Base64.NO_WRAP).trimEnd('=')
}

/** JSch 通过它把主机公钥交给 TOFU 记录；指纹不一致时拒绝。 */
private class FingerprintRepository(
    private val store: SshHostKeys,
    private val scope: String,
    private val host: String,
    private val port: Int,
    private val expected: String,
) : HostKeyRepository {
    override fun check(host: String?, key: ByteArray?): Int {
        if (key == null) return HostKeyRepository.NOT_INCLUDED
        val current = fingerprint(key)
        val saved = store.fingerprint(scope, this.host, port)
        return when {
            saved == null || saved != current -> HostKeyRepository.CHANGED
            saved == expected -> HostKeyRepository.OK
            else -> HostKeyRepository.CHANGED
        }
    }

    override fun add(hostkey: HostKey?, ui: com.jcraft.jsch.UserInfo?) = Unit
    override fun remove(host: String?, type: String?) = Unit
    override fun remove(host: String?, type: String?, key: ByteArray?) = Unit
    override fun getKnownHostsRepositoryID(): String = "qwenpaw-node-tunnel"
    override fun getHostKey(): Array<HostKey> = emptyArray()
    override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
}
