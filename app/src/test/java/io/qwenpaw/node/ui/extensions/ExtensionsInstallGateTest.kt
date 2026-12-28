package io.qwenpaw.node.ui.extensions

import io.qwenpaw.node.MainDispatcherRule
import io.qwenpaw.node.TestTexts
import io.qwenpaw.node.data.model.PluginMarketEntryDto
import io.qwenpaw.node.data.model.PluginMarketLocaleDto
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.data.remote.SafZipSource
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.TimeUnit

/** 应用安装与插件安装共享一个 InstallGate，这里用真实 HTTP 请求验证互斥。 */
class ExtensionsInstallGateTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var server: MockWebServer
    private lateinit var vm: ExtensionsViewModel

    @Before
    fun setUp() {
        TestTexts.install()
        server = MockWebServer()
        server.start()
        val conn = Connection(server.url("/").toString().trimEnd('/'), null, "default")
        vm = ExtensionsViewModel(api = QwenPawApi(), connection = { conn })
    }

    @After
    fun tearDown() {
        vm.close()
        mainDispatcherRule.onReset { server.shutdown() }
    }

    private fun installResponse() = MockResponse().setBody(
        """{"id":"demo","name":"Demo","version":"1.0","loaded":true}""",
    )

    /** 响应头立即返回、正文延迟，安装请求会停在读取阶段，便于观察进行中的状态。 */
    private fun slowInstallResponse() = installResponse().setBodyDelay(2, TimeUnit.SECONDS)

    private fun appEntry() = PluginMarketEntryDto(
        id = "@qwenpaw/notes",
        displayName = "Quick Notes",
        version = "1.0.0",
        locales = mapOf("zh" to PluginMarketLocaleDto(category = "app")),
    )

    private fun awaitLease() {
        val deadline = System.currentTimeMillis() + 5_000
        while (vm.installGate.lease.value == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
        }
        assertNotNull("安装未在预期时间内占用安装许可", vm.installGate.lease.value)
    }

    private fun awaitFree() {
        val deadline = System.currentTimeMillis() + 5_000
        while (vm.installGate.lease.value != null && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
        }
        assertNull("安装结束后安装许可没有释放", vm.installGate.lease.value)
    }

    private fun awaitRequestCount(expected: Int) {
        val deadline = System.currentTimeMillis() + 5_000
        while (server.requestCount < expected && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
        }
        assertEquals(expected, server.requestCount)
    }

    private fun awaitConflict() {
        val deadline = System.currentTimeMillis() + 5_000
        while (vm.market.state.value.pluginInstall?.conflictSource == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
        }
        assertNotNull(vm.market.state.value.pluginInstall?.conflictSource)
    }

    @Test
    fun `plugin install is rejected while an app install is running`() {
        server.enqueue(slowInstallResponse())
        vm.apps.installApp(appEntry())
        awaitLease()
        assertNotNull(vm.apps.state.value.installingId)
        awaitRequestCount(1)

        vm.market.installPluginFromUrl("https://example.com/demo.zip")
        assertEquals(1, server.requestCount)
        assertNull(vm.market.state.value.pluginInstall)
        assertNotNull(vm.installGate.lease.value)
    }

    @Test
    fun `app install is rejected while a plugin install is running`() {
        server.enqueue(slowInstallResponse())
        vm.market.installPluginFromUrl("https://example.com/demo.zip")
        awaitLease()
        awaitRequestCount(1)

        vm.apps.installApp(appEntry())
        assertEquals(1, server.requestCount)
        assertNull(vm.apps.state.value.installingId)
        assertNotNull(vm.installGate.lease.value)
    }

    @Test
    fun `market install carries the entry target id`() {
        server.enqueue(slowInstallResponse())
        vm.market.installMarketPlugin(
            PluginMarketEntryDto(
                id = "@qwenpaw/mermaid",
                displayName = "Mermaid Preview",
                version = "1.4.0",
            ),
        )
        awaitLease()
        assertEquals(
            "market:@qwenpaw/mermaid",
            vm.market.state.value.pluginInstall?.targetId,
        )
        awaitFree()
    }

    @Test
    fun `catalog install carries the plugin id target`() {
        server.enqueue(slowInstallResponse())
        vm.market.installCatalogPlugin(
            io.qwenpaw.node.data.model.PluginCatalogEntryDto(
                id = "qwenpaw/mermaid/1.4.0",
                pluginId = "qwenpaw/mermaid",
                name = "Mermaid Preview",
                version = "1.4.0",
                installUrl = "https://example.com/mermaid.zip",
            ),
        )
        awaitLease()
        assertEquals(
            "official:qwenpaw/mermaid",
            vm.market.state.value.pluginInstall?.targetId,
        )
        awaitFree()
    }

    @Test
    fun `file and url installs have no target`() {
        server.enqueue(slowInstallResponse())
        vm.market.installPluginFromUrl("https://example.com/demo.zip")
        awaitLease()
        assertNull(vm.market.state.value.pluginInstall?.targetId)
        awaitFree()
    }

    @Test
    fun `app install releases the gate on success`() {
        // 快响应下安装可能先于断言完成，租约从未被观察到；用慢响应保证能读到占用态。
        server.enqueue(slowInstallResponse())
        vm.apps.installApp(appEntry())
        awaitLease()
        awaitFree()
        assertNull(vm.apps.state.value.installingId)
    }

    @Test
    fun `app install releases the gate on failure`() {
        server.enqueue(
            MockResponse().setResponseCode(500).setBody("""{"detail":"boom"}""")
                .setHeadersDelay(2, TimeUnit.SECONDS),
        )
        vm.apps.installApp(appEntry())
        awaitLease()
        awaitFree()
        assertNull(vm.apps.state.value.installingId)
    }

    @Test
    fun `plugin url install releases the gate on failure`() {
        server.enqueue(
            MockResponse().setResponseCode(500).setBody("""{"detail":"boom"}""")
                .setHeadersDelay(2, TimeUnit.SECONDS),
        )
        vm.market.installPluginFromUrl("https://example.com/demo.zip")
        awaitLease()
        awaitFree()
        // 失败也走统一 notice，进度状态在结束时撤掉。
        assertNull(vm.market.state.value.pluginInstall)
        assertNotNull(vm.market.state.value.notice)
    }

    @Test
    fun `same name conflict keeps the gate until dismissed`() {
        server.enqueue(
            MockResponse().setResponseCode(409).setBody(
                """{"detail":{"code":"plugin_exists","message":"already installed"}}""",
            ),
        )
        vm.market.installPluginFromUrl("https://example.com/demo.zip")
        awaitLease()
        awaitConflict()
        assertNotNull("同名冲突待确认期间必须继续占用", vm.installGate.lease.value)

        vm.market.dismissPluginInstall()
        assertNull(vm.market.state.value.pluginInstall)
        awaitFree()
    }

    @Test
    fun `force install after conflict releases the gate when done`() {
        server.enqueue(
            MockResponse().setResponseCode(409).setBody(
                """{"detail":{"code":"plugin_exists","message":"already installed"}}""",
            ),
        )
        server.enqueue(installResponse())
        vm.market.installPluginFromUrl("https://example.com/demo.zip")
        awaitLease()
        awaitConflict()

        vm.market.forcePluginInstall()
        awaitFree()
        assertNotNull(vm.market.state.value.notice)
    }

    @Test
    fun `update all returns immediately while another install holds the gate`() {
        server.enqueue(slowInstallResponse())
        vm.apps.installApp(appEntry())
        awaitLease()
        awaitRequestCount(1)

        vm.market.updateAllPlugins()
        assertFalse(vm.market.state.value.updatingAll)
        assertEquals(1, server.requestCount)
        assertNotNull(vm.installGate.lease.value)
    }

    @Test
    fun `dismissing a running install does nothing`() {
        server.enqueue(slowInstallResponse())
        vm.market.installPluginFromUrl("https://example.com/demo.zip")
        awaitLease()

        vm.market.dismissPluginInstall()
        assertNotNull("进行中的安装不能被关闭", vm.market.state.value.pluginInstall)
        assertNotNull(vm.installGate.lease.value)
    }

    @Test
    fun `clear cancels the running install and frees the gate`() {
        server.enqueue(slowInstallResponse())
        vm.apps.installApp(appEntry())
        awaitLease()

        vm.clear()
        assertNull(vm.installGate.lease.value)
        assertNull(vm.apps.state.value.installingId)
    }

    @Test
    fun `file install is rejected without a second request while the gate is busy`() {
        server.enqueue(slowInstallResponse())
        vm.apps.installApp(appEntry())
        awaitLease()

        awaitRequestCount(1)
        val source = SafZipSource.fromStream("demo.zip", 4) { "data".byteInputStream() }
        vm.market.installPluginFromFile(source)
        assertEquals(1, server.requestCount)
        assertNull(vm.market.state.value.pluginInstall)
    }
}
