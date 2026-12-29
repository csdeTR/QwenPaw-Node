package io.qwenpaw.node.localplugin.store

import android.content.Context
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PluginStoreTest {

    private lateinit var context: Context
    private lateinit var root: File

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        root = File(context.filesDir, "local-plugins")
        root.deleteRecursively()
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun plugin(id: String, version: String = "1.0.0") = InstalledPlugin(
        id = id,
        name = id,
        version = version,
        activeVersion = version,
    )

    @Test
    fun `default page round trip and clear`() {
        val store = PluginStore(context)
        assertTrue(store.install(plugin("io.example.one")))

        assertTrue(store.setDefaultPage("io.example.one", "index"))
        assertEquals("index", store.find("io.example.one")?.defaultPageId)

        assertTrue(store.setDefaultPage("io.example.one", ""))
        assertEquals("", store.find("io.example.one")?.defaultPageId)
    }

    @Test
    fun `unknown plugin cannot set default page`() {
        val store = PluginStore(context)
        assertFalse(store.setDefaultPage("io.example.missing", "index"))
    }

    @Test
    fun `old registry without default page decodes with empty value`() {
        root.mkdirs()
        File(root, "registry.json").writeText(
            """{"format":1,"plugins":[{"id":"io.example.one","name":"One","version":"1.0.0","activeVersion":"1.0.0"}]}""",
        )

        val store = PluginStore(context)

        assertEquals("", store.find("io.example.one")?.defaultPageId)
    }

    @Test
    fun `upgrade install keeps previous default page`() {
        val store = PluginStore(context)
        assertTrue(store.install(plugin("io.example.one")))
        assertTrue(store.setDefaultPage("io.example.one", "docs"))

        assertTrue(store.install(plugin("io.example.one", version = "1.1.0")))

        assertEquals("docs", store.find("io.example.one")?.defaultPageId)
        assertEquals("1.1.0", store.find("io.example.one")?.version)
    }
}
