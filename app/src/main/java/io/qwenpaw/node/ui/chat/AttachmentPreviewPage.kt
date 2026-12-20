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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.NetworkMonitor
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.remote.DownloadClient
import io.qwenpaw.node.data.remote.QwenPawApi
import io.qwenpaw.node.data.stream.ChatAttachment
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
 * 非图片附件预览页：文本/代码/Markdown/CSV 与 PDF 在应用内渲染，
 * 其它类型弹「暂不支持预览」并保留元数据与下载入口。
 */
@Composable
fun AttachmentPreviewPage(
    attachment: ChatAttachment,
    imageLoader: ChatImageLoader?,
    connection: Connection?,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { keyboard?.hide() }
    val scope = rememberCoroutineScope()
    val kind = remember(attachment.id, attachment.displayName, attachment.isImage) {
        attachmentPreviewKind(attachment)
    }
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

                else -> Unit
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
                if (downloading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(onClick = { requestDownload() }),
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
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }

                    loadFailed -> Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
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

                    unsupported || previewUnsupported(kind, textContent, pdfPages) -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AttachmentMetadataCard(attachment)
                        }
                    }

                    kind == AttachmentPreviewKind.MARKDOWN -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                    ) {
                        MarkdownText(markdown = textContent.orEmpty())
                        if (truncated) {
                            TruncatedHint()
                        }
                    }

                    kind == AttachmentPreviewKind.CSV -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                    ) {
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

                    kind == AttachmentPreviewKind.TEXT -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                    ) {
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
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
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
        }
    }

    if (unsupported) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.chat_attachment_preview_title)) },
            text = { Text(stringResource(R.string.chat_attachment_preview_unsupported)) },
            confirmButton = {
                TextButton(onClick = { requestDownload() }) {
                    Text(stringResource(R.string.chat_attachment_preview_download))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_close))
                }
            },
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
                    val width = 720
                    val height = (width * page.height.toFloat() / page.width.coerceAtLeast(1)).toInt()
                        .coerceAtLeast(1)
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
    } finally {
        runCatching { pfd.close() }
        runCatching { file.delete() }
    }
    check(pages.isNotEmpty()) { "empty pdf" }
    return pages
}

@Composable
private fun AttachmentMetadataCard(attachment: ChatAttachment) {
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
                text = attachment.displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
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
