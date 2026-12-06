package io.qwenpaw.node.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `GET/PUT /api/workspace/audio-mode`，取值 `auto` 或 `native`。 */
@Serializable
data class AudioModeDto(
    @SerialName("audio_mode") val audioMode: String = "auto",
)

/** `GET/PUT /api/workspace/transcription-model`，空串表示服务端默认 `whisper-1`。 */
@Serializable
data class TranscriptionModelDto(
    @SerialName("transcription_model") val model: String = "",
)

/** `GET/POST /api/coding-mode`。 */
@Serializable
data class CodingModeDto(
    val enabled: Boolean = false,
    @SerialName("agent_id") val agentId: String? = null,
)

/** 技能批量操作的逐条结果。 */
@Serializable
data class BatchSkillResultDto(
    val success: Boolean = false,
    val reason: String? = null,
)

@Serializable
data class BatchSkillResultsDto(
    val results: Map<String, BatchSkillResultDto> = emptyMap(),
)
