package io.qwenpaw.node.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** 本地草稿。每个 (实例, 会话) 一条，用于断网或退出后恢复输入。 */
@Entity(tableName = "drafts")
data class DraftEntity(
    @PrimaryKey val key: String,
    val instanceId: String,
    val chatId: String,
    val text: String,
    val updatedAt: Long,
)

/**
 * 本地缓存的消息，用于离线查看历史。
 *
 * 主键必须包含 `instanceId` 与 `chatId`：本地回显 id（如 `local-user-1`）按会话各自
 * 从 0 开始计数，不同会话会重名；不同实例的会话 id 也可能相同。
 */
@Entity(
    tableName = "cached_messages",
    primaryKeys = ["instanceId", "chatId", "id"],
)
data class CachedMessageEntity(
    val id: String,
    val chatId: String,
    val instanceId: String,
    val role: String,
    val kind: String,
    val text: String,
    val payload: String?,
    val createdAt: Long,
    val position: Int,
)

/**
 * 等待网络恢复后确认发送的纯文本消息。
 *
 * `chatId` 为空串表示尚未创建会话的新对话；附件不进入离线队列。
 */
@Entity(
    tableName = "pending_sends",
    primaryKeys = ["instanceId", "agentId", "chatId"],
)
data class PendingSendEntity(
    val instanceId: String,
    val agentId: String,
    val chatId: String,
    val text: String,
    val createdAt: Long,
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM drafts WHERE chatId = :chatId AND instanceId = :instanceId LIMIT 1")
    suspend fun draft(instanceId: String, chatId: String): DraftEntity?

    @Query("SELECT * FROM drafts WHERE instanceId = :instanceId ORDER BY updatedAt DESC")
    fun drafts(instanceId: String): Flow<List<DraftEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDraft(draft: DraftEntity)

    @Query("DELETE FROM drafts WHERE chatId = :chatId AND instanceId = :instanceId")
    suspend fun deleteDraft(instanceId: String, chatId: String)

    @Query("SELECT * FROM cached_messages WHERE instanceId = :instanceId AND chatId = :chatId ORDER BY position ASC")
    fun messages(instanceId: String, chatId: String): Flow<List<CachedMessageEntity>>

    @Query("SELECT * FROM cached_messages WHERE instanceId = :instanceId AND chatId = :chatId ORDER BY position ASC")
    suspend fun messagesOnce(instanceId: String, chatId: String): List<CachedMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveMessages(messages: List<CachedMessageEntity>)

    /**
     * 用这一份消息整体替换某个实例下某个对话的缓存。
     *
     * [saveMessages] 只能按主键覆盖：同一条消息在本地与历史里 id 可能不同，
     * 直接追加会让退出重进后的列表出现重复气泡。
     */
    @Transaction
    suspend fun replaceMessages(instanceId: String, chatId: String, messages: List<CachedMessageEntity>) {
        clearMessages(instanceId, chatId)
        saveMessages(messages)
    }

    @Query("DELETE FROM cached_messages WHERE instanceId = :instanceId AND chatId = :chatId")
    suspend fun clearMessages(instanceId: String, chatId: String)

    @Query("DELETE FROM drafts WHERE instanceId = :instanceId")
    suspend fun clearDraftsForInstance(instanceId: String)

    @Query("DELETE FROM cached_messages WHERE instanceId = :instanceId")
    suspend fun clearMessagesForInstance(instanceId: String)

    @Query(
        "SELECT * FROM pending_sends WHERE instanceId = :instanceId AND agentId = :agentId " +
            "AND chatId = :chatId LIMIT 1",
    )
    suspend fun pendingSend(instanceId: String, agentId: String, chatId: String): PendingSendEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun savePendingSend(pending: PendingSendEntity)

    @Query(
        "DELETE FROM pending_sends WHERE instanceId = :instanceId AND agentId = :agentId " +
            "AND chatId = :chatId",
    )
    suspend fun deletePendingSend(instanceId: String, agentId: String, chatId: String)

    @Query("DELETE FROM pending_sends WHERE instanceId = :instanceId")
    suspend fun clearPendingSendsForInstance(instanceId: String)

    /** 删除实例时清理该实例的全部本地草稿、消息缓存与待发记录，不触碰其它实例。 */
    @Transaction
    suspend fun deleteInstanceData(instanceId: String) {
        clearDraftsForInstance(instanceId)
        clearMessagesForInstance(instanceId)
        clearPendingSendsForInstance(instanceId)
    }
}

@Database(
    entities = [DraftEntity::class, CachedMessageEntity::class, PendingSendEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao

    companion object {
        /**
         * v1 → v2：`cached_messages` 主键由 `id` 改为 `(instanceId, chatId, id)`。
         *
         * SQLite 不能直接改主键，按「建新表 → 复制 → 删旧表 → 改名」在事务内完成；
         * `drafts` 表不动。旧行的 `instanceId` 原样保留（为空的行不会命中查询）。
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cached_messages_new` (" +
                        "`instanceId` TEXT NOT NULL, " +
                        "`chatId` TEXT NOT NULL, " +
                        "`id` TEXT NOT NULL, " +
                        "`role` TEXT NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`text` TEXT NOT NULL, " +
                        "`payload` TEXT, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`position` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`instanceId`, `chatId`, `id`))",
                )
                db.execSQL(
                    "INSERT OR REPLACE INTO `cached_messages_new` " +
                        "(`instanceId`, `chatId`, `id`, `role`, `kind`, `text`, `payload`, `createdAt`, `position`) " +
                        "SELECT `instanceId`, `chatId`, `id`, `role`, `kind`, `text`, `payload`, `createdAt`, `position` " +
                        "FROM `cached_messages`",
                )
                db.execSQL("DROP TABLE `cached_messages`")
                db.execSQL("ALTER TABLE `cached_messages_new` RENAME TO `cached_messages`")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pending_sends` (" +
                        "`instanceId` TEXT NOT NULL, " +
                        "`agentId` TEXT NOT NULL, " +
                        "`chatId` TEXT NOT NULL, " +
                        "`text` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`instanceId`, `agentId`, `chatId`))",
                )
            }
        }

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "qwenpaw-node.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
