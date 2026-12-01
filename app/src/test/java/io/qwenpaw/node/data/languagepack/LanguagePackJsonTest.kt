package io.qwenpaw.node.data.languagepack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguagePackJsonTest {

    private fun bytes(text: String) = text.toByteArray(Charsets.UTF_8)

    @Test
    fun `解析完整包并忽略未知字段`() {
        val pack = LanguagePackJson.parse(
            bytes(
                """
                {
                  "format": 1,
                  "tag": "ja",
                  "nativeName": "日本語",
                  "version": "2",
                  "translator": "someone",
                  "futureField": true,
                  "strings": { "action_cancel": "キャンセル" },
                  "plurals": { "home_count": { "other": "%1${'$'}d 件" } }
                }
                """.trimIndent(),
            ),
        )
        assertNotNull(pack)
        assertEquals("ja", pack!!.tag)
        assertEquals("キャンセル", pack.strings["action_cancel"])
        assertEquals("%1${'$'}d 件", pack.plurals["home_count"]?.get("other"))
    }

    @Test
    fun `坏 JSON 返回 null 而不是抛异常`() {
        assertNull(LanguagePackJson.parse(bytes("{not json")))
        assertNull(LanguagePackJson.parse(bytes("[]")))
    }

    @Test
    fun `索引解析保留下载所需字段`() {
        val index = LanguagePackJson.parseIndex(
            """
            {
              "format": 1,
              "packs": [
                {
                  "tag": "ja",
                  "nativeName": "日本語",
                  "version": "1",
                  "file": "ja.json",
                  "sha256": "abc",
                  "sizeBytes": 12345,
                  "minAppVersionCode": 30
                }
              ]
            }
            """.trimIndent(),
        )
        assertNotNull(index)
        val entry = index!!.packs.single()
        assertEquals("ja.json", entry.file)
        assertEquals(12345L, entry.sizeBytes)
        assertEquals(30, entry.minAppVersionCode)
    }

    @Test
    fun `空包也能解析但词条为空`() {
        val pack = LanguagePackJson.parse(bytes("""{"format":1,"tag":"en"}"""))
        assertNotNull(pack)
        assertTrue(pack!!.strings.isEmpty())
        assertTrue(pack.plurals.isEmpty())
    }
}
