package io.qwenpaw.node.data.remote

import io.qwenpaw.node.R
import io.qwenpaw.node.TestTexts
import io.qwenpaw.node.ui.i18n.Texts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test

/**
 * 令牌尝试失败的文案。
 *
 * 令牌模式下 401 不是「登录状态过期」：用户可能从未登录过，
 * 应提示重新生成令牌，而不是引导他去「重新登录」。
 */
class ErrorTextTokenAttemptTest {

    @Before
    fun setUp() {
        TestTexts.install()
    }

    private val tokenInvalid: String get() = Texts.get(R.string.drest_bad_token)

    @Test
    fun `token 401 maps to regenerate token`() {
        assertEquals(
            tokenInvalid,
            ErrorText.ofTokenAttempt(
                ApiException(401, "Invalid or expired token", tokenSent = true),
            ),
        )
        assertEquals(
            tokenInvalid,
            ErrorText.ofTokenAttempt(
                ApiException(401, "Not authenticated", tokenSent = true),
            ),
        )
    }

    @Test
    fun `proxy basic 401 keeps proxy hint`() {
        val failure = ApiException(
            401,
            "unauthorized",
            wwwAuthenticate = "Basic realm=\"restricted\"",
            tokenSent = true,
        )
        assertEquals(ErrorText.of(failure), ErrorText.ofTokenAttempt(failure))
        assertNotEquals(tokenInvalid, ErrorText.ofTokenAttempt(failure))
    }

    @Test
    fun `trusted address 401 keeps bridge hint`() {
        val failure = ApiException(401, "trusted_address_required", tokenSent = true)
        assertEquals(ErrorText.of(failure), ErrorText.ofTokenAttempt(failure))
    }

    @Test
    fun `password mode wording is unchanged`() {
        // 账号密码模式仍要说「登录已失效」，不能跟着令牌模式一起改。
        assertEquals(
            "登录已失效，请重新登录",
            ErrorText.of(ApiException(401, "Invalid or expired token", tokenSent = true)),
        )
        assertEquals(
            "用户名或密码不正确",
            ErrorText.of(ApiException(401, "Invalid username or password")),
        )
    }

    @Test
    fun `network failure is not reported as token problem`() {
        val failure = java.io.IOException("connection reset")
        assertEquals(ErrorText.of(failure), ErrorText.ofTokenAttempt(failure))
        assertNotEquals(tokenInvalid, ErrorText.ofTokenAttempt(failure))
    }
}
