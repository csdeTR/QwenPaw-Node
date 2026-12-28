package io.qwenpaw.node.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class HeadlineFilterTest {

    @Test
    fun `removes full headline line and keeps body`() {
        val text = "已完成，无遗留事项。\n\n⟦ 后台任务收尾｜状态：task-9bed 已完成，无遗留事项｜锚点：task-9bed ⟧"
        assertEquals("已完成，无遗留事项。", HeadlineFilter.stripHeadlines(text))
    }

    @Test
    fun `removes legacy html comment headline`() {
        val text = "第一段\n<!--⟦ 后台任务收尾｜状态：完成 ⟧-->\n第二段"
        assertEquals("第一段\n第二段", HeadlineFilter.stripHeadlines(text))
    }

    @Test
    fun `removes double bracket variant`() {
        val text = "正文\n〚 后台任务收尾｜状态：完成 〛"
        assertEquals("正文", HeadlineFilter.stripHeadlines(text))
    }

    @Test
    fun `drops unclosed streaming headline line`() {
        val text = "正文\n\n⟦ 后台任务收尾｜状态：task-9b"
        assertEquals("正文", HeadlineFilter.stripHeadlines(text))
    }

    @Test
    fun `drops unclosed legacy comment prefix`() {
        val text = "正文\n<!--⟦ 后台任务收尾｜状"
        assertEquals("正文", HeadlineFilter.stripHeadlines(text))
    }

    @Test
    fun `keeps text without markers untouched`() {
        val text = "正文里有 ⟦ 但不是行首标记\n第二行"
        assertEquals(text, HeadlineFilter.stripHeadlines(text))
    }

    @Test
    fun `collapses extra blank lines left behind`() {
        val text = "第一段\n\n\n⟦ 后台任务收尾｜状态：完成 ⟧\n\n\n第二段"
        assertEquals("第一段\n\n第二段", HeadlineFilter.stripHeadlines(text))
    }

    @Test
    fun `keeps inline brackets with text on the same line`() {
        val text = "前缀 ⟦ 引用 ⟧ 后缀"
        assertEquals(text, HeadlineFilter.stripHeadlines(text))
    }
}
