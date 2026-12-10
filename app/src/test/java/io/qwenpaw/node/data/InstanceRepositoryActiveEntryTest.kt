package io.qwenpaw.node.data

import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.InstanceConfig
import io.qwenpaw.node.data.local.InstanceStorage
import io.qwenpaw.node.data.remote.QwenPawApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 首页地址行反查当前生效条目；只覆盖不依赖真实隧道的直连路径。 */
class InstanceRepositoryActiveEntryTest {

    private class MemoryStore(
        private val items: List<InstanceConfig>,
        private val activeId: String?,
    ) : InstanceStorage {
        override fun load(): List<InstanceConfig> = items
        override fun save(instances: List<InstanceConfig>) = Unit
        override fun activeId(): String? = activeId
        override fun setActiveId(id: String?) = Unit
    }

    private fun repository(instance: InstanceConfig): InstanceRepository =
        InstanceRepository(MemoryStore(listOf(instance), instance.id), QwenPawApi())

    private fun instance(
        addresses: List<AddressEntry>,
        preferred: String? = null,
    ) = InstanceConfig(
        id = "instance",
        name = "测试实例",
        agentId = "default",
        addresses = addresses,
        preferredBaseUrl = preferred,
    )

    @Test
    fun `默认顺序命中第一条`() {
        val first = AddressEntry(url = "http://10.0.0.1:8088", alias = "本地")
        val second = AddressEntry(url = "http://10.0.0.2:8088", alias = "备用")
        val config = instance(listOf(first, second))
        assertEquals(first.ensureId().id, repository(config).activeEntry(config)?.id)
    }

    @Test
    fun `长期偏好地址排在最前`() {
        val first = AddressEntry(url = "http://10.0.0.1:8088", alias = "本地")
        val second = AddressEntry(url = "http://10.0.0.2:8088", alias = "指定")
        val config = instance(listOf(first, second), preferred = second.url)
        assertEquals(second.ensureId().id, repository(config).activeEntry(config)?.id)
    }

    @Test
    fun `没有地址时不猜条目`() {
        val config = instance(emptyList())
        assertNull(repository(config).activeEntry(config))
    }
}
