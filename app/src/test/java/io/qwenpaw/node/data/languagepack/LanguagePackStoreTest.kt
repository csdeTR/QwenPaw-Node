package io.qwenpaw.node.data.languagepack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class LanguagePackStoreTest {

    private fun store() = LanguagePackStore.of(RuntimeEnvironment.getApplication())

    private fun packJson(tag: String, strings: Map<String, String>): ByteArray {
        val body = strings.entries.joinToString(",") { (k, v) ->
            "\"$k\":\"${v.replace("\"", "\\\"")}\""
        }
        return """
            {"format":1,"tag":"$tag","nativeName":"Test","version":"1","strings":{$body}}
        """.trimIndent().toByteArray()
    }

    @Test
    fun `内置英语包存在且可解析`() {
        val store = store()
        assertTrue(store.isBundled("en"))
        assertNotNull(store.load("en"))
    }

    @Test
    fun `导入后可以读取与删除`() {
        val store = store()
        val bytes = packJson("ja", mapOf("action_cancel" to "キャンセル"))
        assertNull(store.install(bytes))
        assertTrue(store.has("ja"))
        assertEquals("キャンセル", store.load("ja")?.strings?.get("action_cancel"))
        assertTrue("ja" in store.installedTags())
        assertTrue(store.delete("ja"))
        assertFalse(store.has("ja"))
    }

    @Test
    fun `内置标签与占用标签被拒绝`() {
        val store = store()
        val conflict = store.install(packJson("en", mapOf("action_cancel" to "Cancel")))
        assertEquals(InstallError.TAG_CONFLICT, conflict?.error)
        val zh = store.install(packJson("zh-CN", mapOf("action_cancel" to "取消")))
        assertEquals(InstallError.TAG_CONFLICT, zh?.error)
    }

    @Test
    fun `非法标签与坏 JSON 被拒绝`() {
        val store = store()
        assertEquals(InstallError.TAG, store.install(packJson("ja_JP", mapOf()))?.error)
        assertEquals(InstallError.FORMAT, store.install("{oops".toByteArray())?.error)
    }

    @Test
    fun `占位符与简体中文不一致被拒绝`() {
        val store = store()
        val failure = store.install(packJson("ko", mapOf("action_cancel" to "Cancel %1\$s")))
        assertEquals(InstallError.PLACEHOLDER, failure?.error)
        assertEquals("action_cancel", failure?.detail)
    }

    @Test
    fun `未知键保留但计入过时键而不阻止导入`() {
        val store = store()
        val bytes = packJson(
            "nl",
            mapOf(
                "action_cancel" to "Annuleren",
                "removed_in_this_version" to "Weg",
            ),
        )
        assertNull(store.install(bytes))
        assertEquals("Annuleren", store.load("nl")?.strings?.get("action_cancel"))
        store.delete("nl")
    }

    @Test
    fun `内置包不可删除`() {
        val store = store()
        assertFalse(store.delete("en"))
        assertTrue(store.isBundled("en"))
    }

    @Test
    fun `超过体积上限的输入被拒绝`() {
        val store = store()
        val huge = ByteArray((PackValidator.MAX_BYTES + 1).toInt())
        assertEquals(InstallError.TOO_LARGE, store.install(huge)?.error)
    }
}
