package io.qwenpaw.node.ui.chat

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.data.remote.Connection
import io.qwenpaw.node.data.stream.ToolImage
import io.qwenpaw.node.ui.theme.QwenIcons

/**
 * 工具卡片下方的图片缩略图行。
 *
 * `view_image` 的结果在 Web 控制台里会直接显示图片；这里给同样的一排 96dp
 * 方图，点开走聊天页现有的大图预览。横向滚动而不是换行，避免一张长截图
 * 把整张工具卡撑到半屏。
 */
@Composable
internal fun ToolImageStrip(
    images: List<ToolImage>,
    imageLoader: ChatImageLoader?,
    connection: Connection?,
    onImageClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (images.isEmpty()) return
    Spacer(Modifier.height(6.dp))
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        images.forEach { image ->
            ToolImageThumb(
                image = image,
                imageLoader = imageLoader,
                connection = connection,
                onClick = { onImageClick(image.source) },
            )
        }
    }
}

@Composable
private fun ToolImageThumb(
    image: ToolImage,
    imageLoader: ChatImageLoader?,
    connection: Connection?,
    onClick: () -> Unit,
) {
    // 预览环境不执行 LaunchedEffect，data URI 改在组合时同步解码一次，
    // 否则参考图里永远只有占位图标，看不出真实效果。
    val inPreview = androidx.compose.ui.platform.LocalInspectionMode.current
    var bitmap by remember(image.source, inPreview) {
        mutableStateOf(if (inPreview) decodeDataUriPreview(image.source) else null)
    }
    LaunchedEffect(image.source, imageLoader, connection) {
        if (imageLoader == null || connection == null) return@LaunchedEffect
        bitmap = imageLoader.load(connection, image.source)
    }
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .size(96.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = image.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(96.dp).clip(shape),
            )
        } else {
            Icon(
                imageVector = QwenIcons.image,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 仅预览使用：同步解码 data URI，避免参考图里只有占位图标。 */
private fun decodeDataUriPreview(source: String): Bitmap? {
    if (!source.startsWith("data:")) return null
    val comma = source.indexOf(',')
    if (comma < 0) return null
    val bytes = runCatching {
        android.util.Base64.decode(source.substring(comma + 1), android.util.Base64.DEFAULT)
    }.getOrNull() ?: return null
    return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}
