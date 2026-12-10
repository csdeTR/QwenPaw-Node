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
    fun `fingerprint is stable and key dependent`() {
        assertEquals(sshKeyFingerprint("KEY-A"), sshKeyFingerprint("KEY-A\n"))
        assertFalse(sshKeyFingerprint("KEY-A") == sshKeyFingerprint("KEY-B"))
        assertTrue(sshKeyFingerprint("KEY-A").startsWith("SHA256:"))
    }
}