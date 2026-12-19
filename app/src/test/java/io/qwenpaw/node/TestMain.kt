package io.qwenpaw.node

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.TimeoutCancellationException
import org.junit.Assert.fail
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * 统一安装与复位 Main 调度器。
 *
 * 用例的 `@After` 先关闭组件，再把需要等 resetMain 之后执行的清理（如
 * MockWebServer.shutdown）登记到 [onReset]；规则在复位 Main 后依次执行，
 * 保证顺序固定为「先 close 组件，再 resetMain，再关 MockWebServer」。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    private val dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
) : TestWatcher() {
    private val afterReset = mutableListOf<() -> Unit>()

    fun onReset(action: () -> Unit) {
        afterReset += action
    }

    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
        val actions = afterReset.toList()
        afterReset.clear()
        actions.forEach { runCatching { it() } }
    }
}

/** 有界等待异步条件；超时给出台词方便定位，不无限自旋。 */
fun awaitCondition(
    timeoutMs: Long = 5_000,
    message: String = "condition not met in time",
    condition: () -> Boolean,
) {
    try {
        runBlocking {
            withTimeout(timeoutMs) {
                while (!condition()) delay(5)
            }
        }
    } catch (_: TimeoutCancellationException) {
        fail(message)
    }
}
