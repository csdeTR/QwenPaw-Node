package io.qwenpaw.node.data.terminal

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 一条地址级隧道的凭据；私钥本体仍只在全局私钥库。 */
@Serializable
data class TunnelCredential(
    val auth: SshAuthType = SshAuthType.KEY,
    val keyId: String? = null,
    val password: String? = null,
    val passphrase: String? = null,
)

/**
 * 地址级隧道凭据的加密存储。
 *
 * 与直连终端的 [SshProfileStore] 完全分开：键强制带实例与地址 id，
 * 不复用任何终端凭据。主密钥不可用时整体不可用，不降级到明文。
 */
class TunnelCredentialStore internal constructor(
    private val prefs: SharedPreferences?,
    private val json: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true },
) {

    constructor(context: Context) : this(open(context))

    @Volatile
    private var readFailedState: Boolean = false

    val available: Boolean get() = prefs != null

    /** 读取失败后为 true；隧道需要重新填写凭据，原配置不删除。 */
    val readFailed: Boolean get() = readFailedState

    private fun markReadFailed() {
        readFailedState = true
    }

    fun load(instanceId: String, addressId: String): TunnelCredential? {
        val store = prefs ?: return null
        val raw = runCatching { store.getString(key(instanceId, addressId), null) }.getOrElse {
            markReadFailed()
            return null
        } ?: return null
        return runCatching {
            json.decodeFromString<TunnelCredential>(raw)
        }.getOrElse {
            markReadFailed()
            null
        }
    }

    fun save(instanceId: String, addressId: String, credential: TunnelCredential): Boolean {
        val store = prefs ?: return false
        val written = runCatching {
            store.edit()
                .putString(key(instanceId, addressId), json.encodeToString(TunnelCredential.serializer(), credential))
                .apply()
        }.isSuccess
        if (written) readFailedState = false
        return written
    }

    fun delete(instanceId: String, addressId: String): Boolean {
        val store = prefs ?: return false
        return runCatching {
            store.edit().remove(key(instanceId, addressId)).apply()
        }.isSuccess
    }

    private fun key(instanceId: String, addressId: String): String = "cred|$instanceId|$addressId"

    private companion object {
        fun open(context: Context): SharedPreferences? = runCatching {
            val masterKey = MasterKey.Builder(context.applicationContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context.applicationContext,
                "qwenpaw_tunnel_credentials",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.getOrNull()
    }
}