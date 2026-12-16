package io.qwenpaw.node.notify

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.i18n.Texts

/** 隧道运行期间在长按应用图标菜单里提供「断开隧道」快捷方式。 */
object TunnelShortcut {

    private const val SHORTCUT_ID = "disconnect_ssh_tunnel"

    fun sync(context: Context, active: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return
        if (!active) {
            runCatching { manager.removeDynamicShortcuts(listOf(SHORTCUT_ID)) }
            return
        }
        val label = Texts.get(R.string.tunnel_action_stop)
        val intent = Intent(context, TunnelShortcutActivity::class.java)
            .setAction(TunnelShortcutActivity.ACTION_DISCONNECT)
        val shortcut = ShortcutInfo.Builder(context, SHORTCUT_ID)
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
            .setIntent(intent)
            .build()
        runCatching { manager.setDynamicShortcuts(listOf(shortcut)) }
    }
}
