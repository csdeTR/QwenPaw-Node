package io.qwenpaw.node.ui.diagnostics

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.AddressProbeResult
import io.qwenpaw.node.data.InstanceRepository
import io.qwenpaw.node.data.NetworkMonitor
import io.qwenpaw.node.data.NetworkProbe
import io.qwenpaw.node.data.TcpProbe
import io.qwenpaw.node.data.local.AddressEntry
import io.qwenpaw.node.data.local.AddressType
import io.qwenpaw.node.data.local.InstanceConfig
import io.qwenpaw.node.data.terminal.SshTunnelState
import io.qwenpaw.node.data.terminal.TunnelFailureText
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenDivider
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenTag
import io.qwenpaw.node.ui.design.QwenTextAction
import io.qwenpaw.node.ui.design.QwenTopBar
import io.qwenpaw.node.ui.settings.PrimaryBarButton
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

private data class DiagRow(
    val id: String,
    val entry: AddressEntry,
    val alias: String? = null,
    val preferred: Boolean = false,
    val session: Boolean = false,
    val tcp: TcpProbe? = null,
    val qwen: AddressProbeResult? = null,
    /** 最近一次 SSH 动作的结论；全局网关状态没有地址 id，只能按行保存快照。 */
    val tunnelNotice: String? = null,
    val tunnelFailed: Boolean = false,
    val testing: Boolean = false,
)

private fun buildRows(instance: InstanceConfig?): List<DiagRow> {
    if (instance == null) return emptyList()
    return instance.addresses.map { entry ->
        val ready = entry.ensureId()
        DiagRow(
            id = ready.id,
            entry = ready,
            alias = ready.alias?.takeIf { it.isNotBlank() },
            preferred = ready.type == AddressType.DIRECT &&
                instance.preferredBaseUrl == ready.url,
            session = false,
        )
    }
}

/**
 * 按实例的连接诊断。
 *
 * 每个地址独立给出结论：直连测 TCP 与 QwenPaw；SSH 测 SSH 端口、临时拉起
 * 隧道看是否可用，再经隧道验证 QwenPaw。网关同一时刻只保活一条隧道，
 * 因此 SSH 动作串行，并在测试结束后尽力恢复原先运行的隧道。
 */
