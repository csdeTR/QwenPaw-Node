package io.qwenpaw.node.ui.settings

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.VerifyResult
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.InstanceDraft
import io.qwenpaw.node.data.model.AgentDto
import io.qwenpaw.node.ui.common.SecretVisibilityTrailingIcon
import io.qwenpaw.node.ui.common.rememberSecretVisibility
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenFieldHeader
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import io.qwenpaw.node.ui.theme.QwenIcons

/**
 * 引导式创建实例：一步一屏，每屏只处理一件事。
 *
 * 与 [InstanceForm] 的分工：那张表是「全部字段铺开」，适合已经熟悉这个应用、
 * 想一次改很多项的人；这里是首次启动的路径，使用者不知道有哪些概念，
 * 所以拆成「地址 → 账号 → 智能体」，每步只问必要信息，下一步按钮在
 * 这一步真做完之前保持不可点。
 *
 * 引导页不提供多地址：多数人只有一个地址，把「备用地址」「回退」这类概念
 * 摆在首次启动的路径上只会让人怀疑自己是不是漏填了什么。需要多地址的人
 * 可以在设置里用填表方式再补。
 */
private val wizardAddressesSaver =
    listSaver<MutableState<List<AddressEntry>>, String>(
        save = { state -> state.value.map { Json.encodeToString(it) } },
        restore = { saved ->
            mutableStateOf(saved.map { Json.decodeFromString<AddressEntry>(it) })
        },
    )

