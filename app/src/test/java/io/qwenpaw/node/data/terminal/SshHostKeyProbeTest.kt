package io.qwenpaw.node.data.terminal

import com.jcraft.jsch.HostKeyRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 主机指纹的格式、算法名解析与三种信任判定。 */
class SshHostKeyProbeTest {

    private val ed25519Blob: ByteArray = run {
        val type = "ssh-ed25519".toByteArray(Charsets.US_ASCII)
        byteArrayOf(0, 0, 0, type.size.toByte()) + type + byteArrayOf(0, 0, 0, 32) +
            ByteArray(32) { it.toByte() }
    }

    @Test
    fun `fingerprint uses SHA256 without padding`() {
        val fp = fingerprintOf(ed25519Blob)
        assertTrue(fp.startsWith("SHA256:"))
        assertFalse(fp.substringAfter(':').contains('='))
        assertEquals(fp, fingerprintOf(ed25519Blob))
        assertFalse(fp == fingerprintOf(ed25519Blob.copyOf().also { it[it.lastIndex] = 1 }))
    }

    @Test
    fun `key type parses ssh algorithm name`() {
        assertEquals("ssh-ed25519", keyTypeOf(ed25519Blob))
        assertEquals(null, keyTypeOf(byteArrayOf(0, 0, 0)))
        assertEquals(null, keyTypeOf(byteArrayOf(0, 0, 0, 9, 1, 2)))
    }

    @Test
    fun `capture repository records fingerprint and refuses`() {
        val repo = CaptureHostKeyRepository()
        assertEquals(HostKeyRepository.NOT_INCLUDED, repo.check("host", null))
        assertEquals(HostKeyRepository.CHANGED, repo.check("host", ed25519Blob))
        val captured = repo.captured
        assertNotNull(captured)
        assertEquals(fingerprintOf(ed25519Blob), captured?.fingerprint)
        assertEquals("ssh-ed25519", captured?.keyType)
    }

    @Test
    fun `match repository only accepts expected fingerprint`() {
        val expected = fingerprintOf(ed25519Blob)
        val match = MatchHostKeyRepository(expected)
        assertEquals(HostKeyRepository.OK, match.check("host", ed25519Blob))
        val other = MatchHostKeyRepository("SHA256:other")
        assertEquals(HostKeyRepository.CHANGED, other.check("host", ed25519Blob))
    }

    @Test
    fun `host key trust distinguishes first use change and match`() {
        assertEquals(HostKeyTrust.NEEDS_CONFIRM, hostKeyTrust(null, "SHA256:a"))
        assertEquals(HostKeyTrust.CHANGED, hostKeyTrust("SHA256:a", "SHA256:b"))
        assertEquals(HostKeyTrust.MATCHES, hostKeyTrust("SHA256:a", "SHA256:a"))
    }
}