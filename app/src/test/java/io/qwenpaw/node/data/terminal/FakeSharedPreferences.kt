package io.qwenpaw.node.data.terminal

import android.content.SharedPreferences

/** 仅测试用；SshProfileStore 的加密层在真实设备上由 EncryptedSharedPreferences 提供。 */
class FakeSharedPreferences : SharedPreferences {

    private val data = mutableMapOf<String, Any?>()

    /** 测试注入：模拟加密存储读取时的 AEADBadTagException / IOException 等。 */
    var failReads: (() -> Throwable)? = null
    var failWrites: (() -> Throwable)? = null

    private fun checkReads() {
        failReads?.let { throw it.invoke() }
    }

    private fun checkWrites() {
        failWrites?.let { throw it.invoke() }
    }

    override fun getAll(): MutableMap<String, *> {
        checkReads()
        return data.toMutableMap()
    }

    override fun getString(key: String, defValue: String?): String? {
        checkReads()
        return data[key] as? String ?: defValue
    }

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? {
        checkReads()
        return (data[key] as? MutableSet<String>) ?: defValues
    }

    override fun getInt(key: String, defValue: Int): Int {
        checkReads()
        return data[key] as? Int ?: defValue
    }

    override fun getLong(key: String, defValue: Long): Long {
        checkReads()
        return data[key] as? Long ?: defValue
    }

    override fun getFloat(key: String, defValue: Float): Float {
        checkReads()
        return data[key] as? Float ?: defValue
    }

    override fun getBoolean(key: String, defValue: Boolean): Boolean {
        checkReads()
        return data[key] as? Boolean ?: defValue
    }

    override fun contains(key: String): Boolean {
        checkReads()
        return data.containsKey(key)
    }

    override fun edit(): SharedPreferences.Editor {
        checkWrites()
        return Editor()
    }

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) = Unit

    private inner class Editor : SharedPreferences.Editor {
        private val changes = mutableMapOf<String, Any?>()
        private var clearRequested = false

        override fun putString(key: String, value: String?): SharedPreferences.Editor = apply {
            changes[key] = value
        }

        override fun putStringSet(
            key: String,
            values: MutableSet<String>?,
        ): SharedPreferences.Editor = apply { changes[key] = values }

        override fun putInt(key: String, value: Int): SharedPreferences.Editor = apply {
            changes[key] = value
        }

        override fun putLong(key: String, value: Long): SharedPreferences.Editor = apply {
            changes[key] = value
        }

        override fun putFloat(key: String, value: Float): SharedPreferences.Editor = apply {
            changes[key] = value
        }

        override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = apply {
            changes[key] = value
        }

        override fun remove(key: String): SharedPreferences.Editor = apply {
            changes[key] = null
        }

        override fun clear(): SharedPreferences.Editor = apply {
            changes.clear()
            clearRequested = true
        }

        override fun commit(): Boolean {
            checkWrites()
            if (clearRequested) {
                data.clear()
                clearRequested = false
            }
            changes.forEach { (key, value) ->
                if (value == null) data.remove(key) else data[key] = value
            }
            changes.clear()
            return true
        }

        override fun apply() {
            commit()
        }
    }
}
