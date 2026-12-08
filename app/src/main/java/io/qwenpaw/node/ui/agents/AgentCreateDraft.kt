package io.qwenpaw.node.ui.agents

import io.qwenpaw.node.data.model.AgentCreateRequestDto
import io.qwenpaw.node.data.model.AgentMailConfigDto
import io.qwenpaw.node.data.model.AgentMailCredentialDto
import io.qwenpaw.node.data.model.AgentMailPushConfigDto
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/** 邮箱模式：不配、个人邮箱、专用邮箱。 */
enum class AgentMailMode { NONE, PERSONAL, DEDICATED }

/** 凭据输入框的语义；label/helper 与 16 位校验按域名切换。 */
enum class MailCredentialKind { AUTH_CODE, GMAIL_APP_PASSWORD, ALIYUN_PASSWORD }

fun mailCredentialKind(domain: String): MailCredentialKind = when (domain.trim()) {
    "gmail.com" -> MailCredentialKind.GMAIL_APP_PASSWORD
    "aliyun.com" -> MailCredentialKind.ALIYUN_PASSWORD
    else -> MailCredentialKind.AUTH_CODE
}

/** 初始技能来源：全部、仅内置、不选。 */
enum class InitialSkillChoice { ALL, BUILTIN, NONE }

/** 邮箱推送模式。legacy 值只在回显旧配置时出现，界面不主动提供。 */
enum class MailPushMode(val wire: String) {
    OFF("off"),
    RULES_ONLY("rules_only"),
    RULES_THEN_AGENT("rules_then_agent"),
    AGENT_ALL("agent_all");

    companion object {
        fun fromWire(value: String?): MailPushMode =
            entries.firstOrNull { it.wire == value } ?: OFF
    }
}

/** 已知域名；与企业服务商不能同用（qp-test 实测 400）。 */
val KnownMailDomains = listOf(
    "163.com",
    "126.com",
    "yeah.net",
    "qq.com",
    "foxmail.com",
    "sina.com",
    "sina.cn",
    "aliyun.com",
    "gmail.com",
)

/** 自定义域名时可选的邮件服务商。 */
val CustomMailProviders = listOf(
    "tencent_exmail",
    "aliyun_qiye",
    "netease_qiye",
)

/**
 * 新建智能体的表单草稿与校验。
 *
 * 规则来自 qp-test 2.3.0.post1 实测：
 * - id 只允许字母、数字、`-`、`_`，且不能以 `-`/`_` 开头结尾；重复 id 返回 400。
 * - 邮箱授权码必须正好 16 位；已知域名与自定义服务商不能同用。
 * - 第三方后端禁止携带 mail；空 skill_names 与省略等价。
 *
 * 纯数据与纯函数，放这里是为了 JVM 单测能覆盖全部组合。
 */
