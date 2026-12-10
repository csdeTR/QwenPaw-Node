package io.qwenpaw.node.data.terminal

import java.util.Base64
import java.security.MessageDigest
import kotlinx.serialization.Serializable

/** 一把全局可用 SSH 私钥的元数据；私钥本体与口令不在这里。 */
@Serializable
data class SshKeyMeta(
    val id: String,
    val label: String,
    val fingerprint: String,
    val algorithm: String,
    val createdAt: Long,
    val needsPassphrase: Boolean = false,
)

/** 私钥本体与可选口令，只在本机加密存储与连接内存里出现。 */
class SshKeySecret(
    private val privateKey: String,
    private val passphrase: String? = null,
) {
    fun privateKey(): String = privateKey
    fun passphrase(): String? = passphrase

    override fun toString(): String =
        "SshKeySecret(key=${privateKey.isNotBlank()}, passphrase=${!passphrase.isNullOrBlank()})"
}

/** 私钥正文的稳定标识：同一把私钥重复导入不会产生两条记录。 */
internal fun sshKeyId(privateKey: String): String {
    val digest = MessageDigest.getInstance("SHA-1")
        .digest(normalizedKeyText(privateKey).toByteArray())
    return "k-" + digest.joinToString("") { "%02x".format(it) }.take(16)
}

/** 指纹按 SSH 惯例展示：SHA-256 的 Base64，去掉末尾填充。 */
internal fun sshKeyFingerprint(privateKey: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(normalizedKeyText(privateKey).toByteArray())
    return "SHA256:" + Base64.getEncoder().encodeToString(digest).trimEnd('=')
}

internal fun sshKeyAlgorithm(privateKey: String): String {
    val header = privateKey.lineSequence().firstOrNull { it.contains("BEGIN") } ?: return "SSH"
    return when {
        header.contains("OPENSSH") -> "OPENSSH"
        header.contains("RSA") -> "RSA"
        header.contains("EC") -> "ECDSA"
        header.contains("DSA") -> "DSA"
        else -> "SSH"
    }
}

private fun normalizedKeyText(privateKey: String): String = privateKey.trim().replace("\r\n", "\n")