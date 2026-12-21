package io.qwenpaw.node.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.theme.LocalCaptionColor
import io.qwenpaw.node.ui.theme.QwenIcons

/**
 * 统一的居中弹窗外壳。
 *
 * 默认沿用平台宽度（与 [io.qwenpaw.node.ui.chat.OptionDialog] 一致）；[fullWidth] 改为铺满屏幕
 * 留 16dp 边距，并默认限高 620dp，承载规则列表、广播等长内容。[scrollable] 只负责整列滚动；
 * 列表类内容仍由调用方放 `LazyColumn` 自行限高。
 */
@Composable
fun QwenDialog(
    onDismissRequest: () -> Unit,
    title: String,
    onClose: (() -> Unit)? = { onDismissRequest() },
    onDismissAllowed: Boolean = true,
    subtitle: String? = null,
    fullWidth: Boolean = false,
    maxHeight: Dp? = if (fullWidth) 620.dp else null,
    scrollable: Boolean = false,
    showDivider: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val properties = if (fullWidth) {
        DialogProperties(usePlatformDefaultWidth = false)
    } else {
        DialogProperties()
    }
    Dialog(
        onDismissRequest = { if (onDismissAllowed) onDismissRequest() },
        properties = properties,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fullWidth) Modifier.padding(horizontal = 16.dp) else Modifier),
        ) {
            QwenDialogSurface(
                title = title,
                onClose = if (onDismissAllowed) onClose else null,
                subtitle = subtitle,
                maxHeight = maxHeight,
                scrollable = scrollable,
                showDivider = showDivider,
                contentPadding = contentPadding,
                footer = footer,
                modifier = modifier,
                content = content,
            )
        }
    }
}

/** 无窗口的弹窗表面，供预览与 [QwenDialog] 共用。 */
@Composable
internal fun QwenDialogSurface(
    title: String,
    onClose: (() -> Unit)?,
    subtitle: String? = null,
    maxHeight: Dp? = null,
    scrollable: Boolean = false,
    showDivider: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    val headerStart = (18.dp - contentPadding.calculateStartPadding(layoutDirection))
        .coerceAtLeast(0.dp)
    val headerEnd = (8.dp - contentPadding.calculateEndPadding(layoutDirection))
        .coerceAtLeast(0.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (maxHeight != null) Modifier.heightIn(max = maxHeight) else Modifier)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(contentPadding),
    ) {
        QwenOverlayHeader(
            title = title,
            subtitle = subtitle,
            onClose = onClose,
            horizontalStart = headerStart,
            horizontalEnd = headerEnd,
        )
        if (showDivider) {
            Spacer(Modifier.height(6.dp))
            QwenDivider()
            Spacer(Modifier.height(6.dp))
        } else {
            Spacer(Modifier.height(6.dp))
        }
        val bodyModifier = if (maxHeight != null) {
            Modifier.weight(1f, fill = false)
        } else {
            Modifier
        }
        Column(
            modifier = if (scrollable) {
                bodyModifier.verticalScroll(rememberScrollState())
            } else {
                bodyModifier
            },
        ) {
            content()
        }
        footer?.let {
            Spacer(Modifier.height(8.dp))
            it()
        }
    }
}

@Composable
internal fun QwenOverlayHeader(
    title: String,
    subtitle: String?,
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier,
    horizontalStart: Dp = 18.dp,
    horizontalEnd: Dp = 8.dp,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = horizontalStart, end = horizontalEnd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalCaptionColor.current,
                )
            }
        }
        if (onClose != null) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = QwenIcons.close,
                    contentDescription = stringResource(R.string.action_close),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