data class AgentCreateDraft(
    val backend: String = QWENPAW_BACKEND,
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val workspaceDir: String = "",
    val mailMode: AgentMailMode = AgentMailMode.NONE,
    val mailAccount: String = "",
    val mailDomain: String = "163.com",
    val mailProvider: String = "",
    val mailAuthCode: String = "",
    val mailPushMode: MailPushMode = MailPushMode.OFF,
    val mailAccessControl: Boolean = false,
    val mailPollSeconds: Int = 60,
    val initialSkills: InitialSkillChoice = InitialSkillChoice.NONE,
    val selectedSkills: Set<String> = emptySet(),
    val backendSettings: Map<String, String> = emptyMap(),
    val importAfterCreate: Boolean = false,
) {
    val isQwenPaw: Boolean get() = backend == QWENPAW_BACKEND

    val isThirdParty: Boolean get() = backend != QWENPAW_BACKEND

    val isCustomMailDomain: Boolean
        get() = mailDomain.trim().isNotBlank() && mailDomain.trim() !in KnownMailDomains

    val credentialKind: MailCredentialKind get() = mailCredentialKind(mailDomain)

    /** 名字必填；id 留空由服务端生成；第三方必须选定 provider。 */
    fun validate(keepExistingMailSecret: Boolean = false): AgentCreateValidation {
        val nameError = if (name.isBlank()) AgentNameError.MISSING else null
        val idError = validateAgentId(id)
        val backendError = if (isThirdParty && backend.isBlank()) {
            AgentBackendError.PROVIDER_MISSING
        } else {
            null
        }
        val mail = validateMail(keepExistingMailSecret)
        return AgentCreateValidation(
            nameError = nameError,
            idError = idError,
            backendError = backendError,
            mailError = mail,
            canSave = nameError == null && idError == null && backendError == null && mail == null,
        )
    }

    private fun validateMail(keepExistingMailSecret: Boolean = false): AgentMailError? {
        if (!isQwenPaw || mailMode == AgentMailMode.NONE) return null
        if (mailDomain.isBlank()) return AgentMailError.DOMAIN_MISSING
        if (mailDomain.trim() !in KnownMailDomains) return AgentMailError.DOMAIN_INVALID
        if (isCustomMailDomain && mailProvider !in CustomMailProviders) {
            return AgentMailError.PROVIDER_MISSING
        }
        val authCodeRequired = mailMode == AgentMailMode.PERSONAL && !keepExistingMailSecret
        if (mailMode == AgentMailMode.PERSONAL && mailAccount.isBlank()) {
            return AgentMailError.ACCOUNT_MISSING
        }
        if (authCodeRequired && mailAuthCode.isBlank()) {
            return AgentMailError.AUTH_CODE_MISSING
        }
        if (mailMode == AgentMailMode.DEDICATED && mailAuthCode.isNotBlank() &&
            mailAccount.isBlank()
        ) {
            return AgentMailError.ACCOUNT_MISSING
        }
        if (credentialKind != MailCredentialKind.ALIYUN_PASSWORD &&
            mailAuthCode.isNotBlank() && mailAuthCode.length != AUTH_CODE_LENGTH
        ) {
            return AgentMailError.AUTH_CODE_LENGTH
        }
        return null
    }

    /**
     * 生成请求载荷。
     *
     * 第三方后端不发 mail / skill_names；先经 [validate] 通过的草稿才能构造。
     */
    fun toRequestDto(
        allSkillNames: List<String> = emptyList(),
        builtinSkillNames: List<String> = emptyList(),
    ): AgentCreateRequestDto {
        val skillNames = if (!isQwenPaw) {
            null
        } else if (selectedSkills.isNotEmpty()) {
            // 手动勾选优先：三档按钮只是快捷选择，用户随后取消几项时以勾选为准。
            selectedSkills.toList().sorted()
        } else {
            when (initialSkills) {
                InitialSkillChoice.ALL -> allSkillNames
                InitialSkillChoice.BUILTIN -> builtinSkillNames
                InitialSkillChoice.NONE -> emptyList()
            }
        }
        return AgentCreateRequestDto(
            id = id.trim().ifBlank { null },
            name = name.trim(),
            description = description.trim().ifBlank { null },
            workspaceDir = workspaceDir.trim().ifBlank { null },
            skillNames = skillNames,
            mail = if (isQwenPaw) buildMail() else null,
            backend = if (isQwenPaw) QWENPAW_BACKEND else backend,
            backendSettings = if (isQwenPaw) null else backendSettings.filterValues { it.isNotBlank() }
                .ifEmpty { null },
        )
    }

    private fun buildMail(): AgentMailConfigDto? {
        if (mailMode == AgentMailMode.NONE) return null
        return AgentMailConfigDto(
            isNewAccount = mailMode == AgentMailMode.DEDICATED,
            credential = AgentMailCredentialDto(
                name = mailAccount.trim(),
                domain = mailDomain.trim(),
                authCode = mailAuthCode.trim(),
                // 已知域名必须留空交给服务端识别，填了企业服务商会被 400 拒绝。
                provider = if (isCustomMailDomain) mailProvider else "",
            ),
            push = AgentMailPushConfigDto(
                mode = mailPushMode.wire,
                pollIntervalSeconds = mailPollSeconds.coerceAtLeast(1),
                accessControlEnabled = mailAccessControl,
            ),
        )
    }

    companion object {
        const val QWENPAW_BACKEND = "qwenpaw"
        // 首尾必须是字母或数字；中间允许连字符与下划线，最长 64。
        const val ID_PATTERN = "^[A-Za-z0-9](?:[A-Za-z0-9_-]{0,62}[A-Za-z0-9])?$"
        const val ID_MIN = 2
        const val ID_MAX = 64
        const val AUTH_CODE_LENGTH = 16

        fun validateAgentId(raw: String): AgentIdError? {
            val id = raw.trim()
            if (id.isEmpty()) return null
            if (id == "default") return AgentIdError.RESERVED
            if (id.length < ID_MIN || id.length > ID_MAX) return AgentIdError.LENGTH
            if (!Regex(ID_PATTERN).matches(id)) return AgentIdError.CHARACTERS
            return null
        }
    }
}

