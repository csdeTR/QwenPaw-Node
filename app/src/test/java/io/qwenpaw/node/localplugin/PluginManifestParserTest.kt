package io.qwenpaw.node.localplugin

import io.qwenpaw.node.localplugin.manifest.PluginManifestParseResult
import io.qwenpaw.node.localplugin.manifest.PluginManifestParser
import io.qwenpaw.node.localplugin.model.Placement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val VALID_PAGES =
    """[{"id":"main","title":"PlantUML","entry":"ui/index.html","icon":"icon.png","placements":["console","home"]}]"""

class PluginManifestParserTest {

    private val parser = PluginManifestParser()

    private fun manifestJson(
        id: String = "io.example.plantuml",
        format: Int = 1,
        version: String = "1.0.0",
        minAppVersion: String = "1.1.0",
        pages: String = VALID_PAGES,
        handlers: String = """{"codeLanguages":["puml","plantuml"],"mimeTypes":["text/x-plantuml"]}""",
        permissions: String = """["storage","network"]""",
        storageScope: String = "global",
    ): ByteArray = """
        {
          "format": $format,
          "id": "$id",
          "name": "PlantUML",
          "version": "$version",
          "minAppVersion": "$minAppVersion",
          "description": "PlantUML 预览",
          "author": "QwenPaw Node",
          "icon": "icon.png",
          "pages": $pages,
          "handlers": $handlers,
          "permissions": $permissions,
          "storageScope": "$storageScope",
          "i18n": {"zh-CN": "i18n/zh-CN.json"},
          "futureField": {"ignored": true}
        }
    """.trimIndent().toByteArray()

    private fun failure(result: PluginManifestParseResult): PluginManifestParseResult.Failure {
        assertTrue("expected failure, got $result", result is PluginManifestParseResult.Failure)
        return result as PluginManifestParseResult.Failure
    }

    @Test
    fun `valid manifest parses with defaults and entry files`() {
        val result = parser.parse(manifestJson())
        assertTrue(result is PluginManifestParseResult.Success)
        val success = result as PluginManifestParseResult.Success
        assertEquals("io.example.plantuml", success.manifest.id)
        assertEquals("PlantUML", success.manifest.name)
        assertEquals(listOf("ui/index.html"), success.parsed.entryFiles)
        assertEquals(listOf(Placement.CONSOLE, Placement.HOME), success.manifest.pages.single().placements)
    }

    @Test
    fun `bad id is rejected`() {
        listOf("PlantUML", "io..example", "io.example.", "io.example.-bad").forEach { id ->
            assertEquals(
                PluginManifestParser.CODE_ID,
                failure(parser.parse(manifestJson(id = id))).code,
            )
        }
    }

    @Test
    fun `bad entry paths are rejected`() {
        val badEntries = listOf(
            "../evil.html",
            "/etc/index.html",
            "ui\\\\index.html",
            "ui/index.js",
            "ui/%2e%2e/index.html",
            "ui//index.html",
        )
        badEntries.forEach { entry ->
            val pages = """[{"id":"main","title":"Main","entry":"$entry","placements":["console"]}]"""
            assertEquals(
                "entry=$entry",
                PluginManifestParser.CODE_ENTRY,
                failure(parser.parse(manifestJson(pages = pages))).code,
            )
        }
    }

    @Test
    fun `two tab pages are rejected`() {
        val pages = """
            [
              {"id":"main","title":"Main","entry":"ui/index.html","placements":["tab"]},
              {"id":"second","title":"Second","entry":"ui/second.html","placements":["console","tab"]}
            ]
        """.trimIndent()
        assertEquals(
            PluginManifestParser.CODE_PLACEMENT,
            failure(parser.parse(manifestJson(pages = pages))).code,
        )
    }

    @Test
    fun `unknown permission is rejected`() {
        assertEquals(
            PluginManifestParser.CODE_PERMISSION,
            failure(parser.parse(manifestJson(permissions = """["storage","filesystem"]"""))).code,
        )
    }

    @Test
    fun `empty pages are rejected`() {
        assertEquals(
            PluginManifestParser.CODE_PAGES,
            failure(parser.parse(manifestJson(pages = "[]"))).code,
        )
    }

    @Test
    fun `format must be one`() {
        assertEquals(
            PluginManifestParser.CODE_FORMAT,
            failure(parser.parse(manifestJson(format = 2))).code,
        )
    }

    @Test
    fun `version must have three numeric segments`() {
        listOf("1.0", "1.0.0-beta", "v1.0.0").forEach { version ->
            assertEquals(
                "version=$version",
                PluginManifestParser.CODE_VERSION,
                failure(parser.parse(manifestJson(version = version))).code,
            )
        }
    }

    @Test
    fun `handlers are capped at sixteen`() {
        val languages = (1..17).joinToString(",") { "\"lang$it\"" }
        val handlers = """{"codeLanguages":[$languages],"mimeTypes":[]}"""
        assertEquals(
            PluginManifestParser.CODE_HANDLERS,
            failure(parser.parse(manifestJson(handlers = handlers))).code,
        )
    }

    @Test
    fun `storage scope accepts only global or agent`() {
        assertEquals(
            PluginManifestParser.CODE_STORAGE_SCOPE,
            failure(parser.parse(manifestJson(storageScope = "user"))).code,
        )
        val agent = parser.parse(manifestJson(storageScope = "agent"))
        assertTrue(agent is PluginManifestParseResult.Success)
        assertEquals("agent", (agent as PluginManifestParseResult.Success).manifest.storageScope)
    }

    @Test
    fun `manifest over 256KB is rejected before parsing`() {
        val bytes = ByteArray(PluginManifestParser.MAX_MANIFEST_BYTES + 1) { 'a'.code.toByte() }
        assertEquals(
            PluginManifestParser.CODE_TOO_LARGE,
            failure(parser.parse(bytes)).code,
        )
    }

    @Test
    fun `unknown fields are ignored`() {
        val result = parser.parse(manifestJson())
        assertTrue(result is PluginManifestParseResult.Success)
    }

}
