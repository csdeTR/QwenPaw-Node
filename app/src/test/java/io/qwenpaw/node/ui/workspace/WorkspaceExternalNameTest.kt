package io.qwenpaw.node.ui.workspace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkspaceExternalNameTest {

    @Test
    fun `keeps basename only`() {
        assertEquals("a.txt", safeExternalFileName("/tmp/a.txt"))
        assertEquals("b.txt", safeExternalFileName("dir/sub/b.txt"))
        assertEquals("中文 名.pdf", safeExternalFileName("中文 名.pdf"))
    }

    @Test
    fun `rejects unsafe names`() {
        assertNull(safeExternalFileName(""))
        assertNull(safeExternalFileName("."))
        assertNull(safeExternalFileName(".."))
        assertNull(safeExternalFileName("a/b/.."))
        assertNull(safeExternalFileName("a\\b.txt"))
        assertNull(safeExternalFileName("a\u0000b.txt"))
    }
}