@Composable
fun InstanceWizard(
    /** 由宿主提供的占用空间；放在 Column 里时传 `Modifier.weight(1f)`。 */
    modifier: Modifier = Modifier,
    connecting: Boolean,
    error: String?,
    onFinish: (InstanceDraft) -> Unit,
    /** 查服务端是否要求登录。异常时返回 false，按「不需要」处理。 */
    onCheckAuth: suspend (String) -> Boolean,
    /**
     * 试登录一次，判断账号密码是否可用。
     *
     * 返回 null 表示通过，否则返回要显示给用户的原因。第 2 步点「下一步」
     * 时先调它，失败就留在这一步并把原因弹出来。
     */
    onCheckLogin: suspend (
        url: String,
        username: String,
        password: String,
        basicAuth: io.qwenpaw.node.data.remote.BasicAuth?,
    ) -> String?,
    /**
     * 试探一枚尚未保存的令牌。
     *
     * 令牌模式下第 2 步点「下一步」先调它：令牌从未生效与「登录状态过期」
     * 是两件事，提前校验才能给出正确提示，而不是让第 3 步报「登录已失效」。
     */
    onCheckToken: suspend (
        hosts: List<String>,
        token: String,
        basicAuth: io.qwenpaw.node.data.remote.BasicAuth?,
    ) -> io.qwenpaw.node.data.TokenCheck,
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
    ) -> VerifyResult,
    /**
     * 是否自带滚动。
     *
     * 首次启动页在外层已经有滚动容器（它还要把「已保存的实例」接在下面），
     * 这里再套一层会两层抢手势；设置页的子页面则只有这一层，必须自己滚。
     */
    scrollable: Boolean = true,
    /** 首启外层已有 16dp 时传 8dp，使卡片距屏边与设置入口一致为 24dp。 */
    horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
    /** 该主机已在「受信任的连接」里时返回 true，此时不弹安全提示。 */
    isTrustedHost: (String) -> Boolean = { false },
    /** 扫码得到的配对码；非空时填入令牌并切到扫码登录。 */
    scannedPair: io.qwenpaw.node.data.qr.TokenPair? = null,
    /** 表单已消费扫码结果。 */
    onConsumeScannedPair: () -> Unit = {},
    /** 打开扫码页；为 null 时不显示扫描按钮。 */
    onOpenScanner: (() -> Unit)? = null,
    /** 扫码说明里的 QwenPaw Node Pair 链接；为 null 时不显示。 */
    onOpenPair: (() -> Unit)? = null,
    /** 用访问令牌读一次智能体列表，用于扫码登录的下一步。 */
    onLoadAgentsWithToken: suspend (
        hosts: List<String>,
        token: String,
        basicAuth: io.qwenpaw.node.data.remote.BasicAuth?,
    ) -> List<AgentDto> = { _, _, _ -> emptyList() },
    /** 首启时第 1 步的返回：回到扫码/交互式选择页。设置页内为 null。 */
    onExit: (() -> Unit)? = null,
    /** 为 SSH 隧道条目临时启动隧道，返回「地址 id → 本地 URL」。 */
    onEnsureTunnels: suspend (
        instanceId: String,
        entries: List<io.qwenpaw.node.data.local.AddressEntry>,
    ) -> Map<String, String> = { _, _ -> emptyMap() },
    /** 离开向导时停掉为验证临时拉起的隧道；完成连接时不调用。 */
    onStopTunnels: () -> Unit = {},
    /** 地址子页或私钥库覆盖时通知宿主隐藏顶栏。 */
    onSubPageOpenChange: (Boolean) -> Unit = {},
) {
    var step by rememberSaveable { mutableStateOf(1) }
    val addressSection = rememberAddressEntrySectionState()

    // 进入向导时就确定实例 id：临时隧道、正式连接、凭据与主机指纹都按它存取，
    // 否则正式连接会生成新 id，刚信任的指纹在另一个域下读不到。
    val draftInstanceId: String = rememberSaveable {
        java.util.UUID.randomUUID().toString()
    }

    // 第 1 步
    // 地址统一为条目列表：从空白开始，由「添加地址 / 添加 SSH 隧道」进入子页。
    var addresses by rememberSaveable(saver = wizardAddressesSaver) {
        mutableStateOf(emptyList())
    }
    var tunnelUrls by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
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
            tunnelUrls = onEnsureTunnels(draftInstanceId, wanted)
        }
    }
    // 完成连接后隧道由实例连接流程接管；中途退出则要停掉验证用的临时隧道。
    var finished by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose { if (!finished) onStopTunnels() }
    }
    // 连接失败后向导会留在原地；此时再退出仍要停掉临时隧道。
    LaunchedEffect(error) {
        if (error != null) finished = false
    }
    var instanceName by rememberSaveable { mutableStateOf("") }
    var verifying by remember { mutableStateOf(false) }
    var verified by remember { mutableStateOf(false) }
    var verifyMessage by remember { mutableStateOf<String?>(null) }
    var verifyFailed by remember { mutableStateOf(false) }
    // 验证通过后检测到的安全风险。非空时弹窗，用户点「知道了」才清空。
    var securityNotice by remember { mutableStateOf<io.qwenpaw.node.data.SecurityNotice?>(null) }
    // 低版本只提示、不阻断；两段弹窗按安全提示优先显示。
    var versionWarning by remember { mutableStateOf<String?>(null) }
    // 反向代理的 HTTP Basic 凭据。验证时被发现需要（proxyAuthRequired）就自动展开。
    var basicUser by remember { mutableStateOf("") }
    var basicPassword by remember { mutableStateOf("") }
    var proxyExpanded by remember { mutableStateOf(false) }
    var proxyRequired by remember { mutableStateOf(false) }

    // 第 2 步
    var checkingAuth by remember { mutableStateOf(false) }
    var needsLogin by remember { mutableStateOf<Boolean?>(null) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    // 登录方式：扫码优先，账号密码作为原有路径保留。
    var loginMode by remember {
        mutableStateOf(io.qwenpaw.node.data.CredentialMode.TOKEN)
    }
    var accessToken by remember { mutableStateOf("") }
    // 点「下一步」时正在试登录。与 checkingAuth 分开：前者是进这一步的自动判定，
    // 后者是用户主动触发的校验，两者都可能阻塞按钮。
    var checkingLogin by remember { mutableStateOf(false) }
    var loginIssue by remember { mutableStateOf<String?>(null) }

    // 第 3 步
    var agents by remember { mutableStateOf<List<AgentDto>>(emptyList()) }
    var loadingAgents by remember { mutableStateOf(false) }
    var agentError by remember { mutableStateOf<String?>(null) }
    var agentId by remember { mutableStateOf("") }
    var manualId by remember { mutableStateOf(false) }
    var manualText by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val keyStore = remember(context) { io.qwenpaw.node.data.terminal.SshKeyStore(context) }

    fun hosts(): List<String> = addresses.mapNotNull { entry ->
        when (entry.type) {
            io.qwenpaw.node.data.local.AddressType.DIRECT -> entry.url.trim().takeIf { it.isNotBlank() }
            io.qwenpaw.node.data.local.AddressType.SSH ->
                tunnelUrls[entry.ensureId().id]?.takeIf { it.isNotBlank() }
        }
    }
    fun primaryHost(): String = hosts().firstOrNull().orEmpty()

    /** 地址一改动，上一轮验证、登录判定与风险结论全部作废。 */
    fun applyAddresses(next: List<io.qwenpaw.node.data.local.AddressEntry>) {
        addresses = next
        verified = false
        verifyMessage = null
        verifyFailed = false
        needsLogin = null
        securityNotice = null
        versionWarning = null
    }

    fun draft(): InstanceDraft = InstanceDraft(
        addresses = addresses.map {
            it.copy(url = it.url.trim(), alias = it.alias?.trim()?.takeIf(String::isNotBlank))
        }.filter {
            when (it.type) {
                io.qwenpaw.node.data.local.AddressType.DIRECT -> it.url.isNotBlank()
                io.qwenpaw.node.data.local.AddressType.SSH ->
                    !it.tunnel?.host.isNullOrBlank() && !it.tunnel?.user.isNullOrBlank()
            }
        },
        instanceName = instanceName.trim(),
        username = username.trim(),
        password = password,
        agentId = agentId.ifBlank { "default" },
        basicUser = basicUser.trim(),
        basicPassword = basicPassword,
        mode = loginMode,
        token = accessToken,
        instanceId = draftInstanceId,
    )

    /** 反代凭据；两个都非空才生效。 */
    fun proxyAuth(): io.qwenpaw.node.data.remote.BasicAuth? =
        io.qwenpaw.node.data.remote.BasicAuth(basicUser.trim(), basicPassword)
            .takeIf { basicUser.isNotBlank() && basicPassword.isNotBlank() }

    /** 地址子页的就地验证：只测当前草稿这一条。 */
    suspend fun verifyEntry(entry: io.qwenpaw.node.data.local.AddressEntry): AddressVerifyOutcome =
        verifyAddressEntry(
            context = context,
            entry = entry,
            instanceId = draftInstanceId,
            basicAuth = proxyAuth(),
            onEnsureTunnels = onEnsureTunnels,
            verify = { hosts, basic, attempt -> onVerifyHosts(hosts, basic, attempt) },
        )

    fun verify() {
        if (verifying) return
        verifying = true
        verifyMessage = null
        verifyFailed = false
        versionWarning = null
        scope.launch {
            val wanted = addresses.filter {
                it.type == io.qwenpaw.node.data.local.AddressType.SSH &&
                    entryVerifiable(it)
            }
            var targets = hosts()
            if (targets.isEmpty() && wanted.isNotEmpty()) {
                val started = runCatching { onEnsureTunnels(draftInstanceId, wanted) }.getOrNull()
                if (!started.isNullOrEmpty()) {
                    tunnelUrls = started
                    targets = hosts()
                }
            }
            if (targets.isEmpty()) {
                verifying = false
                verifyFailed = true
                verifyMessage = context.getString(R.string.address_ssh_tunnel_failed)
                return@launch
            }
            runCatching { onVerifyHosts(targets, proxyAuth()) {} }
                .onSuccess { result ->
                    verified = !result.proxyAuthRequired
                    verifyFailed = false
                    proxyRequired = result.proxyAuthRequired
                    if (result.proxyAuthRequired) {
                        // 不是「连不上」：地址是通的，被反代拦住了。就地展开凭据输入，
                        // 比让用户回到地址那一步重填有用得多。
                        proxyExpanded = true
                        verifyMessage = context.getString(R.string.wizard_proxy_protected)
                    } else {
                        verifyMessage = buildString {
                            append(
                                if (result.version.isNotBlank()) {
                                    context.getString(
                                        R.string.wizard_verify_ok_version,
                                        result.version,
                                        bridgeLabel(result.bridge),
                                    )
                                } else {
                                    context.getString(
                                        R.string.wizard_verify_ok_bridge,
                                        bridgeLabel(result.bridge),
                                    )
                                },
                            )
                        }
                    }
                    // 验证已经顺带查过 `/api/auth/status`，而且带着反代凭据。
                    // 第 2 步不再重复查：反代开启 `auth_basic` 时，不带凭据的那一次
                    // 必然 401，会被误判成「不需要登录」，于是第 2 步被跳过、
                    // 直接进第 3 步报错。
                    needsLogin = result.needsLogin
                    // 地址通不通只是第一步：公网地址若不设防，等于是把整台机器
                    // 交出去。提示放在这里而不是「完成」之后，因为这是唯一一个
                    // 用户还愿意回头改地址或补凭据的时刻。
                    securityNotice = if (result.proxyAuthRequired) {
                        null
                    } else {
                        io.qwenpaw.node.data.assessSecurity(
                            url = result.baseUrl,
                            loginRequired = result.needsLogin,
                        ).takeIf { it.any && !isTrustedHost(it.host) }
                    }
                    versionWarning = if (result.proxyAuthRequired) {
                        null
                    } else {
                        result.version.takeIf {
                            io.qwenpaw.node.data.ServerVersion.needsFullFeaturesWarning(it)
                        }
                    }
                }
                .onFailure { e ->
                    verified = false
                    verifyFailed = true
                    versionWarning = null
                    val tunnelByUrl = addresses.mapNotNull { entry ->
                        val tunnel = entry.tunnel ?: return@mapNotNull null
                        tunnelUrls[entry.ensureId().id]?.let { url -> url to tunnel }
                    }.toMap()
                    verifyMessage = io.qwenpaw.node.data.terminal.TunnelFailureText.ofVerifyFailure(
                        e,
                        tunnelByUrl,
                        primaryHost(),
                        io.qwenpaw.node.data.InstanceRepository.usesHttps(primaryHost()),
                    )
                }
            verifying = false
        }
    }

    fun loadAgents() {
        if (loadingAgents) return
        loadingAgents = true
        agentError = null
        scope.launch {
            runCatching {
                if (loginMode == io.qwenpaw.node.data.CredentialMode.TOKEN) {
                    onLoadAgentsWithToken(hosts(), accessToken, proxyAuth())
                } else {
                    onLoadAgents(hosts(), username, password, proxyAuth())
                }
            }
                .onSuccess { list ->
                    agents = list
                    if (list.size == 1) agentId = list.first().id
                }
                .onFailure { e ->
                    agentError = if (loginMode == io.qwenpaw.node.data.CredentialMode.TOKEN) {
                        io.qwenpaw.node.data.remote.ErrorText.ofTokenAttempt(e)
                    } else {
                        io.qwenpaw.node.data.remote.ErrorText.of(e)
                    }
                }
            loadingAgents = false
        }
    }

    // 扫码结果：填入令牌、切到扫码登录；第 1 步还没有地址时用二维码里的第一条。
    LaunchedEffect(scannedPair) {
        val pair = scannedPair ?: return@LaunchedEffect
        loginMode = io.qwenpaw.node.data.CredentialMode.TOKEN
        accessToken = pair.token
        if (instanceName.isBlank()) pair.name?.let { instanceName = it }
        if (basicUser.isBlank() && basicPassword.isBlank() &&
            pair.basicUser != null && pair.basicPassword != null
        ) {
            basicUser = pair.basicUser
            basicPassword = pair.basicPassword
        }
        if (addresses.all { it.url.isBlank() } &&
            (pair.entries.isNotEmpty() || pair.addresses.isNotEmpty())
        ) {
            addresses = pairAddressEntries(pair)
            verified = false
            needsLogin = null
        }
        onConsumeScannedPair()
    }

    // 进入第 2 步时先问服务端要不要登录；不需要就直接推到第 3 步。
    //
    // 「是否已判定」与「是否要跳走」是两件事，不能因为缓存命中就整体跳过。
    // 此前写成 `if (needsLogin != null) return`，于是从第 3 步点「上一步」回到第 2 步时
    // 既不再自动跳到第 3 步，又因为 `needsLogin == false` 不渲染输入框，
    // 「下一步」的前提（账号密码非空）永远无法满足——第 2 步成了死页面。
    LaunchedEffect(step, loginMode, needsLogin) {
        if (step != 2) return@LaunchedEffect
        val fresh = needsLogin == null
        if (fresh) {
            checkingAuth = true
            needsLogin = runCatching { onCheckAuth(primaryHost()) }.getOrDefault(false)
            checkingAuth = false
        }
        if (wizardAutoSkip(needsLogin, loginMode)) {
            // 只在首次判定时提示；从第 3 步返回时不再重复弹，避免每次返回都被打断。
            if (fresh) {
                Toast.makeText(
                    context,
                    context.getString(R.string.wizard_skip_login_toast),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            step = 3
        }
    }

    // 进入第 3 步自动读一次列表；已经有列表时不重复请求。
    LaunchedEffect(step) {
        if (step == 3 && agents.isEmpty() && !loadingAgents) loadAgents()
    }

    Box(modifier = modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = horizontalPadding, vertical = 16.dp),
    ) {        StepIndicator(step = step, total = 3)
        Spacer(Modifier.height(18.dp))
        QwenCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = when (step) {
                        1 -> stringResource(R.string.wizard_title_server)
                        2 -> stringResource(R.string.wizard_title_login)
                        else -> stringResource(R.string.wizard_title_agent)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when (step) {
                        1 -> stringResource(R.string.wizard_subtitle_server)
                        2 -> stringResource(R.string.wizard_subtitle_login)
                        else -> stringResource(R.string.wizard_subtitle_agent)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))

                when (step) {
            1 -> StepServer(
                addresses = addresses,
                addressSection = addressSection,
                onAddresses = ::applyAddresses,
                instanceName = instanceName,
                onInstanceName = { instanceName = it },
                basicUser = basicUser,
                onBasicUser = {
                    basicUser = it
                    // 凭据一改，上一轮验证结论与「反代拦住」的判定都作废，
                    // 否则改完账号不点验证也能点「下一步」。
                    verified = false
                    verifyMessage = null
                    verifyFailed = false
                    needsLogin = null
                    versionWarning = null
                },
                basicPassword = basicPassword,
                onBasicPassword = {
                    basicPassword = it
                    verified = false
                    verifyMessage = null
                    verifyFailed = false
                    needsLogin = null
                    versionWarning = null
                },
                proxyExpanded = proxyExpanded,
                onToggleProxy = { proxyExpanded = !proxyExpanded },
                proxyRequired = proxyRequired,
                verifying = verifying,
                verified = verified,
                verifyMessage = verifyMessage,
                verifyFailed = verifyFailed,
                onVerify = { verify() },
            )

            2 -> StepLogin(
                checking = checkingAuth || checkingLogin,
                needsLogin = needsLogin == true,
                authDisabled = needsLogin == false,
                mode = loginMode,
                onMode = {
                    loginMode = it
                    loginIssue = null
                },
                username = username,
                onUsername = { username = it },
                password = password,
                onPassword = { password = it },
                token = accessToken,
                onToken = { accessToken = it },
                canScan = onOpenScanner != null,
                onScan = { onOpenScanner?.invoke() },
                onOpenPair = onOpenPair,
            )

            else -> StepAgent(
                loading = loadingAgents,
                error = agentError,
                agents = agents,
                selectedId = agentId,
                onPick = { agentId = it },
                onRetry = { loadAgents() },
                manual = manualId,
                onToggleManual = { manualId = !manualId },
                manualText = manualText,
                onManualText = {
                    manualText = it
                    agentId = it.trim()
                },
            )
        }

                if (error != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        val canNext = when (step) {
            // 名称是可选项：留空时由 InstanceDraft.resolvedName() 回落到地址，
            // 与「填表添加」的名称字段口径一致。硬条件只有地址验证通过。
            // 检测到安全风险时先要求读完提示（对话框未确认前这一步不可点），
            // 否则「下一步」会被用户直接点掉，提示等于没出现过。
            1 -> verified && hosts().isNotEmpty() && !verifying && securityNotice == null
            2 -> wizardSecondStepCanAdvance(
                loginMode,
                needsLogin,
                accessToken,
                username,
                password,
            ) && !checkingAuth && !checkingLogin

            else -> agentId.isNotBlank() && !connecting
        }
        WizardButton(
            text = when (step) {
                1 -> stringResource(R.string.action_next)
                2 -> stringResource(R.string.action_next)
                else -> if (connecting) {
                    stringResource(R.string.wizard_connecting)
                } else {
                    stringResource(R.string.action_done)
                }
            },
            enabled = canNext,
            busy = connecting || checkingLogin,
            onClick = {
                when (step) {
                    1 -> step = 2
                    // 令牌也在本步校验：令牌从未生效与「登录状态过期」是两件事，
                    // 留到第 3 步只会报一句误导的「登录已失效」。
                    2 -> if (checkingLogin) {
                        return@WizardButton
                    } else if (needsLogin == false) {
                        // 鉴权关闭时两种模式都没有可校验的凭据，直接进入下一步。
                        step = 3
                    } else if (loginMode == io.qwenpaw.node.data.CredentialMode.TOKEN) {
                        checkingLogin = true
                        loginIssue = null
                        scope.launch {
                            val check = runCatching {
                                onCheckToken(hosts(), accessToken, proxyAuth())
                            }.getOrElse { e ->
                                io.qwenpaw.node.data.TokenCheck.Invalid(
                                    io.qwenpaw.node.data.remote.ErrorText.of(e),
                                )
                            }
                            checkingLogin = false
                            when (check) {
                                is io.qwenpaw.node.data.TokenCheck.Valid -> step = 3

                                is io.qwenpaw.node.data.TokenCheck.AuthDisabled -> {
                                    // 服务端没开登录时令牌不参与校验，说明一句再放行。
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.wizard_token_unverified),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    step = 3
                                }

                                is io.qwenpaw.node.data.TokenCheck.Invalid ->
                                    loginIssue = check.reason

                                is io.qwenpaw.node.data.TokenCheck.ProxyAuthRequired -> {
                                    proxyExpanded = true
                                    loginIssue = context.getString(R.string.connect_proxy_protected)
                                }
                            }
                        }
                    } else {
                        checkingLogin = true
                        loginIssue = null
                        scope.launch {
                            val failure = runCatching {
                                onCheckLogin(
                                    primaryHost(),
                                    username.trim(),
                                    password,
                                    proxyAuth(),
                                )
                            }.getOrElse { e ->
                                io.qwenpaw.node.data.remote.ErrorText.of(e)
                            }
                            checkingLogin = false
                            if (failure == null) step = 3 else loginIssue = failure
                        }
                    }
                    else -> {
                        finished = true
                        onFinish(draft())
                    }
                }
            },
        )
        Spacer(Modifier.height(8.dp))
        if (step > 1) {
            Text(
                text = stringResource(R.string.action_previous),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .clickable(enabled = !connecting && !checkingLogin) {
                        step = wizardBackStep(step, needsLogin)
                    }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            )
        } else if (onExit != null) {
            Text(
                text = stringResource(R.string.connect_entry_back),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .clickable(enabled = !connecting) { onExit() }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
    }
    AddressEntryOverlays(
        entries = addresses,
        onChange = ::applyAddresses,
        state = addressSection,
        currentKind = io.qwenpaw.node.data.NetworkMonitor.Snapshot.KIND_OTHER,
        currentSsid = null,
        onSubPageOpenChange = onSubPageOpenChange,
        onVerifyEntry = ::verifyEntry,
    )
    }

    securityNotice?.let { notice ->
        SecurityNoticeDialog(
            notice = notice,
            onDismiss = { securityNotice = null },
        )
    }

    if (securityNotice == null) {
        versionWarning?.let { raw ->
            androidx.compose.material3.AlertDialog(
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
                    androidx.compose.material3.TextButton(
                        onClick = { versionWarning = null },
                    ) {
                        Text(stringResource(R.string.wizard_got_it))
                    }
                },
            )
        }
    }

    // 账号密码被服务端拒绝时就地弹出来，用户改完再点一次「下一步」。
    // 不用行内错误：第 2 步的内容区会被滚动推走，弹窗不会看丢。
    loginIssue?.let { issue ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { loginIssue = null },
            title = { Text(stringResource(R.string.wizard_login_failed)) },
            text = { Text(issue, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { loginIssue = null }) {
                    Text(stringResource(R.string.wizard_got_it))
                }
            },
        )
    }

    val keyTunnels = addresses.indices.filter { index ->
        val entry = addresses.getOrNull(index) ?: return@filter false
        entry.type == io.qwenpaw.node.data.local.AddressType.SSH &&
            entry.tunnel?.auth == io.qwenpaw.node.data.terminal.SshAuthType.KEY &&
            entry.tunnel?.keyId == null
    }
    if (scannedPair != null && keyTunnels.isNotEmpty()) {
        val keys = keyStore.list()
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { onConsumeScannedPair() },
            title = { Text(stringResource(R.string.wizard_tunnel_keys_title)) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.wizard_tunnel_keys_intro),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    keyTunnels.forEach { index ->
                        val entry = addresses[index]
                        val copy = entry.tunnel ?: return@forEach
                        Spacer(Modifier.height(8.dp))
                        val currentId = copy.keyId
                        val currentLabel = currentId?.let { keyStore.meta(it)?.label }
                        Text(
                            text = copy.host + "  " +
                                (currentLabel ?: stringResource(R.string.wizard_tunnel_keys_pick)),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (keys.isEmpty()) return@clickable
                                    val next = keys.getOrNull(
                                        (keys.indexOfFirst { it.id == currentId } + 1).mod(keys.size),
                                    ) ?: keys.first()
                                    addresses = addresses.toMutableList().also { list ->
                                        list[index] = entry.copy(tunnel = copy.copy(keyId = next.id))
                                    }
                                }
                                .padding(vertical = 6.dp),
                        )
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    enabled = keyTunnels.all { addresses[it].tunnel?.keyId != null },
                    onClick = { onConsumeScannedPair() },
                ) { Text(stringResource(R.string.wizard_tunnel_keys_ready)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { onConsumeScannedPair() }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

/**
 * 公网地址的安全风险提示。
 *
 * 两条风险分成两个对话框，按严重程度依次出现：先「未启用登录」，关掉之后才是
 * 「通信内容未加密」。两者的处置不同（一条去服务端开启登录认证，一条配证书或
 * 反向代理），合在一个长对话框里时，用户往往只看前半段就点掉。
 *
 * 「文档」只在登录这一条上出现：官方文档的该锚点讲的是 Web 登录认证，
 * 与证书配置不是同一篇内容，挂在 TLS 那条上会把人带到错误的位置。
 */
@Composable
internal fun SecurityNoticeDialog(
    notice: io.qwenpaw.node.data.SecurityNotice,
    onDismiss: () -> Unit,
) {
    var stage by remember(notice) {
        mutableStateOf(if (notice.exposed) SecurityStage.AUTH else SecurityStage.TLS)
    }
    // 关掉登录这一条后，如果还存在明文传输，接着弹第二条；否则退出。
    val advance = {
        if (stage == SecurityStage.AUTH && notice.noTls) {
            stage = SecurityStage.TLS
        } else {
            onDismiss()
        }
    }
    val confirmBrowser = io.qwenpaw.node.ui.common.rememberBrowserConfirm()
    val docUrl = "https://qwenpaw.agentscope.io/docs/security" +
        "#Web-%E7%99%BB%E5%BD%95%E8%AE%A4%E8%AF%81"

    when (stage) {
        SecurityStage.AUTH -> androidx.compose.material3.AlertDialog(
            onDismissRequest = advance,
            title = { Text(stringResource(R.string.wizard_security_title)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.wizard_security_auth_body, notice.host),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.wizard_security_auth_advice),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TrustedHostHint()
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = advance) {
                    Text(stringResource(R.string.wizard_got_it))
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        confirmBrowser(docUrl)
                        advance()
                    },
                ) { Text(stringResource(R.string.wizard_doc)) }
            },
        )

        SecurityStage.TLS -> androidx.compose.material3.AlertDialog(
            onDismissRequest = advance,
            title = { Text(stringResource(R.string.wizard_security_tls_title)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.wizard_security_tls_body),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.wizard_security_tls_advice),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TrustedHostHint()
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = advance) {
                    Text(stringResource(R.string.wizard_got_it))
                }
            },
        )
    }
}

