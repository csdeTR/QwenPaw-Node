package io.qwenpaw.node.ui.localplugin

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** 开发者模式开关的偏好文件名与键名；主流程接线时保持一致即可。 */
private const val DEV_MODE_PREFS = "local_plugin_prefs"
private const val DEV_MODE_KEY = "local_plugin_dev_mode"
private const val DEV_URL_KEY = "local_plugin_dev_url"

/**
 * 插件管理页的路由壳：订阅 [LocalPluginViewModel.state]，把开发者模式（SharedPreferences）
 * 读成普通的 Boolean/onToggle 传下去，避免 ViewModel 直接依赖界面偏好。
 */
@Composable
fun LocalPluginManageRoute(
    viewModel: LocalPluginViewModel,
    onBack: () -> Unit,
    onOpenMarket: () -> Unit,
    onOpenPluginPage: (pluginId: String, pageId: String) -> Unit,
    onOpenTabBarSettings: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(DEV_MODE_PREFS, Context.MODE_PRIVATE) }
    var devMode by remember { mutableStateOf(prefs.getBoolean(DEV_MODE_KEY, false)) }
    var devUrl by remember { mutableStateOf(prefs.getString(DEV_URL_KEY, "").orEmpty()) }

    LaunchedEffect(Unit) { viewModel.refreshDataSizes() }

    LocalPluginManageScreen(
        state = state,
        devMode = devMode,
        onToggleDevMode = { enabled ->
            devMode = enabled
            prefs.edit().putBoolean(DEV_MODE_KEY, enabled).apply()
        },
        devUrl = devUrl,
        onDevUrlChange = { url ->
            devUrl = url
            prefs.edit().putString(DEV_URL_KEY, url).apply()
        },
        onBack = onBack,
        onOpenMarket = onOpenMarket,
        onOpenPluginPage = onOpenPluginPage,
        pagesFor = viewModel::pagesFor,
        onSetEnabled = viewModel::setEnabled,
        onUninstall = viewModel::uninstall,
        onInstallIndex = viewModel::installFromIndex,
        onInstallZip = viewModel::installZip,
        onInstallUrl = viewModel::installUrl,
        onConfirmInstall = { viewModel.confirmInstall() },
        onDismissPrompt = viewModel::dismissPrompt,
        onDismissInstall = viewModel::dismissInstall,
        onDismissNotice = viewModel::dismissNotice,
        onDismissError = viewModel::dismissError,
        onUploadData = viewModel::uploadPluginData,
        onDownloadData = viewModel::downloadPluginData,
    )
    // onOpenTabBarSettings 由宿主在需要「添加到我的底栏」流程时接入，这里仅透传占位。
}

/**
 * 插件市场页的路由壳：进入时刷新全部来源索引，其余动作直接转发给 ViewModel。
 */
@Composable
fun LocalPluginMarketRoute(
    viewModel: LocalPluginViewModel,
    onBack: () -> Unit,
    onInstall: (sourceId: String, entry: io.qwenpaw.node.localplugin.index.PluginIndexEntry) -> Unit =
        viewModel::installFromIndex,
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(Unit) { viewModel.refreshMarket() }

    LocalPluginMarketScreen(
        state = state,
        onBack = onBack,
        onRefreshSource = viewModel::refreshMarket,
        onAddSource = viewModel::addSource,
        onRemoveSource = viewModel::removeSource,
        onInstall = onInstall,
        onConfirmInstall = { viewModel.confirmInstall() },
        onDismissPrompt = viewModel::dismissPrompt,
        onDismissInstall = viewModel::dismissInstall,
        onDismissNotice = viewModel::dismissNotice,
        onDismissError = viewModel::dismissError,
    )
}
