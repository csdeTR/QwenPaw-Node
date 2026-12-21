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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import io.qwenpaw.node.ui.design.QwenDivider
import io.qwenpaw.node.ui.design.QwenGroupCard
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.navigation.AppTransitions
import io.qwenpaw.node.ui.navigation.PageOverlay
import kotlinx.coroutines.delay
import io.qwenpaw.node.ui.theme.QwenIcons
import io.qwenpaw.node.ui.design.QwenTokens

/**
 * 新建智能体。
 *
 * 字段与官方 Console `/settings/agents` 对齐：后端类型、标识、名称、描述、
 * 工作目录、邮箱、初始技能，以及「创建后导入其他客户端数据」。
 * 邮箱只在 qwenpaw 后端出现；第三方后端改为显示其 config_fields。
 */
enum class AgentCreateSubPage { MAIN, MAIL, SKILLS }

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
    initialSubPage: AgentCreateSubPage = AgentCreateSubPage.MAIN,
    /** 编辑态在邮箱子页提供邮件访问控制入口。 */
    onOpenMailAcl: () -> Unit = {},
) {
    LaunchedEffect(Unit) { onEnsureOptions() }
    LaunchedEffect(state.draft.backend) {
        if (!state.draft.isQwenPaw) onLoadHarness()
    }
    val draft = state.draft
    val validation = state.validation
    val editing = state.editingAgentId != null
    var saving by remember { mutableStateOf(false) }
    var skillQuery by remember { mutableStateOf("") }
    var subPage by rememberSaveable {
        mutableStateOf(if (editing) AgentCreateSubPage.MAIN else initialSubPage)
    }
    LaunchedEffect(subPage, editing) {
        if (editing && subPage == AgentCreateSubPage.SKILLS) {
            subPage = AgentCreateSubPage.MAIN
        }
    }
    var subPageOverlayActive by remember { mutableStateOf(false) }
    LaunchedEffect(subPage) {
        if (subPage != AgentCreateSubPage.MAIN) {
            subPageOverlayActive = true
        } else if (subPageOverlayActive) {
            delay(AppTransitions.PAGE_DURATION_MS.toLong())
            subPageOverlayActive = false
        }
    }
    fun closeSubPage() {
        if (subPage != AgentCreateSubPage.MAIN) subPage = AgentCreateSubPage.MAIN
    }
    BackHandler {
        when {
            subPage != AgentCreateSubPage.MAIN -> subPage = AgentCreateSubPage.MAIN
            subPageOverlayActive -> Unit
            else -> onBack()
        }
    }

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

                val mailContent: @Composable () -> Unit = {
                QwenCard {
                    Column(modifier = Modifier.padding(QwenTokens.cardPadding)) {
                        MailModeOption(
                            label = stringResource(R.string.agent_create_mail_none),
                            selected = draft.mailMode == AgentMailMode.NONE,
                            onClick = {
                                onTouch()
                                onDraftChange { it.copy(mailMode = AgentMailMode.NONE) }
                            },
                        )
                        MailModeOption(
                            label = stringResource(R.string.agent_create_mail_personal),
                            selected = draft.mailMode == AgentMailMode.PERSONAL,
                            onClick = {
                                onTouch()
                                onDraftChange { it.copy(mailMode = AgentMailMode.PERSONAL) }
                            },
                        )
                        MailModeOption(
                            label = stringResource(R.string.agent_create_mail_dedicated),
                            selected = draft.mailMode == AgentMailMode.DEDICATED,
                            onClick = {
                                onTouch()
                                onDraftChange { it.copy(mailMode = AgentMailMode.DEDICATED) }
                            },
                        )
                        if (draft.mailMode != AgentMailMode.NONE) {
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = draft.mailAccount,
                                onValueChange = { value -> onDraftChange { it.copy(mailAccount = value) } },
                                label = {
                                    Text(
                                        stringResource(
                                            if (draft.mailMode == AgentMailMode.DEDICATED) {
                                                R.string.agent_create_mail_name_dedicated
                                            } else {
                                                R.string.agent_create_mail_name
                                            },
                                        ),
                                    )
                                },
                                isError = (state.fieldTouched && validation.mailError != null) &&
                                    validation.mailError == AgentMailError.ACCOUNT_MISSING,
                                supportingText = if (
                                    (state.fieldTouched && validation.mailError != null) &&
                                    validation.mailError == AgentMailError.ACCOUNT_MISSING
                                ) {
                                    { Text(stringResource(R.string.agent_create_error_mail_account)) }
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
                                isError = (state.fieldTouched && validation.mailError != null) &&
                                    (validation.mailError == AgentMailError.DOMAIN_MISSING ||
                                        validation.mailError == AgentMailError.DOMAIN_INVALID),
                                errorText = when {
                                    !(state.fieldTouched && validation.mailError != null) -> null
                                    validation.mailError == AgentMailError.DOMAIN_MISSING ->
                                        stringResource(R.string.agent_create_error_mail_domain)
                                    validation.mailError == AgentMailError.DOMAIN_INVALID ->
                                        stringResource(R.string.agent_create_error_mail_domain_invalid)
                                    else -> null
                                },
                                onDomain = { value ->
                                    onDraftChange { it.copy(mailDomain = value) }
                                },
                            )
                            Spacer(Modifier.height(10.dp))
                            AuthCodeField(
                                domain = draft.mailDomain,
                                mode = draft.mailMode,
                                value = draft.mailAuthCode,
                                onValue = { value -> onDraftChange { it.copy(mailAuthCode = value) } },
                                isError = (state.fieldTouched && validation.mailError != null) &&
                                    (validation.mailError == AgentMailError.AUTH_CODE_MISSING ||
                                        validation.mailError == AgentMailError.AUTH_CODE_LENGTH),
                                errorText = when {
                                    !(state.fieldTouched && validation.mailError != null) -> null
                                    validation.mailError == AgentMailError.AUTH_CODE_MISSING ->
                                        stringResource(R.string.agent_create_error_mail_auth_code_missing)
                                    validation.mailError == AgentMailError.AUTH_CODE_LENGTH ->
                                        stringResource(R.string.agent_create_error_mail_auth_code)
                                    else -> null
                                },
                            )
                            if (editing) {
                                Text(
                                    text = stringResource(R.string.agent_edit_mail_secret_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            MailPushField(
                                mode = draft.mailPushMode,
                                onMode = { value -> onDraftChange { it.copy(mailPushMode = value) } },
                            )
                            if (draft.mailPushMode != MailPushMode.OFF) {
                                QwenSwitchRow(
                                    title = stringResource(R.string.agent_create_mail_access_control),
                                    subtitle = stringResource(R.string.agent_create_mail_access_control_hint),
                                    checked = draft.mailAccessControl,
                                    onCheckedChange = { value ->
                                        onDraftChange { it.copy(mailAccessControl = value) }
                                    },
                                )
                            }
                            if (editing) {
                                QwenDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenMailAcl() }
                                        .padding(top = 10.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.agent_edit_mail_acl),
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                        Text(
                                            text = stringResource(R.string.agent_edit_mail_acl_hint),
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
                        }
                    }
                }
                }
                val skillsContent: @Composable (Modifier) -> Unit = { modifier ->
                QwenCard(modifier = modifier) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(QwenTokens.cardPadding),
                    ) {
                        if (!editing) {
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
                        }
                        val effectiveSelected = when {
                            draft.selectedSkills.isNotEmpty() -> draft.selectedSkills
                            draft.initialSkills == InitialSkillChoice.ALL ->
                                state.allSkillNames.toSet()
                            draft.initialSkills == InitialSkillChoice.BUILTIN ->
                                state.builtinSkillNames.toSet()
                            else -> emptySet()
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
                            state.skillsError != null -> {
                                Text(
                                    text = stringResource(R.string.agent_create_skills_failed),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                TextButton(onClick = onEnsureOptions) {
                                    Text(stringResource(R.string.action_retry))
                                }
                            }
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
                                Column(modifier = Modifier.weight(1f)) {
                                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                                        items(visible, key = { it.name }) { skill ->
                                            SkillCheckRow(
                                                skill = skill,
                                                checked = skill.name in effectiveSelected,
                                                onToggle = {
                                                    onDraftChange {
                                                        val next = effectiveSelected.toMutableSet()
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
    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = io.qwenpaw.node.ui.common.pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = if (editing) {
                    stringResource(
                        R.string.agent_edit_title,
                        draft.name.ifBlank { state.editingAgentId.orEmpty() },
                    )
                } else {
                    stringResource(R.string.agent_create_title)
                },
                subtitle = stringResource(
                    if (editing) {
                        R.string.agent_edit_subtitle
                    } else {
                        R.string.agent_create_subtitle
                    },
                ),
                onBack = {
                    if (subPage == AgentCreateSubPage.MAIN && !subPageOverlayActive) onBack() else closeSubPage()
                },
                action = stringResource(
                    if (saving) R.string.agent_create_action_saving
                    else R.string.agent_create_action_save,
                ),
                busy = saving,
                onAction = { submit() },
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState()),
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
                    Text(
                        text = stringResource(R.string.agent_create_arch_type_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.agent_create_arch_type_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ArchitectureCard(
                            modifier = Modifier.weight(1f),
                            title = stringResource(R.string.agent_create_backend_qwenpaw),
                            badge = stringResource(R.string.agent_create_arch_native_badge),
                            description = stringResource(R.string.agent_create_backend_qwenpaw_hint),
                            selected = draft.isQwenPaw,
                            onClick = {
                                onDraftChange {
                                    it.copy(
                                        backend = AgentCreateDraft.QWENPAW_BACKEND,
                                        selectedSkills = emptySet(),
                                    )
                                }
                            },
                        )
                        ArchitectureCard(
                            modifier = Modifier.weight(1f),
                            title = stringResource(R.string.agent_create_backend_third_party),
                            badge = stringResource(R.string.agent_create_arch_third_badge),
                            description = stringResource(
                                R.string.agent_create_backend_third_party_hint,
                            ),
                            selected = !draft.isQwenPaw,
                            onClick = {
                                onDraftChange {
                                    if (it.isQwenPaw) {
                                        it.copy(
                                            backend = "",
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
                                    } else {
                                        it
                                    }
                                }
                            },
                        )
                    }
                    if (validation.backendError != null && state.fieldTouched) {
                        Text(
                            text = stringResource(R.string.agent_create_backend_provider_required),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    if (!draft.isQwenPaw) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.agent_create_backend_provider_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.agent_create_backend_provider_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        val providers = state.backends.filter {
                            it.id != AgentCreateDraft.QWENPAW_BACKEND
                        }
                        when {
                            state.backendsLoading -> {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }

                            state.backendsError != null -> {
                                Text(
                                    text = stringResource(R.string.agent_create_skills_failed),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                TextButton(onClick = onEnsureOptions) {
                                    Text(stringResource(R.string.action_retry))
                                }
                            }

                            providers.isEmpty() -> {
                                Text(
                                    text = stringResource(R.string.agent_create_backend_none),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                TextButton(onClick = { onOpenInstall("") }) {
                                    Text(stringResource(R.string.agent_create_backend_install))
                                }
                            }

                            else -> BackendRow(
                                backends = providers,
                                selected = draft.backend,
                                onSelect = { backend ->
                                    onDraftChange {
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
                                },
                            )
                        }
                    }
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
                        value = if (editing) state.editingAgentId.orEmpty() else draft.id,
                        onValueChange = { value ->
                            if (!editing) {
                                onDraftChange { it.copy(id = value) }
                                onTouch()
                            }
                        },
                        enabled = !editing,
                        label = {
                            Text(
                                stringResource(
                                    if (editing) R.string.agent_edit_field_id
                                    else R.string.agents_field_id_optional,
                                ),
                            )
                        },
                        supportingText = {
                            Text(
                                text = if (editing) {
                                    stringResource(R.string.agent_edit_field_id_hint)
                                } else {
                                    when (validation.idError) {
                                        AgentIdError.RESERVED ->
                                            stringResource(R.string.agent_create_error_id_reserved)
                                        AgentIdError.LENGTH ->
                                            stringResource(R.string.agent_create_error_id_length)
                                        AgentIdError.CHARACTERS ->
                                            stringResource(R.string.agent_create_error_id_chars)
                                        null -> stringResource(R.string.agents_field_id_hint)
                                    }
                                },
                            )
                        },
                        isError = !editing && invalid(validation.idError?.name),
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
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = draft.workspaceDir,
                        onValueChange = { value ->
                            if (!editing) {
                                onDraftChange { it.copy(workspaceDir = value) }
                            }
                        },
                        enabled = !editing,
                        label = {
                            Text(
                                stringResource(
                                    if (editing) R.string.agent_edit_field_workspace
                                    else R.string.agent_create_section_workspace,
                                ),
                            )
                        },
                        supportingText = {
                            Text(
                                stringResource(
                                    if (editing) R.string.agent_edit_field_workspace_hint
                                    else R.string.agent_create_workspace_hint,
                                ),
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (draft.isQwenPaw) {
                QwenSectionHeader(stringResource(R.string.agent_create_section_more))
                QwenGroupCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { subPage = AgentCreateSubPage.MAIL }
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
                    if (!editing) {
                        QwenDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { subPage = AgentCreateSubPage.SKILLS }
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
                }

            }

            if (draft.isQwenPaw) {

            }

            Spacer(Modifier.height(28.dp))
        }
    }

    PageOverlay(
        targetState = subPage.takeIf { it != AgentCreateSubPage.MAIN },
        contentKey = { it },
        label = "agent-create-subpage",
    ) { page ->
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = io.qwenpaw.node.ui.common.pageContentInsets(),
            topBar = {
                QwenTopBar(
                    title = stringResource(
                        when (page) {
                            AgentCreateSubPage.MAIL -> R.string.agent_create_section_mail
                            AgentCreateSubPage.SKILLS -> R.string.agent_create_section_skills
                            AgentCreateSubPage.MAIN -> R.string.agent_create_title
                        },
                    ),
                    subtitle = stringResource(
                        when (page) {
                            AgentCreateSubPage.MAIL -> R.string.agent_create_mail_subtitle
                            AgentCreateSubPage.SKILLS -> R.string.agent_create_skills_subtitle
                            AgentCreateSubPage.MAIN -> R.string.agent_create_subtitle
                        },
                    ),
                    onBack = { if (subPage == page) closeSubPage() },
                    action = stringResource(
                        if (saving) R.string.agent_create_action_saving
                        else R.string.agent_create_action_save,
                    ),
                    busy = saving,
                    onAction = { submit() },
                )
            },
        ) { padding ->
            if (page == AgentCreateSubPage.MAIL) {
                QwenPage(
                    modifier = Modifier
                        .padding(padding)
                        .verticalScroll(rememberScrollState()),
                ) {
                    mailContent()
                    Spacer(Modifier.height(28.dp))
                }
            } else {
                QwenPage(modifier = Modifier.padding(padding)) {
                    skillsContent(Modifier.weight(1f))
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
    }
}

@Composable
private fun ArchitectureCard(
    title: String,
    badge: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                else MaterialTheme.colorScheme.surface,
            )
            .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
                shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = description,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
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
private fun MailModeOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun MailDomainField(
    domain: String,
    isError: Boolean,
    errorText: String?,
    onDomain: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = domain,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.agent_create_mail_domain)) },
            isError = isError,
            supportingText = errorText?.let { { Text(it) } },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            KnownMailDomains.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item) },
                    onClick = {
                        onDomain(item)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun AuthCodeField(
    domain: String,
    mode: AgentMailMode,
    value: String,
    onValue: (String) -> Unit,
    isError: Boolean,
    errorText: String?,
) {
    val kind = mailCredentialKind(domain)
    val dedicated = mode == AgentMailMode.DEDICATED
    val label = when (kind) {
        MailCredentialKind.ALIYUN_PASSWORD -> stringResource(
            if (dedicated) R.string.agent_create_mail_credential_optional
            else R.string.agent_create_mail_credential_label,
        )
        MailCredentialKind.GMAIL_APP_PASSWORD -> stringResource(
            if (dedicated) R.string.agent_create_mail_auth_code_optional
            else R.string.agent_create_mail_auth_code,
        )
        MailCredentialKind.AUTH_CODE -> stringResource(
            if (dedicated) R.string.agent_create_mail_auth_code_optional
            else R.string.agent_create_mail_auth_code,
        )
    }
    val baseHint = stringResource(
        when (kind) {
            MailCredentialKind.ALIYUN_PASSWORD -> R.string.agent_create_mail_auth_code_aliyun_hint
            MailCredentialKind.GMAIL_APP_PASSWORD -> R.string.agent_create_mail_auth_code_gmail_hint
            MailCredentialKind.AUTH_CODE -> R.string.agent_create_mail_auth_code_hint
        },
    )
    val hint = if (dedicated) {
        stringResource(R.string.agent_create_mail_dedicated_helper, baseHint)
    } else {
        baseHint
    }
    val secret = rememberSecretVisibility()
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        placeholder = { Text(hint) },
        supportingText = { Text(errorText ?: hint) },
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

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun MailPushField(
    mode: MailPushMode,
    onMode: (MailPushMode) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val options = listOf(
        MailPushMode.OFF to stringResource(R.string.agent_create_mail_push_off),
        MailPushMode.AGENT_ALL to stringResource(R.string.agent_create_mail_push_all),
    ).let { base ->
        if (mode == MailPushMode.RULES_ONLY || mode == MailPushMode.RULES_THEN_AGENT) {
            val legacy = if (mode == MailPushMode.RULES_ONLY) {
                stringResource(R.string.agent_create_mail_push_rules)
            } else {
                stringResource(R.string.agent_create_mail_push_rules_then)
            }
            listOf(mode to "$legacy${stringResource(R.string.agent_create_mail_push_legacy_suffix)}") +
                base
        } else {
            base
        }
    }
    val selected = options.firstOrNull { it.first == mode }?.second ?: options.first().second
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = selected,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.agent_create_mail_push_title)) },
            supportingText = {
                Text(
                    stringResource(
                        if (mode == MailPushMode.AGENT_ALL) {
                            R.string.agent_create_mail_push_all_hint
                        } else {
                            R.string.agent_create_mail_push_off_hint
                        },
                    ),
                )
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        onMode(value)
                        expanded = false
                    },
                )
            }
        }
    }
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
                )
                .border(
                    1.dp,
                    if (checked) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(6.dp),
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