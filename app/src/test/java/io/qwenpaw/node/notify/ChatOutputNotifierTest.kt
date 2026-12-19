package io.qwenpaw.node.notify

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import io.qwenpaw.node.ui.i18n.AppLocale
import io.qwenpaw.node.ui.i18n.Texts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ChatOutputNotifierTest {

    private lateinit var context: Context
    private lateinit var manager: NotificationManager

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        AppLocale.write(AppLocale.prefs(context), AppLocale.DEFAULT_TAG)
        Texts.install(context)
        manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    private fun titleOf(notification: Notification): String =
        notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString()

    @Test
    fun `running and done titles use the quoted conversation name`() {
        ChatOutputNotifier.notifyRunning(context, "chat-1", "项目讨论")
        ChatOutputNotifier.notifyDone(context, "chat-1", "项目讨论")

        val done = shadowOf(manager).getNotification(doneId("chat-1"))
        assertNotNull(done)
        assertEquals("对话「项目讨论」已完成", titleOf(done!!))
        assertEquals("点击查看对话", done.extras.getCharSequence(Notification.EXTRA_TEXT).toString())

        ChatOutputNotifier.notifyRunning(context, "chat-2", "测试对话")
        val running = shadowOf(manager).getNotification(ChatOutputNotifier.notificationId("chat-2"))
        assertNotNull(running)
        assertEquals("对话「测试对话」正在回复", titleOf(running!!))
    }

    @Test
    fun `done channel is high importance with a fresh id`() {
        ChatOutputNotifier.notifyDone(context, "chat-1", "项目")
        val channel = manager.getNotificationChannel("qwenpaw_chat_monitor_done_v2")
        assertNotNull(channel)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, channel.importance)
        val done = shadowOf(manager).getNotification(doneId("chat-1"))
        assertNotNull(done)
        assertEquals(Notification.PRIORITY_HIGH, done!!.priority)
        assertTrue(done.flags and Notification.FLAG_AUTO_CANCEL != 0)
    }

    @Test
    fun `notifyDone removes running notification before posting a fresh done notification`() {
        ChatOutputNotifier.notifyRunning(context, "chat-1", "项目")
        assertNotNull(shadowOf(manager).getNotification(ChatOutputNotifier.notificationId("chat-1")))

        ChatOutputNotifier.notifyDone(context, "chat-1", "项目")
        assertNull(shadowOf(manager).getNotification(ChatOutputNotifier.notificationId("chat-1")))
        assertNotNull(shadowOf(manager).getNotification(doneId("chat-1")))

        ChatOutputNotifier.notifyDone(context, "chat-1", "项目")
        assertNotNull(shadowOf(manager).getNotification(doneId("chat-1")))
    }

    @Test
    fun `multiple conversations keep independent running and done ids`() {
        ChatOutputNotifier.notifyRunning(context, "chat-1", "一")
        ChatOutputNotifier.notifyRunning(context, "chat-2", "二")
        ChatOutputNotifier.notifyDone(context, "chat-1", "一")

        assertNull(shadowOf(manager).getNotification(ChatOutputNotifier.notificationId("chat-1")))
        assertNotNull(shadowOf(manager).getNotification(doneId("chat-1")))
        assertNotNull(shadowOf(manager).getNotification(ChatOutputNotifier.notificationId("chat-2")))

        ChatOutputNotifier.cancel(context, "chat-1")
        assertNull(shadowOf(manager).getNotification(doneId("chat-1")))
        assertNotNull(shadowOf(manager).getNotification(ChatOutputNotifier.notificationId("chat-2")))
    }

    private fun doneId(chatId: String): Int =
        ChatOutputNotifier.notificationId(chatId) + 0x0100_0000
}
