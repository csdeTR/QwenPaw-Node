package io.qwenpaw.node.data.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `view_image` 的工具输出是「base64 图片块 + 一行说明」，形状取自服务端真实历史。
 */
class ToolOutputImagesTest {

    private val imageBlock =
        """{"type":"data","id":"65103c","source":{"type":"base64",""" +
            """"data":"iVBORw0KGgoAAAANSUhEUg==","media_type":"image/png"},"name":null}"""

    @Test
    fun `base64 image is extracted and text stays`() {
        val output = """[$imageBlock,{"type":"text","text":"Image loaded: a.png"}]"""
        val (images, rest) = ToolOutputImages.split(output)
        assertEquals(1, images.size)
        assertEquals("data:image/png;base64,iVBORw0KGgoAAAANSUhEUg==", images[0].source)
        assertTrue(rest.orEmpty().contains("Image loaded: a.png"))
        assertTrue("base64 不应留在剩余输出里", !rest.orEmpty().contains("iVBORw0KGgo"))
    }

    @Test
    fun `url image is kept as is`() {
        val output =
            """[{"type":"data","source":{"type":"url","url":"https://example.com/a.png",""" +
                """"media_type":"image/png"}}]"""
        val (images, rest) = ToolOutputImages.split(output)
        assertEquals("https://example.com/a.png", images.single().source)
        assertNull(rest)
    }

    @Test
    fun `text only output is returned unchanged`() {
        val output = """[{"type":"text","text":"total 688"}]"""
        val (images, rest) = ToolOutputImages.split(output)
        assertTrue(images.isEmpty())
        assertEquals(output, rest)
    }

    @Test
    fun `non image data blocks are not mistaken for images`() {
        val output =
            """[{"type":"data","source":{"type":"base64","data":"UEsDBA==",""" +
                """"media_type":"application/zip"}}]"""
        val (images, rest) = ToolOutputImages.split(output)
        assertTrue(images.isEmpty())
        assertEquals(output, rest)
    }

    @Test
    fun `broken or empty output is returned unchanged`() {
        val (images, rest) = ToolOutputImages.split("not json")
        assertTrue(images.isEmpty())
        assertEquals("not json", rest)
        val (blankImages, blankRest) = ToolOutputImages.split(null)
        assertTrue(blankImages.isEmpty())
        assertNull(blankRest)
    }
}
