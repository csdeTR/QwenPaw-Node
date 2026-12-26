package io.qwenpaw.node.ui.extensions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 三个页签的类型标签各有一套映射，这里逐套断言，防止后续被“统一”成一张表。 */
class PluginTagMappingTest {

    @Test
    fun `installed plugin types keep their own colors`() {
        assertEquals(PluginTagTone.BLUE, installedPluginTypeTone("tool"))
        assertEquals(PluginTagTone.PURPLE, installedPluginTypeTone("provider"))
        assertEquals(PluginTagTone.ORANGE, installedPluginTypeTone("hook"))
        assertEquals(PluginTagTone.CYAN, installedPluginTypeTone("command"))
        assertEquals(PluginTagTone.GREEN, installedPluginTypeTone("frontend"))
        assertEquals(PluginTagTone.GEEKBLUE, installedPluginTypeTone("app"))
        assertEquals(PluginTagTone.NEUTRAL, installedPluginTypeTone("channel"))
        assertEquals(PluginTagTone.PURPLE, installedPluginTypeTone("memory"))
        assertEquals(PluginTagTone.NEUTRAL, installedPluginTypeTone("hub"))
        assertEquals(PluginTagTone.NEUTRAL, installedPluginTypeTone("general"))
    }

    @Test
    fun `installed plugin type is case and space tolerant`() {
        assertEquals(PluginTagTone.BLUE, installedPluginTypeTone(" Tool "))
        assertEquals(PluginTagTone.GEEKBLUE, installedPluginTypeTone("APP"))
    }

    @Test
    fun `unknown installed type falls back to neutral`() {
        assertEquals(PluginTagTone.NEUTRAL, installedPluginTypeTone("something-new"))
        assertEquals(PluginTagTone.NEUTRAL, installedPluginTypeTone(""))
    }

    @Test
    fun `official kind only distinguishes bundle`() {
        assertEquals(PluginTagTone.PURPLE, officialPluginKindTone("bundle"))
        assertEquals(PluginTagTone.PURPLE, officialPluginKindTone("Bundle"))
        assertEquals(PluginTagTone.BLUE, officialPluginKindTone("tool"))
        assertEquals(PluginTagTone.BLUE, officialPluginKindTone("apps"))
        assertEquals(PluginTagTone.BLUE, officialPluginKindTone("channel"))
        assertEquals(PluginTagTone.BLUE, officialPluginKindTone(""))
    }

    @Test
    fun `market category is always blue`() {
        assertEquals(PluginTagTone.BLUE, marketPluginCategoryTone())
    }

    @Test
    fun `three tabs do not share one mapping`() {
        // bundle 在官方页是紫色，到了已安装页没有对应类型，只能退回中性色。
        assertEquals(PluginTagTone.PURPLE, officialPluginKindTone("bundle"))
        assertEquals(PluginTagTone.NEUTRAL, installedPluginTypeTone("bundle"))
        assertEquals(PluginTagTone.BLUE, marketPluginCategoryTone())

        // app 在已安装页是 geekblue，官方页只有 blue，市场页恒 blue。
        assertEquals(PluginTagTone.GEEKBLUE, installedPluginTypeTone("app"))
        assertEquals(PluginTagTone.BLUE, officialPluginKindTone("app"))
        assertEquals(PluginTagTone.BLUE, marketPluginCategoryTone())

        // 未知取值：已安装页中性、官方页蓝、市场页蓝。
        assertEquals(PluginTagTone.NEUTRAL, installedPluginTypeTone("unknown"))
        assertEquals(PluginTagTone.BLUE, officialPluginKindTone("unknown"))
        assertEquals(PluginTagTone.BLUE, marketPluginCategoryTone())
    }

    @Test
    fun `compat tone follows server major version`() {
        assertEquals(PluginTagTone.ORANGE, pluginCompatTone(listOf("1.x"), "2.3.1"))
        assertEquals(PluginTagTone.GREEN, pluginCompatTone(listOf("2.x"), "2.3.1"))
        assertEquals(PluginTagTone.GREEN, pluginCompatTone(listOf("1.x", "2.x"), "2.3.1"))
    }

    @Test
    fun `compat tone hides without labels`() {
        assertNull(pluginCompatTone(emptyList(), "2.3.1"))
        assertNull(pluginCompatTone(listOf("", "  "), "2.3.1"))
    }

    @Test
    fun `compat tone treats missing version as compatible`() {
        assertEquals(PluginTagTone.GREEN, pluginCompatTone(listOf("1.x"), null))
        assertEquals(PluginTagTone.GREEN, pluginCompatTone(listOf("1.x"), ""))
    }

    @Test
    fun `compat tone trims labels before matching`() {
        assertEquals(PluginTagTone.GREEN, pluginCompatTone(listOf(" 2.x "), "v2.3.1"))
    }
}