@Composable
internal fun ConnectionDiagnosticsScreen(
    instance: InstanceConfig?,
    repository: InstanceRepository?,
    network: NetworkMonitor.Snapshot,
    online: Boolean,
    onBack: () -> Unit,
    backEnabled: Boolean = true,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var rows by remember(instance?.id, instance?.addresses) {
        mutableStateOf(buildRows(instance))
    }
    var testingAll by remember { mutableStateOf(false) }
    var sshBusy by remember { mutableStateOf(false) }
    val gateway = repository?.tunnelGateway
    val gatewayState by (gateway?.state
        ?: remember { kotlinx.coroutines.flow.MutableStateFlow<SshTunnelState>(SshTunnelState.Disabled) })
        .collectAsState()
    val okCount = rows.count { it.qwen?.version != null }
    val failCount = rows.count {
        !it.testing && (
            it.qwen?.error != null || it.tcp?.reachable == false ||
                it.tunnelFailed
            )
    }
    val displayName = instance?.name?.takeIf { it.isNotBlank() } ?: instance?.id.orEmpty()

    BackHandler(enabled = backEnabled, onBack = onBack)

    fun update(id: String, transform: (DiagRow) -> DiagRow) {
        rows = rows.map { if (it.id == id) transform(it) else it }
    }

    fun testTcp(row: DiagRow) {
        if (row.testing) return
        update(row.id) { it.copy(testing = true) }
        scope.launch {
            try {
                val tcp = when (row.entry.type) {
                    AddressType.DIRECT -> NetworkProbe.tcp(row.entry.url)
                    AddressType.SSH -> {
                        val spec = row.entry.tunnel
                        if (spec == null) {
                            TcpProbe(false, error = context.getString(R.string.diag_error_host))
                        } else {
                            NetworkProbe.tcpHostPort(spec.host, spec.port)
                        }
                    }
                }
                update(row.id) { it.copy(tcp = tcp) }
            } finally {
                update(row.id) { it.copy(testing = false) }
            }
        }
    }

    fun testQwen(row: DiagRow) {
        val current = instance ?: return
        val repo = repository ?: return
        if (row.testing) return
        update(row.id) { it.copy(testing = true) }
        scope.launch {
            try {
                val result = repo.probeAddress(current, row.entry.url)
                update(row.id) {
                    it.copy(
                        tcp = result.tcp,
                        qwen = result,
                        tunnelNotice = null,
                        tunnelFailed = false,
                    )
                }
            } finally {
                update(row.id) { it.copy(testing = false) }
            }
        }
    }

    /** 起隧道 → 做一件事 → 恢复原隧道；整个过程占用 SSH 串行锁。 */
    fun withTunnel(
        row: DiagRow,
        task: suspend (String) -> String?,
    ) {
        val current = instance ?: return
        val repo = repository ?: return
        val gw = repo.tunnelGateway ?: return
        if (sshBusy || row.testing) return
        sshBusy = true
        update(row.id) { it.copy(testing = true, tunnelNotice = null, tunnelFailed = false) }
        scope.launch {
            try {
                val previous = runningTunnelEntry(current.id, current.addresses, gw::runningUrl)
                val entry = row.entry.ensureId()
                val url = gw.ensureStarted(current.id, entry)
                val taskNotice: String?
                val startFailed: Boolean
                if (url == null) {
                    taskNotice = tunnelStateText(context, gw.state.value)
                    startFailed = true
                } else {
                    taskNotice = task(url)
                    startFailed = false
                }
                val decision = tunnelRestoreDecision(previous?.ensureId()?.id, entry.id)
                val restored = restoreTunnelAfterTest(
                    instanceId = current.id,
                    tested = entry,
                    previous = previous,
                    ensureStarted = gw::ensureStarted,
                    stop = gw::stop,
                )
                update(row.id) {
                    val extra = when {
                        decision == TunnelRestore.RESTORE_PREVIOUS && !restored ->
                            context.getString(R.string.diag_tunnel_restore_failed)
                        decision == TunnelRestore.RESTORE_PREVIOUS ->
                            context.getString(R.string.diag_tunnel_restored)
                        decision == TunnelRestore.STOP_TESTED ->
                            context.getString(R.string.diag_tunnel_released)
                        else -> null
                    }
                    it.copy(
                        tunnelNotice = listOfNotNull(taskNotice, extra)
                            .joinToString("\n")
                            .takeIf { text -> text.isNotBlank() },
                        tunnelFailed = startFailed || !restored,
                    )
                }
            } finally {
                update(row.id) { it.copy(testing = false) }
                sshBusy = false
            }
        }
    }

    fun testSsh(row: DiagRow) {
        withTunnel(row) { url ->
            // 隧道状态行已经显示本地 URL，这里只在本地端口不可达时补充原因。
            val tcp = NetworkProbe.tcp(url)
            if (tcp.reachable) {
                null
            } else {
                tcp.error ?: context.getString(R.string.diag_tcp_unknown, "-")
            }
        }
    }

    fun verifySshQwen(row: DiagRow) {
        val current = instance ?: return
        val repo = repository ?: return
        withTunnel(row) { url ->
            val result = repo.probeAddress(current, url)
            update(row.id) { it.copy(qwen = result, tcp = null) }
            null
        }
    }

    fun testAll() {
        val current = instance ?: return
        val repo = repository ?: return
        val directRows = rows.filter { it.entry.type == AddressType.DIRECT }
        if (testingAll || directRows.isEmpty()) return
        testingAll = true
        rows = rows.map { if (it.entry.type == AddressType.DIRECT) it.copy(testing = true) else it }
        scope.launch {
            try {
                val results = kotlinx.coroutines.coroutineScope {
                    directRows.map { row ->
                        async { row.id to repo.probeAddress(current, row.entry.url) }
                    }.awaitAll()
                }.toMap()
                rows = rows.map { row ->
                    val result = results[row.id] ?: return@map row.copy(
                        testing = if (row.entry.type == AddressType.DIRECT) false else row.testing,
                    )
                    row.copy(tcp = result.tcp, qwen = result, testing = false)
                }
            } finally {
                testingAll = false
                rows = rows.map {
                    if (it.entry.type == AddressType.DIRECT) it.copy(testing = false) else it
                }
            }
        }
    }

    fun useAddress(row: DiagRow) {
        val current = instance ?: return
        repository?.chooseSessionAddress(current.id, row.entry.url)
        rows = rows.map { it.copy(session = it.id == row.id) }
    }

    fun typeOf(row: DiagRow): String = when (row.entry.type) {
        AddressType.DIRECT -> context.getString(R.string.address_type_direct)
        AddressType.SSH -> context.getString(R.string.address_type_ssh)
    }

    fun reportTcp(row: DiagRow): String {
        val tcp = row.tcp ?: return context.getString(R.string.diag_not_tested)
        if (!tcp.reachable) {
            return tcp.error ?: context.getString(R.string.diag_tcp_unknown, "-")
        }
        val latency = tcp.latencyMs ?: 0L
        return if (tcp.resolvedIp.isNullOrBlank()) {
            context.getString(R.string.diag_tcp_ok, latency.toInt())
        } else {
            context.getString(R.string.diag_tcp_ok_ip, latency.toInt(), tcp.resolvedIp)
        }
    }

    fun reportQwen(row: DiagRow): String {
        val result = row.qwen ?: return context.getString(R.string.diag_not_tested)
        if (result.error != null) {
            return if (result.proxyAuthRequired) {
                context.getString(R.string.diag_proxy_auth_required)
            } else if (row.entry.type == AddressType.SSH && row.entry.tunnel != null) {
                TunnelFailureText.forTunnel(row.entry.tunnel)
            } else {
                context.getString(R.string.diag_qwenpaw_failed, result.error)
            }
        }
        val version = result.version.orEmpty()
        return when {
            result.tokenValid == false ->
                context.getString(R.string.diag_qwenpaw_token_invalid, version)
            result.tokenValid == true ->
                context.getString(R.string.diag_qwenpaw_ok_token, version)
            result.needsLogin ->
                context.getString(R.string.diag_qwenpaw_ok_login, version)
            else -> context.getString(R.string.diag_qwenpaw_ok, version)
        }
    }

    fun report(): String = buildString {
        appendLine(context.getString(R.string.diag_report_title))
        appendLine(context.getString(R.string.diag_report_instance, displayName))
        appendLine(
            context.getString(
                R.string.diag_report_network,
                network.kind.ifBlank { context.getString(R.string.diag_network_offline) },
            ),
        )
        rows.forEach { row ->
            appendLine(
                context.getString(
                    R.string.diag_report_address,
                    row.alias ?: row.entry.displayAddress,
                ),
            )
            appendLine(context.getString(R.string.diag_report_tcp, reportTcp(row)))
            appendLine(context.getString(R.string.diag_report_qwenpaw, reportQwen(row)))
            if (row.entry.type == AddressType.SSH) {
                appendLine(
                    context.getString(
                        R.string.diag_report_tunnel,
                        row.tunnelNotice ?: context.getString(R.string.diag_not_tested),
                    ),
                )
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.diag_title),
                subtitle = displayName,
                onBack = onBack,
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                Spacer(Modifier.height(14.dp))
                QwenSectionHeader(stringResource(R.string.diag_network_title))
                QwenCard {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = if (online) {
                                stringResource(R.string.diag_network_online)
                            } else {
                                stringResource(R.string.diag_network_offline)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = stringResource(
                                R.string.diag_network_kind,
                                network.kind.ifBlank { "-" },
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        network.ssid?.takeIf { it.isNotBlank() }?.let { ssid ->
                            Text(
                                text = stringResource(R.string.diag_network_ssid, ssid),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                QwenSectionHeader(
                    stringResource(R.string.diag_addresses_title),
                    trailingText = stringResource(R.string.diag_summary, okCount, failCount),
                )
                if (rows.isEmpty()) {
                    QwenCard {
                        Text(
                            text = stringResource(R.string.diag_addresses_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                } else {
                    rows.forEachIndexed { index, row ->
                        if (index > 0) Spacer(Modifier.height(10.dp))
                        DiagAddressCard(
                            row = row,
                            index = index,
                            type = typeOf(row),
                            runningUrl = if (row.entry.type == AddressType.SSH) {
                                // 读一下全局状态，隧道自愈/断开时徽标跟着刷新。
                                gatewayState
                                repository?.tunnelGateway?.runningUrl(
                                    instance?.id.orEmpty(),
                                    row.id,
                                )
                            } else {
                                null
                            },
                            busy = sshBusy,
                            onTestTcp = { testTcp(row) },
                            onTestQwen = { testQwen(row) },
                            onTestSsh = { testSsh(row) },
                            onVerifySshQwen = { verifySshQwen(row) },
                            onUse = { useAddress(row) },
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                PrimaryBarButton(
                    text = stringResource(R.string.diag_action_test_all),
                    enabled = !testingAll && rows.any { it.entry.type == AddressType.DIRECT },
                    onClick = { testAll() },
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    QwenTextAction(
                        label = stringResource(R.string.diag_action_copy_report),
                        onClick = {
                            clipboard.setText(AnnotatedString(report()))
                            Toast.makeText(
                                context,
                                context.getString(R.string.diag_report_copied),
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                    )
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun DiagAddressCard(
    row: DiagRow,
    index: Int,
    type: String,
    runningUrl: String?,
    busy: Boolean,
    onTestTcp: () -> Unit,
    onTestQwen: () -> Unit,
    onTestSsh: () -> Unit,
    onVerifySshQwen: () -> Unit,
    onUse: () -> Unit,
) {
    val isSsh = row.entry.type == AddressType.SSH
    QwenCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = row.alias
                                ?: stringResource(R.string.address_item_title, index + 1),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(Modifier.width(6.dp))
                        QwenTag(type)
                    }
                    Text(
                        text = row.entry.displayAddress,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (row.session) DiagBadge(stringResource(R.string.diag_action_use))
                if (row.preferred) {
                    DiagBadge(stringResource(R.string.settings_instance_address_marker_saved))
                }
            }
            Spacer(Modifier.height(8.dp))
            QwenDivider()
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.diag_label_tcp) + "：" + tcpLabel(row),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.diag_label_qwenpaw) + "：" + qwenLabel(row),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (isSsh) {
                Text(
                    text = if (runningUrl != null) {
                        stringResource(R.string.diag_tunnel_address_running, runningUrl)
                    } else {
                        stringResource(R.string.diag_tunnel_not_running)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (runningUrl != null) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            row.tunnelNotice?.takeIf { it.isNotBlank() }?.let { notice ->
                Text(
                    text = notice,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (row.tunnelFailed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                QwenTextAction(
                    label = stringResource(R.string.diag_action_tcp),
                    onClick = onTestTcp,
                )
                if (isSsh) {
                    QwenTextAction(
                        label = stringResource(R.string.diag_action_ssh),
                        onClick = onTestSsh,
                    )
                    QwenTextAction(
                        label = stringResource(R.string.diag_action_qwenpaw),
                        onClick = onVerifySshQwen,
                    )
                } else {
                    QwenTextAction(
                        label = stringResource(R.string.diag_action_qwenpaw),
                        onClick = onTestQwen,
                    )
                    QwenTextAction(
                        label = stringResource(R.string.diag_action_use),
                        onClick = onUse,
                        active = row.session,
                    )
                }
            }
            if (busy && isSsh) {
                Text(
                    text = stringResource(R.string.diag_testing),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DiagBadge(text: String) {
    Box(
        modifier = Modifier
            .padding(start = 6.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 7.dp, vertical = 1.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}

@Composable
private fun tcpLabel(row: DiagRow): String {
    if (row.testing) return stringResource(R.string.diag_testing)
    val tcp = row.tcp ?: return stringResource(R.string.diag_not_tested)
    if (!tcp.reachable) return tcp.error ?: stringResource(R.string.diag_tcp_unknown, "-")
    val latency = tcp.latencyMs ?: 0L
    return if (tcp.resolvedIp.isNullOrBlank()) {
        stringResource(R.string.diag_tcp_ok, latency.toInt())
    } else {
        stringResource(R.string.diag_tcp_ok_ip, latency.toInt(), tcp.resolvedIp)
    }
}

@Composable
private fun qwenLabel(row: DiagRow): String {
    if (row.testing) return stringResource(R.string.diag_testing)
    val result = row.qwen ?: return stringResource(R.string.diag_not_tested)
    if (result.error != null) {
        return if (result.proxyAuthRequired) {
            stringResource(R.string.diag_proxy_auth_required)
        } else if (row.entry.type == AddressType.SSH && row.entry.tunnel != null) {
            stringResource(
                R.string.address_ssh_tunnel_qwenpaw_failed,
                "${row.entry.tunnel.remoteHost}:${row.entry.tunnel.remotePort}",
            )
        } else {
            stringResource(R.string.diag_qwenpaw_failed, result.error)
        }
    }
    val version = result.version.orEmpty()
    return when {
        result.tokenValid == false -> stringResource(R.string.diag_qwenpaw_token_invalid, version)
        result.tokenValid == true -> stringResource(R.string.diag_qwenpaw_ok_token, version)
        result.needsLogin -> stringResource(R.string.diag_qwenpaw_ok_login, version)
        else -> stringResource(R.string.diag_qwenpaw_ok, version)
    }
}
