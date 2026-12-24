package io.qwenpaw.node.localplugin

import io.qwenpaw.node.localplugin.index.compareVersions
import org.junit.Assert.assertEquals
import org.junit.Test

class PluginVersionsTest {

    @Test
    fun `numeric segments compare by value`() {
        assertEquals(1, compareVersions("1.10.0", "1.9.0"))
        assertEquals(-1, compareVersions("1.9.0", "1.10.0"))
        assertEquals(0, compareVersions("1.0.0", "1.0.0"))
    }

    @Test
    fun `missing segments count as zero`() {
        assertEquals(0, compareVersions("1.0", "1.0.0"))
        assertEquals(-1, compareVersions("1.0", "1.0.1"))
        assertEquals(1, compareVersions("2", "1.9.9"))
    }

    @Test
    fun `v prefix build metadata and prerelease suffix are ignored`() {
        assertEquals(0, compareVersions("v1.2.3", "1.2.3"))
        assertEquals(0, compareVersions("1.2.3+build.7", "1.2.3+other"))
        assertEquals(0, compareVersions("1.2.3-rc1", "1.2.3"))
        assertEquals(-1, compareVersions("v1.2.2", "1.2.3"))
    }

    @Test
    fun `non numeric segments use digit prefix and default to zero`() {
        assertEquals(0, compareVersions("1.0.rc1", "1.0.0"))
        assertEquals(1, compareVersions("1.2beta.0", "1.1.9"))
        assertEquals(0, compareVersions("", "0.0.0"))
    }

    @Test
    fun `whitespace is trimmed`() {
        assertEquals(0, compareVersions(" 1.0.0 ", "1.0.0"))
    }
}
