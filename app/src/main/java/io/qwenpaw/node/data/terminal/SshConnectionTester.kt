package io.qwenpaw.node.data.terminal

import com.jcraft.jsch.JSch
import com.jcraft.jsch.UIKeyboardInteractive
import com.jcraft.jsch.UserInfo
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.i18n.Texts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 测试过程中读取到、尚待用户确认的主机指纹。 */
data class SshPendingHostKey(
    val address: SshAddress,
    val fingerprint: String,
    val keyType: String?,
)

/**
 * 一次「测试连接」的结果。
 *
 * [address] 非空表示成功；[pending] 非空表示首次遇到该主机，需要用户确认指纹后才能
 * 发送凭据；[changed] 非空表示已保存的指纹与本次读取不一致，测试在认证前已停止。
 * [note] 是每次都随结果展示的说明。
 */
data class SshTestResult(
    val address: SshAddress?,
    val message: String,
    val note: String = Texts.get(R.string.ssh_test_note),
    val pending: SshPendingHostKey? = null,
    val changed: SshPendingHostKey? = null,
) {
    val succeeded: Boolean get() = address != null

    companion object {
        fun failure(message: String): SshTestResult = SshTestResult(null, message)
    }
}

/**
 * SSH 直连的「测试连接」。
 *
 * 每个地址先只做密钥交换读取主机公钥（不发送任何凭据）：
 * 没有指纹记录时返回待确认；记录不一致时直接拒绝并提示清除；
 * 一致后才带凭据认证。测试确认的指纹会写入 [SshHostKeys]，与终端页共用同一份 TOFU 记录。
 */
object SshConnectionTester {

    /** 与终端页单次连接的等待上限一致；超时后换下一个地址。 */
    private const val TIMEOUT_MS = 10_000

