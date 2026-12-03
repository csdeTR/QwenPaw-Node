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
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.common.pageContentInsets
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
        Column(
            modifier = Modifier
                .fillMaxSize()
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
            VoiceCapabilityCard(state)
        }
    }
}

@Composable
private fun VoiceCapabilityCard(state: VoiceServerUiState) {
    SectionHeader(stringResource(R.string.voice_capability_title))
    Card {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CapabilityLine(
                label = stringResource(R.string.voice_capability_ffmpeg),
                ok = state.ffmpegInstalled,
            )
            CapabilityLine(
                label = stringResource(R.string.voice_capability_whisper),
                ok = state.whisperInstalled,
            )
            if (state.audioMode == "native") {
                Text(
                    text = stringResource(R.string.voice_native_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.providerType == "local_whisper" && !state.localWhisperAvailable) {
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
