package io.qwenpaw.node.ui.chat

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.stream.ChatAttachment
import io.qwenpaw.node.ui.theme.QwenIcons

/** 输入框里的附件条：图片显示缩略图（点击预览），其它类型保留文件名卡片。 */
@Composable
fun AttachmentComposerChips(
    attachments: List<ChatAttachment>,
    imageLoader: ChatImageLoader?,
    connection: Connection?,
    onPreview: (ChatAttachment) -> Unit = {},
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        attachments.forEach { attachment ->
            AttachmentComposerChip(
                attachment = attachment,
                imageLoader = imageLoader,
                connection = connection,
                onPreview = { onPreview(attachment) },
                onRemove = { onRemove(attachment.url) },
            )
        }
    }
}

@Composable
private fun AttachmentComposerChip(
    attachment: ChatAttachment,
    imageLoader: ChatImageLoader?,
    connection: Connection?,
    onPreview: () -> Unit,
    onRemove: () -> Unit,
) {
    if (attachment.isImage) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
                .clickable(onClick = onPreview),
        ) {
            AttachmentImageThumb(
                attachment = attachment,
                imageLoader = imageLoader,
                connection = connection,
                size = 52.dp,
                shape = RoundedCornerShape(10.dp),
                onClick = onPreview,
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = QwenIcons.close,
                    contentDescription = stringResource(R.string.chatinput_remove_attachment),
                    modifier = Modifier.size(11.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = QwenIcons.fileText,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = attachment.displayName,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 110.dp),
        )
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = QwenIcons.close,
                contentDescription = stringResource(R.string.chatinput_remove_attachment),
                modifier = Modifier.size(13.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 固定尺寸圆角图片缩略图：加载中显示转圈，失败退回图片图标。 */
@Composable
fun AttachmentImageThumb(
    attachment: ChatAttachment,
    imageLoader: ChatImageLoader?,
    connection: Connection?,
    size: Dp,
    shape: RoundedCornerShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var bitmap by remember(attachment.url) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(attachment.url, imageLoader, connection) {
        mutableStateOf(imageLoader == null || connection == null)
    }
    LaunchedEffect(attachment.url, imageLoader, connection) {
        if (imageLoader == null || connection == null) return@LaunchedEffect
        val loaded = imageLoader.load(connection, attachment.url)
        if (loaded == null) failed = true else bitmap = loaded
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = attachment.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(shape),
            )
        } else if (failed) {
            Icon(
                imageVector = QwenIcons.image,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        }
    }
}

/** 用户气泡里的附件：图片合为紧凑缩略图网格，非图片合为卡片。 */
@Composable
fun UserMessageAttachments(
    attachments: List<ChatAttachment>,
    imageLoader: ChatImageLoader?,
    connection: Connection?,
    onImageClick: (String) -> Unit,
    onAttachmentClick: (ChatAttachment) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (attachments.isEmpty()) return
    val images = attachments.filter { it.isImage }
    val files = attachments.filterNot { it.isImage }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (images.isNotEmpty()) {
            images.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { attachment ->
                        AttachmentImageThumb(
                            attachment = attachment,
                            imageLoader = imageLoader,
                            connection = connection,
                            size = 76.dp,
                            shape = RoundedCornerShape(10.dp),
                            onClick = { onImageClick(attachment.url) },
                        )
                    }
                }
            }
        }
        if (files.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                files.forEach { attachment ->
                    UserFileCard(
                        attachment = attachment,
                        onClick = { onAttachmentClick(attachment) },
                    )
                }
            }
        }
    }
}

@Composable
private fun UserFileCard(attachment: ChatAttachment, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = Modifier
            .widthIn(max = 240.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = QwenIcons.fileText,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = attachment.displayName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            formatAttachmentSize(attachment.sizeBytes)?.let { text ->
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
