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

    @Volatile
    private var readFailedState: Boolean = false

    val available: Boolean get() = prefs != null

    /** 读取失败后保持为 true，直到用户重新导入/重置；期间不覆盖原存储。 */
    val readFailed: Boolean get() = readFailedState

    private fun markReadFailed() {
        readFailedState = true
    }

    /** 读取失败返回 null；空存储返回空列表，两者必须分开以免写回时误删旧数据。 */
    private fun readList(): List<SshKeyMeta>? {
        val store = prefs ?: return null
        val raw = runCatching { store.getString(KEY_INDEX, null) }.getOrElse {
            markReadFailed()
            return null
        } ?: return emptyList()
        return runCatching { json.decodeFromString(metaListSerializer, raw) }.getOrElse {
            markReadFailed()
            null
        }
    }

    fun list(): List<SshKeyMeta> = readList().orEmpty()

    fun meta(id: String): SshKeyMeta? = list().firstOrNull { it.id == id }

    fun secret(id: String): SshKeySecret? {
        val store = prefs ?: return null
        return runCatching {
            val key = store.getString(key(KEY_BODY, id), null)?.takeIf { it.isNotBlank() }
                ?: return@runCatching null
            SshKeySecret(
                privateKey = key,
                passphrase = store.getString(key(KEY_PASSPHRASE, id), null)
                    .takeIf { it?.isNotBlank() == true },
            )
        }.getOrElse {
            markReadFailed()
            null
        }
    }

    /** 返回写入后的元数据；存储不可用、读取失败或写入失败时返回 null。 */
    fun save(label: String, privateKey: String, passphrase: String? = null): SshKeyMeta? {
        val store = prefs ?: return null
        if (privateKey.isBlank()) return null
        // 读取失败时按空库重建：用户重新导入并保存是显式恢复动作，成功后清掉 readFailed。
        val current = readList().orEmpty()
        val id = sshKeyId(privateKey)
        val meta = SshKeyMeta(
            id = id,
            label = label.trim().ifBlank { sshKeyAlgorithm(privateKey) },
            fingerprint = sshKeyFingerprint(privateKey),
            algorithm = sshKeyAlgorithm(privateKey),
            createdAt = System.currentTimeMillis(),
            needsPassphrase = !passphrase.isNullOrBlank(),
        )
        val next = (current.filterNot { it.id == id } + meta).sortedByDescending { it.createdAt }
        val written = runCatching {
            store.edit()
                .putString(KEY_INDEX, json.encodeToString(metaListSerializer, next))
                .putString(key(KEY_BODY, id), privateKey.trim())
                .apply {
                    val pp = passphrase?.takeIf { it.isNotBlank() }
                    if (pp == null) remove(key(KEY_PASSPHRASE, id)) else putString(key(KEY_PASSPHRASE, id), pp)
                }
                .apply()
        }.isSuccess
        if (!written) return null
        readFailedState = false
        return meta
    }

    /** 删除元数据与私钥；读取或写入失败时返回 false 且不覆盖原存储。 */
    fun delete(id: String): Boolean {
        val store = prefs ?: return false
        val current = readList() ?: return false
        val next = current.filterNot { it.id == id }
        return runCatching {
            store.edit()
                .putString(KEY_INDEX, json.encodeToString(metaListSerializer, next))
                .remove(key(KEY_BODY, id))
                .remove(key(KEY_PASSPHRASE, id))
                .apply()
        }.isSuccess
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