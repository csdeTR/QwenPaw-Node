package io.qwenpaw.node.ui.chat

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.NetworkMonitor
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.DownloadClient
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.data.stream.ChatAttachment
import io.qwenpaw.node.localplugin.runtime.PluginPayload
import io.qwenpaw.node.ui.localplugin.LocalPluginSendHost
import io.qwenpaw.node.ui.localplugin.PluginSendTargetDialog
import io.qwenpaw.node.ui.theme.CodeTextStyle
import io.qwenpaw.node.ui.theme.QwenIcons
import io.qwenpaw.node.ui.workspace.DownloadPolicy
import io.qwenpaw.node.ui.workspace.SingleFileSink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

/**
 * 非图片附件预览页：文本/代码/Markdown/CSV 与 PDF 在应用内渲染。
 *
 * 顶部信息卡与正文在同一个滚动列里，随内容上下移动；不支持的类型显示同一张卡片，
 * 并在页内给出提示，不再额外弹窗重复下载/关闭按钮（顶栏已有返回与下载）。
 */
@Composable
fun AttachmentPreviewPage(
    attachment: ChatAttachment,
    imageLoader: ChatImageLoader?,
    connection: Connection?,
    onDismiss: () -> Unit,
    /** 退场动画期间由覆盖层禁用，避免重复返回。 */
    backEnabled: Boolean = true,
) {
    BackHandler(enabled = backEnabled, onBack = onDismiss)
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { keyboard?.hide() }
    val scope = rememberCoroutineScope()
    val kind = remember(attachment.id, attachment.displayName, attachment.isImage) {
        attachmentPreviewKind(attachment)
    }
    val sendHost = LocalPluginSendHost.current
    val sendMime = attachment.mimeType?.takeIf { it.isNotBlank() } ?: when (kind) {
        AttachmentPreviewKind.TEXT -> "text/plain"
        AttachmentPreviewKind.MARKDOWN -> "text/markdown"
        AttachmentPreviewKind.CSV -> "text/csv"
        AttachmentPreviewKind.PDF -> "application/pdf"
        AttachmentPreviewKind.IMAGE -> "image/*"
        AttachmentPreviewKind.UNSUPPORTED -> "application/octet-stream"
    }
    val sendTargets = sendHost?.attachmentTargets(sendMime).orEmpty()
    var showSendPicker by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var loading by remember(kind) {
        mutableStateOf(
            kind == AttachmentPreviewKind.TEXT ||
                kind == AttachmentPreviewKind.MARKDOWN ||
                kind == AttachmentPreviewKind.CSV ||
                kind == AttachmentPreviewKind.PDF,
        )
    }
    var loadFailed by remember(kind) { mutableStateOf(false) }
    var unsupported by remember(kind) { mutableStateOf(kind == AttachmentPreviewKind.UNSUPPORTED) }
    var textContent by remember(kind) { mutableStateOf<String?>(null) }
    var truncated by remember(kind) { mutableStateOf(false) }
    var pdfPages by remember(kind) { mutableStateOf<List<Bitmap>>(emptyList()) }

    // 预览被替换或页面退出时回收旧位图；PageOverlay 会保留退场内容到动画结束，
    // DisposableEffect 只在真正离开组合时触发，不会提前回收正在绘制的位图。
    DisposableEffect(pdfPages) {
        onDispose { pdfPages.forEach { runCatching { it.recycle() } } }
    }

    LaunchedEffect(attachment.url, kind, retry) {
        if (kind == AttachmentPreviewKind.UNSUPPORTED || kind == AttachmentPreviewKind.IMAGE) return@LaunchedEffect
        loading = true
        loadFailed = false
        val result = runCatching {
            val loader = imageLoader ?: error("no loader")
            val conn = connection ?: error("no connection")
            when (kind) {
                AttachmentPreviewKind.TEXT,
                AttachmentPreviewKind.MARKDOWN,
                AttachmentPreviewKind.CSV,
                -> {
                    val raw = withContext(Dispatchers.IO) {
                        loader.fetchText(conn, attachment.url, ATTACHMENT_TEXT_MAX_CHARS + 4096)
                    } ?: error("no content")
                    val limited = limitAttachmentPreviewText(raw, kind)
                    truncated = limited.length < raw.length
                    textContent = limited
                }

                AttachmentPreviewKind.PDF -> {
                    val bytes = withContext(Dispatchers.IO) {
                        loader.fetchBytes(conn, attachment.url)
                    } ?: error("no content")
                    val rendered = withContext(Dispatchers.IO) {
                        renderPdfPages(File(context.cacheDir, "attachment-preview.pdf"), bytes)
                    }
                    pdfPages = rendered
                }

                AttachmentPreviewKind.UNSUPPORTED,
                AttachmentPreviewKind.IMAGE,
                -> Unit
            }
        }
        if (result.isFailure) {
            if (kind == AttachmentPreviewKind.PDF) unsupported = true else loadFailed = true
        }
        loading = false
    }

    // 下载：沿用工作区同一套 SAF 落盘、流量提示与 DownloadClient。
    var downloading by remember { mutableStateOf(false) }
    var downloadFailed by remember { mutableStateOf(false) }
    var pendingWarning by remember { mutableStateOf<String?>(null) }
    val network = remember(context) { NetworkMonitor(context.applicationContext) }
    val downloadClient = remember { DownloadClient(QwenPawApi.defaultClient()) }
    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            downloading = true
            downloadFailed = false
            val ok = runCatching {
                withContext(Dispatchers.IO) {
                    val request = if (imageLoader != null && connection != null) {
                        imageLoader.request(connection, attachment.url)
                    } else {
                        Request.Builder().url(attachment.url).build()
                    }
                    val out = SingleFileSink(context.contentResolver, uri).open()
                        ?: error("no output")
                    out.use { downloadClient.download(request, it) }
                }
            }.isSuccess
            if (!ok) downloadFailed = true
            downloading = false
        }
    }
    fun requestDownload() {
        val warning = DownloadPolicy.warning(
            sizeBytes = attachment.sizeBytes,
            fileCount = null,
            metered = network.isMetered(),
            vpn = network.current.value.kind == NetworkMonitor.Snapshot.KIND_VPN,
        )
        if (warning != null) {
            pendingWarning = warning
        } else {
            saveLauncher.launch(attachment.displayName)
        }
    }

    AttachmentPreviewFrame(
        attachment = attachment,
        onDismiss = onDismiss,
        downloading = downloading,
        downloadFailed = downloadFailed,
        onDownload = ::requestDownload,
        onSendToPlugin = if (sendTargets.isEmpty()) null else {
            { showSendPicker = true }
        },
    ) {
        AttachmentMetadataCard(attachment)
        when {
            loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }

            loadFailed -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.chat_attachment_preview_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { retry++ }) {
                    Text(stringResource(R.string.action_retry))
                }
            }

            unsupported || previewUnsupported(kind, textContent, pdfPages) -> Text(
                text = stringResource(R.string.chat_attachment_preview_unsupported),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
            )

            kind == AttachmentPreviewKind.MARKDOWN -> {
                MarkdownText(markdown = textContent.orEmpty())
                if (truncated) {
                    TruncatedHint()
                }
            }

            kind == AttachmentPreviewKind.CSV -> {
                SelectionContainer {
                    Text(
                        text = textContent.orEmpty(),
                        style = CodeTextStyle.copy(fontFamily = FontFamily.Monospace),
                    )
                }
                if (truncated) {
                    TruncatedHint()
                }
            }

            kind == AttachmentPreviewKind.TEXT -> {
                SelectionContainer {
                    Text(
                        text = textContent.orEmpty(),
                        style = CodeTextStyle,
                    )
                }
                if (truncated) {
                    TruncatedHint()
                }
            }

            kind == AttachmentPreviewKind.PDF -> Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                pdfPages.forEachIndexed { index, bitmap ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = attachment.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(
                                R.string.chat_attachment_preview_pdf_page,
                                index + 1,
                                pdfPages.size,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showSendPicker) {
        PluginSendTargetDialog(
            targets = sendTargets,
            onPick = { target ->
                sendHost?.send(
                    target,
                    PluginPayload.Attachment(
                        url = attachment.url,
                        mime = sendMime,
                        fileName = attachment.displayName,
                        sizeBytes = attachment.sizeBytes ?: 0L,
                        text = textContent.takeIf {
                            kind == AttachmentPreviewKind.TEXT ||
                                kind == AttachmentPreviewKind.MARKDOWN ||
                                kind == AttachmentPreviewKind.CSV
                        },
                    ),
                )
                showSendPicker = false
            },
            onDismiss = { showSendPicker = false },
        )
    }

    pendingWarning?.let { warning ->
        AlertDialog(
            onDismissRequest = { pendingWarning = null },
            title = { Text(stringResource(R.string.chat_attachment_preview_download)) },
            text = { Text(warning) },
            confirmButton = {
                TextButton(onClick = {
                    pendingWarning = null
                    saveLauncher.launch(attachment.displayName)
                }) {
                    Text(stringResource(R.string.chat_attachment_preview_download))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingWarning = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

private fun previewUnsupported(
    kind: AttachmentPreviewKind,
    textContent: String?,
    pdfPages: List<Bitmap>,
): Boolean = when (kind) {
    AttachmentPreviewKind.TEXT,
    AttachmentPreviewKind.MARKDOWN,
    AttachmentPreviewKind.CSV,
    -> textContent == null

    AttachmentPreviewKind.PDF -> pdfPages.isEmpty()
    AttachmentPreviewKind.UNSUPPORTED -> true
    AttachmentPreviewKind.IMAGE -> false
}

private fun renderPdfPages(file: File, bytes: ByteArray): List<Bitmap> {
    if (file.exists()) file.delete()
    file.writeBytes(bytes)
    val pages = mutableListOf<Bitmap>()
    val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    try {
        val renderer = PdfRenderer(pfd)
        try {
            val count = minOf(renderer.pageCount, 8)
            for (index in 0 until count) {
                val page = renderer.openPage(index)
                try {
                    val (width, height) = pdfPageSize(page.width, page.height)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    pages += bitmap
                } finally {
                    page.close()
                }
            }
        } finally {
            renderer.close()
        }
    } catch (e: Throwable) {
        // 中途失败时已生成的页不会再被界面持有，就地回收，避免大 PDF 反复失败吃内存。
        pages.forEach { runCatching { it.recycle() } }
        throw e
    } finally {
        runCatching { pfd.close() }
        runCatching { file.delete() }
    }
    check(pages.isNotEmpty()) { "empty pdf" }
    return pages
}

/**
 * PDF 页渲染尺寸：宽固定 720，高按页面比例，超过 1600 时等比缩到高 1600。
 * 超长页面（截图打印成 PDF 很常见）不限制高度会分配数十 MB 的位图。
 */
internal fun pdfPageSize(
    pageWidth: Int,
    pageHeight: Int,
    maxWidth: Int = 720,
    maxHeight: Int = 1600,
): Pair<Int, Int> {
    val sourceWidth = pageWidth.coerceAtLeast(1).toLong()
    val sourceHeight = pageHeight.coerceAtLeast(1).toLong()
    var width = maxWidth.coerceAtLeast(1)
    var height = (width.toLong() * sourceHeight / sourceWidth).coerceAtLeast(1L).toInt()
    if (height > maxHeight) {
        height = maxHeight.coerceAtLeast(1)
        width = (height.toLong() * sourceWidth / sourceHeight).coerceAtLeast(1L).toInt()
    }
    return width to height
}

/** 预览页外壳：顶栏固定，信息卡与正文放在同一个滚动列里，供截图预览复用。 */
@Composable
internal fun AttachmentPreviewFrame(
    attachment: ChatAttachment,
    onDismiss: () -> Unit,
    downloading: Boolean = false,
    downloadFailed: Boolean = false,
    onDownload: () -> Unit = {},
    onSendToPlugin: (() -> Unit)? = null,
    body: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = QwenIcons.arrowLeft,
                        contentDescription = stringResource(R.string.action_back),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = attachment.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    formatAttachmentSize(attachment.sizeBytes)?.let { size ->
                        Text(
                            text = size,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (onSendToPlugin != null) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onSendToPlugin),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = QwenIcons.send,
                            contentDescription = stringResource(R.string.local_plugin_send_attachment),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (downloading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDownload),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = QwenIcons.download,
                            contentDescription = stringResource(R.string.chat_attachment_preview_download),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            if (downloadFailed) {
                Text(
                    text = stringResource(R.string.chat_attachment_preview_download_failed),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = body,
            )
        }
    }
}

@Composable
internal fun AttachmentMetadataCard(attachment: ChatAttachment) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = QwenIcons.fileText,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = attachment.storedName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Text(
            text = stringResource(R.string.chat_attachment_preview_metadata),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val mime = attachment.mimeType?.takeIf { it.isNotBlank() }
            ?: attachment.displayName.substringAfterLast('.', "").takeIf { it.isNotBlank() }?.uppercase()
        if (mime != null) {
            Text(
                text = stringResource(R.string.chat_attachment_preview_type, mime),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        formatAttachmentSize(attachment.sizeBytes)?.let { size ->
            Text(
                text = stringResource(R.string.chat_attachment_preview_size, size),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun TruncatedHint() {
    Text(
        text = stringResource(
            R.string.chat_attachment_preview_truncated,
            ATTACHMENT_TEXT_MAX_CHARS,
        ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 12.dp),
    )
}
