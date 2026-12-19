package io.qwenpaw.node.data

import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.InstanceConfig
import io.qwenpaw.node.data.local.InstanceStorage
import io.qwenpaw.node.data.remote.QwenPawApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 实例仓库向界面暴露存储降级状态，并只在显式重置后恢复。 */
class InstanceRepositoryDegradedTest {

    private class ToggleStore : InstanceStorage {
        var items: List<InstanceConfig> = listOf(
            InstanceConfig(
                id = "i",
                name = "实例",
                agentId = "a",
                addresses = listOf(AddressEntry(url = "http://10.0.0.5:8088", id = "a-1")),
            ),
        )
        var active: String? = "i"
        override var degraded: Boolean = false
        var resetCount = 0
        var failNextSave = false

        override fun load(): List<InstanceConfig> = if (degraded) emptyList() else items

        override fun save(instances: List<InstanceConfig>) {
            if (degraded) return
            if (failNextSave) {
                failNextSave = false
                degraded = true
                return
            }
            items = instances
        }

        override fun activeId(): String? = if (degraded) null else active

        override fun setActiveId(id: String?) {
            if (!degraded) active = id
        }

        override fun reset() {
            resetCount++
            degraded = false
            items = emptyList()
            active = null
        }
    }

    @Test
    fun `write failure degrades and reset clears configuration`() {
        val store = ToggleStore()
        val repository = InstanceRepository(store, QwenPawApi())
        assertFalse(repository.storageDegraded.value)

        store.failNextSave = true
        repository.updateServerVersion("i", "2.3.1")
        assertTrue(repository.storageDegraded.value)

        repository.resetStorage()
        assertEquals(1, store.resetCount)
        assertFalse(repository.storageDegraded.value)
        assertTrue(repository.instances.value.isEmpty())
    }

    @Test
    fun `initial degraded store is exposed immediately`() {
        val store = ToggleStore().apply { degraded = true }
        val repository = InstanceRepository(store, QwenPawApi())
        assertTrue(repository.storageDegraded.value)
        assertTrue(repository.instances.value.isEmpty())
    }
}
