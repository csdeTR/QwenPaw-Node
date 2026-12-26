package io.qwenpaw.node.ui.extensions

import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.ui.apps.AppCenterViewModel
import io.qwenpaw.node.ui.common.ScopedComponent
import io.qwenpaw.node.ui.market.MarketViewModel

/**
 * 「扩展」页的唯一状态入口。
 *
 * 应用与市场各自保留独立的状态机（两者加载与错误互相隔离），但由这个对象统一持有，
 * 保证整应用只有一个扩展页实例，切换实例时也只需清空一次。
 * 安装许可也放在这里：应用与插件共享同一个 [InstallGate]，任一安装进行中，
 * 两个页签的安装入口一起置灰，与 Web 控制台一致。
 */
class ExtensionsViewModel(
    api: QwenPawApi,
    connection: () -> Connection?,
) : ScopedComponent {
    val installGate = InstallGate()
    val market = MarketViewModel(api, connection, installGate = installGate)
    val apps = AppCenterViewModel(api, connection, installGate = installGate)

    fun clear() {
        market.clear()
        apps.clear()
        installGate.reset()
    }

    override fun close() {
        market.close()
        apps.close()
        installGate.reset()
    }
}
