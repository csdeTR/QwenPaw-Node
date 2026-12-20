package io.qwenpaw.node.ui.chat

import io.qwenpaw.node.TestTexts
import io.qwenpaw.node.data.stream.ChatAttachment
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class AttachmentPreviewKindTest {

    @Before
    fun setUp() {
        TestTexts.install()
    }

    private fun file(name: String, mime: String? = null, image: Boolean = false) =
        ChatAttachment(id = name, url = "/tmp/$name", fileName = name, mimeType = mime, isImage = image)

    @Test
    fun `classifies image text markdown csv and pdf`() {
        assertEquals(AttachmentPreviewKind.IMAGE, attachmentPreviewKind(file("a.png", image = true)))
        assertEquals(AttachmentPreviewKind.TEXT, attachmentPreviewKind(file("a.kt")))
        assertEquals(AttachmentPreviewKind.MARKDOWN, attachmentPreviewKind(file("README.md")))
        assertEquals(AttachmentPreviewKind.CSV, attachmentPreviewKind(file("data.csv")))
        assertEquals(AttachmentPreviewKind.PDF, attachmentPreviewKind(file("report.pdf")))
        assertEquals(AttachmentPreviewKind.UNSUPPORTED, attachmentPreviewKind(file("archive.zip")))
    }

    @Test
    fun `mime wins over missing extension`() {
        val attachment = ChatAttachment(
            id = "x",
            url = "/tmp/x",
            fileName = "photo",
            mimeType = "image/webp",
            isImage = true,
        )
        assertEquals(AttachmentPreviewKind.IMAGE, attachmentPreviewKind(attachment))
    }

    @Test
    fun `csv preview limits rows`() {
        val text = (1..205).joinToString("\n") { "row$it" }
        val limited = limitAttachmentPreviewText(text, AttachmentPreviewKind.CSV, maxCsvRows = 200)
        assertEquals(200, limited.lines().size)
    }
}
