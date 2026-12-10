package io.qwenpaw.node.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import io.qwenpaw.node.MainActivity
import io.qwenpaw.node.QwenPawApp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.terminal.SshTunnelState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * SSH 隧道的前台服务。
 *
 * 只负责保活与通知，不持有 JSch 会话；会话仍在应用的 AddressTunnelGateway。通知随状态变化，
 * 动作为「断开」，点开回到首页。
 */
class SshTunnelService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.channel_tunnel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = getString(R.string.channel_tunnel_desc)
                    setShowBadge(false)
                },
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            (application as? QwenPawApp)?.tunnelGateway?.stop()
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, buildNotification(SshTunnelState.Starting))
        acquireWakeLock()
        scope.launch {
            (application as? QwenPawApp)?.tunnelGateway?.state?.collectLatest { state ->
                startForeground(NOTIFICATION_ID, buildNotification(state))
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = power.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "qwenpaw:ssh-tunnel",
        ).apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    private fun buildNotification(state: SshTunnelState) = NotificationCompat.Builder(this, CHANNEL_ID)
        .setContentTitle(getString(R.string.tunnel_notification_title))
        .setContentText(
            when (state) {
                is SshTunnelState.Running ->
                    getString(
                        R.string.tunnel_notification_running,
                        state.localPort,
                        state.remoteHost,
                        state.remotePort,
                    )
                is SshTunnelState.Failed -> getString(R.string.tunnel_notification_failed)
                else -> getString(R.string.tunnel_notification_starting)
            },
        )
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentIntent(openIntent())
        .addAction(R.mipmap.ic_launcher, getString(R.string.tunnel_stop_action), stopIntent())
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setShowWhen(false)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .build()

    private fun openIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            this,
            REQUEST_OPEN,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun stopIntent(): PendingIntent {
        val intent = Intent(this, SshTunnelService::class.java).setAction(ACTION_STOP)
        return PendingIntent.getService(
            this,
            REQUEST_STOP,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    companion object {
        private const val CHANNEL_ID = "qwenpaw_ssh_tunnel"
        private const val NOTIFICATION_ID = 1004
        private const val REQUEST_OPEN = 31
        private const val REQUEST_STOP = 32
        private const val ACTION_START = "io.qwenpaw.node.action.SSH_TUNNEL"
        private const val ACTION_STOP = "io.qwenpaw.node.action.STOP_SSH_TUNNEL"

        fun intent(context: Context): Intent =
            Intent(context, SshTunnelService::class.java).setAction(ACTION_START)
    }
}

/** 隧道的启动与停止；服务只在前台，调用方负责只在启用期间调用。 */
object SshTunnelNotifier {
    fun start(context: Context) {
        // 系统可能在应用处于后台时禁止再次启动前台服务；失败不致命，
        // 会话仍在应用进程内，回前台后状态照常可见。
        runCatching {
            androidx.core.content.ContextCompat.startForegroundService(
                context,
                SshTunnelService.intent(context),
            )
        }
    }

    fun stop(context: Context) {
        runCatching { context.stopService(Intent(context, SshTunnelService::class.java)) }
    }
}