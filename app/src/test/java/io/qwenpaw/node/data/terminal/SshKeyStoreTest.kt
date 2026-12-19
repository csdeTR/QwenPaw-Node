package io.qwenpaw.node.data.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SshKeyStoreTest {

    @Test
    fun `save and reload keeps label and body`() {
        val store = SshKeyStore(FakeSharedPreferences())
        val meta = store.save("部署密钥", "-----BEGIN OPENSSH PRIVATE KEY-----\nabc\n", "pp")
        assertTrue(meta != null)
        assertTrue(store.available)
        assertEquals("部署密钥", store.list().single().label)
        assertEquals("OPENSSH", store.list().single().algorithm)
        assertTrue(store.list().single().needsPassphrase)
        assertEquals("-----BEGIN OPENSSH PRIVATE KEY-----\nabc", store.secret(meta!!.id)!!.privateKey())
        assertFalse(store.secret(meta.id).toString().contains("PRIVATE KEY"))
    }

    @Test
    fun `same key is stored once`() {
        val store = SshKeyStore(FakeSharedPreferences())
        val first = store.save("a", "KEY-BODY")
        val second = store.save("b", "KEY-BODY")
        assertEquals(first!!.id, second!!.id)
        assertEquals(1, store.list().size)
        assertEquals("b", store.list().single().label)
    }

    @Test
    fun `delete removes metadata and secrets`() {
        val store = SshKeyStore(FakeSharedPreferences())
        val meta = store.save("k", "KEY-BODY")!!
        store.delete(meta.id)
        assertTrue(store.list().isEmpty())
        assertNull(store.secret(meta.id))
    }

    @Test
    fun `unavailable store refuses writes`() {
        val store = SshKeyStore(null)
        assertFalse(store.available)
        assertNull(store.save("k", "KEY-BODY"))
        assertTrue(store.list().isEmpty())
    }

    @Test
    fun `read failure is reported and preserves stored keys`() {
        val prefs = FakeSharedPreferences()
        val store = SshKeyStore(prefs)
        val meta = store.save("k", "KEY-BODY")!!
        prefs.failReads = { java.io.IOException("AEAD failure") }

        assertTrue(store.list().isEmpty())
        assertTrue(store.readFailed)
        assertNull(store.secret(meta.id))
        assertFalse(store.delete(meta.id))

        prefs.failReads = null
        assertEquals(1, store.list().size)
        assertEquals("KEY-BODY", store.secret(meta.id)!!.privateKey())
    }

    @Test
    fun `explicit save recovers from unreadable index`() {
        val prefs = FakeSharedPreferences()
        val store = SshKeyStore(prefs)
        val old = store.save("k", "KEY-BODY")!!
        prefs.failReads = { java.io.IOException("AEAD failure") }
        assertTrue(store.list().isEmpty())
        assertTrue(store.readFailed)

        val rebuilt = store.save("new", "NEW-KEY")!!
        assertFalse(store.readFailed)
        prefs.failReads = null
        assertEquals(listOf(rebuilt.id), store.list().map { it.id })
        assertEquals("NEW-KEY", store.secret(rebuilt.id)!!.privateKey())
        assertEquals(1, store.list().size)
    }

    @Test
    fun `malformed index reports read failure without overwriting`() {
        val prefs = FakeSharedPreferences()
        prefs.edit().putString("keys_json", "{not-json").apply()
        val store = SshKeyStore(prefs)

        assertTrue(store.list().isEmpty())
        assertTrue(store.readFailed)
        prefs.failWrites = { SecurityException("read-only") }
        assertNull(store.save("k", "KEY-BODY"))
        prefs.failWrites = null
        assertEquals("{not-json", prefs.getString("keys_json", null))
    }

    @Test
    fun `write failure returns failure and keeps existing data`() {
        val prefs = FakeSharedPreferences()
        val store = SshKeyStore(prefs)
        val meta = store.save("k", "KEY-BODY")!!
        prefs.failWrites = { SecurityException("read-only") }

        assertNull(store.save("k2", "OTHER"))
        assertFalse(store.delete(meta.id))
        assertNull(store.save("k", "KEY-BODY"))

        prefs.failWrites = null
        assertEquals("k", store.list().single().label)
        assertEquals("KEY-BODY", store.secret(meta.id)!!.privateKey())
    }

    @Test
    fun `fingerprint is stable and key dependent`() {
        assertEquals(sshKeyFingerprint("KEY-A"), sshKeyFingerprint("KEY-A\n"))
        assertFalse(sshKeyFingerprint("KEY-A") == sshKeyFingerprint("KEY-B"))
        assertTrue(sshKeyFingerprint("KEY-A").startsWith("SHA256:"))
    }
}