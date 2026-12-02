package io.qwenpaw.node.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import io.qwenpaw.node.MainActivity
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.i18n.Texts

/**
 * 本地通知。
 *
 * QwenPaw 没有推送通道，也没有常驻长连接的保活机制，所以这里只做
 * 「本进程已经拿到结果」的提醒：调用方需要自己判断 App 是否在前台，
 * 前台时不打扰。注意 App 进程被系统杀掉后不会再有提醒。
 */
object ChatNotifier {

    private const val DONE_CHANNEL_ID = "qwenpaw_chat_done"
    private const val DONE_NOTIFICATION_ID = 1002
    private const val APPROVAL_CHANNEL_ID = "qwenpaw_chat_approval"
    private const val APPROVAL_NOTIFICATION_ID = 1003
    private const val INBOX_CHANNEL_ID = "qwenpaw_inbox"
    private const val INBOX_NOTIFICATION_ID = 1004

    /** 提示「回复已完成」。点击通知回到对话列表。 */
    fun notifyDone(context: Context, title: String, text: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // 已存在的渠道也会更新名称与描述：切换应用语言后渠道名要跟着变，
            // 只在 getNotificationChannel == null 时创建会留下旧语言的名称。
            manager.createNotificationChannel(
                NotificationChannel(
                    DONE_CHANNEL_ID,
                    Texts.get(R.string.channel_done_name),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = Texts.get(R.string.channel_done_desc)
                    // 锁屏上不展示助手回复正文，只留通用说明。
                    lockscreenVisibility = Notification.VISIBILITY_SECRET
                },
            )
        }
        val open = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val publicVersion = NotificationCompat.Builder(context, DONE_CHANNEL_ID)
            .setContentTitle(Texts.get(R.string.channel_done_name))
            .setContentText(Texts.get(R.string.notification_reply_done_public))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        val notification = NotificationCompat.Builder(context, DONE_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setPublicVersion(publicVersion)
            .build()
        runCatching { manager.notify(DONE_NOTIFICATION_ID, notification) }
    }

    /** 提示有新的待审批请求。 */
    fun notifyApproval(context: Context, count: Int) {
        notifyCount(
            context = context,
            channelId = APPROVAL_CHANNEL_ID,
            channelNameRes = R.string.channel_approval_name,
            channelDescRes = R.string.channel_approval_desc,
            notificationId = APPROVAL_NOTIFICATION_ID,
            titleRes = R.string.channel_approval_name,
            countRes = R.plurals.notification_approval_count,
            count = count,
            publicRes = R.string.notification_approval_public,
        )
    }

    /** 提示后台消息带来新的未读。 */
    fun notifyInbox(context: Context, count: Int) {
        notifyCount(
            context = context,
            channelId = INBOX_CHANNEL_ID,
            channelNameRes = R.string.channel_inbox_name,
            channelDescRes = R.string.channel_inbox_desc,
            notificationId = INBOX_NOTIFICATION_ID,
            titleRes = R.string.channel_inbox_name,
            countRes = R.plurals.notification_inbox_count,
            count = count,
            publicRes = R.string.notification_inbox_public,
        )
    }

    private fun notifyCount(
        context: Context,
        channelId: String,
        channelNameRes: Int,
        channelDescRes: Int,
        notificationId: Int,
        titleRes: Int,
        countRes: Int,
        count: Int,
        publicRes: Int,
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // 渠道名随应用语言刷新：只创建一次会让切语言后的通知仍显示旧文案。
            manager.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    Texts.get(channelNameRes),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = Texts.get(channelDescRes)
                    lockscreenVisibility = Notification.VISIBILITY_SECRET
                },
            )
        }
        val open = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val publicVersion = NotificationCompat.Builder(context, channelId)
            .setContentTitle(Texts.get(titleRes))
            .setContentText(Texts.get(publicRes))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        val notification = NotificationCompat.Builder(context, channelId)
            .setContentTitle(Texts.get(titleRes))
            .setContentText(Texts.quantity(countRes, count, count))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setPublicVersion(publicVersion)
            .build()
        runCatching { manager.notify(notificationId, notification) }
    }
}