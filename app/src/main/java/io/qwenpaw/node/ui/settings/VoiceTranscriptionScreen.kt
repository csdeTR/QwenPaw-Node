package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenActionChip
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenTopBar

/** 控制台「语音转写」：只管理服务端侧设置，本机识别仍留在本机设置。 */
@Composable
fun VoiceTranscriptionScreen(
    state: VoiceServerUiState,
    onBack: () -> Unit,
    onLoad: () -> Unit,
    onAudioMode: (String) -> Unit,
    onProviderType: (String) -> Unit,
    onProvider: (String) -> Unit,
    onModel: (String) -> Unit,
    onInstallLocalWhisper: () -> Unit = {},
    onEnableLocalWhisper: () -> Unit = {},
    onRefreshLocalWhisper: () -> Unit = {},
) {
    LaunchedEffect(Unit) { onLoad() }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.console_entry_voice),
                subtitle = stringResource(R.string.console_entry_voice_sub),
                onBack = onBack,
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
        ) {
            VoiceServerSettingsCard(
                voiceServer = state,
                onAudioMode = onAudioMode,
                onTranscriptionProviderType = onProviderType,
                onTranscriptionProvider = onProvider,
                onTranscriptionModel = onModel,
            )
            if (state.audioMode != "native") {
                VoiceCapabilityCard(
                    state = state,
                    onInstall = onInstallLocalWhisper,
                    onEnable = onEnableLocalWhisper,
                    onRefresh = onRefreshLocalWhisper,
                )
            }
        }
    }
}

@Composable
private fun VoiceCapabilityCard(
    state: VoiceServerUiState,
    onInstall: () -> Unit,
    onEnable: () -> Unit,
    onRefresh: () -> Unit,
) {
    val local = state.localWhisper
    val newApi = local != null && (local.state.isNotBlank() || local.pluginStatus.isNotBlank())
    QwenSectionHeader(stringResource(R.string.voice_capability_title))
    QwenCard {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CapabilityLine(
                label = stringResource(R.string.voice_capability_ffmpeg),
                ok = state.ffmpegInstalled,
            )
            CapabilityLine(
                label = stringResource(R.string.voice_capability_whisper),
                ok = state.whisperInstalled,
            )
            if (newApi && local != null) {
                val stateRes = when (local.state) {
                    "missing" -> R.string.voice_local_plugin_missing
                    "disabled" -> R.string.voice_local_plugin_disabled
                    "installing" -> R.string.voice_local_installing
                    "needs_confirmation" -> R.string.voice_local_needs_confirmation
                    "missing_dependencies" -> R.string.voice_local_missing_deps
                    "failed" -> R.string.voice_local_failed
                    "inactive" -> R.string.voice_local_inactive
                    "ready" -> R.string.voice_local_ready
                    else -> R.string.voice_local_inactive
                }
                Text(
                    text = stringResource(stateRes),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (local.available) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.error,
                )
                local.error?.takeIf { it.isNotBlank() }?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val canInstall = local.state != "installing" && !state.localWhisperBusy &&
                        local.state != "needs_confirmation"
                    if (canInstall && local.state != "ready" && local.state != "disabled") {
                        QwenActionChip(
                            text = stringResource(
                                if (local.pluginInstalled) R.string.voice_local_action_retry
                                else R.string.voice_local_action_install,
                            ),
                            onClick = onInstall,
                            enabled = !state.localWhisperBusy,
                        )
                    }
                    if (local.pluginInstalled && !local.pluginEnabled && local.state == "disabled") {
                        QwenActionChip(
                            text = stringResource(R.string.voice_local_action_enable),
                            onClick = onEnable,
                            enabled = !state.localWhisperBusy,
                        )
                    }
                    QwenActionChip(
                        text = stringResource(R.string.voice_local_action_refresh),
                        onClick = onRefresh,
                        enabled = !state.localWhisperBusy,
                    )
                }
            } else if (state.providerType == "local_whisper" && !state.localWhisperAvailable) {
                Text(
                    text = stringResource(R.string.voice_local_missing),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun CapabilityLine(label: String, ok: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(
                if (ok) R.string.voice_capability_ready else R.string.voice_capability_missing,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = if (ok) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.error,
        )
    }
}
