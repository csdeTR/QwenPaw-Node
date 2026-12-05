package io.qwenpaw.node.ui.workspace

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.qwenpaw.node.data.remote.WorkspaceRequestScope

/** 远端路径选择页的请求。文件选择限定在 [root] 对应的当前工作区内。 */
data class RemotePathRequest(
    val initialPath: String? = null,
    val allowFile: Boolean = false,
    val allowDir: Boolean = true,
    val root: String = "project",
    val rootAbsolutePath: String = "",
    val scope: WorkspaceRequestScope? = null,
)

data class RemotePathResult(
    val path: String,
    val isDir: Boolean,
)

/**
 * Activity 级结果通道。
 *
 * 导航库没有 savedStateHandle 结果回传，页面之间统一用这个 store：调用方先 [launch]
 * 再打开选择页，页面完成后 [complete] 并返回，调用方消费一次。
 */
class RemotePathPickerStore {
    var request by mutableStateOf<RemotePathRequest?>(null)
        private set

    var result by mutableStateOf<RemotePathResult?>(null)
        private set

    fun launch(request: RemotePathRequest) {
        this.request = request
        result = null
    }

    fun complete(result: RemotePathResult) {
        this.result = result
    }

    fun consume(): RemotePathResult? {
        val value = result
        result = null
        return value
    }
}
