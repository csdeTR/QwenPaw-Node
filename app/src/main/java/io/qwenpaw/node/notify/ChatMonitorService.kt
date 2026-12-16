package io.qwenpaw.node.notify

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import io.qwenpaw.node.QwenPawApp

/**
 * 对话输出监控的前台服务。
 *
 * 只负责在后台保活与把当前监控对话挂成前台通知；轮询与状态归 [ChatOutputMonitor]。
 * 任务从最近任务划掉时停止监听并清理常驻通知。
 */
class ChatMonitorService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val monitor = (application as? QwenPawApp)?.chatOutputMonitor
        if (intent?.action == ChatOutputNotifier.ACTION_STOP_CHAT) {
            val chatId = intent.getStringExtra(ChatOutputNotifier.EXTRA_CHAT_ID)
            if (monitor == null || chatId.isNullOrBlank()) {
                stopSelf()
            } else {
                monitor.stopListening(chatId)
            }
            return START_NOT_STICKY
        }
        val primary = monitor?.activeChats?.value?.firstOrNull()
        if (monitor == null || primary == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(
            ChatOutputNotifier.notificationId(primary.chatId),
            ChatOutputNotifier.runningNotification(this, primary.chatId, primary.name),
        )
        acquireWakeLock()
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        (application as? QwenPawApp)?.chatOutputMonitor?.shutdown()
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = power.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "qwenpaw:chat-monitor",
        ).apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
    }

    companion object {
        private const val ACTION_START = "io.qwenpaw.node.action.CHAT_MONITOR"

        fun intent(context: Context): Intent =
            Intent(context, ChatMonitorService::class.java).setAction(ACTION_START)

        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(context, intent(context))
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, ChatMonitorService::class.java)) }
        }
    }
}
