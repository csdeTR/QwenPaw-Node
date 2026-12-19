package io.qwenpaw.node.data.local

import io.qwenpaw.node.data.terminal.FakeSharedPreferences
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 加密实例存储创建/读取/写入失败时的降级、保留原文件与显式重置。 */
class InstanceStoreFailureTest {

    private fun config(id: String = "i", token: String? = "tok") = InstanceConfig(
        id = id,
        name = "实例",
        agentId = "a",
        addresses = listOf(AddressEntry(url = "http://10.0.0.5:8088", id = "a-1")),
        token = token,
        username = "user",
        basicUser = "proxy-user",
        basicPassword = "proxy-pass",
    )

    @Test
    fun `load failure degrades and does not overwrite stored config`() {
        val prefs = FakeSharedPreferences()
        val store = InstanceStore(prefs, true)
        store.save(listOf(config()))
        val original = prefs.getString("instances_json", null)
        assertNotNull(original)

        prefs.failReads = { IOException("AEAD failure") }
        assertTrue(store.load().isEmpty())
        assertTrue(store.degraded)
        assertNull(store.activeId())

        // 降级后任何写入都被忽略，损坏或读不出的原文件保持原样供显式重置。
        store.save(listOf(config(id = "default", token = null)))
        store.setActiveId("default")
        prefs.failReads = null
        assertEquals(original, prefs.getString("instances_json", null))
        assertNull(prefs.getString("active_instance", null))

        store.reset()
        assertFalse(store.degraded)
        assertNull(prefs.getString("instances_json", null))
        assertTrue(store.load().isEmpty())
    }

    @Test
    fun `malformed config degrades until reset`() {
        val prefs = FakeSharedPreferences()
        prefs.edit().putString("instances_json", "{not-json").apply()
        val store = InstanceStore(prefs, true)

        assertTrue(store.load().isEmpty())
        assertTrue(store.degraded)
        assertEquals("{not-json", prefs.getString("instances_json", null))

        store.reset()
        assertFalse(store.degraded)
        assertTrue(store.load().isEmpty())
        assertNull(prefs.getString("instances_json", null))
    }

    @Test
    fun `write failure degrades without overwriting`() {
        val prefs = FakeSharedPreferences()
        val store = InstanceStore(prefs, true)
        store.save(listOf(config()))
        val original = prefs.getString("instances_json", null)

        prefs.failWrites = { SecurityException("read-only") }
        store.save(listOf(config(id = "new")))
        assertTrue(store.degraded)
        prefs.failWrites = null
        assertEquals(original, prefs.getString("instances_json", null))

        store.reset()
        assertFalse(store.degraded)
        store.save(listOf(config(id = "new")))
        assertFalse(store.degraded)
        assertEquals("new", store.load().single().id)
    }

    @Test
    fun `missing preferences reports degraded instead of throwing`() {
        val store = InstanceStore(null, true)
        assertTrue(store.load().isEmpty())
        assertTrue(store.degraded)
        assertNull(store.activeId())
        store.setActiveId("x")
        store.save(listOf(config()))
        assertTrue(store.degraded)
        store.reset()
        assertFalse(store.degraded)
    }

    @Test
    fun `non-secure storage strips credentials on save and load`() {
        val prefs = FakeSharedPreferences()
        val store = InstanceStore(prefs, false)
        store.save(listOf(config()))
        val raw = prefs.getString("instances_json", null)!!
        assertFalse(raw.contains("\"token\":\"tok\""))
        assertFalse(raw.contains("\"basicPassword\":\"proxy-pass\""))
        val loaded = store.load().single()
        assertNull(loaded.token)
        assertNull(loaded.basicPassword)
        assertEquals("user", loaded.username)
        assertEquals("proxy-user", loaded.basicUser)
    }
}
