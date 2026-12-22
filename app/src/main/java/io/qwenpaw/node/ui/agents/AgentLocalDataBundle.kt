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
)

data class AgentLocalDataFiles(
    val avatar: ByteArray? = null,
    val lightBackground: ByteArray? = null,
    val darkBackground: ByteArray? = null,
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
        }
        return out.toByteArray()
    }

    fun decode(bytes: ByteArray): AgentLocalDataBundle? = runCatching {
        if (bytes.size > BUNDLE_MAX_BYTES) return@runCatching null
        var manifest: AgentLocalDataManifest? = null
        var avatar: ByteArray? = null
        var light: ByteArray? = null
        var dark: ByteArray? = null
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
                }
                zip.closeEntry()
            }
        }
        val parsed = manifest ?: return@runCatching null
        if (parsed.version != 1) return@runCatching null
        AgentLocalDataBundle(
            manifest = parsed,
            files = AgentLocalDataFiles(avatar, light, dark),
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

fun AgentPresentationStore.exportBundle(instanceId: String, agentId: String): ByteArray {
    val presentation = get(instanceId, agentId)
    val files = AgentLocalDataFiles(
        avatar = presentation.avatarFile?.let { file(it)?.readBytes() },
        lightBackground = presentation.lightBackgroundFile?.let { file(it)?.readBytes() },
        darkBackground = presentation.darkBackgroundFile?.let { file(it)?.readBytes() },
    )
    val manifest = AgentLocalDataManifest(
        version = 1,
        agentId = agentId,
        opacity = presentation.opacity,
        blurDp = presentation.blurDp,
        lightBackgroundFrame = presentation.lightBackgroundFrame,
        darkBackgroundFrame = presentation.darkBackgroundFrame,
        enterChatId = presentation.enterChatId,
        enterNewChat = presentation.enterNewChat,
    )
    return AgentLocalDataCodec.encode(AgentLocalDataBundle(manifest, files))
}

fun AgentPresentationStore.importBundle(instanceId: String, agentId: String, bytes: ByteArray): Boolean {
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
    return true
}

fun AgentPresentationStore.hasLocalBackground(instanceId: String, agentId: String): Boolean =
    backgroundSelection(instanceId, agentId, false) != null ||
        backgroundSelection(instanceId, agentId, true) != null
