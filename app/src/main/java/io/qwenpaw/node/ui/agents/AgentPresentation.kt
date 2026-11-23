package io.qwenpaw.node.ui.agents

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class AgentPresentation(
    /** 私有目录下的头像文件名；null 表示使用默认头像资源。 */
    val avatarFile: String? = null,
    /** 浅色与深色背景图片文件名；null 表示使用默认渐变。 */
    val lightBackgroundFile: String? = null,
    val darkBackgroundFile: String? = null,
    val brightness: Float = 1f,
    val blurDp: Float = 0f,
    /** 点第二次时进入的会话 id；与 enterNewChat 互斥。 */
    val enterChatId: String? = null,
    val enterNewChat: Boolean = false,
) {

    fun normalized(): AgentPresentation {
        val newChat = enterNewChat
        return copy(
            brightness = brightness.coerceIn(0.5f, 1.4f),
            blurDp = blurDp.coerceIn(0f, 10f),
            enterChatId = if (newChat) null else enterChatId,
            enterNewChat = newChat,
        )
    }

    fun chooseEnterChat(chatId: String?): AgentPresentation =
        copy(enterChatId = chatId, enterNewChat = chatId == null).normalized()

    fun chooseNewChat(): AgentPresentation =
        copy(enterChatId = null, enterNewChat = true).normalized()
}

@Serializable
private data class AgentPresentationMap(
    val items: Map<String, AgentPresentation> = emptyMap(),
)

object AgentPresentationCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(all: Map<String, AgentPresentation>): String =
        json.encodeToString(
            AgentPresentationMap.serializer(),
            AgentPresentationMap(all.mapValues { it.value.normalized() }),
        )

    fun decode(raw: String?): Map<String, AgentPresentation> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString(AgentPresentationMap.serializer(), raw)
        }.getOrDefault(AgentPresentationMap()).items.mapValues { it.value.normalized() }
    }
}

/**
 * 智能体展示资料的本地存储。
 *
 * 图片由调用方先压缩后写入；这里只负责私有目录文件与映射，不把图片塞进 SharedPreferences。
 */
class AgentPresentationStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("qwenpaw_ui", Context.MODE_PRIVATE)
    private val dir = File(appContext.filesDir, "agent_presentation").apply { mkdirs() }

    fun loadAll(): Map<String, AgentPresentation> =
        AgentPresentationCodec.decode(prefs.getString(KEY, null))

    fun get(agentId: String): AgentPresentation = loadAll()[agentId] ?: AgentPresentation()

    fun update(agentId: String, transform: (AgentPresentation) -> AgentPresentation) {
        val next = loadAll().toMutableMap()
        next[agentId] = transform(next[agentId] ?: AgentPresentation()).normalized()
        prefs.edit().putString(KEY, AgentPresentationCodec.encode(next)).apply()
    }

    /** 调用方负责压缩；空数据不覆盖旧图。 */
    fun saveImage(agentId: String, kind: Kind, bytes: ByteArray): AgentPresentation? {
        if (bytes.isEmpty()) return null
        val safeId = agentId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val name = "${safeId}_${kind.name.lowercase()}.jpg"
        val file = File(dir, name)
        runCatching { file.writeBytes(bytes) }.getOrNull() ?: return null
        update(agentId) { current ->
            when (kind) {
                Kind.AVATAR -> current.copy(avatarFile = name)
                Kind.LIGHT_BACKGROUND -> current.copy(lightBackgroundFile = name)
                Kind.DARK_BACKGROUND -> current.copy(darkBackgroundFile = name)
            }
        }
        return get(agentId)
    }

    fun clearImage(agentId: String, kind: Kind) {
        val current = get(agentId)
        val name = when (kind) {
            Kind.AVATAR -> current.avatarFile
            Kind.LIGHT_BACKGROUND -> current.lightBackgroundFile
            Kind.DARK_BACKGROUND -> current.darkBackgroundFile
        }
        if (name != null) File(dir, name).delete()
        update(agentId) { value ->
            when (kind) {
                Kind.AVATAR -> value.copy(avatarFile = null)
                Kind.LIGHT_BACKGROUND -> value.copy(lightBackgroundFile = null)
                Kind.DARK_BACKGROUND -> value.copy(darkBackgroundFile = null)
            }
        }
    }

    fun file(name: String?): File? {
        if (name.isNullOrBlank()) return null
        val file = File(dir, name)
        return file.takeIf { it.isFile }
    }

    fun avatar(agentId: String): File? = file(get(agentId).avatarFile)

    /** 深色主题优先深色图；缺失时回落到另一张，仍没有则返回 null。 */
    fun background(agentId: String, darkTheme: Boolean): File? {
        val value = get(agentId)
        val preferred = if (darkTheme) value.darkBackgroundFile else value.lightBackgroundFile
        val fallback = if (darkTheme) value.lightBackgroundFile else value.darkBackgroundFile
        return file(preferred) ?: file(fallback)
    }

    enum class Kind { AVATAR, LIGHT_BACKGROUND, DARK_BACKGROUND }

    private companion object {
        const val KEY = "agent_presentations_1_0"
    }
}
