package io.qwenpaw.node.notify

import android.app.Activity
import android.os.Bundle
import io.qwenpaw.node.QwenPawApp

/** 长按应用图标「断开隧道」快捷方式的透明桥接页。 */
class TunnelShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        (application as? QwenPawApp)?.tunnelGateway?.stop()
        finish()
    }

    companion object {
        const val ACTION_DISCONNECT = "io.qwenpaw.node.action.DISCONNECT_TUNNEL_SHORTCUT"
    }
}
