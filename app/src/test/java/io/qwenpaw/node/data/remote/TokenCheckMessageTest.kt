package io.qwenpaw.node.data.remote

import io.qwenpaw.node.R
import io.qwenpaw.node.TestTexts
import io.qwenpaw.node.data.TokenCheck
import io.qwenpaw.node.ui.i18n.Texts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class TokenCheckMessageTest {

    @Before
    fun setUp() {
        TestTexts.install()
    }

    @Test
    fun `valid and auth disabled can continue`() {
        assertNull(ErrorText.tokenCheckMessage(TokenCheck.Valid(null)))
        assertNull(ErrorText.tokenCheckMessage(TokenCheck.AuthDisabled))
    }

    @Test
    fun `invalid keeps the reason`() {
        assertEquals("具体原因", ErrorText.tokenCheckMessage(TokenCheck.Invalid("具体原因")))
    }

    @Test
    fun `proxy required asks for basic credentials`() {
        assertEquals(
            Texts.get(R.string.connect_proxy_protected),
            ErrorText.tokenCheckMessage(TokenCheck.ProxyAuthRequired),
        )
    }
}