    suspend fun test(
        profile: SshProfile,
        secret: SshSecret,
        scope: String,
        hostKeys: SshHostKeys,
        vpnActive: Boolean = false,
    ): SshTestResult = withContext(Dispatchers.IO) {
        val addresses = SshEndpointOrder.order(profile.addresses, vpnActive)
        if (addresses.isEmpty()) {
            return@withContext SshTestResult.failure(Texts.get(R.string.ssh_error_no_address))
        }
        val auth = authFor(profile.auth, secret)
            ?: return@withContext SshTestResult.failure(
                Texts.get(R.string.ssh_test_error_no_credential),
            )
        val failures = mutableListOf<String>()
        for (address in addresses) {
            val host = address.host.trim()
            val port = address.port.takeIf { it in 1..65535 } ?: 22
            val probed = SshHostKeyProbe.probe(host, port, TIMEOUT_MS)
            if (probed == null) {
                failures += Texts.get(R.string.ssh_test_error_probe, host)
                continue
            }
            val saved = hostKeys.fingerprint(scope, host, port)
            when (hostKeyTrust(saved, probed.fingerprint)) {
                HostKeyTrust.NEEDS_CONFIRM -> return@withContext SshTestResult(
                    address = null,
                    message = Texts.get(
                        R.string.ssh_test_pending,
                        "${address.user.trim()}@$host:$port",
                        probed.fingerprint,
                    ),
                    pending = SshPendingHostKey(address, probed.fingerprint, probed.keyType),
                )
                HostKeyTrust.CHANGED -> return@withContext SshTestResult(
                    address = null,
                    message = Texts.get(
                        R.string.ssh_test_error_hostkey_changed,
                        saved.orEmpty(),
                        probed.fingerprint,
                    ),
                    changed = SshPendingHostKey(address, probed.fingerprint, probed.keyType),
                )
                HostKeyTrust.MATCHES -> Unit
            }
            try {
                connectOnce(address, auth, probed.fingerprint)
                return@withContext SshTestResult(
                    address = address,
                    message = Texts.get(
                        R.string.ssh_test_success,
                        "${address.user.trim()}@$host:$port",
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failures += describe(e)
            }
        }
        SshTestResult.failure(
            if (failures.size == 1) {
                failures.first()
            } else {
                Texts.get(
                    R.string.ssh_error_all_addresses_failed,
                    failures.joinToString(Texts.get(R.string.ssh_error_list_separator)),
                )
            },
        )
    }

    private fun authFor(auth: SshAuthType, secret: SshSecret): SshAuth? = when (auth) {
        SshAuthType.KEY -> secret.privateKey()
            ?.takeIf { it.isNotBlank() }
            ?.let { SshAuth.Key(it, secret.passphrase()) }
        SshAuthType.PASSWORD -> secret.password()
            ?.takeIf { it.isNotBlank() }
            ?.let { SshAuth.Password(it) }
    }

    /**
     * 认证配置与 `SshTransport.connectOne` 保持一致，避免测试通过而终端连不上。
     *
     * 主机密钥在认证前由 [MatchHostKeyRepository] 再核对一次；探测后被换掉同样会中止。
     */
    private fun connectOnce(address: SshAddress, auth: SshAuth, expectedFingerprint: String) {
        val host = address.host.trim()
        val port = address.port.takeIf { it in 1..65535 } ?: 22
        val jsch = JSch()
        if (auth is SshAuth.Key) {
            jsch.addIdentity(
                "qwenpaw-test",
                auth.privateKey.toByteArray(Charsets.UTF_8),
                null,
                auth.passphrase?.toByteArray(Charsets.UTF_8),
            )
        }
        val session = jsch.getSession(address.user.trim(), host, port)
        try {
            session.hostKeyRepository = MatchHostKeyRepository(expectedFingerprint)
            session.setConfig("StrictHostKeyChecking", "yes")
            // 读超时与连接超时同值：目标只完成 TCP 握手但不再应答 SSH 协议时也要尽快结束。
            session.setTimeout(TIMEOUT_MS)
            when (auth) {
                is SshAuth.Password -> {
                    session.setPassword(auth.password)
                    session.setConfig(
                        "PreferredAuthentications",
                        "password,keyboard-interactive",
                    )
                    session.setUserInfo(KeyboardPassword(auth.password))
                }
                is SshAuth.Key -> {
                    session.setConfig("PreferredAuthentications", "publickey")
                }
            }
            session.connect(TIMEOUT_MS)
        } finally {
            runCatching { session.disconnect() }
        }
    }

    private fun describe(e: Throwable): String {
        val message = e.message.orEmpty()
        val lower = message.lowercase()
        return when {
            lower.contains("host key") || lower.contains("hostkey") ->
                Texts.get(R.string.ssh_error_host_key_changed)
            lower.contains("auth fail") || lower.contains("auth cancel") ->
                Texts.get(R.string.ssh_error_auth_failed_local)
            lower.contains("timed out") ||
                lower.contains("timeout") ||
                e is java.net.SocketTimeoutException ->
                Texts.get(R.string.ssh_test_error_timeout)
            lower.contains("connection refused") ||
                e is java.net.ConnectException ->
                Texts.get(R.string.ssh_test_error_refused)
            message.contains("Algorithm negotiation fail", true) ->
                Texts.get(R.string.ssh_error_algorithm)
            lower.contains("ed25519") ||
                lower.contains("eddsa") ||
                lower.contains("no such algorithm") ->
                Texts.get(R.string.ssh_error_ed25519)
            else ->
                Texts.get(
                    R.string.ssh_test_error_unknown,
                    message.ifBlank { e.javaClass.simpleName },
                )
        }
    }

    /** 密码认证可能落到 keyboard-interactive，JSch 只从 [UserInfo] 取答案。 */
    private class KeyboardPassword(private val password: String) : UserInfo, UIKeyboardInteractive {

        override fun getPassphrase(): String = ""

        override fun getPassword(): String = password

        override fun promptPassword(message: String?): Boolean = true

        override fun promptPassphrase(message: String?): Boolean = false

        override fun promptYesNo(message: String?): Boolean = false

        override fun showMessage(message: String?) = Unit

        override fun promptKeyboardInteractive(
            destination: String?,
            name: String?,
            instruction: String?,
            prompt: Array<out String>?,
            echo: BooleanArray?,
        ): Array<String>? = Array(prompt?.size ?: 1) { password }
    }
}