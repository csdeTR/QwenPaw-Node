package io.qwenpaw.node.ui.home

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class HomeSubtitlesStoreTest {

    private lateinit var context: Context
    private lateinit var file: File

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("qwenpaw_ui", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        File(context.filesDir, "home").deleteRecursively()
        file = File(context.filesDir, "home/subtitles.json")
    }

    private fun writeLegacy(json: String) {
        context.getSharedPreferences("qwenpaw_ui", Context.MODE_PRIVATE)
            .edit()
            .putString("home_preferences_1_0", json)
            .commit()
    }

    @Test
    fun `missing file falls back to bundled json defaults`() {
        val store = HomeSubtitlesStore(context)
        assertNull(store.load())
        val defaults = store.defaults()
        assertEquals(18, defaults.size)
        assertEquals("遇到问题或者有优化建议，欢迎提交议题哦", defaults.first())
        assertEquals(defaults, store.effective())
        assertFalse(file.exists())
    }

    @Test
    fun `legacy custom list migrates to json file`() {
        writeLegacy("""{"hitokotoPresets":["第一条","第二条"]}""")
        val store = HomeSubtitlesStore(context)
        assertEquals(listOf("第一条", "第二条"), store.load())
        assertTrue(file.isFile)
        assertEquals(
            listOf("第一条", "第二条"),
            HomeSubtitlesCodec.decode(file.readText()),
        )
        assertEquals(listOf("第一条", "第二条"), HomeSubtitlesStore(context).load())
    }

    @Test
    fun `legacy empty list migrates as empty file not defaults`() {
        writeLegacy("""{"hitokotoPresets":[]}""")
        val store = HomeSubtitlesStore(context)
        assertEquals(emptyList<String>(), store.load())
        assertTrue(file.isFile)
    }

    @Test
    fun `existing file is not overwritten by legacy data`() {
        val store = HomeSubtitlesStore(context)
        assertTrue(store.save(listOf("新文案")))
        writeLegacy("""{"hitokotoPresets":["旧文案"]}""")
        assertEquals(listOf("新文案"), HomeSubtitlesStore(context).load())
    }

    @Test
    fun `save accepts empty list and reset restores defaults without reimporting`() {
        val store = HomeSubtitlesStore(context)
        writeLegacy("""{"hitokotoPresets":["旧文案"]}""")
        assertTrue(store.save(emptyList()))
        assertEquals(emptyList<String>(), store.load())

        store.reset()
        assertFalse(file.exists())
        assertNull(HomeSubtitlesStore(context).load())
    }
}
