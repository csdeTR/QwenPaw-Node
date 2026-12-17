package io.qwenpaw.node.data.remote

import io.qwenpaw.node.TestTexts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * 错误文案映射。
 *
 * 连接页与聊天页共用这一套：先前连接页直接显示 `e.message`，
 * 用户在界面上看到的是 `Failed to connect to /10.0.2.2:8099` 这样的英文异常。
 */
class ErrorTextTest {

    @Before
    fun setUp() {
        TestTexts.install()
    }

    @Test
    fun `503 mcp plugin unavailable maps to plugin guidance`() {
        val failure = ApiException(
            503,
            "MCP plugin is unavailable",
            detail = "MCP plugin is unavailable",
            errorCode = "mcp_plugin_unavailable",
        )
        assertEquals(
            io.qwenpaw.node.ui.i18n.Texts.get(io.qwenpaw.node.R.string.error_mcp_plugin_unavailable),
            ErrorText.of(failure),
        )
        assertTrue(isMcpPluginUnavailable(failure))
        assertFalse(isMcpPluginUnavailable(ApiException(503, "disabled")))
    }

    @Test
    fun `business errors win over network heuristics`() {
        // ApiException 继承自 IOException，若不先判会落进「网络中断」分支。
        // 401 的三种成因各有专属文案，见 ErrorTextAuthTest；这里的 detail 无法归类，
        // 按「未知 401」保留服务端原文。
        assertEquals("unauthorized", ErrorText.of(ApiException(401, "unauthorized", tokenSent = true)))
        assertEquals("对话不存在或已被删除", ErrorText.of(ApiException(404, "not found")))
        assertEquals(
            "请求冲突：conflict",
            ErrorText.of(ApiException(409, "conflict")),
        )
        assertEquals("Console 频道未启用，请在服务端开启", ErrorText.of(ApiException(503, "x")))
    }

    @Test
    fun `409 chat task keeps the chat wording`() {
        assertEquals(
            "该对话已有任务在运行，请先停止或等待完成",
            ErrorText.of(
                ApiException(
                    409,
                    "A task is already running for this chat. Wait for it to finish.",
                ),
            ),
        )
    }

    @Test
    fun `409 already loaded plugin is not reported as a chat task`() {
        assertEquals(
            "插件已安装，请先在插件管理中卸载再重装",
            ErrorText.of(
                ApiException(
                    409,
                    "Plugin 'qwenpaw-node-bridge' is already loaded. " +
                        "Uninstall it first before reinstalling.",
                ),
            ),
        )
    }

    @Test
    fun `channel runtime integration error has its own wording`() {
        assertEquals(
            "当前服务端没有集成频道运行时，官方频道插件无法安装；" +
                "请改用带频道运行时的 QwenPaw 桌面版，或安装不依赖频道运行时的插件",
            ErrorText.of(ApiException(400, "channel_runtime_not_integrated")),
        )
    }

    @Test
    fun `unknown status code keeps server detail`() {
        assertEquals("teapot", ErrorText.of(ApiException(418, "teapot")))
    }

    @Test
    fun `okhttp plain ioexception is translated`() {
        val text = ErrorText.of(IOException("Failed to connect to /10.0.2.2:8099"))
        assertEquals("无法连接服务器，请确认 QwenPaw 已启动且地址端口正确", text)
        assertFalse("不应把英文异常原样抛给用户", text.contains("Failed to connect"))
    }

    @Test
    fun `unknown host is more specific than connect failure`() {
        assertEquals(
            "找不到服务器，请检查地址与网络",
            ErrorText.of(UnknownHostException("paw.invalid")),
        )
    }

    @Test
    fun `wrapped causes are still recognized`() {
        val wrapped = IOException("wrapper", ConnectException("Connection refused"))
        assertEquals("无法连接服务器，请确认 QwenPaw 已启动且地址端口正确", ErrorText.of(wrapped))
    }

    @Test
    fun `timeout has its own wording`() {
        assertEquals("连接超时，请检查网络后重试", ErrorText.of(SocketTimeoutException()))
    }

    @Test
    fun `generic io failure mentions saved draft`() {
        val text = ErrorText.of(IOException("unexpected end of stream"))
        assertTrue(text.startsWith("网络中断"))
        assertTrue(text.contains("草稿已保存"))
    }

    @Test
    fun `never returns blank`() {
        assertEquals("未知错误", ErrorText.of(RuntimeException()))
    }

    /**
     * 登录接口的 404 不能复用「对话不存在或已被删除」。
     *
     * 真正的原因通常是地址写成了 http，被反代 301 到 https 后 POST 被改写成 GET。
     * 文案必须把用户指向地址，而不是对话数据。
     */
    @Test
    fun `login 404 points at the address instead of the chat`() {
        val e = ApiException(404, "Not Found", QwenPawApi.LOGIN_NOT_REACHED)
        val text = ErrorText.of(e)

        assertTrue(text.contains("https://"))
        assertFalse(text.contains("对话不存在"))
        assertEquals(text, ErrorText.ofWithHint(e, usedHttps = false))
    }

    @Test
    fun `hint suggests https only when the failed request used http`() {
        val e = ApiException(404, "Not Found")
        assertEquals(ErrorText.HTTPS_REQUIRED, ErrorText.hint(e, usedHttps = false))
        // 已经走 https 却拿到 4xx，说明问题不在协议上。
        assertNull(ErrorText.hint(e, usedHttps = true))
    }

    @Test
    fun `hint suggests http when https cannot connect`() {
        val e = IOException("Failed to connect to /10.0.2.2:8099")
        assertEquals(ErrorText.HTTP_ONLY, ErrorText.hint(e, usedHttps = true))
        assertNull(ErrorText.hint(e, usedHttps = false))
    }

    @Test
    fun `ofWithHint joins both lines`() {
        val text = ErrorText.ofWithHint(IOException("Connection refused"), usedHttps = true)
        assertTrue(text.contains("无法连接服务器"))
        assertTrue(text.contains(ErrorText.HTTP_ONLY))
    }
}