/** 编辑保存时哪些块被用户改过；未改的块不写回，避免覆盖密钥与规则。 */
data class AgentEditTouched(
    val backend: Boolean = false,
    val mail: Boolean = false,
    val skills: Boolean = false,
)

internal fun mailFieldsChanged(a: AgentCreateDraft, b: AgentCreateDraft): Boolean =
    a.mailMode != b.mailMode ||
        a.mailAccount != b.mailAccount ||
        a.mailDomain != b.mailDomain ||
        a.mailProvider != b.mailProvider ||
        a.mailAuthCode != b.mailAuthCode ||
        a.mailPushMode != b.mailPushMode ||
        a.mailAccessControl != b.mailAccessControl ||
        a.mailPollSeconds != b.mailPollSeconds

/** 原邮箱身份；`is_new_account=true` 表示尚未完成注册，没有可保留的密钥。 */
internal fun agentMailIdentity(raw: JsonObject): Triple<String, String, String>? {
    val mail = raw["mail"] as? JsonObject ?: return null
    if (mail["is_new_account"]?.jsonPrimitive?.booleanOrNull == true) return null
    val credential = mail["credential"] as? JsonObject ?: return null
    val name = credential["name"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
    val domain = credential["domain"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
    if (name.isBlank() || domain.isBlank()) return null
    val provider = credential["provider"]?.jsonPrimitive?.contentOrNull.orEmpty().trim()
    return Triple(name, domain, provider)
}

/** 把 `GET /api/agents/{id}` 的完整配置映射成编辑表单。 */
internal fun agentDraftFromRaw(raw: JsonObject): AgentCreateDraft {
    fun text(key: String): String = raw[key]?.jsonPrimitive?.contentOrNull.orEmpty()
    val mail = raw["mail"] as? JsonObject
    val credential = mail?.get("credential") as? JsonObject
    val push = mail?.get("push") as? JsonObject
    val skills = (raw["skill_names"] as? JsonArray)
        ?.mapNotNull { it.jsonPrimitive.contentOrNull?.takeIf(String::isNotBlank) }
        .orEmpty()
    val backendSettings = (raw["backend_settings"] as? JsonObject)
        ?.mapNotNull { (key, value) ->
            value.jsonPrimitive.contentOrNull?.let { key to it }
        }
        ?.toMap()
        .orEmpty()
    return AgentCreateDraft(
        backend = text("backend").ifBlank { AgentCreateDraft.QWENPAW_BACKEND },
        // 编辑态 id 只展示、不参与保存；留空可跳过新建时的 id 规则校验。
        id = "",
        name = text("name"),
        description = text("description"),
        workspaceDir = text("workspace_dir"),
        mailMode = when {
            mail == null -> AgentMailMode.NONE
            mail["is_new_account"]?.jsonPrimitive?.booleanOrNull == true -> AgentMailMode.DEDICATED
            else -> AgentMailMode.PERSONAL
        },
        mailAccount = credential?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty(),
        mailDomain = credential?.get("domain")?.jsonPrimitive?.contentOrNull
            .orEmpty().ifBlank { "163.com" },
        mailProvider = credential?.get("provider")?.jsonPrimitive?.contentOrNull.orEmpty(),
        mailAuthCode = "",
        mailPushMode = MailPushMode.fromWire(
            push?.get("mode")?.jsonPrimitive?.contentOrNull,
        ),
        mailAccessControl = push?.get("access_control_enabled")
            ?.jsonPrimitive?.booleanOrNull == true,
        mailPollSeconds = push?.get("poll_interval_seconds")
            ?.jsonPrimitive?.intOrNull ?: 60,
        initialSkills = InitialSkillChoice.NONE,
        selectedSkills = skills.toSet(),
        backendSettings = backendSettings,
        importAfterCreate = false,
    )
}

/**
 * 在完整配置原文上只覆盖用户改过的块。
 *
 * 服务端要求整份回写；未改的邮箱与技能必须原样保留。第三方后端必须没有
 * mail / skill_names，因此切到第三方时要显式写 null。
 */
internal fun buildAgentUpdateBody(
    raw: JsonObject,
    draft: AgentCreateDraft,
    touched: AgentEditTouched,
): JsonObject {
    val dropMail = touched.mail || (touched.backend && draft.backend != AgentCreateDraft.QWENPAW_BACKEND)
    val dropSkills = touched.skills || (touched.backend && draft.backend != AgentCreateDraft.QWENPAW_BACKEND)
    val skip = buildSet {
        add("name")
        add("description")
        if (touched.backend) {
            add("backend")
            add("backend_settings")
        }
        if (dropMail) add("mail")
        if (dropSkills) add("skill_names")
    }
    return buildJsonObject {
        raw.forEach { (key, value) -> if (key !in skip) put(key, value) }
        put("name", JsonPrimitive(draft.name.trim()))
        put("description", JsonPrimitive(draft.description.trim()))
        if (touched.backend) {
            put("backend", JsonPrimitive(draft.backend))
            put(
                "backend_settings",
                if (draft.isQwenPaw) {
                    JsonObject(emptyMap())
                } else {
                    JsonObject(draft.backendSettings.mapValues { JsonPrimitive(it.value) })
                },
            )
        }
        if (dropMail) {
            put(
                "mail",
                if (draft.mailMode == AgentMailMode.NONE ||
                    draft.backend != AgentCreateDraft.QWENPAW_BACKEND
                ) {
                    JsonNull
                } else {
                    mailJson(draft, raw)
                },
            )
        }
        if (dropSkills) {
            put(
                "skill_names",
                if (draft.backend != AgentCreateDraft.QWENPAW_BACKEND) {
                    JsonNull
                } else {
                    JsonArray(draft.selectedSkills.sorted().map { JsonPrimitive(it) })
                },
            )
        }
    }
}

private fun mailJson(draft: AgentCreateDraft, raw: JsonObject): JsonObject {
    val rawPush = (raw["mail"] as? JsonObject)?.get("push") as? JsonObject
    return buildJsonObject {
        put("is_new_account", JsonPrimitive(draft.mailMode == AgentMailMode.DEDICATED))
        put(
            "credential",
            buildJsonObject {
                put("name", JsonPrimitive(draft.mailAccount.trim()))
                put("domain", JsonPrimitive(draft.mailDomain.trim()))
                put("provider", JsonPrimitive(draft.mailProvider.trim()))
                if (draft.mailAuthCode.isNotBlank()) {
                    put("auth_code", JsonPrimitive(draft.mailAuthCode.trim()))
                }
            },
        )
        put(
            "push",
            buildJsonObject {
                put("mode", JsonPrimitive(draft.mailPushMode.wire))
                put("poll_interval_seconds", JsonPrimitive(draft.mailPollSeconds.coerceAtLeast(1)))
                put("access_control_enabled", JsonPrimitive(draft.mailAccessControl))
                rawPush?.get("rules")?.let { put("rules", it) }
            },
        )
    }
}

data class AgentCreateValidation(
    val nameError: AgentNameError? = null,
    val idError: AgentIdError? = null,
    val backendError: AgentBackendError? = null,
    val mailError: AgentMailError? = null,
    val canSave: Boolean = false,
)

enum class AgentNameError { MISSING }

enum class AgentIdError { RESERVED, LENGTH, CHARACTERS }

enum class AgentMailError {
    ACCOUNT_MISSING,
    DOMAIN_MISSING,
    DOMAIN_INVALID,
    PROVIDER_MISSING,
    AUTH_CODE_MISSING,
    AUTH_CODE_LENGTH,
}

enum class AgentBackendError { PROVIDER_MISSING }