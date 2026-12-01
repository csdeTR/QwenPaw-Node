package io.qwenpaw.node.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeAgentModelLabelTest {

    @Test
    fun `有效模型显示名优先`() {
        assertEquals(
            "qwen3.5-max",
            homeAgentModelLabel("qwen3.5-max", "qwen3.5-max-2026"),
        )
    }

    @Test
    fun `显示名缺失时退回智能体记录的模型 id`() {
        assertEquals("qwen3.5-max-2026", homeAgentModelLabel(null, "qwen3.5-max-2026"))
        assertEquals("qwen3.5-max-2026", homeAgentModelLabel("  ", "qwen3.5-max-2026"))
    }

    @Test
    fun `两者都缺失时为空串`() {
        assertEquals("", homeAgentModelLabel(null, null))
        assertEquals("", homeAgentModelLabel("", ""))
    }
}
