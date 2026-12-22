package io.qwenpaw.node.data.terminal

import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.JSch
import com.jcraft.jsch.UserInfo
import java.security.MessageDigest

/** 一次只做密钥交换得到的主机公钥信息。 */
internal data class HostKeyInfo(
    val fingerprint: String,
    val keyType: String?,
)

/** 与终端、隧道共用的指纹格式：`SHA256:` + 无填充 Base64。 */
internal fun fingerprintOf(key: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(key)
    return "SHA256:" + java.util.Base64.getEncoder().withoutPadding().encodeToString(digest)
}

/** SSH 公钥 blob 开头的算法名，例如 `ssh-ed25519`；解析失败时返回 null。 */
internal fun keyTypeOf(key: ByteArray): String? {
    if (key.size < 4) return null
    val length = ((key[0].toInt() and 0xFF) shl 24) or
        ((key[1].toInt() and 0xFF) shl 16) or
        ((key[2].toInt() and 0xFF) shl 8) or
        (key[3].toInt() and 0xFF)
    if (length <= 0 || length > key.size - 4) return null
    return runCatching { String(key, 4, length, Charsets.US_ASCII) }.getOrNull()
}

/**
 * 只捕获主机公钥、不做认证的仓库。
 *
 * JSch 在 userauth 之前调用 [check]；这里记录指纹后返回 [CHANGED]，
 * `StrictHostKeyChecking=yes` 会让连接在密钥交换后立刻中止，因此密码与私钥不会发出。
 */
internal class CaptureHostKeyRepository : HostKeyRepository {

    var captured: HostKeyInfo? = null
        private set

    override fun check(host: String?, key: ByteArray?): Int {
        if (key == null) return HostKeyRepository.NOT_INCLUDED
        captured = HostKeyInfo(fingerprintOf(key), keyTypeOf(key))
        return HostKeyRepository.CHANGED
    }

    override fun add(hostkey: HostKey?, ui: UserInfo?) = Unit
    override fun remove(host: String?, type: String?) = Unit
    override fun remove(host: String?, type: String?, key: ByteArray?) = Unit
    override fun getKnownHostsRepositoryID(): String = "qwenpaw-node-capture"
    override fun getHostKey(): Array<HostKey> = emptyArray()
    override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
}

/** 已确认指纹的校验仓库；不一致时在认证前中止。 */
internal class MatchHostKeyRepository(private val expected: String) : HostKeyRepository {

    override fun check(host: String?, key: ByteArray?): Int {
        if (key == null) return HostKeyRepository.NOT_INCLUDED
        return if (fingerprintOf(key) == expected) {
            HostKeyRepository.OK
        } else {
            HostKeyRepository.CHANGED
        }
    }

    override fun add(hostkey: HostKey?, ui: UserInfo?) = Unit
    override fun remove(host: String?, type: String?) = Unit
    override fun remove(host: String?, type: String?, key: ByteArray?) = Unit
    override fun getKnownHostsRepositoryID(): String = "qwenpaw-node-match"
    override fun getHostKey(): Array<HostKey> = emptyArray()
    override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()
}

/**
 * 只完成密钥交换，读取主机公钥后立即断开。
 *
 * 不设置用户信息，也不添加私钥，因此不会进入认证阶段。
 */
internal object SshHostKeyProbe {

    fun probe(host: String, port: Int, timeoutMs: Int = 15_000): HostKeyInfo? {
        val jsch = JSch()
        val session = jsch.getSession("qwenpaw-probe", host, port)
        val capture = CaptureHostKeyRepository()
        return try {
            session.hostKeyRepository = capture
            session.setConfig("StrictHostKeyChecking", "yes")
            session.timeout = timeoutMs
            session.connect(timeoutMs)
            capture.captured
        } catch (e: Exception) {
            capture.captured
        } finally {
            runCatching { session.disconnect() }
        }
    }
}

/** 指纹判定结果，便于单测覆盖三种分支。 */
internal enum class HostKeyTrust { NEEDS_CONFIRM, CHANGED, MATCHES }

internal fun hostKeyTrust(saved: String?, actual: String): HostKeyTrust = when {
    saved == null -> HostKeyTrust.NEEDS_CONFIRM
    saved != actual -> HostKeyTrust.CHANGED
    else -> HostKeyTrust.MATCHES
}