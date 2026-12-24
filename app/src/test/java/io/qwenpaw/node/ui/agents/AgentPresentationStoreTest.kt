package io.qwenpaw.node.ui.agents

import android.content.Context
import io.qwenpaw.node.avatar.AgentBackgroundFrame
import io.qwenpaw.node.ui.agents.AgentPresentationStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class AgentPresentationStoreTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("qwenpaw_ui", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        File(context.filesDir, "agent_presentation").deleteRecursively()
    }

    private fun store() = AgentPresentationStore(context)

    @Test
    fun `saving avatar writes png and increments version`() {
        val store = store()
        val instanceId = "inst-1"
        val id = "agent-avatar"
        assertEquals(0L, store.version.value)

        val updated = store.saveImage(
            instanceId,
            id,
            AgentPresentationStore.Kind.AVATAR,
            byteArrayOf(1, 2, 3),
        )
        assertNotNull(updated)
        assertTrue(updated!!.avatarFile!!.endsWith(".png"))
        assertTrue(store.file(updated.avatarFile)!!.isFile)
        assertEquals(1L, store.version.value)

        val old = updated.avatarFile
        store.saveImage(instanceId, id, AgentPresentationStore.Kind.AVATAR, byteArrayOf(4, 5, 6))
        assertFalse(File(context.filesDir, "agent_presentation/$old").isFile)
        assertEquals(2L, store.version.value)
    }

    @Test
    fun `saving background writes frame and clear resets it`() {
        val store = store()
        val instanceId = "inst-1"
        val id = "agent-background"
        val frame = AgentBackgroundFrame(0.2f, 0.8f, 2.5f)

        val updated = store.saveImage(
            instanceId = instanceId,
            agentId = id,
            kind = AgentPresentationStore.Kind.LIGHT_BACKGROUND,
            bytes = byteArrayOf(7, 8, 9),
            frame = frame,
        )
        assertNotNull(updated)
        assertEquals(".jpg", updated!!.lightBackgroundFile!!.takeLast(4))
        val selection = store.backgroundSelection(instanceId, id, darkTheme = false)
        assertNotNull(selection)
        assertEquals(0.2f, selection!!.frame.focusX, 1e-6f)
        assertEquals(0.8f, selection.frame.focusY, 1e-6f)
        assertEquals(2.5f, selection.frame.zoom, 1e-6f)

        val fallback = store.backgroundSelection(instanceId, id, darkTheme = true)
        assertNotNull(fallback)
        assertEquals(selection.frame.focusX, fallback!!.frame.focusX, 1e-6f)

        store.clearImage(instanceId, id, AgentPresentationStore.Kind.LIGHT_BACKGROUND)
        assertNull(store.get(instanceId, id).lightBackgroundFile)
        assertNull(store.get(instanceId, id).lightBackgroundFrame)
        assertNull(store.backgroundSelection(instanceId, id, darkTheme = false))
        assertEquals(2L, store.version.value)
    }

    @Test
    fun `same agent id on two instances keeps separate backgrounds`() {
        val store = store()
        val a = store.saveImage(
            "inst-a", "default", AgentPresentationStore.Kind.LIGHT_BACKGROUND, byteArrayOf(1),
        )!!
        val b = store.saveImage(
            "inst-b", "default", AgentPresentationStore.Kind.LIGHT_BACKGROUND, byteArrayOf(2),
        )!!
        assertEquals(a.lightBackgroundFile, store.get("inst-a", "default").lightBackgroundFile)
        assertEquals(b.lightBackgroundFile, store.get("inst-b", "default").lightBackgroundFile)
        assertTrue(a.lightBackgroundFile != b.lightBackgroundFile)
        assertTrue(store.backgroundSelection("inst-a", "default", false)!!.file.readBytes().contentEquals(byteArrayOf(1)))
        assertTrue(store.backgroundSelection("inst-b", "default", false)!!.file.readBytes().contentEquals(byteArrayOf(2)))

        store.removeInstance("inst-a")
        assertNull(store.get("inst-a", "default").lightBackgroundFile)
        assertNotNull(store.get("inst-b", "default").lightBackgroundFile)
    }

    @Test
    fun `legacy data migrates to first instance and bundle round trips`() {
        val raw = """{"items":{"default":{"opacity":0.5,"enterNewChat":true}}}"""
        context.getSharedPreferences("qwenpaw_ui", Context.MODE_PRIVATE)
            .edit()
            .putString("agent_presentations_1_0", raw)
            .commit()
        val store = store()
        val migrated = store.get("inst-1", "default")
        assertEquals(0.5f, migrated.opacity, 1e-6f)
        assertTrue(migrated.enterNewChat)
        // 旧键已经迁移到新键，后续新实例不会再次拿到同一份旧数据。
        assertNull(store.get("inst-2", "default").enterChatId)
        assertEquals(false, store.get("inst-2", "default").enterNewChat)

        store.saveImage(
            "inst-1", "default", AgentPresentationStore.Kind.LIGHT_BACKGROUND, byteArrayOf(9, 8),
            AgentBackgroundFrame(0.3f, 0.7f, 2f),
        )
        store.update("inst-1", "default") { it.copy(opacity = 0.25f, enterChatId = "c9", enterNewChat = false) }
        val bundle = store.exportBundle("inst-1", "default")
        assertTrue(store.importBundle("inst-2", "default", bundle))

        val imported = store.get("inst-2", "default")
        assertEquals(0.25f, imported.opacity, 1e-6f)
        assertEquals("c9", imported.enterChatId)
        assertEquals(0.3f, imported.lightBackgroundFrame!!.focusX, 1e-6f)
        assertTrue(store.hasLocalBackground("inst-2", "default"))
        assertTrue(store.backgroundSelection("inst-2", "default", false)!!.file.readBytes().contentEquals(byteArrayOf(9, 8)))
        assertFalse(store.importBundle("inst-2", "default", byteArrayOf(1, 2, 3)))

        val withPlugin = store.exportBundle(
            "inst-1",
            "default",
            mapOf("io.example.notes" to "{\"count\":2}".toByteArray()),
        )
        val decoded = AgentLocalDataCodec.decode(withPlugin)
        requireNotNull(decoded)
        assertEquals(2, decoded.manifest.version)
        assertEquals(listOf("io.example.notes"), decoded.manifest.pluginData)
        assertEquals(
            "{\"count\":2}",
            decoded.files.pluginData.getValue("io.example.notes").toString(Charsets.UTF_8),
        )
    }
}