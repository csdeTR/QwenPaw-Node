package io.qwenpaw.node.data.qr

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentScopeQrTest {

    @Test
    fun `platform and bare hosts match`() {
        assertTrue(isAgentScopeQrContent("https://platform.agentscope.io/m/?node_id=x#ticket=y"))
        assertTrue(isAgentScopeQrContent("https://agentscope.io"))
        assertTrue(isAgentScopeQrContent("https://foo.agentscope.io/path"))
        assertTrue(isAgentScopeQrContent("AGENTSCOPE.IO"))
        assertTrue(isAgentScopeQrContent("x https://platform.agentscope.io/m y"))
    }

    @Test
    fun `lookalike hosts do not match`() {
        assertFalse(isAgentScopeQrContent("https://notagentscope.io"))
        assertFalse(isAgentScopeQrContent("https://agentscope.io.evil.com"))
        assertFalse(isAgentScopeQrContent("https://agentscope.iou"))
        assertFalse(isAgentScopeQrContent("qwenpaw-node://pair?v=1&addr=x"))
        assertFalse(isAgentScopeQrContent(""))
        assertFalse(isAgentScopeQrContent("这是一段普通文字"))
    }
}
