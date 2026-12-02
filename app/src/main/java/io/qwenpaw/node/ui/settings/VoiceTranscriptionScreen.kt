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
        }
    }
}
