package io.qwenpaw.node.ui.settings

import io.qwenpaw.node.data.CredentialMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InstanceFormStateTest {

    @Test
    fun `token mode prefers typed token`() {
        assertEquals(
            "new-token",
            formActiveToken(CredentialMode.TOKEN, " new-token ", "saved-token"),
        )
    }

    @Test
    fun `token mode falls back to saved token when blank`() {
        assertEquals("saved-token", formActiveToken(CredentialMode.TOKEN, "  ", "saved-token"))
        assertNull(formActiveToken(CredentialMode.TOKEN, "", null))
    }

    @Test
    fun `password mode never reuses saved token`() {
        // 否则编辑页「读取列表」会拿旧 token 顶替用户刚输入的账号密码。
        assertNull(formActiveToken(CredentialMode.PASSWORD, "", "saved-token"))
        assertNull(formActiveToken(CredentialMode.PASSWORD, "typed", "saved-token"))
    }
}
