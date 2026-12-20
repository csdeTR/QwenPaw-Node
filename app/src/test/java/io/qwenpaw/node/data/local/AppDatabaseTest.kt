package io.qwenpaw.node.data.local

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** 本地草稿与消息缓存的实例/会话隔离及 v1→v2 迁移。 */
@RunWith(RobolectricTestRunner::class)
class AppDatabaseTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: ChatDao

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        dao = db.chatDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun msg(
        instanceId: String,
        chatId: String,
        id: String,
        text: String,
        position: Int = 0,
    ) = CachedMessageEntity(
        id = id,
        chatId = chatId,
        instanceId = instanceId,
        role = "USER",
        kind = "TEXT",
        text = text,
        payload = null,
        createdAt = 1L,
        position = position,
    )

    @Test
    fun `same local id in different chats of one instance does not collide`() = runBlocking {
        dao.replaceMessages("i1", "chat-a", listOf(msg("i1", "chat-a", "local-user-1", "A")))
        dao.replaceMessages("i1", "chat-b", listOf(msg("i1", "chat-b", "local-user-1", "B")))

        assertEquals(listOf("A"), dao.messagesOnce("i1", "chat-a").map { it.text })
        assertEquals(listOf("B"), dao.messagesOnce("i1", "chat-b").map { it.text })

        // 替换 chat-b 不应影响 chat-a
        dao.replaceMessages("i1", "chat-b", listOf(msg("i1", "chat-b", "local-user-1", "B2")))
        assertEquals(listOf("A"), dao.messagesOnce("i1", "chat-a").map { it.text })
        assertEquals(listOf("B2"), dao.messagesOnce("i1", "chat-b").map { it.text })
    }

    @Test
    fun `same chat id in different instances is isolated`() = runBlocking {
        dao.replaceMessages("i1", "shared", listOf(msg("i1", "shared", "local-user-1", "one")))
        dao.replaceMessages("i2", "shared", listOf(msg("i2", "shared", "local-user-1", "two")))

        assertEquals(listOf("one"), dao.messagesOnce("i1", "shared").map { it.text })
        assertEquals(listOf("two"), dao.messagesOnce("i2", "shared").map { it.text })

        dao.clearMessages("i1", "shared")
        assertTrue(dao.messagesOnce("i1", "shared").isEmpty())
        assertEquals(listOf("two"), dao.messagesOnce("i2", "shared").map { it.text })
    }

    @Test
    fun `delete instance data only clears drafts and cache of that instance`() = runBlocking {
        dao.saveDraft(DraftEntity("i1:c1", "i1", "c1", "draft1", 1L))
        dao.saveDraft(DraftEntity("i2:c1", "i2", "c1", "draft2", 1L))
        dao.replaceMessages("i1", "c1", listOf(msg("i1", "c1", "m1", "one")))
        dao.replaceMessages("i2", "c1", listOf(msg("i2", "c1", "m1", "two")))

        dao.deleteInstanceData("i1")

        assertNull(dao.draft("i1", "c1"))
        assertTrue(dao.messagesOnce("i1", "c1").isEmpty())
        assertEquals("draft2", dao.draft("i2", "c1")?.text)
        assertEquals(listOf("two"), dao.messagesOnce("i2", "c1").map { it.text })
    }

    @Test
    fun `pending send round trip is isolated and cleared with instance`() = runBlocking {
        val pending = PendingSendEntity("i1", "agent-a", "chat-1", "稍后发送", 123L)
        dao.savePendingSend(pending)
        dao.savePendingSend(PendingSendEntity("i1", "agent-a", "", "新对话待发", 456L))
        dao.savePendingSend(PendingSendEntity("i2", "agent-a", "chat-1", "另一实例", 789L))

        assertEquals(pending, dao.pendingSend("i1", "agent-a", "chat-1"))
        assertEquals("新对话待发", dao.pendingSend("i1", "agent-a", "")?.text)
        assertNull(dao.pendingSend("i1", "agent-b", "chat-1"))

        dao.deletePendingSend("i1", "agent-a", "chat-1")
        assertNull(dao.pendingSend("i1", "agent-a", "chat-1"))
        assertEquals("另一实例", dao.pendingSend("i2", "agent-a", "chat-1")?.text)

        dao.deleteInstanceData("i1")
        assertNull(dao.pendingSend("i1", "agent-a", ""))
        assertEquals("另一实例", dao.pendingSend("i2", "agent-a", "chat-1")?.text)
    }

    @Test
    fun `migration 1 to 2 preserves drafts and copies cached messages`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val name = "migration-test.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()

        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            old.execSQL(
                "CREATE TABLE IF NOT EXISTS `drafts` (`key` TEXT NOT NULL, `instanceId` TEXT NOT NULL, " +
                    "`chatId` TEXT NOT NULL, `text` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`key`))",
            )
            old.execSQL(
                "CREATE TABLE IF NOT EXISTS `cached_messages` (`id` TEXT NOT NULL, `chatId` TEXT NOT NULL, " +
                    "`instanceId` TEXT NOT NULL, `role` TEXT NOT NULL, `kind` TEXT NOT NULL, `text` TEXT NOT NULL, " +
                    "`payload` TEXT, `createdAt` INTEGER NOT NULL, `position` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            old.execSQL(
                "INSERT INTO drafts (`key`,`instanceId`,`chatId`,`text`,`updatedAt`) VALUES ('i1:c1','i1','c1','留草稿',7)",
            )
            old.execSQL(
                "INSERT INTO cached_messages (`id`,`chatId`,`instanceId`,`role`,`kind`,`text`,`payload`,`createdAt`,`position`) " +
                    "VALUES ('local-user-1','c1','i1','USER','TEXT','旧消息',NULL,1,0)",
            )
            old.version = 1
        }

        val migrated = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            assertEquals("留草稿", migrated.chatDao().draft("i1", "c1")?.text)
            val cached = migrated.chatDao().messagesOnce("i1", "c1")
            assertEquals(listOf("旧消息"), cached.map { it.text })
            assertEquals("local-user-1", cached.single().id)
        } finally {
            migrated.close()
            context.deleteDatabase(name)
        }
    }
}
