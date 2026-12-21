package io.qwenpaw.node.ui.agents

import org.junit.Assert.assertEquals
import org.junit.Test

class AgentCardTextTest {

    @Test
    fun `listed description drops profile markdown after separator`() {
        assertEquals(
            "测试智能体",
            pureAgentDescription("测试智能体 | - **名字**: QwenPaw\n- **角色**: 助手"),
        )
    }

    @Test
    fun `listed description without separator is shown as is`() {
        assertEquals("资料整理与检索", pureAgentDescription("资料整理与检索"))
    }

    @Test
    fun `empty listed description stays empty`() {
        assertEquals("", pureAgentDescription(""))
        assertEquals("", pureAgentDescription(" | profile.md"))
    }
}
