package io.qwenpaw.node.data.stream

import org.junit.Assert.assertEquals
import org.junit.Test

class ChatAttachmentTest {

    @Test
    fun `explicit file name keeps leading hex-like prefix`() {
        val explicit = "c31dce403b4d46db882e1d83f49c6711_keep.zip"
        val attachment = ChatAttachment(
            id = "a1",
            url = "/media/ffffffffffffffffffffffffffffffff_other.zip",
            fileName = explicit,
        )
        assertEquals(explicit, attachment.displayName)
    }

    @Test
    fun `blank file name falls back to url basename without prefix`() {
        val attachment = ChatAttachment(
            id = "a2",
            url = "http://host/media/2d929fe22fd6484ea8164d979d3df321_QQMusic.exe?download=1",
            fileName = "",
        )
        assertEquals("QQMusic.exe", attachment.displayName)
    }

    @Test
    fun `old cached file name equal to stored basename is normalized`() {
        val url = "/media/2d929fe22fd6484ea8164d979d3df321_QQMusic.exe"
        assertEquals("QQMusic.exe", normalizeAttachmentName("2d929fe22fd6484ea8164d979d3df321_QQMusic.exe", url))
        assertEquals("original.exe", normalizeAttachmentName("original.exe", url))
    }

    @Test
    fun `data uri does not leak into display name when file name exists`() {
        val attachment = ChatAttachment(
            id = "a3",
            url = "data:image/png;base64,AAAA",
            fileName = "photo.png",
            isImage = true,
        )
        assertEquals("photo.png", attachment.displayName)
    }
}