private enum class SecurityStage { AUTH, TLS }

/**
 * 安全弹窗底部的「受信任的连接」去处。
 *
 * 两个阶段都要给这一句：无论用户是被哪条风险拦下的，只要这台服务器是自己的，
 * 处置方式就是同一条。不做成可点击跳转——弹窗可能在连接前出现，此时设置页不可达。
 */
@Composable
private fun TrustedHostHint() {
    Spacer(Modifier.height(10.dp))
    Text(
        text = stringResource(R.string.wizard_trusted_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * 点「上一步」时应当回到的步骤。
 *
 * 第 2 步在「服务端未开启 Web 登录认证」时是**不可停留**的：`LaunchedEffect` 会立刻
 * 把页面推回第 3 步，而第 2 步又没有输入框可填。此时从第 3 步返回若落在第 2 步，
 * 用户只会看到画面闪一下又被送回原处。因此这种情况下直接回第 1 步。
 *
 * 抽成纯函数是为了让「哪种组合回哪一步」可以脱离 Compose 断言。
 */
internal fun wizardBackStep(step: Int, needsLogin: Boolean?): Int = when {
    step <= 1 -> 1
    step == 3 && needsLogin == false -> 1
    else -> step - 1
}

/** 服务端没开鉴权时，第 2 步无论令牌还是密码模式都不应停留。 */
internal fun wizardAutoSkip(
    needsLogin: Boolean?,
    mode: io.qwenpaw.node.data.CredentialMode,
): Boolean = needsLogin == false

/** 第 2 步「下一步」是否可点；鉴权关闭时允许空凭据。 */
internal fun wizardSecondStepCanAdvance(
    mode: io.qwenpaw.node.data.CredentialMode,
    needsLogin: Boolean?,
    token: String,
    username: String,
    password: String,
): Boolean {
    if (needsLogin == false) return true
    return when (mode) {
        io.qwenpaw.node.data.CredentialMode.TOKEN -> token.isNotBlank()
        io.qwenpaw.node.data.CredentialMode.PASSWORD ->
            needsLogin == true && username.isNotBlank() && password.isNotBlank()
    }
}

/** 第 1 步：实例名与一组地址。地址与别名用同一套卡片，不再分成两层。 */
@Composable
private fun StepServer(
    addresses: List<io.qwenpaw.node.data.local.AddressEntry>,
    addressSection: AddressEntrySectionState,
    onAddresses: (List<io.qwenpaw.node.data.local.AddressEntry>) -> Unit,
    instanceName: String,
    onInstanceName: (String) -> Unit,
    basicUser: String,
    onBasicUser: (String) -> Unit,
    basicPassword: String,
    onBasicPassword: (String) -> Unit,
    proxyExpanded: Boolean,
    onToggleProxy: () -> Unit,
    /** 反代确实在要凭据：此时折叠项默认展开并给一句说明。 */
    proxyRequired: Boolean,
    verifying: Boolean,
    verified: Boolean,
    verifyMessage: String?,
    verifyFailed: Boolean,
    onVerify: () -> Unit,
) {
    val proxyPasswordVisibility = rememberSecretVisibility()
    // 名称在上、地址与别名收在同一个灰框里：与填表添加的步骤 1 同构，
    // 两处填的是同一批字段，排版不同会让人以为其中一个少填了什么。
    QwenFieldHeader(
        label = stringResource(R.string.wizard_server_name),
    )
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(
        value = instanceName,
        onValueChange = onInstanceName,
        placeholder = { Text(stringResource(R.string.wizard_name_placeholder)) },
        singleLine = true,
        shape = RoundedCornerShape(11.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text = stringResource(R.string.wizard_name_hint),
        style = MaterialTheme.typography.labelSmall,
        color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
    )
    Spacer(Modifier.height(14.dp))

    QwenFieldHeader(
        label = stringResource(R.string.wizard_server_address),
        hint = stringResource(R.string.wizard_required),
    )
    Spacer(Modifier.height(6.dp))
    AddressEntryListSection(
        entries = addresses,
        onChange = onAddresses,
        state = addressSection,
    )
    Spacer(Modifier.height(10.dp))
    // 反向代理验证收在折叠项里：多数人没有反代，把它铺开会让第 1 步多出两个
    // 用不到的输入框。只有验证时真的被拦住，才自动展开并给说明。
    Text(
        text = if (proxyExpanded) {
            stringResource(R.string.wizard_proxy_collapse)
        } else {
            stringResource(R.string.wizard_proxy_expand)
        },
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onToggleProxy)
            .padding(horizontal = 4.dp, vertical = 4.dp),
    )
    if (proxyExpanded) {
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (proxyRequired) {
                stringResource(R.string.wizard_proxy_required)
            } else {
                stringResource(R.string.wizard_proxy_hint)
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (proxyRequired) {
                MaterialTheme.colorScheme.secondary
            } else {
                io.qwenpaw.node.ui.theme.LocalCaptionColor.current
            },
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = basicUser,
            onValueChange = onBasicUser,
            placeholder = { Text(stringResource(R.string.wizard_proxy_user)) },
            singleLine = true,
            shape = RoundedCornerShape(11.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = basicPassword,
            onValueChange = onBasicPassword,
            placeholder = { Text(stringResource(R.string.wizard_proxy_password)) },
            singleLine = true,
            visualTransformation = if (proxyPasswordVisibility.visible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            trailingIcon = {
                SecretVisibilityTrailingIcon(
                    visible = proxyPasswordVisibility.visible,
                    onToggle = proxyPasswordVisibility.toggle,
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            shape = RoundedCornerShape(11.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.wizard_proxy_both_hint),
            style = MaterialTheme.typography.labelSmall,
            color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
        )
    }

    Spacer(Modifier.height(16.dp))
    val canVerify = addressesVerifiable(addresses) && !verifying
    OutlinedButton(
        onClick = onVerify,
        enabled = canVerify,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = if (verified) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.primary
            },
        ),
    ) {
        if (verifying) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = when {
                verifying -> stringResource(R.string.wizard_verifying)
                verified -> stringResource(R.string.wizard_verified)
                else -> stringResource(R.string.wizard_verify)
            },
            style = MaterialTheme.typography.labelLarge,
        )
        if (verified) {
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = QwenIcons.check,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.secondary,
            )
        }
    }
    if (verifyMessage != null) {
        Spacer(Modifier.height(8.dp))
        val success = verified && !verifyFailed
        val background = when {
            success -> MaterialTheme.colorScheme.secondaryContainer
            verifyFailed -> MaterialTheme.colorScheme.errorContainer
            else -> MaterialTheme.colorScheme.surfaceVariant
        }
        val content = when {
            success -> MaterialTheme.colorScheme.onSecondaryContainer
            verifyFailed -> MaterialTheme.colorScheme.onErrorContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        Text(
            text = verifyMessage,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(background)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}

/**
 * 第 2 步：扫码登录优先，账号密码作为原有方式保留。
 *
 * 扫码一次即取得地址与令牌，不需要在手机上输入密码；令牌由 Web 控制台的
 * 「设备配对」签发，依赖配套插件 0.4.3 及以上。
 */
@Composable
private fun StepLogin(
    checking: Boolean,
    needsLogin: Boolean,
    authDisabled: Boolean = false,
    mode: io.qwenpaw.node.data.CredentialMode,
    onMode: (io.qwenpaw.node.data.CredentialMode) -> Unit,
    username: String,
    onUsername: (String) -> Unit,
    password: String,
    onPassword: (String) -> Unit,
    token: String,
    onToken: (String) -> Unit,
    canScan: Boolean,
    onScan: () -> Unit,
    onOpenPair: (() -> Unit)? = null,
) {
    val confirmBrowser = io.qwenpaw.node.ui.common.rememberBrowserConfirm()
    val tokenVisibility = rememberSecretVisibility()
    val passwordVisibility = rememberSecretVisibility()
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        Chip(
            text = stringResource(R.string.wizard_login_mode_scan),
            selected = mode == io.qwenpaw.node.data.CredentialMode.TOKEN,
            onClick = { onMode(io.qwenpaw.node.data.CredentialMode.TOKEN) },
        )
        Chip(
            text = stringResource(R.string.wizard_login_mode_password),
            selected = mode == io.qwenpaw.node.data.CredentialMode.PASSWORD,
            onClick = { onMode(io.qwenpaw.node.data.CredentialMode.PASSWORD) },
        )
    }
    Spacer(Modifier.height(14.dp))
    if (authDisabled) {
        Text(
            text = stringResource(R.string.wizard_auth_disabled_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary,
        )
        Spacer(Modifier.height(10.dp))
    }

    if (mode == io.qwenpaw.node.data.CredentialMode.TOKEN) {
        // 首次使用的人容易以为 QwenPaw 本身就能发这枚令牌；把依赖放在最前面、
        // 用带底色与边框的提示卡，不依赖用户去读文档。
        BridgeScanNotice(
            onOpenRepo = { confirmBrowser(io.qwenpaw.node.BuildConfig.BRIDGE_REPO_URL) },
            onOpenPair = onOpenPair,
        )
        Spacer(Modifier.height(12.dp))
        if (canScan) {
            OutlinedTextField(
                value = token,
                onValueChange = onToken,
                singleLine = true,
                placeholder = { Text(stringResource(R.string.wizard_scan_placeholder)) },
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
                shape = RoundedCornerShape(11.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.wizard_token_manual),
                style = MaterialTheme.typography.labelSmall,
                color = io.qwenpaw.node.ui.theme.LocalCaptionColor.current,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(
                    if (token.isBlank()) R.string.wizard_scan_button else R.string.wizard_scan_again,
                ),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(11.dp))
                    .clickable(onClick = onScan)
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            )
        } else {
            Text(
                text = stringResource(R.string.wizard_scan_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (checking) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.wizard_checking_login),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    if (checking) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.wizard_checking_login),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    if (!needsLogin) {
        Text(
            text = stringResource(R.string.wizard_no_login),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Text(
        text = stringResource(R.string.wizard_login_required),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(14.dp))
    QwenFieldHeader(
        label = stringResource(R.string.wizard_username),
        hint = stringResource(R.string.wizard_required),
    )
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(
        value = username,
        onValueChange = onUsername,
        singleLine = true,
        shape = RoundedCornerShape(11.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(12.dp))
    QwenFieldHeader(
        label = stringResource(R.string.wizard_password),
        hint = stringResource(R.string.wizard_required),
    )
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(
        value = password,
        onValueChange = onPassword,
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

/** 第 3 步：读列表单选，手填 id 作为备用入口收在下面。 */
@Composable
private fun StepAgent(
    loading: Boolean,
    error: String?,
    agents: List<AgentDto>,
    selectedId: String,
    onPick: (String) -> Unit,
    onRetry: () -> Unit,
    manual: Boolean,
    onToggleManual: () -> Unit,
    manualText: String,
    onManualText: (String) -> Unit,
) {
    when {
        loading -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.wizard_loading_agents),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        error != null -> Column {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.action_retry),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onRetry)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            )
        }

        agents.isEmpty() -> Text(
            text = stringResource(R.string.wizard_agents_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        else -> Column {
            agents.forEach { agent ->
                WizardAgentRow(
                    agent = agent,
                    selected = agent.id == selectedId,
                    onClick = { onPick(agent.id) },
                )
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    Spacer(Modifier.height(14.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onToggleManual)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (manual) {
                stringResource(R.string.wizard_manual_collapse)
            } else {
                stringResource(R.string.wizard_manual_expand)
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
        )
    }
    AnimatedVisibility(visible = manual) {
        Column {
            OutlinedTextField(
                value = manualText,
                onValueChange = onManualText,
                placeholder = { Text("default") },
                singleLine = true,
                shape = RoundedCornerShape(11.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun WizardAgentRow(agent: AgentDto, selected: Boolean, onClick: () -> Unit) {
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
            Text(
                text = agent.name.ifBlank { agent.id },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = QwenIcons.check,
                contentDescription = stringResource(R.string.wizard_selected),
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

/** 主按钮。不可点时会明显变灰，而不是只说「未完成」。 */
@Composable
private fun WizardButton(
    text: String,
    enabled: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(
                when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)
                    busy -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    else -> MaterialTheme.colorScheme.primary
                },
            )
            .clickable(enabled = enabled && !busy, onClick = onClick)
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}