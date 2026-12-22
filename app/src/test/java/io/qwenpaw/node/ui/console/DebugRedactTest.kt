package io.qwenpaw.node.ui.console

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** 服务端日志展示与复制前必须脱敏。 */
class DebugRedactTest {

    @Test
    fun `redacts secrets in debug lines`() {
        val lines = listOf(
            "INFO request done path=/api/chat",
            "WARN password=topsecret",
            "INFO Authorization: Bearer abc.def",
            "INFO call http://host/api?token=tok123&x=1",
        )
        val out = redactDebugLines(lines)
        assertEquals(4, out.size)
        assertFalse(out.any { it.contains("topsecret") })
        assertFalse(out.any { it.contains("abc.def") })
        assertFalse(out.any { it.contains("tok123") })
        assertEquals("INFO request done path=/api/chat", out.first())
    }
}