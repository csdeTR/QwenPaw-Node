package io.qwenpaw.node.ui.i18n

import android.content.res.Resources
import io.qwenpaw.node.data.languagepack.LanguagePackDto
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class PackResourcesTest {

    private fun app() = RuntimeEnvironment.getApplication()

    private fun pack(
        strings: Map<String, String>,
        plurals: Map<String, Map<String, String>> = emptyMap(),
    ) = LanguagePackDto(
        format = 1,
        tag = "en",
        nativeName = "English",
        version = "1",
        strings = strings,
        plurals = plurals,
    )

    private fun overlay(pack: LanguagePackDto): Resources {
        val app = app()
        val base = app.resources
        val config = AppLocale.localeConfig(base.configuration, Locale.ENGLISH)
        val inner = app.createConfigurationContext(config)
        return PackResources(
            inner.resources.assets,
            inner.resources.displayMetrics,
            inner.resources.configuration,
            pack,
        )
    }

    private fun id(name: String): Int {
        val app = app()
        val value = app.resources.getIdentifier(name, "string", app.packageName)
        check(value != 0) { "string $name not found" }
        return value
    }

    private fun pluralId(name: String): Int {
        val app = app()
        val value = app.resources.getIdentifier(name, "plurals", app.packageName)
        check(value != 0) { "plurals $name not found" }
        return value
    }

    @Test
    fun `包内词条命中并覆盖取文案`() {
        val resources = overlay(pack(mapOf("action_cancel" to "Cancel")))
        assertEquals("Cancel", resources.getString(id("action_cancel")))
        assertEquals("Cancel", resources.getText(id("action_cancel")).toString())
    }

    @Test
    fun `包未命中的键回退简体中文`() {
        val resources = overlay(pack(mapOf("action_cancel" to "Cancel")))
        val base = app().resources.getString(id("language_gate_continue"))
        assertEquals(base, resources.getString(id("language_gate_continue")))
    }

    @Test
    fun `带格式参数按包语言格式化`() {
        val resources = overlay(pack(mapOf("notify_done_title" to "Done %1\$s")))
        assertEquals("Done X", resources.getString(id("notify_done_title"), "X"))
    }

    @Test
    fun `复数按 CLDR 类别选择并支持格式化`() {
        val resources = overlay(
            pack(
                strings = emptyMap(),
                plurals = mapOf(
                    "chatlist_selected_count" to mapOf(
                        "one" to "%1\$d chat selected",
                        "other" to "%1\$d chats selected",
                    ),
                ),
            ),
        )
        assertEquals("1 chat selected", resources.getQuantityString(pluralId("chatlist_selected_count"), 1, 1))
        assertEquals("5 chats selected", resources.getQuantityString(pluralId("chatlist_selected_count"), 5, 5))
    }

    @Test
    fun `复数缺类别时回退到 other`() {
        val resources = overlay(
            pack(
                strings = emptyMap(),
                plurals = mapOf("chatlist_selected_count" to mapOf("other" to "%1\$d 件")),
            ),
        )
        assertEquals("3 件", resources.getQuantityString(pluralId("chatlist_selected_count"), 1, 3))
    }

    @Test
    fun `复数未命中回退简体中文资源`() {
        val resources = overlay(pack(strings = emptyMap()))
        val app = app()
        val expected = app.resources.getQuantityString(pluralId("chatlist_selected_count"), 2, 2)
        assertEquals(expected, resources.getQuantityString(pluralId("chatlist_selected_count"), 2, 2))
    }

    @Test
    fun `资源名解析忽略调试包名差异`() {
        // debug 变体的 applicationIdSuffix 不改变资源包名，getResourceName 前缀一致。
        val resources = overlay(pack(mapOf("action_cancel" to "Cancel")))
        assertEquals("Cancel", resources.getString(id("action_cancel")))
    }
}
