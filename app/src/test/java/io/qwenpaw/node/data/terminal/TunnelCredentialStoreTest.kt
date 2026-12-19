package io.qwenpaw.node.data.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TunnelCredentialStoreTest {

    @Test
    fun saveAndLoadRoundTrip() {
        val store = TunnelCredentialStore(FakeSharedPreferences())
        assertTrue(
            store.save(
                "inst",
                "addr",
                TunnelCredential(auth = SshAuthType.PASSWORD, password = "secret"),
            ),
        )
        val loaded = store.load("inst", "addr")!!
        assertEquals(SshAuthType.PASSWORD, loaded.auth)
        assertEquals("secret", loaded.password)
    }

    @Test
    fun credentialIsScopedByInstanceAndAddress() {
        val store = TunnelCredentialStore(FakeSharedPreferences())
        store.save("a", "x", TunnelCredential(password = "one"))
        store.save("a", "y", TunnelCredential(password = "two"))
        assertEquals("one", store.load("a", "x")!!.password)
        assertEquals("two", store.load("a", "y")!!.password)
        assertNull(store.load("b", "x"))
    }

    @Test
    fun readFailureIsReportedAndDoesNotDeleteStoredCredential() {
        val prefs = FakeSharedPreferences()
        val store = TunnelCredentialStore(prefs)
        store.save("inst", "addr", TunnelCredential(password = "secret"))
        prefs.failReads = { java.io.IOException("AEAD failure") }

        assertNull(store.load("inst", "addr"))
        assertTrue(store.readFailed)

        prefs.failReads = null
        assertEquals("secret", store.load("inst", "addr")!!.password)
    }

    @Test
    fun writeFailureReturnsFalseAndKeepsStoredCredential() {
        val prefs = FakeSharedPreferences()
        val store = TunnelCredentialStore(prefs)
        store.save("inst", "addr", TunnelCredential(password = "secret"))
        prefs.failWrites = { SecurityException("read-only") }

        assertFalse(store.save("inst", "addr", TunnelCredential(password = "new")))
        assertFalse(store.delete("inst", "addr"))

        prefs.failWrites = null
        assertEquals("secret", store.load("inst", "addr")!!.password)
    }

    @Test
    fun unavailableStoreRefusesWrites() {
        val store = TunnelCredentialStore(null)
        assertFalse(store.available)
        assertFalse(store.save("inst", "addr", TunnelCredential(password = "secret")))
        assertNull(store.load("inst", "addr"))
    }
}