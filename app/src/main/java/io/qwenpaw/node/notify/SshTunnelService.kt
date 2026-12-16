package io.qwenpaw.node.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import io.qwenpaw.node.MainActivity
import io.qwenpaw.node.QwenPawApp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.terminal.SshTunnelState
import io.qwenpaw.node.ui.i18n.Texts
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
                TunnelShortcut.sync(
                    this@SshTunnelService,
                    active = state is SshTunnelState.Starting ||
                        state is SshTunnelState.Running,
                )
            }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        (application as? QwenPawApp)?.tunnelGateway?.stop()
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        scope.cancel()
        releaseWakeLock()
        TunnelShortcut.sync(this, false)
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
                        io.qwenpaw.node.data.terminal.formatTunnelEndpoint(state),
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
        internal const val ACTION_STOP = "io.qwenpaw.node.action.STOP_SSH_TUNNEL"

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

    private const val IDLE_CHANNEL_ID = "qwenpaw_ssh_tunnel_idle"
    private const val IDLE_NOTIFICATION_ID = 1005
    private const val REQUEST_IDLE_OPEN = 33
    private const val REQUEST_IDLE_STOP = 34

    fun showIdleReminder(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    IDLE_CHANNEL_ID,
                    Texts.get(R.string.channel_tunnel_idle_name),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = Texts.get(R.string.channel_tunnel_idle_desc)
                },
            )
        }
        val open = PendingIntent.getActivity(
            context,
            REQUEST_IDLE_OPEN,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            context,
            REQUEST_IDLE_STOP,
            Intent(context, SshTunnelService::class.java).setAction(SshTunnelService.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val publicVersion = NotificationCompat.Builder(context, IDLE_CHANNEL_ID)
            .setContentTitle(Texts.get(R.string.tunnel_idle_public))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        val notification = NotificationCompat.Builder(context, IDLE_CHANNEL_ID)
            .setContentTitle(Texts.get(R.string.tunnel_idle_title))
            .setContentText(Texts.get(R.string.tunnel_idle_text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(Texts.get(R.string.tunnel_idle_text)))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(open)
            .addAction(
                R.mipmap.ic_launcher,
                Texts.get(R.string.tunnel_action_stop),
                stop,
            )
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setPublicVersion(publicVersion)
            .build()
        runCatching { manager.notify(IDLE_NOTIFICATION_ID, notification) }
    }

    fun cancelIdleReminder(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { manager.cancel(IDLE_NOTIFICATION_ID) }
    }
}