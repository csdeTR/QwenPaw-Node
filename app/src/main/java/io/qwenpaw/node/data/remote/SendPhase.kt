package io.qwenpaw.node.data.remote

import okhttp3.Call
import okhttp3.EventListener
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** 一次发送失败发生在请求离开设备之前，还是之后无法确认。 */
enum class SendPhase {
    /** DNS、连接拒绝、连接超时等：请求还没写出，可以安全地待网络恢复后发送。 */
    NEVER_SENT,

    /** 已开始写请求或收到响应：服务端可能已收到，只能人工重试并先对账。 */
    AMBIGUOUS,
}

/** 携带阶段信息的网络异常；[phase] 只描述请求是否可能已离开设备。 */
class SendPhaseException(
    val phase: SendPhase,
    cause: IOException,
) : IOException(cause.message, cause)

/** 通过 OkHttp 回调记录请求是否真正开始写出。 */
internal class SendPhaseTracker : EventListener() {
    @Volatile
    private var started = false

    override fun requestHeadersStart(call: Call) {
        started = true
    }

    override fun requestBodyStart(call: Call) {
        started = true
    }

    override fun responseHeadersStart(call: Call) {
        started = true
    }

    fun phase(): SendPhase = if (started) SendPhase.AMBIGUOUS else SendPhase.NEVER_SENT
}

/**
 * 判定一次发送失败的阶段。
 *
 * 流式发送与建会话走 OkHttp EventListener 包装；其它路径按异常类型兜底：
 * UnknownHost/ConnectException/NoRouteToHost 以及带 `failed to connect` 的
 * connect timeout 都是请求未写出；其余 IO、超时、HTTP 错误与业务错误均按
 * 可能已送达处理，避免重复消息。
 */
fun classifySendFailure(e: Throwable): SendPhase {
    var current: Throwable? = e
    while (current != null) {
        if (current is SendPhaseException) return current.phase
        current = current.cause
    }
    if (e is ApiException) return SendPhase.AMBIGUOUS
    var cause: Throwable? = e
    while (cause != null) {
        when (cause) {
            is UnknownHostException,
            is ConnectException,
            is NoRouteToHostException,
            -> return SendPhase.NEVER_SENT

            is SocketTimeoutException -> {
                val message = cause.message.orEmpty()
                if (message.contains("failed to connect", ignoreCase = true) ||
                    message.contains("connect timed out", ignoreCase = true)
                ) {
                    return SendPhase.NEVER_SENT
                }
                return SendPhase.AMBIGUOUS
            }
        }
        cause = cause.cause
    }
    return SendPhase.AMBIGUOUS
}

/** 包装为带阶段的 IO 异常，保留原始 cause 供 ErrorText 映射文案。 */
internal fun IOException.withPhase(phase: SendPhase): SendPhaseException =
    SendPhaseException(phase, this)
