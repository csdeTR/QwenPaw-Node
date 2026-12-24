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
 */
class ExtensionsViewModel(
    api: QwenPawApi,
    connection: () -> Connection?,
) : ScopedComponent {
    val market = MarketViewModel(api, connection)
    val apps = AppCenterViewModel(api, connection)

    fun clear() {
        market.clear()
        apps.clear()
    }

    override fun close() {
        market.close()
        apps.close()
    }
}
