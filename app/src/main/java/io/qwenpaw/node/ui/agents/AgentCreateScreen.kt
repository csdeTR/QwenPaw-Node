package io.qwenpaw.node.ui.agents

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.AgentBackendDto
import io.qwenpaw.node.data.model.HarnessProviderDto
import io.qwenpaw.node.data.model.PluginCatalogEntryDto
import io.qwenpaw.node.data.model.PoolSkillDto
import io.qwenpaw.node.ui.settings.HarnessUiState
import io.qwenpaw.node.ui.settings.harnessStateText
import io.qwenpaw.node.ui.common.SecretVisibilityTrailingIcon
import io.qwenpaw.node.ui.common.rememberSecretVisibility
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenChip
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenSwitchRow
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.theme.QwenIcons
import io.qwenpaw.node.ui.design.QwenTokens

/**
 * 新建智能体。
 *
 * 字段与官方 Console `/settings/agents` 对齐：后端类型、标识、名称、描述、
 * 工作目录、邮箱、初始技能，以及「创建后导入其他客户端数据」。
 * 邮箱只在 qwenpaw 后端出现；第三方后端改为显示其 config_fields。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AgentCreateScreen(
    state: AgentCreateUiState,
    portabilityReady: Boolean,
    onBack: () -> Unit,
    onDraftChange: ((AgentCreateDraft) -> AgentCreateDraft) -> Unit,
    onTouch: () -> Unit,
    onEnsureOptions: () -> Unit,
    onSave: (onResult: (String?) -> Unit) -> Unit,
    onOpenPortability: (String) -> Unit,
    /** 第三方后端对应的 Harness 运行时状态：安装与登录都在新建页完成。 */
    harness: HarnessUiState = HarnessUiState(),
    onLoadHarness: () -> Unit = {},
    onProbeHarness: (String) -> Unit = {},
    onLoginHarness: (String) -> Unit = {},
    onDismissHarnessLogin: () -> Unit = {},
    onOpenInstall: (String) -> Unit = {},
) {
    LaunchedEffect(Unit) { onEnsureOptions() }
    LaunchedEffect(state.draft.backend) {
        if (!state.draft.isQwenPaw) onLoadHarness()
    }
    BackHandler { onBack() }

    val draft = state.draft
    val validation = state.validation
    var saving by remember { mutableStateOf(false) }
    var skillQuery by remember { mutableStateOf("") }
    var mailPanel by remember { mutableStateOf(false) }
    var skillsPanel by remember { mutableStateOf(false) }

    fun invalid(text: String?): Boolean = state.fieldTouched && text != null

    fun submit() {
        onTouch()
        if (!state.canSave || saving) return
        saving = true
        onSave { newId ->
            saving = false
            if (newId == null) {
                // 服务端错误已写入 state.error，下方统一显示一次。
            } else if (draft.importAfterCreate) {
                onOpenPortability(newId)
            } else {
                onBack()
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = io.qwenpaw.node.ui.common.pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.agent_create_title),
                subtitle = stringResource(R.string.agent_create_subtitle),
                onBack = onBack,
                action = stringResource(
                    if (saving) R.string.agent_create_action_saving
                    else R.string.agent_create_action_save,
                ),
                busy = saving,
                onAction = { submit() },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = QwenTokens.pagePadding),
        ) {
            state.error?.let { message ->
                Spacer(Modifier.height(8.dp))
                QwenCard {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(QwenTokens.cardPadding),
                    )
                }
            }
            QwenSectionHeader(stringResource(R.string.agent_create_section_backend))
            QwenCard {
                Column(modifier = Modifier.padding(QwenTokens.cardPadding)) {
                    val backends = state.backends.ifEmpty {
                        listOf(AgentBackendDto(id = AgentCreateDraft.QWENPAW_BACKEND, label = "QwenPaw"))
                    }
                    BackendRow(
                        backends = backends,
                        selected = draft.backend,
                        onSelect = { backend ->
                            onDraftChange {
                                if (backend == AgentCreateDraft.QWENPAW_BACKEND) {
                                    it.copy(backend = backend, selectedSkills = emptySet())
                                } else {
                                    // 第三方后端不支持邮箱：凭据也一并从内存里清掉，
                                    // 不只是不发；切回 QwenPaw 时不应残留上一次的授权码。
                                    it.copy(
                                        backend = backend,
                                        mailMode = AgentMailMode.NONE,
                                        mailAccount = "",
                                        mailDomain = "163.com",
                                        mailProvider = "",
                                        mailAuthCode = "",
                                        mailPushMode = MailPushMode.OFF,
                                        mailAccessControl = false,
                                        initialSkills = InitialSkillChoice.NONE,
                                        selectedSkills = emptySet(),
                                    )
                                }
                            }
                        },
                    )
                    if (!draft.isQwenPaw) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.agent_create_backend_settings),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        state.backends.firstOrNull { it.id == draft.backend }
                            ?.configFields
                            ?.forEach { field ->
                                val fieldName = (field["name"] as? kotlinx.serialization.json.JsonPrimitive)
                                    ?.content.orEmpty()
                                if (fieldName.isBlank()) return@forEach
                                val name = fieldName
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = draft.backendSettings[name].orEmpty(),
                                    onValueChange = { value ->
                                        onDraftChange {
                                            it.copy(
                                                backendSettings = it.backendSettings + (name to value),
                                            )
                                        }
                                    },
                                    label = {
                                        Text(
                                            (field["label"] as? kotlinx.serialization.json.JsonPrimitive)
                                                ?.content ?: name,
                                        )
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        HarnessBackendStatus(
                            backend = state.backends.firstOrNull { it.id == draft.backend },
                            harness = harness,
                            onProbe = onProbeHarness,
                            onLogin = onLoginHarness,
                            onDismissLogin = onDismissHarnessLogin,
                            onInstall = onOpenInstall,
                        )
                    }
                }
            }

            QwenSectionHeader(stringResource(R.string.agent_create_section_basic))
            QwenCard {
                Column(modifier = Modifier.padding(QwenTokens.cardPadding)) {
                    OutlinedTextField(
                        value = draft.id,
                        onValueChange = { value -> onDraftChange { it.copy(id = value) }; onTouch() },
                        label = { Text(stringResource(R.string.agents_field_id_optional)) },
                        supportingText = {
                            Text(
                                text = when (validation.idError) {
                                    AgentIdError.RESERVED ->
                                        stringResource(R.string.agent_create_error_id_reserved)
                                    AgentIdError.LENGTH ->
                                        stringResource(R.string.agent_create_error_id_length)
                                    AgentIdError.CHARACTERS ->
                                        stringResource(R.string.agent_create_error_id_chars)
                                    null -> stringResource(R.string.agents_field_id_hint)
                                },
                            )
                        },
                        isError = invalid(validation.idError?.name),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = draft.name,
                        onValueChange = { value -> onDraftChange { it.copy(name = value) }; onTouch() },
                        label = { Text(stringResource(R.string.agents_field_name)) },
                        isError = invalid(validation.nameError?.name),
                        supportingText = if (invalid(validation.nameError?.name)) {
                            { Text(stringResource(R.string.agent_create_error_name)) }
                        } else {
                            null
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions.Default,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = draft.description,
                        onValueChange = { value -> onDraftChange { it.copy(description = value) } },
                        label = { Text(stringResource(R.string.agents_field_description_optional)) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            QwenSectionHeader(stringResource(R.string.agent_create_section_workspace))
            QwenCard {
                Column(modifier = Modifier.padding(QwenTokens.cardPadding)) {
                    OutlinedTextField(
                        value = draft.workspaceDir,
                        onValueChange = { value -> onDraftChange { it.copy(workspaceDir = value) } },
                        label = { Text(stringResource(R.string.agent_create_section_workspace)) },
                        supportingText = {
                            Text(stringResource(R.string.agent_create_workspace_hint))
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (draft.isQwenPaw) {
                QwenSectionHeader(stringResource(R.string.agent_create_section_mail))
                QwenCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { mailPanel = true }
                            .padding(QwenTokens.cardPadding),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.agent_create_section_mail),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(
                                    when (draft.mailMode) {
                                        AgentMailMode.NONE -> R.string.agent_create_mail_none
                                        AgentMailMode.PERSONAL -> R.string.agent_create_mail_personal
                                        AgentMailMode.DEDICATED -> R.string.agent_create_mail_dedicated
                                    },
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = QwenIcons.chevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                val mailContent: @Composable () -> Unit = {
                QwenCard {
                    Column(modifier = Modifier.padding(QwenTokens.cardPadding)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QwenChip(
                                label = stringResource(R.string.agent_create_mail_none),
                                selected = draft.mailMode == AgentMailMode.NONE,
                                onClick = {
                                    onTouch()
                                    onDraftChange { it.copy(mailMode = AgentMailMode.NONE) }
                                },
                            )
                            QwenChip(
                                label = stringResource(R.string.agent_create_mail_personal),
                                selected = draft.mailMode == AgentMailMode.PERSONAL,
                                onClick = {
                                    onTouch()
                                    onDraftChange { it.copy(mailMode = AgentMailMode.PERSONAL) }
                                },
                            )
                            QwenChip(
                                label = stringResource(R.string.agent_create_mail_dedicated),
                                selected = draft.mailMode == AgentMailMode.DEDICATED,
                                onClick = {
                                    onTouch()
                                    onDraftChange { it.copy(mailMode = AgentMailMode.DEDICATED) }
                                },
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = when (draft.mailMode) {
                                AgentMailMode.NONE -> ""
                                AgentMailMode.PERSONAL ->
                                    stringResource(R.string.agent_create_mail_personal_hint)
                                AgentMailMode.DEDICATED ->
                                    stringResource(R.string.agent_create_mail_dedicated_hint)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (draft.mailMode != AgentMailMode.NONE) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = draft.mailAccount,
                                onValueChange = { value -> onDraftChange { it.copy(mailAccount = value) } },
                                label = { Text(stringResource(R.string.agent_create_mail_account)) },
                                isError = invalid(validation.mailError?.name),
                                supportingText = if (invalid(validation.mailError?.name)) {
                                    {
                                        Text(
                                            when (validation.mailError) {
                                                AgentMailError.ACCOUNT_MISSING ->
                                                    stringResource(R.string.agent_create_error_mail_account)
                                                AgentMailError.DOMAIN_MISSING ->
                                                    stringResource(R.string.agent_create_error_mail_domain)
                                                AgentMailError.PROVIDER_MISSING ->
                                                    stringResource(R.string.agent_create_error_mail_provider)
                                                AgentMailError.AUTH_CODE_LENGTH ->
                                                    stringResource(R.string.agent_create_error_mail_auth_code)
                                                null -> ""
                                            },
                                        )
                                    }
                                } else {
                                    null
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(10.dp))
                            MailDomainField(
                                domain = draft.mailDomain,
                                onDomain = { value -> onDraftChange { it.copy(mailDomain = value) } },
                            )
                            if (draft.isCustomMailDomain) {
                                Spacer(Modifier.height(10.dp))
                                ProviderField(
                                    provider = draft.mailProvider,
                                    onProvider = { value -> onDraftChange { it.copy(mailProvider = value) } },
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            AuthCodeField(
                                value = draft.mailAuthCode,
                                onValue = { value -> onDraftChange { it.copy(mailAuthCode = value) } },
                                isError = invalid(validation.mailError?.name),
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = stringResource(R.string.agent_create_mail_push),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                QwenChip(
                                    label = stringResource(R.string.agent_create_mail_push_off),
                                    selected = draft.mailPushMode == MailPushMode.OFF,
                                    onClick = {
                                        onDraftChange { it.copy(mailPushMode = MailPushMode.OFF) }
                                    },
                                )
                                Spacer(Modifier.width(8.dp))
                                QwenChip(
                                    label = stringResource(R.string.agent_create_mail_push_rules),
                                    selected = draft.mailPushMode == MailPushMode.RULES_ONLY,
                                    onClick = {
                                        onDraftChange { it.copy(mailPushMode = MailPushMode.RULES_ONLY) }
                                    },
                                )
                                Spacer(Modifier.width(8.dp))
                                QwenChip(
                                    label = stringResource(R.string.agent_create_mail_push_rules_then),
                                    selected = draft.mailPushMode == MailPushMode.RULES_THEN_AGENT,
                                    onClick = {
                                        onDraftChange {
                                            it.copy(mailPushMode = MailPushMode.RULES_THEN_AGENT)
                                        }
                                    },
                                )
                                Spacer(Modifier.width(8.dp))
                                QwenChip(
                                    label = stringResource(R.string.agent_create_mail_push_all),
                                    selected = draft.mailPushMode == MailPushMode.AGENT_ALL,
                                    onClick = {
                                        onDraftChange { it.copy(mailPushMode = MailPushMode.AGENT_ALL) }
                                    },
                                )
                            }
                            QwenSwitchRow(
                                title = stringResource(R.string.agent_create_mail_access_control),
                                subtitle = stringResource(R.string.agent_create_mail_access_control_hint),
                                checked = draft.mailAccessControl,
                                onCheckedChange = { value ->
                                    onDraftChange { it.copy(mailAccessControl = value) }
                                },
                            )
                        }
                    }
                }
                }
                if (mailPanel) {
                    ModalBottomSheet(onDismissRequest = { mailPanel = false }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.agent_create_section_mail),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(bottom = 10.dp),
                            )
                            mailContent()
                        }
                    }
                }
            }

            if (draft.isQwenPaw) {
                QwenSectionHeader(
                    title = stringResource(R.string.agent_create_section_skills),
                    trailing = {
                        Text(
                            text = stringResource(
                                R.string.agent_create_skills_selected,
                                if (draft.selectedSkills.isEmpty()) {
                                    when (draft.initialSkills) {
                                        InitialSkillChoice.ALL -> state.allSkillNames.size
                                        InitialSkillChoice.BUILTIN -> state.builtinSkillNames.size
                                        InitialSkillChoice.NONE -> 0
                                    }
                                } else {
                                    draft.selectedSkills.size
                                },
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
                QwenCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { skillsPanel = true }
                            .padding(QwenTokens.cardPadding),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.agent_create_section_skills),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = stringResource(R.string.agent_create_skills_row_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = QwenIcons.chevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                val skillsContent: @Composable () -> Unit = {
                QwenCard {
                    Column(modifier = Modifier.padding(QwenTokens.cardPadding)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QwenChip(
                                label = stringResource(R.string.agent_create_skills_all),
                                selected = draft.initialSkills == InitialSkillChoice.ALL &&
                                    draft.selectedSkills.isEmpty(),
                                onClick = {
                                    onDraftChange {
                                        it.copy(
                                            initialSkills = InitialSkillChoice.ALL,
                                            selectedSkills = emptySet(),
                                        )
                                    }
                                },
                            )
                            QwenChip(
                                label = stringResource(R.string.agent_create_skills_builtin),
                                selected = draft.initialSkills == InitialSkillChoice.BUILTIN &&
                                    draft.selectedSkills.isEmpty(),
                                onClick = {
                                    onDraftChange {
                                        it.copy(
                                            initialSkills = InitialSkillChoice.BUILTIN,
                                            selectedSkills = emptySet(),
                                        )
                                    }
                                },
                            )
                            QwenChip(
                                label = stringResource(R.string.agent_create_skills_none),
                                selected = draft.initialSkills == InitialSkillChoice.NONE &&
                                    draft.selectedSkills.isEmpty(),
                                onClick = {
                                    onDraftChange {
                                        it.copy(
                                            initialSkills = InitialSkillChoice.NONE,
                                            selectedSkills = emptySet(),
                                        )
                                    }
                                },
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        when {
                            state.skillsLoading -> {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.agent_create_skills_loading),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            state.skillsError != null -> Text(
                                text = stringResource(R.string.agent_create_skills_failed),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            state.skills.isEmpty() -> Text(
                                text = stringResource(R.string.agent_create_skills_empty),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            else -> {
                                OutlinedTextField(
                                    value = skillQuery,
                                    onValueChange = { skillQuery = it },
                                    label = { Text(stringResource(R.string.agent_create_skills_search)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(6.dp))
                                val visible = state.skills.filter {
                                    skillQuery.isBlank() ||
                                        it.name.contains(skillQuery, ignoreCase = true) ||
                                        it.description.contains(skillQuery, ignoreCase = true)
                                }
                                Column(modifier = Modifier.heightIn(max = 260.dp)) {
                                    LazyColumn {
                                        items(visible, key = { it.name }) { skill ->
                                            SkillCheckRow(
                                                skill = skill,
                                                checked = skill.name in draft.selectedSkills,
                                                onToggle = {
                                                    onDraftChange {
                                                        val next = it.selectedSkills.toMutableSet()
                                                        if (!next.add(skill.name)) next.remove(skill.name)
                                                        it.copy(
                                                            selectedSkills = next,
                                                            initialSkills = InitialSkillChoice.NONE,
                                                        )
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
                if (skillsPanel) {
                    ModalBottomSheet(onDismissRequest = { skillsPanel = false }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.agent_create_section_skills),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(bottom = 10.dp),
                            )
                            skillsContent()
                        }
                    }
                }
            }

            QwenSectionHeader(stringResource(R.string.agent_create_section_import))
            QwenCard {
                Column {
                    QwenSwitchRow(
                        title = stringResource(R.string.agent_create_import_switch),
                        subtitle = if (portabilityReady && draft.isQwenPaw) {
                            stringResource(R.string.agent_create_import_hint)
                        } else {
                            stringResource(R.string.agent_create_import_unavailable)
                        },
                        checked = draft.importAfterCreate && portabilityReady && draft.isQwenPaw,
                        enabled = portabilityReady && draft.isQwenPaw,
                        onCheckedChange = { value ->
                            onDraftChange { it.copy(importAfterCreate = value) }
                        },
                    )
                    if (draft.importAfterCreate && portabilityReady && draft.isQwenPaw) {
                        Text(
                            text = stringResource(R.string.agents_import_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(
                                start = QwenTokens.cardPadding,
                                end = QwenTokens.cardPadding,
                                bottom = 12.dp,
                            ),
                        )
                    }
                }
            }

            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun BackendRow(
    backends: List<AgentBackendDto>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        backends.forEach { backend ->
            val enabled = backend.isAvailable || backend.id == AgentCreateDraft.QWENPAW_BACKEND
            val active = backend.id == selected
            val shape = RoundedCornerShape(14.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(
                        if (active) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                    )
                    .border(
                        1.dp,
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant,
                        shape,
                    )
                    .clickable(enabled = enabled) { onSelect(backend.id) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = backend.label.ifBlank { backend.id },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (enabled) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        if (active) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.agent_create_backend_selected),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Text(
                        text = if (backend.id == AgentCreateDraft.QWENPAW_BACKEND) {
                            stringResource(R.string.agent_create_backend_qwenpaw_hint)
                        } else {
                            stringResource(R.string.agent_create_backend_third_party_hint)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (backend.status.isNotBlank() && !enabled) {
                        Text(
                            text = stringResource(R.string.agent_create_backend_unavailable),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                if (active) {
                    Icon(
                        imageVector = QwenIcons.check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/** 后端与 Harness provider 对齐用的键：插件 id 优先，旧形状退回后端 id。 */
internal fun harnessBackendKey(backend: AgentBackendDto): String =
    backend.pluginId?.takeIf { it.isNotBlank() } ?: backend.id

internal fun harnessProviderFor(
    backend: AgentBackendDto,
    providers: List<HarnessProviderDto>,
): HarnessProviderDto? {
    val key = harnessBackendKey(backend)
    return providers.firstOrNull { provider ->
        // 探测接口返回的 provider 不带 plugin_id，需按后端 id 再对一次。
        provider.id == key || (provider.pluginId.isNotBlank() && provider.pluginId == key) ||
            provider.id == backend.id ||
            (backend.pluginId != null && provider.pluginId == backend.pluginId)
    }
}

internal fun harnessInstallableFor(
    backend: AgentBackendDto,
    installable: List<PluginCatalogEntryDto>,
): PluginCatalogEntryDto? {
    val key = harnessBackendKey(backend)
    return installable.firstOrNull { it.id == key || it.pluginId == key }
}

/**
 * 第三方后端依赖 Harness 运行时：未安装给安装入口，未登录给登录入口，
 * 状态与运行时页共用 [harnessStateText]，不再要求用户切到 ACP 页操作。
 */
@Composable
private fun HarnessBackendStatus(
    backend: AgentBackendDto?,
    harness: HarnessUiState,
    onProbe: (String) -> Unit,
    onLogin: (String) -> Unit,
    onDismissLogin: () -> Unit,
    onInstall: (String) -> Unit,
) {
    if (backend == null) return
    val provider = harnessProviderFor(backend, harness.providers)
    val installable = if (provider == null) {
        harnessInstallableFor(backend, harness.installable)
    } else {
        null
    }
    if (provider == null && installable == null) return
    val confirmBrowser = io.qwenpaw.node.ui.common.rememberBrowserConfirm()

    Spacer(Modifier.height(10.dp))
    Text(
        text = stringResource(R.string.agent_create_backend_runtime),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(4.dp))

    if (provider != null) {
        Text(
            text = harnessStateText(provider),
            style = MaterialTheme.typography.bodySmall,
            color = if (provider.authenticated) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        provider.error?.takeIf { it.isNotBlank() }?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TextButton(
                enabled = provider.isAvailable && !harness.saving,
                onClick = { onProbe(provider.id) },
            ) { Text(stringResource(R.string.runtime_action_probe)) }
            TextButton(
                enabled = provider.isAvailable && provider.installed &&
                    !provider.authenticated && !harness.saving,
                onClick = { onLogin(provider.id) },
            ) { Text(stringResource(R.string.runtime_action_login)) }
        }
    } else if (installable != null) {
        Text(
            text = stringResource(
                R.string.agent_create_backend_needs_install,
                installable.name.ifBlank { installable.pluginId },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = { onInstall(installable.installUrl) }) {
            Text(stringResource(R.string.runtime_action_install))
        }
    }

    harness.login?.let { login ->
        AlertDialog(
            onDismissRequest = onDismissLogin,
            title = { Text(login.title) },
            text = {
                Column {
                    login.fields.forEach { (name, value) ->
                        Text(
                            text = stringResource(R.string.runtime_login_field, name, value),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                    if (harness.waitingLogin != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = stringResource(R.string.runtime_waiting_login),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                login.url?.let { url ->
                    TextButton(onClick = { confirmBrowser(url) }) {
                        Text(stringResource(R.string.runtime_open_verify_page))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissLogin) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
}

@Composable
private fun MailDomainField(domain: String, onDomain: (String) -> Unit) {
    OutlinedTextField(
        value = domain,
        onValueChange = onDomain,
        label = { Text(stringResource(R.string.agent_create_mail_domain)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ProviderField(provider: String, onProvider: (String) -> Unit) {
    Column {
        Text(
            text = stringResource(R.string.agent_create_mail_provider),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CustomMailProviders.forEach { id ->
                QwenChip(
                    label = id,
                    selected = provider == id,
                    onClick = { onProvider(id) },
                )
            }
        }
    }
}

@Composable
private fun AuthCodeField(
    value: String,
    onValue: (String) -> Unit,
    isError: Boolean,
) {
    val secret = rememberSecretVisibility()
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(stringResource(R.string.agent_create_mail_auth_code)) },
        supportingText = { Text(stringResource(R.string.agent_create_mail_auth_code_hint)) },
        isError = isError,
        singleLine = true,
        visualTransformation = if (secret.visible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        trailingIcon = {
            SecretVisibilityTrailingIcon(visible = secret.visible, onToggle = secret.toggle)
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SkillCheckRow(
    skill: PoolSkillDto,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .background(
                    color = if (checked) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    shape = RoundedCornerShape(6.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = QwenIcons.check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = skill.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (skill.description.isNotBlank()) {
                Text(
                    text = skill.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (skill.isBuiltin) {
            Text(
                text = stringResource(R.string.agent_create_skills_builtin),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}