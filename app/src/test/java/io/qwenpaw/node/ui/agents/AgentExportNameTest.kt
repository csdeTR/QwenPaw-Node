package io.qwenpaw.node.ui.agents

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class AgentExportNameTest {

    private val now = Instant.parse("2021-09-21T02:43:20Z")
    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun `instance name wins and time uses requested zone`() {
        val name = AgentExportName.fileName(
            alias = "EasyTier",
            address = "http://10.0.0.2:8088",
            instanceName = "notebook",
            agentId = "default",
            now = now,
            zone = zone,
        )
        assertEquals("[qpnode]notebook-default-2021_09_21-10_43_20.zip", name)
    }

    @Test
    fun `address keeps explicit and default ports`() {
        assertEquals(
            "104.32.02.87:8088",
            AgentExportName.addressLabel("http://104.32.02.87:8088/"),
        )
        assertEquals("paw.example.com:443", AgentExportName.addressLabel("https://paw.example.com"))
        assertEquals("paw.example.com:80", AgentExportName.addressLabel("paw.example.com:80"))
    }

    @Test
    fun `ip and domain fallback to host with port`() {
        val ip = AgentExportName.fileName(
            alias = " ",
            address = "http://104.32.02.87:8088",
            instanceName = "",
            agentId = "nahida",
            now = now,
            zone = zone,
        )
        assertEquals("[qpnode]104.32.02.87:8088-nahida-2021_09_21-10_43_20.zip", ip)
        val domain = AgentExportName.fileName(
            alias = null,
            address = "https://paw.example.com",
            instanceName = "",
            agentId = "nahida",
            now = now,
            zone = zone,
        )
        assertEquals("[qpnode]paw.example.com:443-nahida-2021_09_21-10_43_20.zip", domain)
    }

    @Test
    fun `invalid filename characters are cleaned while colon remains`() {
        val name = AgentExportName.fileName(
            alias = "a/b:c?d|e",
            address = null,
            instanceName = null,
            agentId = "x*y",
            now = now,
            zone = zone,
        )
        assertEquals("[qpnode]a_b:c_d_e-x_y-2021_09_21-10_43_20.zip", name)
    }

    @Test
    fun `address alias is used when instance name is blank`() {
        val name = AgentExportName.fileName(
            alias = "EasyTier",
            address = "http://10.0.0.2:8088",
            instanceName = "10.0.0.2:8088",
            agentId = "default",
            now = now,
            zone = zone,
        )
        assertEquals("[qpnode]EasyTier-default-2021_09_21-10_43_20.zip", name)
    }

    @Test
    fun `instance name is used when alias and address are absent`() {
        val name = AgentExportName.fileName(
            alias = null,
            address = "",
            instanceName = "my instance",
            agentId = "default",
            now = now,
            zone = zone,
        )
        assertEquals("[qpnode]my instance-default-2021_09_21-10_43_20.zip", name)
    }
}
