package io.qwenpaw.node.ui.agents

import io.qwenpaw.node.avatar.AgentBackgroundFrame
import io.qwenpaw.node.data.remote.BUNDLE_ENTRY_MAX_BYTES
import io.qwenpaw.node.data.remote.BUNDLE_MAX_BYTES
import io.qwenpaw.node.data.remote.BUNDLE_MAX_ENTRIES
import io.qwenpaw.node.data.remote.CappedByteArrayOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class AgentLocalDataManifest(
    val version: Int = 1,
    /** 导出时的来源智能体 id，仅用于说明；导入仍写入当前智能体。 */
    val agentId: String = "",
    val opacity: Float = 1f,
    val blurDp: Float = 0f,
    val lightBackgroundFrame: AgentBackgroundFrame? = null,
    val darkBackgroundFrame: AgentBackgroundFrame? = null,
    val enterChatId: String? = null,
    val enterNewChat: Boolean = false,
    /** v2：随智能体一起导出的插件本地数据 id。 */
    val pluginData: List<String> = emptyList(),
)

data class AgentLocalDataFiles(
    val avatar: ByteArray? = null,
    val lightBackground: ByteArray? = null,
    val darkBackground: ByteArray? = null,
    /** 插件 id 到 `PluginDataStore.exportJson` 文本的映射。 */
    val pluginData: Map<String, ByteArray> = emptyMap(),
)

data class AgentLocalDataBundle(
    val manifest: AgentLocalDataManifest,
    val files: AgentLocalDataFiles,
)

object AgentLocalDataCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private const val MANIFEST_ENTRY = "agent-local-data.json"
    private const val AVATAR_ENTRY = "avatar"
    private const val LIGHT_ENTRY = "light-background"
    private const val DARK_ENTRY = "dark-background"

    fun encode(bundle: AgentLocalDataBundle): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zip.write(json.encodeToString(AgentLocalDataManifest.serializer(), bundle.manifest).toByteArray())
            zip.closeEntry()
            bundle.files.avatar?.let { writeEntry(zip, AVATAR_ENTRY, it) }
            bundle.files.lightBackground?.let { writeEntry(zip, LIGHT_ENTRY, it) }
            bundle.files.darkBackground?.let { writeEntry(zip, DARK_ENTRY, it) }
            bundle.files.pluginData.forEach { (id, bytes) ->
                writeEntry(zip, "plugin-data/$id.json", bytes)
            }
        }
        return out.toByteArray()
    }

    fun decode(bytes: ByteArray): AgentLocalDataBundle? = runCatching {
        if (bytes.size > BUNDLE_MAX_BYTES) return@runCatching null
        var manifest: AgentLocalDataManifest? = null
        var avatar: ByteArray? = null
        var light: ByteArray? = null
        var dark: ByteArray? = null
        val pluginData = linkedMapOf<String, ByteArray>()
        var entries = 0
        var total = 0L
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (++entries > BUNDLE_MAX_ENTRIES) return@runCatching null
                val content = readEntry(zip) ?: return@runCatching null
                total += content.size
                if (total > BUNDLE_MAX_BYTES) return@runCatching null
                when (entry.name) {
                    MANIFEST_ENTRY -> manifest = json.decodeFromString(
                        AgentLocalDataManifest.serializer(),
                        content.toString(Charsets.UTF_8),
                    )
                    AVATAR_ENTRY -> avatar = content
                    LIGHT_ENTRY -> light = content
                    DARK_ENTRY -> dark = content
                    else -> if (entry.name.startsWith("plugin-data/") && entry.name.endsWith(".json")) {
                        val id = entry.name.removePrefix("plugin-data/").removeSuffix(".json")
                        if (io.qwenpaw.node.localplugin.model.isSafePluginId(id)) pluginData[id] = content
                    }
                }
                zip.closeEntry()
            }
        }
        val parsed = manifest ?: return@runCatching null
        if (parsed.version !in 1..2) return@runCatching null
        AgentLocalDataBundle(
            manifest = parsed,
            files = AgentLocalDataFiles(avatar, light, dark, pluginData),
        )
    }.getOrNull()

    /** 单条目上限；超过时返回 null，防止压缩炸弹把内存撑满。 */
    private fun readEntry(zip: ZipInputStream): ByteArray? = runCatching {
        val out = CappedByteArrayOutputStream(BUNDLE_ENTRY_MAX_BYTES)
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = zip.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
        }
        out.toByteArray()
    }.getOrNull()

    private fun writeEntry(zip: ZipOutputStream, name: String, bytes: ByteArray) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(bytes)
        zip.closeEntry()
    }
}

