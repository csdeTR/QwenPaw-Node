package io.qwenpaw.node.font

import android.content.Context
import io.qwenpaw.node.font.FontManager
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File
import java.io.RandomAccessFile

@RunWith(RobolectricTestRunner::class)
class FontManagerFamilyTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        File(context.filesDir, "fonts").deleteRecursively()
    }

    private fun fontFile(): File {
        val dir = File(context.filesDir, "fonts").apply { mkdirs() }
        return File(dir, io.qwenpaw.node.font.FontManager.FILE)
    }

    @Test
    fun `family is null without downloaded file`() {
        assertNull(io.qwenpaw.node.font.FontManager(context).family())
    }

    @Test
    fun `family is null for incomplete file`() {
        fontFile().writeBytes(byteArrayOf(1, 2, 3))
        assertNull(io.qwenpaw.node.font.FontManager(context).family())
    }

    @Test
    fun `family loads two weights from single variable font file`() {
        RandomAccessFile(fontFile(), "rw").use { it.setLength(9L * 1024 * 1024) }
        assertNotNull(io.qwenpaw.node.font.FontManager(context).family())
    }
}