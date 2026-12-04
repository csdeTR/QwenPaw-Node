package io.qwenpaw.node.ui.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatWorkspaceDirsTest {

    @Test
    fun `project dirs parse label and skip blank paths`() {
        val json = Json.parseToJsonElement(
            """{"project_dirs":[
                {"path":"/home/u/a","label":"项目 A"},
                {"path":""},
                {"label":"没有路径"}
            ]}""",
        ).jsonObject
        val dirs = parseWorkspaceDirs(json)
        assertEquals(1, dirs.size)
        assertEquals("/home/u/a", dirs[0].path)
        assertEquals("项目 A", dirs[0].label)
        assertEquals("a", dirs[0].name)
    }

    @Test
    fun `workspace projects fall back to last path segment`() {
        val items = Json.parseToJsonElement(
            """[{"path":"/home/u/work"},{"name":"日报","path":"/home/u/daily"}]""",
        ).jsonArray
        val projects = parseWorkspaceProjects(items)
        assertEquals(2, projects.size)
        assertEquals("work", projects[0].name)
        assertEquals("日报", projects[1].name)
    }
}
