package io.qwenpaw.node.data.languagepack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PackValidatorTest {

    @Test
    fun `tag 规则接受标准写法并拒绝异常输入`() {
        assertTrue(PackValidator.isValidTag("ja"))
        assertTrue(PackValidator.isValidTag("pt-BR"))
        assertTrue(PackValidator.isValidTag("zh-Hans-CN"))
        assertFalse(PackValidator.isValidTag("ja_JP"))
        assertFalse(PackValidator.isValidTag("J"))
        assertFalse(PackValidator.isValidTag("ja/../etc"))
        assertFalse(PackValidator.isValidTag(""))
    }

    @Test
    fun `内置标签不允许被语言包占用`() {
        assertTrue(PackValidator.isBuiltInTag("zh-CN"))
        assertTrue(PackValidator.isBuiltInTag("zh-cn"))
        assertTrue(PackValidator.isBuiltInTag("en"))
        assertFalse(PackValidator.isBuiltInTag("ja"))
    }

    @Test
    fun `占位符签名忽略字面百分号并保留位置`() {
        assertEquals(listOf("1:b", "2:s"), PackValidator.placeholderSignature("%2\$s 与 %1\$b"))
        assertEquals(emptyList<String>(), PackValidator.placeholderSignature("完成度 100%%"))
        assertEquals(listOf("0:s"), PackValidator.placeholderSignature("值：%s"))
    }

    @Test
    fun `占位符数量不一致视为不匹配`() {
        val base = "已归档 %1\$d 个对话，共 %2\$d 条"
        // 位置占位符按序号取参，重排顺序不影响语义。
        assertFalse(PackValidator.placeholderMismatch(base, "Archived %2\$d items, %1\$d chats"))
        assertFalse(PackValidator.placeholderMismatch(base, "Archived %1\$d chats, %2\$d items"))
        assertTrue(PackValidator.placeholderMismatch(base, "Archived chats"))
        assertTrue(PackValidator.placeholderMismatch("取消", "Cancel %1\$s"))
    }

    @Test
    fun `字面百分号不要求译文保留`() {
        assertFalse(PackValidator.placeholderMismatch("折扣 50%%", "50% off"))
    }
}
