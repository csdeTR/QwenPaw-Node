package io.qwenpaw.node.ui.settings

import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.data.local.InstanceDraft
import io.qwenpaw.node.data.local.SshTunnelSpec
import io.qwenpaw.node.data.terminal.SshAuthType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressDraftTest {

    private fun direct(url: String = "https://a.example:8088", id: String = "") =
        AddressEntry(url = url, id = id)

    private fun ssh(
        host: String = "ssh.example.com",
        user: String = "qwen",
        keyId: String? = null,
        password: String? = null,
        id: String = "",
    ) = AddressEntry(
        id = id,
        type = AddressType.SSH,
        tunnel = SshTunnelSpec(
            host = host,
            user = user,
            auth = if (password != null) SshAuthType.PASSWORD else SshAuthType.KEY,
            keyId = keyId,
            password = password,
        ),
    )

    @Test
    fun `直连只要有地址就可尝试`() {
        assertTrue(entryVerifiable(direct()))
        assertFalse(entryVerifiable(direct(url = "  ")))
    }

    @Test
    fun `ssh 需要主机用户与一份凭据`() {
        assertTrue(entryVerifiable(ssh(keyId = "k1")))
        assertTrue(entryVerifiable(ssh(password = "p")))
        assertFalse(entryVerifiable(ssh(host = "")))
        assertFalse(entryVerifiable(ssh(user = "")))
        assertFalse(entryVerifiable(ssh()))
    }

    @Test
    fun `密码认证未回显也允许在子页尝试`() {
        val storedPasswordEntry = AddressEntry(
            type = AddressType.SSH,
            tunnel = SshTunnelSpec(
                host = "ssh.example.com",
                user = "qwen",
                auth = SshAuthType.PASSWORD,
                password = null,
            ),
        )
        assertTrue(entryVerifyReady(storedPasswordEntry))
        assertFalse(
            entryVerifyReady(
                storedPasswordEntry.copy(
                    tunnel = SshTunnelSpec(
                        host = "ssh.example.com",
                        user = "qwen",
                        auth = SshAuthType.KEY,
                    ),
                ),
            ),
        )
    }

    @Test
    fun `空地址列表不可尝试`() {
        assertFalse(addressesVerifiable(emptyList()))
        assertFalse(addressesVerifiable(listOf(direct(url = ""), ssh())))
    }

    @Test
    fun `归一化补 id 并剔除空白行`() {
        val normalized = normalizedAddresses(
            listOf(direct(id = ""), direct(url = " "), ssh(host = "", user = "", id = "")),
        )
        assertEquals(1, normalized.size)
        assertEquals("https://a.example:8088", normalized[0].url)
        assertTrue(normalized[0].id.isNotBlank())
    }

    @Test
    fun `移动地址支持首尾与越界`() {
        val list = listOf(direct("a"), direct("b"), direct("c"))
        assertEquals(listOf("b", "a", "c"), moveAddress(list, 0, 1).map { it.url })
        assertEquals(listOf("b", "c", "a"), moveAddress(list, 0, 2).map { it.url })
        assertEquals(list, moveAddress(list, 1, 9))
        assertEquals(list, moveAddress(list, 1, 1))
    }

    @Test
    fun `拖拽目标按半行取整`() {
        assertEquals(1, dragTargetIndex(0, 40f, 72f, 3))
        assertEquals(0, dragTargetIndex(0, 20f, 72f, 3))
        assertEquals(2, dragTargetIndex(2, 100f, 72f, 3))
        assertEquals(0, dragTargetIndex(0, 0f, 0f, 3))
    }

    @Test
    fun `留空密码不算改动而别名与顺序算`() {
        val initial = InstanceDraft(addresses = listOf(direct("a"), direct("b")), instanceName = "家里")
        val same = initial.copy(password = "", basicPassword = "")
        assertFalse(formDirty(same, initial))
        assertTrue(formDirty(initial.copy(addresses = listOf(direct("b"), direct("a"))), initial))
        assertTrue(
            formDirty(
                initial.copy(addresses = listOf(direct("a").copy(alias = "本地"), direct("b"))),
                initial,
            ),
        )
    }
}