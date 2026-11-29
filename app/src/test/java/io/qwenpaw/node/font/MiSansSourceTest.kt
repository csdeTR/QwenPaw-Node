package io.qwenpaw.node.font

import org.junit.Assert.assertEquals
import org.junit.Test

class MiSansSourceTest {

    @Test
    fun `missing and unknown values fall back to downloaded`() {
        assertEquals(MiSansSource.DOWNLOADED, MiSansSource.fromStored(null))
        assertEquals(MiSansSource.DOWNLOADED, MiSansSource.fromStored(""))
        assertEquals(MiSansSource.DOWNLOADED, MiSansSource.fromStored("garbage"))
    }

    @Test
    fun `stored names are case insensitive`() {
        assertEquals(MiSansSource.SYSTEM, MiSansSource.fromStored("system"))
        assertEquals(MiSansSource.SYSTEM, MiSansSource.fromStored("SYSTEM"))
        assertEquals(MiSansSource.DOWNLOADED, MiSansSource.fromStored("downloaded"))
    }
}
