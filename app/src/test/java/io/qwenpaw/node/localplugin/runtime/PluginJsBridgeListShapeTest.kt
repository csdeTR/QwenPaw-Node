package io.qwenpaw.node.localplugin.runtime

import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.localplugin.model.Permission
import io.qwenpaw.node.localplugin.store.PluginDataStore
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PluginJsBridgeListShapeTest {

    private lateinit var server: MockWebServer
    private lateinit var bridge: PluginJsBridge
    private val scripts = mutableListOf<String>()
    private lateinit var latch: CountDownLatch

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        latch = CountDownLatch(1)
        val context = RuntimeEnvironment.getApplication()
        bridge = PluginJsBridge(
            context = context,
            pluginId = "io.qwenpaw.selftest",
            pageId = "main",
            permissions = setOf(Permission.QWENPAW_API),
            dataStore = PluginDataStore(context),
            payloadHolder = PluginPayloadHolder(),
            connection = { Connection(server.url("/").toString().trimEnd('/'), token = "tk") },
            api = QwenPawApi(),
            callbacks = object : PluginJsBridge.Callbacks {
                override fun respond(script: String) {
                    scripts += script
                    latch.countDown()
                }
                override fun openPage(pluginId: String, pageId: String) {}
                override fun close() {}
                override fun setTitle(title: String) {}
                override fun toast(message: String) {}
                override fun log(level: String, message: String) {}
                override fun contextJson(): String = "{}"
            },
        )
    }

    @After
    fun tearDown() {
        bridge.close()
        server.shutdown()
    }

    @Test
    fun `empty list keeps items field`() {
        server.enqueue(MockResponse().setBody("""{"version":1,"items":[]}"""))
        bridge.bridgeList("r1")
        assertTrue(latch.await(10, TimeUnit.SECONDS))
        assertTrue(scripts.single(), scripts.single().contains("""\"items\":[]"""))
    }
}