package io.qwenpaw.node.ui.common

/**
 * 持有页面级协程作用域的组件。
 *
 * [close] 只在所属页面或宿主最终销毁时调用，取消全部任务且不再重建作用域；
 * 换实例或换智能体时的屏幕内重置仍走各自的 `clear()`。
 */
interface ScopedComponent {
    fun close()
}
