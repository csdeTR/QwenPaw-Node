package io.qwenpaw.node.ui.settings

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.BuildConfig
import io.qwenpaw.node.R
import io.qwenpaw.node.data.languagepack.InstallError
import io.qwenpaw.node.data.languagepack.InstallFailure
import io.qwenpaw.node.data.languagepack.LanguagePackIndexEntryDto
import io.qwenpaw.node.data.languagepack.LanguagePackStore
import io.qwenpaw.node.data.languagepack.PackCatalog
import io.qwenpaw.node.ui.common.DestructiveActionDialog
import io.qwenpaw.node.ui.i18n.LanguageCatalog
import io.qwenpaw.node.ui.i18n.UiLanguage
import io.qwenpaw.node.ui.i18n.UiLanguageKind
import io.qwenpaw.node.ui.theme.QwenIcons
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

/**
 * 界面语言：内置语言列表、语言包导入、下载与删除。
 *
 * 语言包是「资源名 → 译文」的 JSON；English 随 APK 内置，其余包由用户导入
 * 或从仓库目录下载。切换语言后由上层写入偏好并重建 Activity 生效。
 */
@Composable
internal fun LanguageSection(
    currentTag: String,
    onPick: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { LanguagePackStore.of(context) }
    val catalog = remember { PackCatalog(context) }
    var reload by remember { mutableStateOf(0) }
    val languages = remember(reload) { LanguageCatalog.list(context) }
    var pendingDelete by remember { mutableStateOf<UiLanguage?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var catalogState by remember { mutableStateOf<CatalogState>(CatalogState.Loading) }
    var downloadingTag by remember { mutableStateOf<String?>(null) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    fun loadCatalog() {
        scope.launch {
            catalogState = CatalogState.Loading
            catalogState = runCatching { catalog.fetchIndex() }.fold(
                onSuccess = { CatalogState.Ready(it) },
                onFailure = { CatalogState.Failed(it.message.orEmpty()) },
            )
        }
    }
    LaunchedEffect(Unit) { loadCatalog() }

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val failure = withContext(Dispatchers.IO) {
                runCatching {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: return@withContext InstallFailure(InstallError.FORMAT)
                    val bytes = input.use { LanguagePackStore.readAll(it) }
                        ?: return@withContext InstallFailure(InstallError.TOO_LARGE)
                    store.install(bytes)
                }.getOrElse { InstallFailure(InstallError.FORMAT) }
            }
            notice = if (failure == null) {
                reload++
                context.getString(R.string.language_import_done)
            } else {
                importErrorText(context, failure)
            }
        }
    }

    fun startDownload(entry: LanguagePackIndexEntryDto) {
        if (downloadingTag != null) return
        downloadingTag = entry.tag
        downloadProgress = 0f
        downloadJob = scope.launch {
            val failure = runCatching {
                catalog.download(entry) { fraction -> downloadProgress = fraction }
            }.getOrElse { InstallFailure(InstallError.FORMAT) }
            downloadingTag = null
            downloadJob = null
            notice = if (failure == null) {
                reload++
                context.getString(
                    R.string.language_download_done,
                    entry.nativeName.ifBlank { entry.tag },
                )
            } else {
                importErrorText(context, failure)
            }
        }
    }

    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Text(
            text = stringResource(R.string.settings_app_language_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        io.qwenpaw.node.ui.design.QwenCard {
            Column {
                languages.forEachIndexed { index, language ->
                    if (index > 0) Divider()
                    LanguageRow(
                        language = language,
                        selected = language.tag.equals(currentTag, ignoreCase = true),
                        onSelect = { onPick(language.tag) },
                        onDelete = if (language.kind == UiLanguageKind.INSTALLED) {
                            { pendingDelete = language }
                        } else {
                            null
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        io.qwenpaw.node.ui.design.QwenCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { importPicker.launch("*/*") }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.language_import_title),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = stringResource(R.string.language_import_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        io.qwenpaw.node.ui.design.QwenCard {
            Column {
                Text(
                    text = stringResource(R.string.language_download_title),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(16.dp),
                )
                Divider()
                when (val state = catalogState) {
                    CatalogState.Loading -> CatalogHint(
                        text = stringResource(R.string.language_download_loading),
                    )

                    is CatalogState.Failed -> Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(
                                R.string.language_download_failed,
                                state.message.ifBlank { "?" },
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { loadCatalog() }) {
                            Text(stringResource(R.string.language_download_retry))
                        }
                    }

                    is CatalogState.Ready -> {
                        val available = state.entries.filter { entry ->
                            !LanguageCatalog.isBuiltInTag(entry.tag) && !store.has(entry.tag)
                        }
                        if (available.isEmpty()) {
                            CatalogHint(text = stringResource(R.string.language_download_empty))
                        } else {
                            available.forEachIndexed { index, entry ->
                                if (index > 0) Divider()
                                DownloadRow(
                                    entry = entry,
                                    downloading = downloadingTag == entry.tag,
                                    progress = downloadProgress,
                                    blockedByVersion =
                                        BuildConfig.VERSION_CODE < entry.minAppVersionCode,
                                    onDownload = { startDownload(entry) },
                                    onCancel = {
                                        downloadJob?.cancel()
                                        downloadJob = null
                                        downloadingTag = null
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        notice?.let { text ->
            Spacer(Modifier.height(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }

    pendingDelete?.let { language ->
        DestructiveActionDialog(
            title = stringResource(R.string.language_delete_title),
            message = stringResource(R.string.language_delete_message, language.displayName),
            confirmLabel = stringResource(R.string.language_delete),
            undoable = false,
            onConfirm = {
                store.delete(language.tag)
                pendingDelete = null
                reload++
                // 删除的是当前语言：立即回退简体中文，避免下次启动落到缺包兜底。
                if (language.tag.equals(currentTag, ignoreCase = true)) {
                    onPick(io.qwenpaw.node.ui.i18n.LanguageCatalog.ZH_TAG)
                }
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

private sealed interface CatalogState {
    data object Loading : CatalogState
    data class Ready(val entries: List<LanguagePackIndexEntryDto>) : CatalogState
    data class Failed(val message: String) : CatalogState
}

@Composable
private fun CatalogHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp),
    )
}

@Composable
private fun DownloadRow(
    entry: LanguagePackIndexEntryDto,
    downloading: Boolean,
    progress: Float,
    blockedByVersion: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.nativeName.ifBlank { entry.tag },
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = when {
                    blockedByVersion -> stringResource(R.string.language_download_need_update)
                    downloading -> stringResource(
                        R.string.language_download_progress,
                        (progress * 100).toInt(),
                    )
                    else -> downloadSubtitle(entry)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        when {
            downloading -> TextButton(onClick = onCancel) {
                Text(stringResource(R.string.language_download_cancel))
            }
            blockedByVersion -> Unit
            else -> TextButton(onClick = onDownload) {
                Text(stringResource(R.string.language_download_action))
            }
        }
    }
}

@Composable
private fun downloadSubtitle(entry: LanguagePackIndexEntryDto): String {
    val sizeMb = String.format(Locale.US, "%.1f", entry.sizeBytes / 1048576.0)
    return if (entry.version.isBlank()) {
        stringResource(R.string.language_download_size_no_version, sizeMb)
    } else {
        stringResource(R.string.language_download_size, entry.version, sizeMb)
    }
}

@Composable
private fun LanguageRow(
    language: UiLanguage,
    selected: Boolean,
    onSelect: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = language.displayName, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = languageSubtitle(language),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (selected) {
            Icon(
                imageVector = QwenIcons.check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp),
            )
        }
        if (onDelete != null) {
            TextButton(onClick = onDelete) {
                Text(
                    text = stringResource(R.string.language_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun languageSubtitle(language: UiLanguage): String = when (language.kind) {
    UiLanguageKind.BUILT_IN -> stringResource(R.string.language_kind_builtin)
    UiLanguageKind.BUNDLED -> stringResource(R.string.language_kind_bundled)
    UiLanguageKind.INSTALLED -> language.coveragePercent?.let { coverage ->
        stringResource(R.string.language_installed_summary, coverage, language.version)
    } ?: stringResource(R.string.language_kind_installed)
}

private fun importErrorText(context: Context, failure: InstallFailure): String =
    when (failure.error) {
        InstallError.TOO_LARGE -> context.getString(R.string.language_error_too_large)
        InstallError.FORMAT -> context.getString(R.string.language_error_format)
        InstallError.TAG -> context.getString(R.string.language_error_tag, failure.detail)
        InstallError.TAG_CONFLICT ->
            context.getString(R.string.language_error_tag_conflict, failure.detail)
        InstallError.NOT_LTR -> context.getString(R.string.language_error_not_ltr)
        InstallError.NATIVE_NAME -> context.getString(R.string.language_error_native_name)
        InstallError.EMPTY -> context.getString(R.string.language_error_empty)
        InstallError.PLURAL_OTHER ->
            context.getString(R.string.language_error_plural_other, failure.detail)
        InstallError.PLACEHOLDER ->
            context.getString(R.string.language_error_placeholder, failure.detail)
    }
