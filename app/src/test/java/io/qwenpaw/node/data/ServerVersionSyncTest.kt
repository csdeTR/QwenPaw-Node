package io.qwenpaw.node.data

import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.InstanceConfig
import io.qwenpaw.node.data.local.InstanceStorage
import io.qwenpaw.node.data.remote.QwenPawApi
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

class ServerVersionSyncTest {

    private class Store(initial: List<InstanceConfig>) : InstanceStorage {
        var saved: List<InstanceConfig> = initial
        var saves = 0
        override fun load(): List<InstanceConfig> = saved
        override fun save(instances: List<InstanceConfig>) {
            saved = instances
            saves += 1
        }
        override fun activeId(): String? = initialActive
        override fun setActiveId(id: String?) {}
        private val initialActive = initial.firstOrNull()?.id
    }

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"version":"2.3.1"}"""))
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `probe refreshes stored server version without touching other fields`() = runBlocking {
        val url = server.url("/").toString().trimEnd('/')
        val current = InstanceConfig(
            id = "i1",
            name = "notebook",
            agentId = "default",
            addresses = listOf(AddressEntry(url = url, id = "a1")),
            serverVersion = "2.3.0.post1",
            token = "tok",
        )
        val store = Store(listOf(current))
        val repository = InstanceRepository(store, QwenPawApi(), network = null)

        assertEquals(url, repository.probeReachable(current))

        val saved = repository.instances.value.single()
        assertEquals("2.3.1", saved.serverVersion)
        assertEquals(current.addresses, saved.addresses)
        assertEquals("default", saved.agentId)
        assertEquals("tok", saved.token)
        assertEquals(1, store.saves)
    }

    @Test
    fun `version update ignores blank unknown and unchanged values`() {
        val one = InstanceConfig(id = "i1", name = "one", agentId = "default", serverVersion = "2.3.0")
        val two = InstanceConfig(id = "i2", name = "two", agentId = "default", serverVersion = "2.3.1")
        val store = Store(listOf(one, two))
        val repository = InstanceRepository(store, QwenPawApi(), network = null)

        repository.updateServerVersion("i1", "")
        repository.updateServerVersion("i2", "2.3.1")
        repository.updateServerVersion("missing", "9.9.9")
        assertEquals(0, store.saves)

        repository.updateServerVersion("i1", "2.3.1")
        assertEquals(1, store.saves)
        assertEquals("2.3.1", repository.instances.value.first { it.id == "i1" }.serverVersion)
        assertEquals("2.3.1", repository.instances.value.first { it.id == "i2" }.serverVersion)
        assertNotNull(repository.instances.value)
    }
}
