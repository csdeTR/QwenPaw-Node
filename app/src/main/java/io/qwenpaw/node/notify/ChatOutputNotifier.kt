package io.qwenpaw.node.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import io.qwenpaw.node.MainActivity
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.i18n.Texts
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** 对话输出监控的通知、停止动作与点击打开请求。 */
object ChatOutputNotifier {

    private const val RUNNING_CHANNEL_ID = "qwenpaw_chat_monitor"
    private const val DONE_CHANNEL_ID = "qwenpaw_chat_monitor_done_v2"
    private const val LEGACY_DONE_CHANNEL_ID = "qwenpaw_chat_monitor_done"
    private const val REQUEST_OPEN = 41
    private const val REQUEST_STOP = 42

    const val ACTION_STOP_CHAT = "io.qwenpaw.node.action.STOP_CHAT_MONITOR"
    const val EXTRA_CHAT_ID = "chat_id"

    private val _openRequests = MutableSharedFlow<String>(replay = 1)
    val openRequests: SharedFlow<String> = _openRequests.asSharedFlow()

    fun notificationId(chatId: String): Int =
        NotificationIds.CHAT_MONITOR_BASE + (chatId.hashCode() and 0x00FF_FFFF)

    private fun doneNotificationId(chatId: String): Int =
        notificationId(chatId) + NotificationIds.CHAT_MONITOR_DONE_OFFSET

    fun requestOpen(chatId: String) {
        _openRequests.tryEmit(chatId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun consumeOpen() {
        _openRequests.resetReplayCache()
    }

    fun runningNotification(context: Context, chatId: String, name: String): Notification {
        ensureRunningChannel(context)
        val title = if (name.isBlank()) {
            Texts.get(R.string.chat_monitor_running_generic)
        } else {
            Texts.get(R.string.chat_monitor_running_title, name)
        }
        val publicVersion = NotificationCompat.Builder(context, RUNNING_CHANNEL_ID)
            .setContentTitle(Texts.get(R.string.chat_monitor_public_running))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        return NotificationCompat.Builder(context, RUNNING_CHANNEL_ID)
            .setContentTitle(title)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(openIntent(context, chatId))
            .addAction(
                R.mipmap.ic_launcher,
                Texts.get(R.string.chat_monitor_stop_action),
                stopIntent(context, chatId),
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setPublicVersion(publicVersion)
            .build()
    }

    fun notifyRunning(context: Context, chatId: String, name: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching {
            manager.cancel(doneNotificationId(chatId))
            manager.notify(notificationId(chatId), runningNotification(context, chatId, name))
        }
    }

    fun notifyDone(context: Context, chatId: String, name: String) {
        ensureDoneChannel(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val id = notificationId(chatId)
        val title = if (name.isBlank()) {
            Texts.get(R.string.chat_monitor_done_generic)
        } else {
            Texts.get(R.string.chat_monitor_done_title, name)
        }
        val publicVersion = NotificationCompat.Builder(context, DONE_CHANNEL_ID)
            .setContentTitle(Texts.get(R.string.chat_monitor_public_done))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        val notification = NotificationCompat.Builder(context, DONE_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(Texts.get(R.string.chat_monitor_done_text))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(openIntent(context, chatId))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .build()
        runCatching {
            manager.cancel(id)
            manager.cancel(doneNotificationId(chatId))
            manager.notify(doneNotificationId(chatId), notification)
        }
    }

    fun cancel(context: Context, chatId: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching {
            manager.cancel(notificationId(chatId))
            manager.cancel(doneNotificationId(chatId))
        }
    }

    private fun ensureRunningChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                RUNNING_CHANNEL_ID,
                Texts.get(R.string.channel_chat_monitor_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = Texts.get(R.string.channel_chat_monitor_desc)
                setShowBadge(false)
            },
        )
    }

    private fun ensureDoneChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.deleteNotificationChannel(LEGACY_DONE_CHANNEL_ID)
        manager.createNotificationChannel(
            NotificationChannel(
                DONE_CHANNEL_ID,
                Texts.get(R.string.channel_chat_monitor_done_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = Texts.get(R.string.channel_chat_monitor_done_desc)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
        )
    }

    private fun chatUri(chatId: String): Uri =
        Uri.Builder()
            .scheme("qwenpaw")
            .authority("chat-monitor")
            .appendPath(chatId)
            .build()

    private fun openIntent(context: Context, chatId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(MainActivity.ACTION_OPEN_CHAT)
            .setData(chatUri(chatId))
            .putExtra(MainActivity.EXTRA_CHAT_ID, chatId)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            REQUEST_OPEN,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun stopIntent(context: Context, chatId: String): PendingIntent {
        val intent = Intent(context, ChatMonitorService::class.java)
            .setAction(ACTION_STOP_CHAT)
            .setData(chatUri(chatId))
            .putExtra(EXTRA_CHAT_ID, chatId)
        return PendingIntent.getService(
            context,
            REQUEST_STOP,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
