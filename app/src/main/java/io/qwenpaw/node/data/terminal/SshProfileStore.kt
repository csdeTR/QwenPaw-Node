package io.qwenpaw.node.data.terminal

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.serialization.json.Json

/**
 * SSH 直连配置的加密存储。
 *
 * 与 [io.qwenpaw.node.data.local.InstanceStore] 不同，这里**不做明文降级**：
 * 主密钥不可用时直连直接不可用，避免把私钥或口令落到普通 SharedPreferences。
 */
class SshProfileStore internal constructor(
    private val prefs: SharedPreferences?,
    private val json: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true },
) {

    constructor(context: Context) : this(open(context))

    @Volatile
    private var readFailedState: Boolean = false

    val available: Boolean get() = prefs != null

    /** 读取失败后为 true；界面据此提示重新填写，原配置不删除。 */
    val readFailed: Boolean get() = readFailedState

    private fun markReadFailed() {
        readFailedState = true
    }

    fun load(instanceId: String): SshProfile? {
        val store = prefs ?: return null
        val raw = runCatching { store.getString(key("profile", instanceId), null) }.getOrElse {
            markReadFailed()
            return null
        } ?: return null
        return runCatching { json.decodeFromString<SshProfile>(raw) }.getOrElse {
            markReadFailed()
            null
        }
    }

    /** 返回 false 表示本机安全存储不可用或写入失败，调用方应禁用直连。 */
    fun save(instanceId: String, profile: SshProfile, secret: SshSecret? = null): Boolean {
        val store = prefs ?: return false
        return runCatching {
            val editor = store.edit()
            editor.putString(
                key("profile", instanceId),
                json.encodeToString(SshProfile.serializer(), profile),
            )
            if (secret != null) {
                when (profile.auth) {
                    SshAuthType.KEY -> {
                        putOrRemove(editor, key("key", instanceId), secret.privateKey())
                        putOrRemove(editor, key("passphrase", instanceId), secret.passphrase())
                        editor.remove(key("password", instanceId))
                    }
                    SshAuthType.PASSWORD -> {
                        putOrRemove(editor, key("password", instanceId), secret.password())
                        editor.remove(key("key", instanceId))
                        editor.remove(key("passphrase", instanceId))
                    }
                }
            }
            editor.apply()
        }.isSuccess.also { if (it) readFailedState = false }
    }

    fun secret(instanceId: String): SshSecret {
        val store = prefs ?: return SshSecret(privateKey = null, passphrase = null, password = null)
        return runCatching {
            SshSecret(
                privateKey = store.getString(key("key", instanceId), null),
                passphrase = store.getString(key("passphrase", instanceId), null),
                password = store.getString(key("password", instanceId), null),
            )
        }.getOrElse {
            markReadFailed()
            SshSecret(privateKey = null, passphrase = null, password = null)
        }
    }

    fun hasCredentials(instanceId: String, auth: SshAuthType): Boolean {
        val store = prefs ?: return false
        return runCatching {
            when (auth) {
                SshAuthType.KEY -> !store.getString(key("key", instanceId), null).isNullOrBlank()
                SshAuthType.PASSWORD ->
                    !store.getString(key("password", instanceId), null).isNullOrBlank()
            }
        }.getOrElse {
            markReadFailed()
            false
        }
    }

    fun delete(instanceId: String) {
        val store = prefs ?: return
        runCatching {
            store.edit()
                .remove(key("profile", instanceId))
                .remove(key("key", instanceId))
                .remove(key("passphrase", instanceId))
                .remove(key("password", instanceId))
                .apply()
        }
    }

    private fun putOrRemove(editor: SharedPreferences.Editor, key: String, value: String?) {
        when {
            value == null -> Unit
            value.isBlank() -> editor.remove(key)
            else -> editor.putString(key, value)
        }
    }

    private fun key(prefix: String, instanceId: String): String = "$prefix|$instanceId"

    private companion object {
        fun open(context: Context): SharedPreferences? = runCatching {
            val masterKey = MasterKey.Builder(context.applicationContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context.applicationContext,
                "qwenpaw_ssh_profiles",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }.getOrNull()
    }
}
