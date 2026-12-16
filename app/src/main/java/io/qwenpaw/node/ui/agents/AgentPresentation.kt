package io.qwenpaw.node.ui.agents

import android.content.Context
import io.qwenpaw.node.avatar.AgentBackgroundFrame
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    /** 背景图的归一化取景参数；旧记录缺字段时为 null，读取时回退中心。 */
    val lightBackgroundFrame: AgentBackgroundFrame? = null,
    val darkBackgroundFrame: AgentBackgroundFrame? = null,
    /** 背景图不透明度；0 表示完全不可见，1 表示不透明。 */
    val opacity: Float = 1f,
    val blurDp: Float = 0f,
    /** 是否在图片左侧叠加渐变遮罩以提高文字可读性。 */
    val backgroundScrim: Boolean = false,
    /** 点第二次时进入的会话 id；与 enterNewChat 互斥。 */
    val enterChatId: String? = null,
    val enterNewChat: Boolean = false,
) {

    fun normalized(): AgentPresentation {
        val newChat = enterNewChat
        return copy(
            lightBackgroundFrame = lightBackgroundFrame?.normalized(),
            darkBackgroundFrame = darkBackgroundFrame?.normalized(),
            opacity = opacity.coerceIn(0f, 1f),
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

/** 背景文件与取景参数取自同一张图，避免深浅色回退时 frame 跟错文件。 */
data class AgentBackgroundSelection(
    val file: File,
    val frame: AgentBackgroundFrame,
)

/**
 * 智能体展示资料的本地存储。
 *
 * 图片由调用方先压缩后写入；这里只负责私有目录文件与映射，不把图片塞进 SharedPreferences。
 */
class AgentPresentationStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("qwenpaw_ui", Context.MODE_PRIVATE)
    private val dir = File(appContext.filesDir, "agent_presentation").apply { mkdirs() }

    private val _version = MutableStateFlow(0L)

    /** 任何一次写入或删除都会 +1，界面据此重新读取文件与取景参数。 */
    val version: StateFlow<Long> = _version.asStateFlow()

    fun loadAll(): Map<String, AgentPresentation> =
        AgentPresentationCodec.decode(prefs.getString(KEY, null))

    fun get(agentId: String): AgentPresentation = loadAll()[agentId] ?: AgentPresentation()

    fun update(agentId: String, transform: (AgentPresentation) -> AgentPresentation) {
        val next = loadAll().toMutableMap()
        next[agentId] = transform(next[agentId] ?: AgentPresentation()).normalized()
        prefs.edit().putString(KEY, AgentPresentationCodec.encode(next)).apply()
        _version.value += 1
    }

    /** 调用方负责压缩；空数据不覆盖旧图。头像写 PNG，背景写 JPEG。 */
    fun saveImage(
        agentId: String,
        kind: Kind,
        bytes: ByteArray,
        frame: AgentBackgroundFrame? = null,
    ): AgentPresentation? {
        if (bytes.isEmpty()) return null
        val safeId = agentId.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val ext = if (kind == Kind.AVATAR) "png" else "jpg"
        val name = "${safeId}_${kind.name.lowercase()}_${System.currentTimeMillis()}_${System.nanoTime() % 1000}.$ext"
        val file = File(dir, name)
        runCatching { file.writeBytes(bytes) }.getOrNull() ?: return null
        val oldName = nameOf(get(agentId), kind)
        update(agentId) { current ->
            when (kind) {
                Kind.AVATAR -> current.copy(avatarFile = name)
                Kind.LIGHT_BACKGROUND -> current.copy(
                    lightBackgroundFile = name,
                    lightBackgroundFrame = (frame ?: AgentBackgroundFrame.DEFAULT).normalized(),
                )
                Kind.DARK_BACKGROUND -> current.copy(
                    darkBackgroundFile = name,
                    darkBackgroundFrame = (frame ?: AgentBackgroundFrame.DEFAULT).normalized(),
                )
            }
        }
        if (oldName != null && oldName != name) File(dir, oldName).delete()
        return get(agentId)
    }

    fun clearImage(agentId: String, kind: Kind) {
        val current = get(agentId)
        val name = nameOf(current, kind)
        if (name != null) File(dir, name).delete()
        update(agentId) { value ->
            when (kind) {
                Kind.AVATAR -> value.copy(avatarFile = null)
                Kind.LIGHT_BACKGROUND -> value.copy(
                    lightBackgroundFile = null,
                    lightBackgroundFrame = null,
                )
                Kind.DARK_BACKGROUND -> value.copy(
                    darkBackgroundFile = null,
                    darkBackgroundFrame = null,
                )
            }
        }
    }

    fun file(name: String?): File? {
        if (name.isNullOrBlank()) return null
        val file = File(dir, name)
        return file.takeIf { it.isFile }
    }

    fun avatar(agentId: String): File? = file(get(agentId).avatarFile)

    /** 深色主题优先深色图；缺失时回落到另一张，frame 与所选文件同源。 */
    fun backgroundSelection(agentId: String, darkTheme: Boolean): AgentBackgroundSelection? {
        val value = get(agentId)
        val preferredName = if (darkTheme) value.darkBackgroundFile else value.lightBackgroundFile
        val preferredFrame = if (darkTheme) value.darkBackgroundFrame else value.lightBackgroundFrame
        file(preferredName)?.let {
            return AgentBackgroundSelection(it, preferredFrame?.normalized() ?: AgentBackgroundFrame.DEFAULT)
        }
        val fallbackName = if (darkTheme) value.lightBackgroundFile else value.darkBackgroundFile
        val fallbackFrame = if (darkTheme) value.lightBackgroundFrame else value.darkBackgroundFrame
        return file(fallbackName)?.let {
            AgentBackgroundSelection(it, fallbackFrame?.normalized() ?: AgentBackgroundFrame.DEFAULT)
        }
    }

    fun background(agentId: String, darkTheme: Boolean): File? =
        backgroundSelection(agentId, darkTheme)?.file

    fun backgroundFrame(agentId: String, darkTheme: Boolean): AgentBackgroundFrame =
        backgroundSelection(agentId, darkTheme)?.frame ?: AgentBackgroundFrame.DEFAULT

    private fun nameOf(value: AgentPresentation, kind: Kind): String? = when (kind) {
        Kind.AVATAR -> value.avatarFile
        Kind.LIGHT_BACKGROUND -> value.lightBackgroundFile
        Kind.DARK_BACKGROUND -> value.darkBackgroundFile
    }

    enum class Kind { AVATAR, LIGHT_BACKGROUND, DARK_BACKGROUND }

    private companion object {
        const val KEY = "agent_presentations_1_0"
    }
}