fun AgentPresentationStore.exportBundle(
    instanceId: String,
    agentId: String,
    pluginData: Map<String, ByteArray> = emptyMap(),
): ByteArray {
    val presentation = get(instanceId, agentId)
    val files = AgentLocalDataFiles(
        avatar = presentation.avatarFile?.let { file(it)?.readBytes() },
        lightBackground = presentation.lightBackgroundFile?.let { file(it)?.readBytes() },
        darkBackground = presentation.darkBackgroundFile?.let { file(it)?.readBytes() },
        pluginData = pluginData,
    )
    val manifest = AgentLocalDataManifest(
        version = 2,
        agentId = agentId,
        opacity = presentation.opacity,
        blurDp = presentation.blurDp,
        lightBackgroundFrame = presentation.lightBackgroundFrame,
        darkBackgroundFrame = presentation.darkBackgroundFrame,
        enterChatId = presentation.enterChatId,
        enterNewChat = presentation.enterNewChat,
        pluginData = pluginData.keys.toList(),
    )
    return AgentLocalDataCodec.encode(AgentLocalDataBundle(manifest, files))
}

fun AgentPresentationStore.importBundle(
    instanceId: String,
    agentId: String,
    bytes: ByteArray,
    pluginDataStore: io.qwenpaw.node.localplugin.store.PluginDataStore? = null,
): Boolean {
    val bundle = AgentLocalDataCodec.decode(bytes) ?: return false
    val manifest = bundle.manifest
    update(instanceId, agentId) {
        AgentPresentation(
            opacity = manifest.opacity,
            blurDp = manifest.blurDp,
            lightBackgroundFrame = manifest.lightBackgroundFrame,
            darkBackgroundFrame = manifest.darkBackgroundFrame,
            enterChatId = manifest.enterChatId,
            enterNewChat = manifest.enterNewChat,
        ).normalized()
    }
    bundle.files.avatar?.let {
        saveImage(instanceId, agentId, AgentPresentationStore.Kind.AVATAR, it)
    } ?: clearImage(instanceId, agentId, AgentPresentationStore.Kind.AVATAR)
    bundle.files.lightBackground?.let {
        saveImage(
            instanceId,
            agentId,
            AgentPresentationStore.Kind.LIGHT_BACKGROUND,
            it,
            manifest.lightBackgroundFrame,
        )
    } ?: clearImage(instanceId, agentId, AgentPresentationStore.Kind.LIGHT_BACKGROUND)
    bundle.files.darkBackground?.let {
        saveImage(
            instanceId,
            agentId,
            AgentPresentationStore.Kind.DARK_BACKGROUND,
            it,
            manifest.darkBackgroundFrame,
        )
    } ?: clearImage(instanceId, agentId, AgentPresentationStore.Kind.DARK_BACKGROUND)
    bundle.files.pluginData.forEach { (id, content) ->
        pluginDataStore?.importJson(id, content.toString(Charsets.UTF_8))
    }
    return true
}

fun AgentPresentationStore.hasLocalBackground(instanceId: String, agentId: String): Boolean =
    backgroundSelection(instanceId, agentId, false) != null ||
        backgroundSelection(instanceId, agentId, true) != null
