package io.qwenpaw.node.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.NetworkMonitor
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.InstanceConfig
import io.qwenpaw.node.data.local.InstanceDraft
import io.qwenpaw.node.data.model.AgentDto
import io.qwenpaw.node.ui.common.SecretVisibilityTrailingIcon
import io.qwenpaw.node.ui.common.rememberSecretVisibility
import io.qwenpaw.node.ui.design.QwenFieldHeader
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.navigation.PageOverlay
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import io.qwenpaw.node.ui.theme.QwenIcons

/** 验证过程中的进度：第几次尝试、共几次、正在试哪条地址。 */
data class VerifyAttempt(val index: Int, val total: Int, val url: String)

/** 首启入口：先选扫码或交互式，再进入具体流程。 */
internal enum class ConnectEntryStage { CHOOSER, SCANNING, WIZARD }

/**
 * 扫码阶段的迁转。
 *
 * 扫到码先进向导；扫码页关闭且没有码（取消或失败）则回选择页。
 */
internal fun nextEntryStage(
    stage: ConnectEntryStage,
    pairReceived: Boolean,
    scanning: Boolean,
): ConnectEntryStage = when {
    pairReceived && stage == ConnectEntryStage.SCANNING -> ConnectEntryStage.WIZARD
    !scanning && !pairReceived && stage == ConnectEntryStage.SCANNING ->
        ConnectEntryStage.CHOOSER

    else -> stage
}

/**
 * 表单本次要用的令牌。
 *
 * 令牌模式：新填的优先，留空回落到已保存的；密码模式一律不用令牌。
 * 密码模式回落到旧 token 会让「读取列表」拿旧凭据顶替用户刚输入的账号。
 */
internal fun formActiveToken(
    mode: io.qwenpaw.node.data.CredentialMode,
    typedToken: String,
    savedToken: String?,
): String? = when {
    mode != io.qwenpaw.node.data.CredentialMode.TOKEN -> null
    typedToken.isNotBlank() -> typedToken.trim()
    else -> savedToken
}

/** 地址列表跨进程重建：别名与网络偏好一并保留。 */
private val AddressEntriesSaver: Saver<List<AddressEntry>, String> = Saver(
    save = { Json.encodeToString(it) },
    restore = { raw ->
        runCatching { Json.decodeFromString<List<AddressEntry>>(raw) }
            .getOrElse { listOf(AddressEntry(url = "")) }
    },
)

/**
 * 实例表单：地址 → 读取智能体列表 → 选一个。
 *
 * 首次连接页和设置页内的「添加实例」共用这套交互，避免出现两套不同逻辑。
 * 用户名密码与智能体 id 都是可选项，收在高级选项里；常用路径是填地址、
 * 读列表、点一个智能体。
 */
