package io.qwenpaw.node.data.terminal

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * 全局 SSH 私钥库的加密存储。
 *
 * 与 [SshProfileStore] 相同，**不做明文降级**：主密钥不可用时私钥库整体不可用。
 * 私钥本体、口令与元数据分开存放，元数据列表只用于列表展示。
 */
class SshKeyStore internal constructor(
    private val prefs: SharedPreferences?,
    private val json: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true },
) {

    constructor(context: Context) : this(open(context))

    val available: Boolean get() = prefs != null

    fun list(): List<SshKeyMeta> {
        val raw = prefs?.getString(KEY_INDEX, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString(metaListSerializer, raw)
        }.getOrDefault(emptyList())
    }

    fun meta(id: String): SshKeyMeta? = list().firstOrNull { it.id == id }

    fun secret(id: String): SshKeySecret? {
        val store = prefs ?: return null
        val key = store.getString(key(KEY_BODY, id), null)?.takeIf { it.isNotBlank() }
            ?: return null
        return SshKeySecret(
            privateKey = key,
            passphrase = store.getString(key(KEY_PASSPHRASE, id), null).takeIf { it?.isNotBlank() == true },
        )
    }

    /** 返回写入后的元数据；存储不可用或私钥为空时返回 null。 */
    fun save(label: String, privateKey: String, passphrase: String? = null): SshKeyMeta? {
        val store = prefs ?: return null
        if (privateKey.isBlank()) return null
        val id = sshKeyId(privateKey)
        val meta = SshKeyMeta(
            id = id,
            label = label.trim().ifBlank { sshKeyAlgorithm(privateKey) },
            fingerprint = sshKeyFingerprint(privateKey),
            algorithm = sshKeyAlgorithm(privateKey),
            createdAt = System.currentTimeMillis(),
            needsPassphrase = !passphrase.isNullOrBlank(),
        )
        val next = (list().filterNot { it.id == id } + meta).sortedByDescending { it.createdAt }
        store.edit()
            .putString(KEY_INDEX, json.encodeToString(metaListSerializer, next))
            .putString(key(KEY_BODY, id), privateKey.trim())
            .apply {
                val pp = passphrase?.takeIf { it.isNotBlank() }
                if (pp == null) remove(key(KEY_PASSPHRASE, id)) else putString(key(KEY_PASSPHRASE, id), pp)
            }
            .apply()
        return meta
    }

    fun delete(id: String) {
        val store = prefs ?: return
        val next = list().filterNot { it.id == id }
        store.edit()
            .putString(KEY_INDEX, json.encodeToString(metaListSerializer, next))
            .remove(key(KEY_BODY, id))
            .remove(key(KEY_PASSPHRASE, id))
            .apply()
    }

    private fun key(prefix: String, id: String): String = "$prefix|$id"

    private companion object {
        val metaListSerializer = ListSerializer(SshKeyMeta.serializer())
        const val KEY_INDEX = "keys_json"
        const val KEY_BODY = "key"
        const val KEY_PASSPHRASE = "passphrase"

        fun open(context: Context): SharedPreferences? = runCatching {
            val masterKey = MasterKey.Builder(context.applicationContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context.applicationContext,
                "qwenpaw_ssh_keys",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.getOrNull()
    }
}