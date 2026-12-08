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
        val id = "agent-avatar"
        assertEquals(0L, store.version.value)

        val updated = store.saveImage(id, AgentPresentationStore.Kind.AVATAR, byteArrayOf(1, 2, 3))
        assertNotNull(updated)
        assertTrue(updated!!.avatarFile!!.endsWith(".png"))
        assertTrue(store.file(updated.avatarFile)!!.isFile)
        assertEquals(1L, store.version.value)

        val old = updated.avatarFile
        store.saveImage(id, AgentPresentationStore.Kind.AVATAR, byteArrayOf(4, 5, 6))
        assertFalse(File(context.filesDir, "agent_presentation/$old").isFile)
        assertEquals(2L, store.version.value)
    }

    @Test
    fun `saving background writes frame and clear resets it`() {
        val store = store()
        val id = "agent-background"
        val frame = AgentBackgroundFrame(0.2f, 0.8f, 2.5f)

        val updated = store.saveImage(
            agentId = id,
            kind = AgentPresentationStore.Kind.LIGHT_BACKGROUND,
            bytes = byteArrayOf(7, 8, 9),
            frame = frame,
        )
        assertNotNull(updated)
        assertEquals(".jpg", updated!!.lightBackgroundFile!!.takeLast(4))
        val selection = store.backgroundSelection(id, darkTheme = false)
        assertNotNull(selection)
        assertEquals(0.2f, selection!!.frame.focusX, 1e-6f)
        assertEquals(0.8f, selection.frame.focusY, 1e-6f)
        assertEquals(2.5f, selection.frame.zoom, 1e-6f)

        val fallback = store.backgroundSelection(id, darkTheme = true)
        assertNotNull(fallback)
        assertEquals(selection.frame.focusX, fallback!!.frame.focusX, 1e-6f)

        store.clearImage(id, AgentPresentationStore.Kind.LIGHT_BACKGROUND)
        assertNull(store.get(id).lightBackgroundFile)
        assertNull(store.get(id).lightBackgroundFrame)
        assertNull(store.backgroundSelection(id, darkTheme = false))
        assertEquals(2L, store.version.value)
    }
}