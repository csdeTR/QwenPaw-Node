package io.qwenpaw.node.ui.agents

import io.qwenpaw.node.data.model.AgentBackendDto
import io.qwenpaw.node.data.model.PoolSkillDto
import io.qwenpaw.node.data.remote.ErrorText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AgentCreateUiState(
    val draft: AgentCreateDraft = AgentCreateDraft(),
    val backends: List<AgentBackendDto> = emptyList(),
    val backendsLoading: Boolean = false,
    val backendsLoaded: Boolean = false,
    val backendsError: String? = null,
    val skills: List<PoolSkillDto> = emptyList(),
    val skillsLoading: Boolean = false,
    val skillsLoaded: Boolean = false,
    val skillsError: String? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val fieldTouched: Boolean = false,
) {
    val allSkillNames: List<String> get() = skills.map { it.name }.filter { it.isNotBlank() }
    val builtinSkillNames: List<String>
        get() = skills.filter { it.isBuiltin }.map { it.name }.filter { it.isNotBlank() }

    val validation: AgentCreateValidation get() = draft.validate()

    /** 保存按钮只在名字与邮箱等硬性校验通过时可用。 */
    val canSave: Boolean get() = validation.canSave && !busy
}

/**
 * 新建智能体页的状态。
 *
 * 挂 Activity 级 AppViewModel：主题/语言切换触发 Activity 重建后，已填内容与
 * 技能池不必重新拉取。凭据只存在内存，不落盘、不进日志。
 */
class AgentCreateViewModel(
    private val openSkills: suspend () -> List<PoolSkillDto>,
    private val openBackends: suspend () -> List<AgentBackendDto>,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(AgentCreateUiState())
    val state: StateFlow<AgentCreateUiState> = _state.asStateFlow()

    fun updateDraft(transform: (AgentCreateDraft) -> AgentCreateDraft) {
        _state.update { it.copy(draft = transform(it.draft), error = null) }
    }

    fun touch() {
        _state.update { it.copy(fieldTouched = true) }
    }

    fun setError(message: String?) {
        _state.update { it.copy(error = message) }
    }

    fun setBusy(busy: Boolean) {
        _state.update { it.copy(busy = busy) }
    }

    fun loadOptions(force: Boolean = false) {
        val current = _state.value
        if (!force &&
            (current.skillsLoaded || current.skillsLoading) &&
            (current.backendsLoaded || current.backendsLoading)
        ) {
            return
        }
        _state.update {
            it.copy(
                skillsLoading = true,
                skillsError = null,
                backendsLoading = true,
                backendsError = null,
            )
        }
        scope.launch {
            val skills = runCatching { withContext(Dispatchers.IO) { openSkills() } }
            val backends = runCatching { withContext(Dispatchers.IO) { openBackends() } }
            _state.update {
                val skillsOk = skills.isSuccess
                val backendsOk = backends.isSuccess
                it.copy(
                    skills = skills.getOrNull() ?: it.skills,
                    skillsLoading = false,
                    skillsLoaded = skillsOk,
                    skillsError = skills.exceptionOrNull()?.let(ErrorText::of),
                    backends = backends.getOrNull() ?: it.backends,
                    backendsLoading = false,
                    backendsLoaded = backendsOk,
                    backendsError = backends.exceptionOrNull()?.let(ErrorText::of),
                )
            }
        }
    }

    fun reset() {
        _state.value = AgentCreateUiState(
            backends = _state.value.backends,
            backendsLoaded = _state.value.backendsLoaded,
            skills = _state.value.skills,
            skillsLoaded = _state.value.skillsLoaded,
        )
    }
}