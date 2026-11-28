package io.qwenpaw.node.ui.git

import io.qwenpaw.node.data.model.GitChangeDto
import io.qwenpaw.node.data.model.GitStatusDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GitStatusTextTest {

    @Test
    fun `untracked accepts one or two question marks`() {
        assertTrue(isUntrackedStatus("?"))
        assertTrue(isUntrackedStatus("??"))
        assertTrue(isUntrackedStatus(" ??"))
        assertFalse(isUntrackedStatus(" M"))
        assertFalse(isUntrackedStatus("M"))
        assertFalse(isUntrackedStatus(""))
    }

    @Test
    fun `glyph normalizes porcelain status`() {
        assertEquals("?", statusGlyph("??"))
        assertEquals("M", statusGlyph(" M"))
        assertEquals("A", statusGlyph("AM"))
        assertEquals("?", statusGlyph(""))
    }

    @Test
    fun `path split separates name and directory`() {
        assertEquals(
            GitPathParts(name = "File.kt", directory = "app/src"),
            splitGitPath("app/src/File.kt"),
        )
        assertEquals(
            GitPathParts(name = "README.md", directory = ""),
            splitGitPath("README.md"),
        )
        assertEquals(
            GitPathParts(name = "dir", directory = ""),
            splitGitPath("dir/"),
        )
    }

    @Test
    fun `state groups two-character untracked status`() {
        val state = GitUiState(
            status = GitStatusDto(
                branch = "main",
                changes = listOf(
                    GitChangeDto(path = "a.kt", status = "M", staged = true),
                    GitChangeDto(path = "b.kt", status = " M", staged = false),
                    GitChangeDto(path = "c.kt", status = "??", staged = false),
                ),
            ),
        )

        assertEquals(listOf("a.kt"), state.staged.map { it.path })
        assertEquals(listOf("b.kt"), state.unstaged.map { it.path })
        assertEquals(listOf("c.kt"), state.untracked.map { it.path })
    }
}
