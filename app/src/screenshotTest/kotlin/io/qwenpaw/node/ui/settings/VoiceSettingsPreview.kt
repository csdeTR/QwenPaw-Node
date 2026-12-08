package io.qwenpaw.node.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import io.qwenpaw.node.data.model.TranscriptionProviderDto
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

private val providers = listOf(
    TranscriptionProviderDto(
        id = "openai",
        name = "OpenAI",
        available = true,
    ),
)

@Composable
private fun PreviewVoice(state: VoiceServerUiState) {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .padding(16.dp),
        ) {
            VoiceServerSettingsCard(
                voiceServer = state,
                onAudioMode = {},
                onTranscriptionProviderType = {},
                onTranscriptionProvider = {},
                onTranscriptionModel = {},
            )
        }
    }
}

@PreviewTest
@Preview(name = "Voice whisper api 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun VoiceWhisperApiPreview() {
    PreviewVoice(
        VoiceServerUiState(
            audioMode = "auto",
            providerType = "whisper_api",
            configuredProviderId = "openai",
            providers = providers,
            model = "whisper-1",
            ffmpegInstalled = true,
            loaded = true,
        ),
    )
}

@PreviewTest
@Preview(name = "Voice transcription page 360", widthDp = 360, heightDp = 900, showBackground = true)
@Composable
fun VoiceTranscriptionPagePreview() {
    QwenPawTheme(mode = ThemeMode.LIGHT) {
        VoiceTranscriptionScreen(
            state = VoiceServerUiState(
                audioMode = "auto",
                providerType = "whisper_api",
                configuredProviderId = "openai",
                providers = providers,
                model = "whisper-1",
                ffmpegInstalled = true,
                loaded = true,
            ),
            onBack = {},
            onLoad = {},
            onAudioMode = {},
            onProviderType = {},
            onProvider = {},
            onModel = {},
        )
    }
}

@PreviewTest
@Preview(name = "Voice native missing ffmpeg 360", widthDp = 360, heightDp = 800, showBackground = true)
@Composable
fun VoiceNativeMissingFfmpegPreview() {
    PreviewVoice(
        VoiceServerUiState(
            audioMode = "native",
            providerType = "whisper_api",
            ffmpegInstalled = false,
            loaded = true,
        ),
    )
}
