package io.qwenpaw.node.ui.plugins

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerConfigResultTest {
    @Test
    fun `404 带 plugin_config_not_found 归为未安装`() {
        assertEquals(
            ServerConfigResult.NotFound,
            serverConfigReadFailure(404, "plugin_config_not_found"),
        )
    }

    @Test
    fun `404 没有机器码归为旧版 Bridge`() {
        assertEquals(ServerConfigResult.Unsupported, serverConfigReadFailure(404, null))
        assertEquals(ServerConfigResult.Unsupported, serverConfigReadFailure(404, "Not Found"))
    }

    @Test
    fun `其余状态码交给普通错误展示`() {
        assertNull(serverConfigReadFailure(401, null))
        assertNull(serverConfigReadFailure(500, "plugin_config_not_found"))
    }
}
