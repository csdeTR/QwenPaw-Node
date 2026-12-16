package io.qwenpaw.node.ui.diagnostics

import android.content.Context
import io.qwenpaw.node.R
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.data.terminal.SshTunnelState
import io.qwenpaw.node.data.terminal.formatTunnelEndpoint

/** 当前正在运行的那条隧道条目；网关同一时刻只保活一条。 */
internal fun runningTunnelEntry(
    instanceId: String,
    entries: List<AddressEntry>,
    runningUrl: (String, String) -> String?,
): AddressEntry? = entries.firstOrNull { entry ->
    entry.type == AddressType.SSH &&
        runningUrl(instanceId, entry.ensureId().id) != null
}

/**
 * 诊断结束后对隧道网关的处理。
 *
 * 原隧道与被测条目不同时一律恢复：无论测试成功与否，`ensureStarted` 都会先
 * 停掉旧会话，原隧道都已经不在了。恢复是 best-effort，失败由下次连接自愈。
 */
internal enum class TunnelRestore {
    /** 什么都不做：被测条目本来就是当前隧道。 */
    NONE,
    /** 测试前没有隧道在跑：收掉测试隧道。 */
    STOP_TESTED,
    /** 恢复测试前运行的那条隧道。 */
    RESTORE_PREVIOUS,
}

internal fun tunnelRestoreDecision(
    previousId: String?,
    testedId: String,
): TunnelRestore = when {
    previousId == null -> TunnelRestore.STOP_TESTED
    previousId == testedId -> TunnelRestore.NONE
    else -> TunnelRestore.RESTORE_PREVIOUS
}

/**
 * 诊断动作结束后把隧道恢复到测试前的状态。
 *
 * 是 best-effort：恢复失败只返回 false，由界面提示，下一次连接会重新拉起。
 */
internal suspend fun restoreTunnelAfterTest(
    instanceId: String,
    tested: AddressEntry,
    previous: AddressEntry?,
    ensureStarted: suspend (String, AddressEntry) -> String?,
    stop: () -> Unit,
): Boolean {
    return when (tunnelRestoreDecision(previous?.ensureId()?.id, tested.ensureId().id)) {
        TunnelRestore.NONE -> true
        TunnelRestore.STOP_TESTED -> {
            stop()
            true
        }
        TunnelRestore.RESTORE_PREVIOUS -> {
            val target = previous ?: return true
            ensureStarted(instanceId, target.ensureId()) != null
        }
    }
}

/** 把网关状态翻成给用户看的一句话。 */
internal fun tunnelStateText(context: Context, state: SshTunnelState): String = when (state) {
    SshTunnelState.Disabled -> context.getString(R.string.tunnel_status_disabled)
    SshTunnelState.Starting -> context.getString(R.string.tunnel_status_starting)
    is SshTunnelState.Running -> context.getString(
        R.string.tunnel_status_running,
        formatTunnelEndpoint(state),
    )
    is SshTunnelState.Failed -> context.getString(R.string.tunnel_status_failed, state.reason)
    is SshTunnelState.NeedHostKey -> context.getString(R.string.tunnel_status_need_hostkey)
    SshTunnelState.NeedCredential -> context.getString(R.string.tunnel_status_need_credential)
    SshTunnelState.NeedSecurityConfirm -> context.getString(R.string.tunnel_status_need_confirm)
}
