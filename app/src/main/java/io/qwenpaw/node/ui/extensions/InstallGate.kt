package io.qwenpaw.node.ui.extensions

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 应用与插件安装共用的非阻塞租约。
 *
 * Web 控制台同一时间只允许一个安装任务；两个页签各有一套状态机，
 * 因此安装许可必须放在两者之外，由 [ExtensionsViewModel] 注入同一实例。
 */
class InstallGate {
    class Lease internal constructor(val label: String)

    private val _lease = MutableStateFlow<Lease?>(null)
    val lease: StateFlow<Lease?> = _lease.asStateFlow()

    /** 已有安装时返回 null，调用方立即返回，不排队等待。 */
    fun tryAcquire(label: String): Lease? {
        val candidate = Lease(label)
        while (true) {
            val current = _lease.value
            if (current != null) return null
            if (_lease.compareAndSet(current, candidate)) return candidate
        }
    }

    /** 按对象身份释放，旧协程的 finally 不会释放同名的新安装。 */
    fun release(lease: Lease?) {
        if (lease != null) _lease.compareAndSet(lease, null)
    }

    /** 换实例或销毁时强制打开，兜底异常路径留下的租约。 */
    fun reset() {
        _lease.value = null
    }
}