@Composable
fun InstanceForm(
    showHeader: Boolean = true,
    connecting: Boolean,
    error: String?,
    /** 预填地址，编辑已有实例时用。第一行为默认地址。 */
    initialAddresses: List<AddressEntry> = emptyList(),
    /** 预填实例显示名，编辑已有实例时用。 */
    initialName: String = "",
    /** 预填登录用户名，编辑已有实例时用。密码不回显，留空表示保留原值。 */
    initialUsername: String = "",
    initialAgentId: String = "default",
    /** 预填反向代理账号与密码，编辑已有实例时用。 */
    initialBasicUser: String = "",
    initialBasicPassword: String = "",
    /** 不显示「已保存的实例」区块时为 null。 */
    saved: List<InstanceConfig>? = null,
    onUseSaved: ((InstanceConfig) -> Unit)? = null,
    onConnect: (InstanceDraft) -> Unit,
    onLoadAgents: suspend (
        hosts: List<String>,
        username: String,
        password: String,
        basicAuth: io.qwenpaw.node.data.remote.BasicAuth?,
    ) -> List<AgentDto>,
    /** 轻量验证地址（只查版本），成功返回命中的地址与版本描述。 */
    onVerifyHosts: suspend (
        hosts: List<String>,
        basicAuth: io.qwenpaw.node.data.remote.BasicAuth?,
        onAttempt: (VerifyAttempt) -> Unit,
        /** 已保存实例的 token；编辑页传进来才能读到配套插件版本。 */
        token: String?,
    ) -> io.qwenpaw.node.data.VerifyResult,
    /** 编辑页传入已保存实例的 token；新增实例时为 null。 */
    verifyToken: String? = null,
    /** 已有凭据或本次输入的令牌，优先用它拉列表。 */
    loadAgentsWithToken: (suspend (
        hosts: List<String>,
        token: String,
        basicAuth: io.qwenpaw.node.data.remote.BasicAuth?,
    ) -> List<AgentDto>)? = null,
    /** 当前网络，用于地址编辑区提示「这条现在会被优先使用」。 */
    currentNetKind: String = NetworkMonitor.Snapshot.KIND_OTHER,
    currentSsid: String? = null,
    submitLabel: String = stringResource(R.string.connect_connect),
    /** 该主机已在「受信任的连接」里时返回 true，此时不弹安全提示。 */
    isTrustedHost: (String) -> Boolean = { false },
    /** 编辑已有实例时提供；新增实例为 null。 */
    onOpenSshProfile: (() -> Unit)? = null,
    /**
     * 编辑已有实例且密码不回显时为 true：密码留空表示保留原密码，
     * 此时无法用它读取智能体列表，需要禁用并说明原因。
     */
    requirePasswordToLoadAgents: Boolean = false,
    /** 预填的登录方式。编辑实例时取它上次用过的方式。 */
    initialMode: io.qwenpaw.node.data.CredentialMode = io.qwenpaw.node.data.CredentialMode.PASSWORD,
    /** 扫码得到的配对码；非空时自动填入地址与令牌。 */
    scannedPair: io.qwenpaw.node.data.qr.TokenPair? = null,
    /** 表单已消费扫码结果。 */
    onConsumeScannedPair: () -> Unit = {},
    /** 打开扫码页；为 null 时不显示扫描按钮。 */
    onOpenScanner: (() -> Unit)? = null,
    /** 编辑已有实例时打开连接诊断；新增表单为 null。 */
    onOpenDiagnostics: (() -> Unit)? = null,
    /** 编辑已有实例的已保存地址；「选择地址」对话框只呈现这批可连接的地址。 */
    savedAddresses: List<AddressEntry> = emptyList(),
    /** 本次运行已指定的地址；null 表示自动。 */
    sessionPick: String? = null,
    /** 长期指定的地址；对话框据此显示「已指定」。 */
    preferredBaseUrl: String? = null,
    /** 只在本次运行生效的地址选择（不写配置）。 */
    onChooseSessionAddress: (String?) -> Unit = {},
    /** 长期偏好（写配置）；「自动选择」会同时清掉它。 */
    onChoosePreferredAddress: (String?) -> Unit = {},
    /** 反代验证二级页是否打开。由宿主提升，便于同时隐藏上层顶栏。 */
    proxyAuthOpen: Boolean = false,
    onProxyAuthOpenChange: (Boolean) -> Unit = {},
    onProxyAuthOverlayActiveChange: (Boolean) -> Unit = {},
    /** 为 SSH 隧道条目临时启动隧道，返回「地址 id → 本地 URL」。 */
    onEnsureTunnels: suspend (
        instanceId: String,
        entries: List<AddressEntry>,
    ) -> Map<String, String> = { _, _ -> emptyMap() },
    /** 编辑已有实例时传真实实例 id；新增时留空，由表单生成并贯穿临时隧道与提交。 */
    tunnelInstanceId: String = "",
    /** 离开表单时停掉验证用的隧道；提交成功时由实例连接流程接管。 */
    onStopTunnels: () -> Unit = {},
    /** 宿主顶栏返回时递增；表单据此决定直接退出还是先确认保存。 */
    exitRequest: Int = 0,
    onExit: () -> Unit = {},
    /** 地址子页或私钥库覆盖时通知宿主隐藏顶栏。 */
    onSubPageOpenChange: (Boolean) -> Unit = {},
) {
    // 地址统一为条目列表：新增表单也从空白开始，由「添加地址 / 添加 SSH 隧道」进入子页。
    var proxyAuthOverlayActive by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = proxyAuthOverlayActive) {
        if (proxyAuthOpen) onProxyAuthOpenChange(false)
    }
    var addresses by rememberSaveable(stateSaver = AddressEntriesSaver) {
        mutableStateOf(initialAddresses)
    }
    // 新增实例在进入表单时就确定 id：临时隧道、提交与指纹/凭据域必须一致。
    val formInstanceId: String = rememberSaveable(tunnelInstanceId) {
        tunnelInstanceId.ifBlank { java.util.UUID.randomUUID().toString() }
    }
    // SSH 条目同步拿不到 URL：验证与「能否继续」都等临时隧道拉起后再判断。
    var tunnelUrls by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var submitted by remember { mutableStateOf(false) }
    LaunchedEffect(addresses, onEnsureTunnels) {
        val wanted = addresses.filter {
            it.type == io.qwenpaw.node.data.local.AddressType.SSH &&
                !it.tunnel?.host.isNullOrBlank() && !it.tunnel?.user.isNullOrBlank() &&
                (it.tunnel?.keyId != null || !it.tunnel?.password.isNullOrBlank())
        }
        if (wanted.isEmpty()) {
            tunnelUrls = emptyMap()
        } else {
            kotlinx.coroutines.delay(600)
            tunnelUrls = onEnsureTunnels(formInstanceId, wanted)
        }
    }
    DisposableEffect(Unit) {
        // 编辑已有实例时，表单可能只是复用该实例正在运行的隧道；退出时停掉会把
        // 当前连接一起断掉。只有新增表单的临时隧道由表单负责收尾。
        onDispose { if (!submitted && tunnelInstanceId.isBlank()) onStopTunnels() }
    }
    // 提交失败后表单会留着让用户改；此时再退出仍要停掉临时隧道。
    LaunchedEffect(connecting, error) {
        if (!connecting && error != null) submitted = false
    }
    // 实例显示名。与地址别名是两件事：前者区分「家里那台」，后者只改某条地址的显示。
    var instanceName by rememberSaveable { mutableStateOf(initialName) }
    var username by rememberSaveable { mutableStateOf(initialUsername) }
    var password by rememberSaveable { mutableStateOf("") }
    // 登录方式与令牌。令牌与密码分开存：切换方式时不要把已经输入的密码当令牌用。
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    var token by rememberSaveable { mutableStateOf("") }
    // 令牌是否由本次扫码填入；编辑页据此提示「留空保留原值」的时机。
    var tokenFromScan by rememberSaveable { mutableStateOf(false) }
    var agentId by rememberSaveable { mutableStateOf(initialAgentId) }
    /** 扫到的是仅令牌二维码：需要用户补充服务器地址。 */
    var tokenOnlyScan by rememberSaveable { mutableStateOf(false) }
    // 反向代理的 HTTP Basic 凭据，收在「高级选项」里。
    var basicUser by rememberSaveable { mutableStateOf(initialBasicUser) }
    var basicPassword by rememberSaveable { mutableStateOf(initialBasicPassword) }
    val passwordVisibility = rememberSecretVisibility()

    /** 反代凭据；两个都非空才生效。 */
    fun proxyAuth(): io.qwenpaw.node.data.remote.BasicAuth? =
        io.qwenpaw.node.data.remote.BasicAuth(basicUser.trim(), basicPassword)
            .takeIf { basicUser.isNotBlank() && basicPassword.isNotBlank() }

    fun draftForSubmit(): InstanceDraft = InstanceDraft(
        addresses = addresses.map {
            it.copy(
                url = it.url.trim(),
                alias = it.alias?.trim()?.takeIf(String::isNotBlank),
            )
        }.filter {
            when (it.type) {
                io.qwenpaw.node.data.local.AddressType.DIRECT -> it.url.isNotBlank()
                io.qwenpaw.node.data.local.AddressType.SSH ->
                    !it.tunnel?.host.isNullOrBlank() && !it.tunnel?.user.isNullOrBlank()
            }
        },
        instanceName = instanceName,
        username = username,
        password = password,
        agentId = agentId.ifBlank { "default" },
        basicUser = basicUser.trim(),
        basicPassword = basicPassword,
        mode = mode,
        token = token.trim(),
        instanceId = formInstanceId,
    )

    val initialDraft = remember(
        formInstanceId,
        initialAddresses,
        initialName,
        initialUsername,
        initialAgentId,
        initialBasicUser,
        initialBasicPassword,
        initialMode,
    ) {
        InstanceDraft(
            addresses = initialAddresses,
            instanceName = initialName,
            username = initialUsername,
            agentId = initialAgentId,
            basicUser = initialBasicUser,
            basicPassword = initialBasicPassword,
            mode = initialMode,
            instanceId = formInstanceId,
        )
    }
    var askExit by remember { mutableStateOf(false) }
    var addressPicker by remember { mutableStateOf(false) }
    val addressSection = rememberAddressEntrySectionState()

    fun submit() {
        submitted = true
        onConnect(draftForSubmit())
    }

    LaunchedEffect(exitRequest) {
        if (exitRequest > 0) {
            if (formDirty(draftForSubmit(), initialDraft)) askExit = true else onExit()
        }
    }

    var agents by remember { mutableStateOf<List<AgentDto>>(emptyList()) }
    var loadingAgents by remember { mutableStateOf(false) }
    var agentError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    /** 令牌模式下本次要用的令牌：新填的优先，编辑时留空则回落到已保存的。 */
    fun activeToken(): String? = formActiveToken(mode, token, verifyToken)

    // 地址是否已验证通过。步骤 1 的勾只在验证成功后出现——
    // 只看「地址非空」会让用户以为这一步已经完成。
    var hostVerified by remember { mutableStateOf(false) }
    var verifying by remember { mutableStateOf(false) }
    var verifyingAt by remember { mutableStateOf<VerifyAttempt?>(null) }
    var verifyMessage by remember { mutableStateOf<String?>(null) }
    var verifyFailed by remember { mutableStateOf(false) }
    /** 验证失败且地址是未使用 8088 的 IP 时，待确认改写的原始地址。 */
    var portFixTargets by remember { mutableStateOf<List<String>>(emptyList()) }
    // 验证通过后检测到的安全风险。非空时弹窗，用户点「知道了」才清空。
    // 与引导式添加共用同一个对话框：两条添加路径都要提示，否则用户只会
    // 在恰好选了引导式的那一次看到提醒。
    var securityNotice by remember {
        mutableStateOf<io.qwenpaw.node.data.SecurityNotice?>(null)
    }
    // 低版本只提示、不阻断；与引导式添加共用同一套判定。
    var versionWarning by remember { mutableStateOf<String?>(null) }
    // 身份不一致时先让用户确认，确认前不算「已验证」。
    var identityWarning by remember { mutableStateOf(false) }

    /** 有效地址：直连取 URL，隧道取本次临时拉起的本地 URL。 */
    val effectiveUrls = addresses.mapNotNull { entry ->
        when (entry.type) {
            io.qwenpaw.node.data.local.AddressType.DIRECT ->
                entry.url.trim().takeIf { it.isNotBlank() }
            io.qwenpaw.node.data.local.AddressType.SSH ->
                tunnelUrls[entry.ensureId().id]?.takeIf { it.isNotBlank() }
        }
    }
    val hostBlank = effectiveUrls.isEmpty()
    val picked = agents.firstOrNull { it.id == agentId }
    // 编辑页密码不回显：留空代表保留原密码，此时没有可用的明文去读列表。
    val needsPasswordForLoad = requirePasswordToLoadAgents &&
        mode == io.qwenpaw.node.data.CredentialMode.PASSWORD &&
        password.isBlank()
    // 一行状态代替原来的四点进度条：整张表在一个页面里，进度条会让人误以为有四屏。
    val formStatus = when {
        hostBlank -> null
        picked != null -> stringResource(
            R.string.connect_status_picked,
            picked.name.ifBlank { picked.id },
        )

        agents.isNotEmpty() -> stringResource(R.string.connect_status_agents, agents.size)
        hostVerified -> stringResource(R.string.connect_status_verified)
        else -> stringResource(R.string.connect_status_unverified)
    }

    /** 地址列表变动后，之前读到的智能体与验证结果都作废。 */
    fun onAddressesChange(next: List<AddressEntry>) {
        addresses = next
        agents = emptyList()
        agentId = ""
        agentError = null
        hostVerified = false
        verifyMessage = null
        verifyFailed = false
        verifyingAt = null
        tokenOnlyScan = false
        // 风险结论描述的是上一个地址。
        securityNotice = null
        versionWarning = null
    }

    /** 只验证地址可达，不拉智能体列表。多个地址时按顺序回退。 */
    fun verifyHosts(urls: List<String> = effectiveUrls) {
        if (verifying) return
        verifying = true
        verifyMessage = null
        verifyFailed = false
        portFixTargets = emptyList()
        verifyingAt = null
        versionWarning = null
        scope.launch {
            var targets = urls
            if (targets.isEmpty()) {
                val wanted = addresses.filter {
                    it.type == io.qwenpaw.node.data.local.AddressType.SSH &&
                        entryVerifyReady(it)
                }
                if (wanted.isNotEmpty()) {
                    val started = runCatching {
                        onEnsureTunnels(formInstanceId, wanted)
                    }.getOrNull()
                    if (!started.isNullOrEmpty()) {
                        tunnelUrls = started
                        targets = addresses.mapNotNull { entry ->
                            when (entry.type) {
                                io.qwenpaw.node.data.local.AddressType.DIRECT ->
                                    entry.url.trim().takeIf { it.isNotBlank() }
                                io.qwenpaw.node.data.local.AddressType.SSH ->
                                    started[entry.ensureId().id]?.takeIf { it.isNotBlank() }
                            }
                        }
                    }
                }
            }
            if (targets.isEmpty()) {
                verifying = false
                verifyFailed = true
                verifyMessage = context.getString(R.string.address_ssh_tunnel_failed)
                return@launch
            }
            runCatching {
                onVerifyHosts(targets, proxyAuth(), { attempt -> verifyingAt = attempt }, activeToken())
            }
                .onSuccess { result ->
                    identityWarning =
                        result.identityVerdict == io.qwenpaw.node.data.IdentityVerdict.DIFFERENT
                    hostVerified = !result.proxyAuthRequired && !identityWarning
                    verifyFailed = false
                    val version = result.version
                    if (result.proxyAuthRequired) {
                        // 被反代拦住不是「连不上」：地址是通的，提示用户就地填反代凭据。
                        verifyMessage = context.getString(R.string.connect_proxy_protected)
                        verifying = false
                        verifyingAt = null
                        return@launch
                    }
                    // 命中的不是第一个地址时明确说出来，让用户知道回退生效了。
                    verifyMessage = verifyOkText(context, result, targets.firstOrNull())
                    // 地址通了不代表可以放心用：公网地址不设防等于是把整台机器交出去。
                    // 受信任的主机除外：用户已经确认过这台服务器属于自己。
                    securityNotice = io.qwenpaw.node.data.assessSecurity(
                        url = result.baseUrl,
                        loginRequired = result.needsLogin,
                    ).takeIf { it.any && !isTrustedHost(it.host) }
                    versionWarning = version.takeIf {
                        io.qwenpaw.node.data.ServerVersion.needsFullFeaturesWarning(it)
                    }
                }
                .onFailure { e ->
                    hostVerified = false
                    verifyFailed = true
                    versionWarning = null
                    val tunnelByUrl = addresses.mapNotNull { entry ->
                        val tunnel = entry.tunnel ?: return@mapNotNull null
                        tunnelUrls[entry.ensureId().id]?.let { url -> url to tunnel }
                    }.toMap()
                    verifyMessage = io.qwenpaw.node.data.terminal.TunnelFailureText.ofVerifyFailure(
                        e,
                        tunnelByUrl,
                        targets.firstOrNull(),
                        io.qwenpaw.node.data.InstanceRepository.usesHttps(
                            targets.firstOrNull().orEmpty(),
                        ),
                    )
                    portFixTargets = targets.filter {
                        io.qwenpaw.node.data.AddressPortFix.needsPortFix(it)
                    }
                }
            verifying = false
            verifyingAt = null
        }
    }

    /** 地址子页的就地验证：只测当前草稿这一条。 */
    suspend fun verifyEntry(entry: AddressEntry): AddressVerifyOutcome =
        verifyAddressEntry(
            context = context,
            entry = entry,
            instanceId = formInstanceId,
            basicAuth = proxyAuth(),
            onEnsureTunnels = onEnsureTunnels,
            verify = { hosts, basic, attempt ->
                onVerifyHosts(hosts, basic, attempt, activeToken())
            },
        )

    /**
     * 把需要补端口的地址改成 8088，并立即用新地址重试。
     *
     * 只改目标地址，保留别名与其他地址；地址列表变体较多，不能用「取第一个再写回」。
     */
    fun applyPortFix(targets: List<String>) {
        if (targets.isEmpty()) return
        val targetSet = targets.toSet()
        val next = addresses.map { entry ->
            if (entry.url.trim() in targetSet) {
                entry.copy(url = io.qwenpaw.node.data.AddressPortFix.withDefaultPort(entry.url))
            } else {
                entry
            }
        }
        addresses = next
        onAddressesChange(next)
        verifyHosts(next.map { it.url.trim() }.filter { it.isNotBlank() })
    }

    fun fetchAgents() {
        // 编辑页密码留空表示保留原密码，没有明文可用；按钮已禁用并给出说明。
        if (hostBlank || loadingAgents || needsPasswordForLoad) return
        loadingAgents = true
        agentError = null
        scope.launch {
            // 令牌能用就优先用令牌。令牌模式失败时不再回退到空账号密码：
            // 那样会把「令牌无效」伪装成「请填写账号密码」。
            val token = activeToken()?.takeIf { it.isNotBlank() }
            val tokenAttempt = if (token != null && loadAgentsWithToken != null) {
                runCatching { loadAgentsWithToken(effectiveUrls, token, proxyAuth()) }
            } else {
                null
            }
            val list = when {
                tokenAttempt?.isSuccess == true -> tokenAttempt.getOrDefault(emptyList())
                tokenAttempt?.isFailure == true && mode == io.qwenpaw.node.data.CredentialMode.TOKEN -> {
                    agentError = io.qwenpaw.node.data.remote.ErrorText.ofTokenAttempt(
                        tokenAttempt.exceptionOrNull()!!,
                    )
                    emptyList()
                }
                else -> runCatching { onLoadAgents(effectiveUrls, username, password, proxyAuth()) }
                    .onFailure { e -> agentError = io.qwenpaw.node.data.remote.ErrorText.of(e) }
                    .getOrDefault(emptyList())
            }
            agents = list
            if (list.size == 1) agentId = list.first().id
            loadingAgents = false
            // 能拉到列表说明地址一定可达，顺带把步骤 1 标记完成，
            // 这样用户不点「验证连接」、直接读列表也能推进。
            if (list.isNotEmpty()) {
                hostVerified = true
                verifyFailed = false
                verifyMessage = context.getString(R.string.connect_verify_ok)
            }
        }
    }

    // 地址已预填时自动读一次，编辑已有实例就不用再多点一下。
    // 密码留空时没有可用凭据，等用户输入后再读。
    LaunchedEffect(Unit) {
        if (initialAddresses.any { it.url.isNotBlank() } && !needsPasswordForLoad) {
            fetchAgents()
        }
    }

    /**
     * 扫码结果。
     *
     * 新实例直接换成扫到的地址（二维码里的第一条），编辑实例只换令牌——
     * 用户正在改的地址是他刚选的，不该被二维码覆盖。
     */
    LaunchedEffect(scannedPair) {
        val pair = scannedPair ?: return@LaunchedEffect
        mode = io.qwenpaw.node.data.CredentialMode.TOKEN
        token = pair.token
        tokenFromScan = true
        tokenOnlyScan = pair.addresses.isEmpty() && pair.entries.isEmpty()
        if (instanceName.isBlank()) pair.name?.let { instanceName = it }
        // 反代凭据是实例级的一对；表单里已经填过就不覆盖。
        if (basicUser.isBlank() && basicPassword.isBlank() &&
            pair.basicUser != null && pair.basicPassword != null
        ) {
            basicUser = pair.basicUser
            basicPassword = pair.basicPassword
        }
        if (initialAddresses.none { it.url.isNotBlank() }) {
            onAddressesChange(pairAddressEntries(pair))
        }
        onConsumeScannedPair()
    }

    // 表单与反代验证二级页共用同一块画面：二级页覆盖在表单之上，
    // 表单的输入、验证结果与滚动位置都不随页面切换丢失。
    Box(modifier = Modifier.fillMaxSize()) {
        QwenPage(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (showHeader) {
                Image(
                    painter = painterResource(R.mipmap.ic_launcher),
                    contentDescription = "QwenPaw Node",
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .size(72.dp)
                        .clip(RoundedCornerShape(18.dp)),
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.connect_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    // 显式给色：这一层没有 Surface 提供 LocalContentColor，
                    // 不写的话深色模式下会退到默认黑色。
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.connect_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(22.dp))
            }

            // 实例名称。放在地址上方，与地址别名在视觉上分开：
    // 名称属于「这个实例叫什么」，别名属于「这条地址叫什么」。
            io.qwenpaw.node.ui.design.QwenFieldHeader(
                label = stringResource(R.string.connect_server_name),
                hint = stringResource(R.string.connect_optional),
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = instanceName,
                onValueChange = { instanceName = it },
                placeholder = { Text(stringResource(R.string.connect_name_placeholder)) },
                singleLine = true,
                shape = RoundedCornerShape(11.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))

            io.qwenpaw.node.ui.design.QwenFieldHeader(
                label = stringResource(R.string.connect_server_address),
                hint = stringResource(R.string.connect_required),
            )
            Spacer(Modifier.height(6.dp))
            if (addresses.isEmpty()) {
                Text(
                    text = stringResource(R.string.address_list_empty),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
            }
            AddressEntryListSection(
                entries = addresses,
                onChange = { next -> onAddressesChange(next) },
                state = addressSection,
            )
            if (tokenOnlyScan) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.connect_token_only_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // 「验证连接」：只查版本，不拉智能体列表。
            // 步骤 1 的勾以验证成功为准，而非「地址非空」。
            // 列表顺序回退的说明只在 AddressListEditor 里写一次，这里不重复。
            Spacer(Modifier.height(4.dp))
            Column(modifier = Modifier.fillMaxWidth()) {
                val canVerify = addresses.any(::entryVerifyReady) && !verifying
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FormActionChip(
                        text = when {
                            verifying -> stringResource(R.string.connect_verifying)
                            hostVerified -> stringResource(R.string.connect_verified)
                            else -> stringResource(R.string.connect_verify)
                        },
                        enabled = canVerify,
                        color = when {
                            hostVerified -> MaterialTheme.colorScheme.secondary
                            canVerify -> MaterialTheme.colorScheme.primary
                            else -> io.qwenpaw.node.ui.theme.LocalCaptionColor.current
                        },
                        borderColor = if (hostVerified) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        onClick = { verifyHosts() },
                    )
                    onOpenDiagnostics?.let { open ->
                        FormActionChip(
                            text = stringResource(R.string.settings_instance_diagnostics_chip),
                            enabled = true,
                            color = MaterialTheme.colorScheme.primary,
                            onClick = open,
                        )
                    }
                    if (savedAddresses.count { it.url.isNotBlank() } > 0) {
                        FormActionChip(
                            text = stringResource(R.string.settings_instance_address_choose),
                            enabled = true,
                            color = MaterialTheme.colorScheme.primary,
                            onClick = { addressPicker = true },
                        )
                    }
                    if (verifying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                }
                val progress = verifyingAt
                val statusText = when {
                    // 多个地址逐个尝试时，把「第几个、哪条」写出来，
                    // 否则用户只看到转圈，分不清是卡住还是在回退。
                    progress != null && progress.total > 1 -> stringResource(
                        R.string.connect_verify_attempting,
                        progress.index,
                        progress.total,
                        progress.url,
                    )
                    progress != null -> stringResource(R.string.connect_verify_url, progress.url)
                    else -> verifyMessage
                }
                if (statusText != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (verifyFailed) {
                            MaterialTheme.colorScheme.error
                        } else {
                            io.qwenpaw.node.ui.theme.LocalCaptionColor.current
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            io.qwenpaw.node.ui.design.QwenFieldHeader(
                label = stringResource(R.string.connect_section_credentials),
                modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
            )
            Column {
                    // 登录方式：两种身份证明，服务端只认其中之一。
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Chip(
                            text = stringResource(R.string.connect_auth_mode_password),
                            selected = mode == io.qwenpaw.node.data.CredentialMode.PASSWORD,
                            onClick = { mode = io.qwenpaw.node.data.CredentialMode.PASSWORD },
                        )
                        Chip(
                            text = stringResource(R.string.connect_auth_mode_token),
                            selected = mode == io.qwenpaw.node.data.CredentialMode.TOKEN,
                            onClick = { mode = io.qwenpaw.node.data.CredentialMode.TOKEN },
                        )
                    }
                    Spacer(Modifier.height(12.dp))

                    if (mode == io.qwenpaw.node.data.CredentialMode.TOKEN) {
                        TokenCredentialFields(
                            token = token,
                            onTokenChange = {
                                token = it
                                tokenFromScan = false
                            },
                            scanned = tokenFromScan,
                            canScan = onOpenScanner != null,
                            onScan = onOpenScanner,
                            hasSavedToken = !verifyToken.isNullOrBlank(),
                        )
                    } else {
                        QwenFieldHeader(
                            label = stringResource(R.string.connect_username),
                            hint = stringResource(R.string.connect_optional),
                        )
                        Spacer(Modifier.height(4.dp))
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            singleLine = true,
                            shape = RoundedCornerShape(11.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        QwenFieldHeader(
                            label = stringResource(R.string.connect_password),
                            hint = stringResource(R.string.connect_optional),
                        )
                        Spacer(Modifier.height(4.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            singleLine = true,
                            visualTransformation = if (passwordVisibility.visible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                SecretVisibilityTrailingIcon(
                                    visible = passwordVisibility.visible,
                                    onToggle = passwordVisibility.toggle,
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            shape = RoundedCornerShape(11.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (mode == io.qwenpaw.node.data.CredentialMode.TOKEN) {
                            stringResource(R.string.connect_token_help)
                        } else {
                            stringResource(R.string.connect_login_hint)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    Divider()
                    NavRow(
                        icon = QwenIcons.shieldCheck,
                        title = stringResource(R.string.connect_proxy_title),
                        subtitle = if (basicUser.isNotBlank()) {
                            stringResource(R.string.connect_proxy_configured)
                        } else {
                            stringResource(R.string.connect_proxy_unconfigured)
                        },
                        onClick = { onProxyAuthOpenChange(true) },
                    )
                    if (onOpenSshProfile != null) {
                        Divider()
                        NavRow(
                            icon = QwenIcons.terminal,
                            title = stringResource(R.string.connect_ssh_title),
                            subtitle = stringResource(R.string.connect_ssh_subtitle),
                            onClick = onOpenSshProfile,
                        )
                    }
            }

            Spacer(Modifier.height(12.dp))

            // 第二步：读智能体列表
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.connect_select_agent),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                if (agents.isEmpty()) {
                    Text(
                        text = if (loadingAgents) {
                            stringResource(R.string.connect_reading)
                        } else {
                            stringResource(R.string.connect_read_list)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (hostBlank || needsPasswordForLoad) {
                            io.qwenpaw.node.ui.theme.LocalCaptionColor.current
                        } else {
                            MaterialTheme.colorScheme.secondary
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(
                                enabled = !hostBlank && !loadingAgents && !needsPasswordForLoad,
                            ) { fetchAgents() }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.connect_reload),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (needsPasswordForLoad) {
                            io.qwenpaw.node.ui.theme.LocalCaptionColor.current
                        } else {
                            MaterialTheme.colorScheme.secondary
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !loadingAgents && !needsPasswordForLoad) {
                                fetchAgents()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            if (needsPasswordForLoad) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.connect_password_needed_for_agents),
                    style = MaterialTheme.typography.labelSmall,
                    color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(6.dp))

            when {
                loadingAgents -> Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.connect_loading_agents),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                agentError != null -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(12.dp),
                ) {
                    Text(
                        text = agentError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.action_retry),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { fetchAgents() }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    ManualAgentIdField(
                        value = agentId,
                        onValueChange = { agentId = it },
                    )
                }

                agents.isEmpty() -> Column {
                    Text(
                        text = stringResource(R.string.connect_agents_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    ManualAgentIdField(
                        value = agentId,
                        onValueChange = { agentId = it },
                    )
                }

                else -> Column {
                    agents.forEach { agent ->
                        AgentRow(
                            agent = agent,
                            selected = agent.id == agentId,
                            onClick = { agentId = agent.id },
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }

            if (!saved.isNullOrEmpty() && onUseSaved != null) {
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.connect_saved_instances),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                saved.forEach { instance ->
                    SavedInstanceRow(instance = instance, onClick = { onUseSaved(instance) })
                    Spacer(Modifier.height(8.dp))
                }
            }

            Spacer(Modifier.height(14.dp))

            formStatus?.let { status ->
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelSmall,
                    color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
            }

            if (error != null) {
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
            }

            val submitEnabled = !connecting && normalizedAddresses(addresses).isNotEmpty()
            if (!submitEnabled && !connecting) {
                Text(
                    text = stringResource(R.string.address_list_empty),
                    style = MaterialTheme.typography.labelSmall,
                    color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
                )
                Spacer(Modifier.height(6.dp))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        if (!submitEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                        else MaterialTheme.colorScheme.primary,
                    )
                    .clickable(enabled = submitEnabled) { submit() }
                    .padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (connecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.connect_connecting),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(
                        text = submitLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.connect_footer_hint),
                style = MaterialTheme.typography.labelSmall,
                color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
            )
            Spacer(Modifier.height(16.dp))
        }

        securityNotice?.let { notice ->
            SecurityNoticeDialog(
                notice = notice,
                onDismiss = { securityNotice = null },
            )
        }

        if (securityNotice == null && !identityWarning) {
            versionWarning?.let { raw ->
                AlertDialog(
                    onDismissRequest = { versionWarning = null },
                    title = { Text(stringResource(R.string.wizard_version_low_title)) },
                    text = {
                        Text(
                            stringResource(
                                R.string.wizard_version_low_message,
                                raw,
                                io.qwenpaw.node.data.ServerVersion.FULL_FEATURES_MIN.label(),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { versionWarning = null }) {
                            Text(stringResource(R.string.wizard_got_it))
                        }
                    },
                )
            }
        }

        if (portFixTargets.isNotEmpty()) {
            AlertDialog(
                onDismissRequest = { portFixTargets = emptyList() },
                title = { Text(stringResource(R.string.connect_port_fix_title)) },
                text = {
                    Text(
                        stringResource(
                            R.string.connect_port_fix_message,
                            portFixTargets.first(),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val targets = portFixTargets
                            portFixTargets = emptyList()
                            applyPortFix(targets)
                        },
                    ) { Text(stringResource(R.string.connect_port_fix_apply)) }
                },
                dismissButton = {
                    TextButton(onClick = { portFixTargets = emptyList() }) {
                        Text(stringResource(R.string.connect_port_fix_keep))
                    }
                },
            )
        }

        PageOverlay(
            targetState = proxyAuthOpen.takeIf { it },
            contentKey = { Unit },
            label = "settings-proxy-auth",
            onActiveChange = { active ->
                proxyAuthOverlayActive = active
                onProxyAuthOverlayActiveChange(active)
            },
        ) {
            ProxyAuthScreen(
                initialUser = basicUser,
                onBack = { onProxyAuthOpenChange(false) },
                onSave = { user, pwd ->
                    basicUser = user
                    basicPassword = pwd
                    hostVerified = false
                    verifyMessage = null
                    verifyFailed = false
                    versionWarning = null
                    onProxyAuthOpenChange(false)
                },
                backEnabled = proxyAuthOpen,
            )
        }

        if (identityWarning) {
            AlertDialog(
                onDismissRequest = { identityWarning = false },
                title = { Text(stringResource(R.string.connect_identity_title)) },
                text = { Text(stringResource(R.string.connect_identity_message)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            identityWarning = false
                            hostVerified = true
                        },
                    ) { Text(stringResource(R.string.connect_identity_continue)) }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            identityWarning = false
                            hostVerified = false
                            versionWarning = null
                        },
                    ) { Text(stringResource(R.string.action_cancel)) }
                },
            )
        }

        AddressEntryOverlays(
            entries = addresses,
            onChange = { next -> onAddressesChange(next) },
            state = addressSection,
            currentKind = currentNetKind,
            currentSsid = currentSsid,
            onSubPageOpenChange = onSubPageOpenChange,
            onVerifyEntry = ::verifyEntry,
        )

        if (addressPicker) {
            AddressPickerDialog(
                addresses = savedAddresses,
                sessionPick = sessionPick,
                preferredBaseUrl = preferredBaseUrl,
                onChooseSession = onChooseSessionAddress,
                onChoosePreferred = onChoosePreferredAddress,
                onDismiss = { addressPicker = false },
            )
        }

        if (askExit) {
            val canSaveNow = normalizedAddresses(addresses).isNotEmpty()
            val choices = if (canSaveNow) {
                listOf(
                    stringResource(R.string.action_save),
                    stringResource(R.string.action_discard),
                )
            } else {
                listOf(stringResource(R.string.action_discard))
            }
            io.qwenpaw.node.ui.common.ChoiceDialog(
                title = stringResource(R.string.edit_unsaved_title),
                message = stringResource(R.string.edit_unsaved_message),
                choices = choices,
                onPick = { choice ->
                    askExit = false
                    if (canSaveNow && choice == 0) submit() else onExit()
                },
                onDismiss = { askExit = false },
            )
        }
    }
}

/**
 * 首次启动的连接页。
 *
 * 用三步引导而不是把整张表铺开：首次使用者不知道「实例名」「地址别名」
 * 「智能体 ID」各指什么，一次看到十几个输入框只会无从下手。
 * 已保存的实例仍列在下方——连不上时想切回旧实例，这是唯一的入口。
 */
@Composable
fun ConnectScreen(
    connecting: Boolean,
    error: String?,
    onConnect: (InstanceDraft) -> Unit,
    onLoadAgents: suspend (
        hosts: List<String>,
        username: String,
        password: String,
        basicAuth: io.qwenpaw.node.data.remote.BasicAuth?,
    ) -> List<AgentDto>,
    onVerifyHosts: suspend (
        hosts: List<String>,
        basicAuth: io.qwenpaw.node.data.remote.BasicAuth?,
        onAttempt: (VerifyAttempt) -> Unit,
    ) -> io.qwenpaw.node.data.VerifyResult,
    /** 服务端是否要求登录。引导第 2 步据此决定要不要填账号。 */
    onCheckAuth: suspend (address: String) -> Boolean,
    /** 试登录一次。返回 null 表示账号密码可用，否则是给用户看的原因。 */
    onCheckLogin: suspend (
        address: String,
        username: String,
        password: String,
        basicAuth: io.qwenpaw.node.data.remote.BasicAuth?,
    ) -> String?,
    /** 引导第 2 步即时校验令牌，失败留在本步。 */
    onCheckToken: suspend (
        hosts: List<String>,
        token: String,
        basicAuth: io.qwenpaw.node.data.remote.BasicAuth?,
    ) -> io.qwenpaw.node.data.TokenCheck,
    saved: List<InstanceConfig>,
    onUseSaved: (InstanceConfig) -> Unit,
    /** 该主机已在「受信任的连接」里时返回 true，此时不弹安全提示。 */
    isTrustedHost: (String) -> Boolean = { false },
    /** 扫码得到的配对码；非空时引导第 2 步填入令牌。 */
    scannedPair: io.qwenpaw.node.data.qr.TokenPair? = null,
    onConsumeScannedPair: () -> Unit = {},
    onOpenScanner: (() -> Unit)? = null,
    /** 扫码登录时用令牌读一次智能体列表。 */
    onLoadAgentsWithToken: suspend (
        hosts: List<String>,
        token: String,
        basicAuth: io.qwenpaw.node.data.remote.BasicAuth?,
    ) -> List<AgentDto> = { _, _, _ -> emptyList() },
    /** 扫码页是否打开；用于取消后回到入口选择。 */
    scanning: Boolean = false,
    /** 为 SSH 隧道条目临时启动隧道，返回「地址 id → 本地 URL」。 */
    onEnsureTunnels: suspend (
        instanceId: String,
        entries: List<io.qwenpaw.node.data.local.AddressEntry>,
    ) -> Map<String, String> = { _, _ -> emptyMap() },
    /** 离开向导时停掉验证用的隧道；连接成功时由实例连接流程接管。 */
    onStopTunnels: () -> Unit = {},
) {
    var entryStage by rememberSaveable {
        mutableStateOf(io.qwenpaw.node.ui.settings.ConnectEntryStage.CHOOSER)
    }
    var bridgeNoticeOpen by rememberSaveable { mutableStateOf(false) }
    val confirmBrowser = io.qwenpaw.node.ui.common.rememberBrowserConfirm()
    // 扫到码先切到向导，再让向导消费配对码；取消扫码则回选择页。
    LaunchedEffect(scanning, scannedPair) {
        entryStage = nextEntryStage(
            stage = entryStage,
            pairReceived = scannedPair != null,
            scanning = scanning,
        )
    }
    // 连接页是裸页面（没有 Scaffold 帮忙处理系统栏），自己让开状态栏与手势条。
    // 引导组件也被设置页复用，那边包在 Scaffold 里、已由 Scaffold 注入留白，
    // 所以留白必须加在这一层，不能加进 InstanceWizard 内部，否则设置页会双重留白。
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            // 键盘弹出时要把底部让开，否则滚动到底也看不到正在填的输入框。
            // 手势条与键盘取并集，避免两者高度相加后多出一段空白。
            .windowInsetsPadding(
                WindowInsets.navigationBars.union(WindowInsets.ime),
            )
            .padding(horizontal = 16.dp),
    ) {
        Image(
            painter = painterResource(R.mipmap.ic_launcher),
            contentDescription = "QwenPaw Node",
            modifier = Modifier
                .padding(top = 8.dp)
                .size(72.dp)
                .clip(RoundedCornerShape(18.dp))
                .align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.connect_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.connect_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(8.dp))

        when (entryStage) {
            io.qwenpaw.node.ui.settings.ConnectEntryStage.CHOOSER,
            io.qwenpaw.node.ui.settings.ConnectEntryStage.SCANNING,
            -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                // 首启先选路径：扫码需要服务端装配套插件，交互式不依赖任何插件。
                QwenSectionHeader(stringResource(R.string.connect_section_choose))
                val choosing = entryStage ==
                    io.qwenpaw.node.ui.settings.ConnectEntryStage.CHOOSER
                ConnectEntryCard(
                    icon = QwenIcons.scanSearch,
                    tint = MaterialTheme.colorScheme.primary,
                    title = stringResource(R.string.connect_entry_scan_title),
                    badge = null,
                    subtitle = stringResource(R.string.connect_entry_scan_sub),
                    onClick = if (choosing) {
                        { bridgeNoticeOpen = true }
                    } else {
                        null
                    },
                )
                if (entryStage == io.qwenpaw.node.ui.settings.ConnectEntryStage.SCANNING) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.connect_scan_waiting),
                        style = MaterialTheme.typography.labelSmall,
                        color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
                    )
                }
                Spacer(Modifier.height(12.dp))
                ConnectEntryCard(
                    icon = QwenIcons.sparkles,
                    tint = MaterialTheme.colorScheme.secondary,
                    title = stringResource(R.string.connect_entry_wizard_title),
                    badge = stringResource(R.string.connect_recommended),
                    subtitle = stringResource(R.string.connect_entry_wizard_sub),
                    onClick = if (choosing) {
                        {
                            entryStage =
                                io.qwenpaw.node.ui.settings.ConnectEntryStage.WIZARD
                        }
                    } else {
                        null
                    },
                )
                }
            }

            else -> InstanceWizard(
                modifier = Modifier.weight(1f),
                connecting = connecting,
                error = error,
                onFinish = onConnect,
                onCheckAuth = onCheckAuth,
                onCheckLogin = onCheckLogin,
                onCheckToken = onCheckToken,
                onLoadAgents = onLoadAgents,
                onVerifyHosts = onVerifyHosts,
                scrollable = true,
                horizontalPadding = 0.dp,
                isTrustedHost = isTrustedHost,
                scannedPair = scannedPair,
                onConsumeScannedPair = onConsumeScannedPair,
                onOpenScanner = onOpenScanner,
                onLoadAgentsWithToken = onLoadAgentsWithToken,
                onExit = {
                    entryStage = io.qwenpaw.node.ui.settings.ConnectEntryStage.CHOOSER
                },
                onEnsureTunnels = onEnsureTunnels,
                onStopTunnels = onStopTunnels,
            )
        }

        if (bridgeNoticeOpen) {
            AlertDialog(
                onDismissRequest = { bridgeNoticeOpen = false },
                title = {
                    Text(
                        text = stringResource(R.string.wizard_scan_bridge_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                text = {
                    Column {
                        Text(
                            text = stringResource(R.string.wizard_scan_bridge_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.wizard_scan_bridge_repo),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    confirmBrowser(io.qwenpaw.node.BuildConfig.BRIDGE_REPO_URL)
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            bridgeNoticeOpen = false
                            entryStage =
                                io.qwenpaw.node.ui.settings.ConnectEntryStage.SCANNING
                            onOpenScanner?.invoke()
                        },
                    ) { Text(stringResource(R.string.connect_scan_continue)) }
                },
                dismissButton = {
                    TextButton(onClick = { bridgeNoticeOpen = false }) {
                        Text(stringResource(R.string.connect_scan_cancel))
                    }
                },
            )
        }

        if (saved.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            QwenSectionHeader(stringResource(R.string.connect_saved_instances))
            saved.forEach { instance ->
                SavedInstanceRow(instance = instance, onClick = { onUseSaved(instance) })
                Spacer(Modifier.height(8.dp))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * 表单与地址子页共用的描边文字胶囊。
 *
 * 「验证连接」「连接诊断」「选择地址」三者同一观感；只靠文案与颜色区分状态，
 * 不再各自实现一套 padding 与圆角。
 */
@Composable
internal fun FormActionChip(
    text: String,
    enabled: Boolean,
    color: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    borderColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.outlineVariant,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

/**
 * 验证结论里的配套插件一句。
 *
 * 401 记为 [io.qwenpaw.node.data.plugin.BridgeStatus.Unknown]，写「未能确认」：
 * 开启了登录的服务端在验证阶段没有 token，这时说「未安装」是错的。
 */
internal fun bridgeLabel(status: io.qwenpaw.node.data.plugin.BridgeStatus): String = when (status) {
    is io.qwenpaw.node.data.plugin.BridgeStatus.Ready ->
        Texts.get(R.string.connect_bridge_ready, status.info.pluginVersion)
    io.qwenpaw.node.data.plugin.BridgeStatus.Absent -> Texts.get(R.string.connect_bridge_absent)
    io.qwenpaw.node.data.plugin.BridgeStatus.Unknown -> Texts.get(R.string.connect_bridge_unknown)
}

/**
 * 验证成功的一句话结论：服务端版本 + 配套插件。
 *
 * [attemptedUrl] 非空且与服务端实际命中不同时补「已回退到」。表单验证用多地址，
 * 地址子页的单条验证传当前条目的地址即可。
 */
internal fun verifyOkText(
    context: android.content.Context,
    result: io.qwenpaw.node.data.VerifyResult,
    attemptedUrl: String? = null,
): String {
    val version = result.version
    val message = if (version.isNotBlank()) {
        context.getString(
            R.string.connect_verify_ok_version,
            version,
            bridgeLabel(result.bridge),
        )
    } else {
        context.getString(R.string.connect_verify_ok_bridge, bridgeLabel(result.bridge))
    }
    val normalized = attemptedUrl?.let { url ->
        runCatching { io.qwenpaw.node.data.InstanceRepository.normalizeBaseUrl(url) }.getOrNull()
    }
    return if (normalized != null && result.baseUrl != normalized) {
        message + context.getString(R.string.connect_verify_fallback, result.baseUrl)
    } else {
        message
    }
}

/** 首启连接方式卡：40dp 图标底、两行副标题，窄屏与大字不溢出。 */
@Composable
private fun ConnectEntryCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    title: String,
    badge: String?,
    subtitle: String,
    onClick: (() -> Unit)?,
) {
    io.qwenpaw.node.ui.design.QwenCard(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    if (badge != null) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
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

/**
 * 步骤进度：只画圆点与连线。
 *
 * 右侧原本还有一行「第 x 步，共 N 步」的灰色小字，与圆点表达的进度完全重复；
 * 当前步骤叫什么由下方加粗的标题说明，不必再复述一遍序号。
 */
@Composable
internal fun StepIndicator(step: Int, total: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (index in 1..total) {
            StepDot(index = index, done = index < step, active = index == step)
            if (index != total) {
                StepLine(done = index < step)
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun StepDot(index: Int, done: Boolean, active: Boolean) {
    val filled = done || active
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(
                if (filled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surface,
            )
            .border(
                1.dp,
                if (filled) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outline,
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            Icon(
                imageVector = QwenIcons.check,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        } else {
            Text(
                text = "$index",
                style = MaterialTheme.typography.labelSmall,
                color = if (active) MaterialTheme.colorScheme.onPrimary
                else io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
            )
        }
    }
}

@Composable
private fun StepLine(done: Boolean) {
    Box(
        modifier = Modifier
            .width(22.dp)
            .height(1.dp)
            .background(
                if (done) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
            ),
    )
}

/**
 * 令牌输入。占位横条里放「扫描 / 粘贴」两个动作，避免再多一行按钮。
 *
 * [scanned] 为 true 时令牌来自本次扫码，界面可以据此提供「有效期至」的提示；
 * 手填的内容不做过期判断——它可能来自任意签发方式。
 */
@Composable
private fun TokenCredentialFields(
    token: String,
    onTokenChange: (String) -> Unit,
    scanned: Boolean,
    canScan: Boolean,
    onScan: (() -> Unit)?,
    hasSavedToken: Boolean,
) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val tokenVisibility = rememberSecretVisibility()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.connect_token),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.connect_optional),
            style = MaterialTheme.typography.labelSmall,
            color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
        )
    }
    Spacer(Modifier.height(4.dp))
    OutlinedTextField(
        value = token,
        onValueChange = onTokenChange,
        singleLine = true,
        placeholder = { Text(stringResource(R.string.connect_token_hint)) },
        visualTransformation = if (tokenVisibility.visible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        trailingIcon = {
            SecretVisibilityTrailingIcon(
                visible = tokenVisibility.visible,
                onToggle = tokenVisibility.toggle,
            )
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        shape = RoundedCornerShape(11.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    if (hasSavedToken && token.isBlank()) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.connect_token_keep),
            style = MaterialTheme.typography.labelSmall,
            color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
        )
    }
    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (canScan) {
            Text(
                text = stringResource(R.string.connect_token_scan),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                    .clickable { onScan?.invoke() }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
        Text(
            text = stringResource(R.string.connect_token_paste),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                .clickable {
                    val text = clipboard.getText()?.text?.trim().orEmpty()
                    if (text.isNotEmpty()) onTokenChange(text)
                    else android.widget.Toast.makeText(
                        context,
                        context.getString(R.string.connect_token_paste_empty),
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
                .padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
    if (scanned) {
        Spacer(Modifier.height(6.dp))
        io.qwenpaw.node.data.qr.TokenClaimsCodec.decodeUnverified(token)?.expiresAt?.let { epoch ->
            Text(
                text = stringResource(
                    R.string.connect_token_expiry,
                    java.time.Instant.ofEpochSecond(epoch)
                        .atZone(java.time.ZoneId.systemDefault())
                        .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd")),
                ),
                style = MaterialTheme.typography.labelSmall,
                color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
            )
        }
    }
}

@Composable
private fun ManualAgentIdField(
    value: String,
    onValueChange: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.connect_agent_id_manual),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.connect_agent_id_manual_hint),
            style = MaterialTheme.typography.labelSmall,
            color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
        )
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text("default") },
            singleLine = true,
            shape = RoundedCornerShape(11.dp),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun AgentRow(agent: AgentDto, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer
                else MaterialTheme.colorScheme.surface,
            )
            .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(11.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = agent.name.ifBlank { agent.id },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    // 同上：卡片在裸 Column 里，没有 Surface 传下 LocalContentColor。
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (agent.name.isNotBlank() && agent.name != agent.id) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = agent.id,
                        style = MaterialTheme.typography.labelSmall,
                        color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
                        maxLines = 1,
                    )
                }
            }
            val desc = agent.description.orEmpty()
            if (desc.isNotBlank()) {
                Text(
                    text = desc,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            agent.activeModel?.model?.let { model ->
                Text(
                    text = stringResource(R.string.connect_agent_model, model),
                    style = MaterialTheme.typography.labelSmall,
                    color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
                )
            }
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = QwenIcons.check,
                contentDescription = stringResource(R.string.connect_selected),
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
private fun SavedInstanceRow(instance: InstanceConfig, onClick: () -> Unit) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(11.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = instance.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(instance.labelOf(instance.primaryBaseUrl))
                    if (instance.backupCount > 0) {
                        append(
                            context.getString(
                                R.string.connect_saved_backups,
                                instance.backupCount,
                            ),
                        )
                    }
                    instance.serverVersion?.let {
                        append(context.getString(R.string.connect_saved_version, it))
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = stringResource(R.string.connect_connect),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
        )
    }
}