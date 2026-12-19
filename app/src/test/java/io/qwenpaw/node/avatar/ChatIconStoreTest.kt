package io.qwenpaw.node.avatar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import java.io.File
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

/** 会话图标按实例隔离、删除实例与旧数据清理。 */
@RunWith(RobolectricTestRunner::class)
class ChatIconStoreTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        File(context.filesDir, "chat-icons").deleteRecursively()
        context.getSharedPreferences("qwenpaw_chat_icons_test", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun store() = ChatIconStore(
        context,
        context.getSharedPreferences("qwenpaw_chat_icons_test", Context.MODE_PRIVATE),
    )

    @Test
    fun `presets and files are isolated by instance`() {
        val store = store()
        assertTrue(store.savePreset("i1", "same-chat", "star") == Unit)
        store.savePreset("i2", "same-chat", "book")

        assertEquals("star", store.presetFor("i1", "same-chat"))
        assertEquals("book", store.presetFor("i2", "same-chat"))

        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
        }
        assertTrue(store.saveImage("i1", "chat-with-image", bitmap))
        val file = store.fileFor("i1", "chat-with-image")
        assertNotNull(file)
        assertTrue(file!!.isFile)
        assertNull(store.fileFor("i2", "chat-with-image"))

        store.clear("i1", "chat-with-image")
        assertNull(store.fileFor("i1", "chat-with-image"))
        assertEquals("book", store.presetFor("i2", "same-chat"))
    }

    @Test
    fun `remove instance clears only its icons`() {
        val store = store()
        store.savePreset("i1", "c1", "star")
        store.savePreset("i2", "c1", "book")
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        assertTrue(store.saveImage("i2", "c1", bitmap))

        store.removeInstance("i2")

        assertNull(store.presetFor("i2", "c1"))
        assertNull(store.fileFor("i2", "c1"))
        assertEquals("star", store.presetFor("i1", "c1"))
        assertFalse(store.presetFor("i1", "c1").isNullOrBlank())
    }

    @Test
    fun `legacy root files and icon keys are cleaned once`() {
        val root = File(context.filesDir, "chat-icons").apply { mkdirs() }
        val legacyFile = File(root, "legacy.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val prefs = context.getSharedPreferences("qwenpaw_chat_icons_test", Context.MODE_PRIVATE)
        prefs.edit().putString("icon_legacy-chat", "star").commit()

        val store = store()

        assertFalse(legacyFile.exists())
        assertNull(prefs.getString("icon_legacy-chat", null))
        // 旧数据清理后新建的实例图标仍可用
        store.savePreset("i1", "c1", "star")
        assertEquals("star", store.presetFor("i1", "c1"))
    }
}
