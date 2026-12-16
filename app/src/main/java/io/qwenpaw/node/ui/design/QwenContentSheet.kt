package io.qwenpaw.node.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/**
 * 统一的底部内容弹层外壳。动作列表仍用 [QwenActionSheet]；本外壳承载表单与长内容。
 *
 * 标题行与滚动/边距由外壳统一：标题右侧为关闭图标；不需要关闭图标或不允许关闭时由
 * [onDismissAllowed] 守卫返回、点外部与拖动，[gesturesEnabled] 可单独禁用手势。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QwenContentSheet(
    onDismissRequest: () -> Unit,
    title: String,
    onDismissAllowed: Boolean = true,
    gesturesEnabled: Boolean = true,
    skipPartiallyExpanded: Boolean = true,
    imePadding: Boolean = false,
    maxHeightFraction: Float = 0.9f,
    contentPadding: PaddingValues = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    scrollable: Boolean = true,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded)
    ModalBottomSheet(
        onDismissRequest = { if (onDismissAllowed) onDismissRequest() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        sheetGesturesEnabled = gesturesEnabled,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .qwenSheetMaxHeight(maxHeightFraction)
                .then(if (imePadding) Modifier.imePadding() else Modifier)
                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(contentPadding),
            verticalArrangement = verticalArrangement,
        ) {
            QwenOverlayHeader(
                title = title,
                subtitle = subtitle,
                onClose = if (onDismissAllowed) onDismissRequest else null,
                horizontalStart = 0.dp,
                horizontalEnd = 0.dp,
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

/** 无窗口的底部弹层表面，供预览与 [QwenContentSheet] 共用。 */
@Composable
internal fun QwenSheetSurface(
    title: String,
    subtitle: String? = null,
    contentPadding: PaddingValues = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
    ) {
        QwenOverlayHeader(
            title = title,
            subtitle = subtitle,
            onClose = {},
            horizontalStart = 0.dp,
            horizontalEnd = 0.dp,
        )
        Spacer(Modifier.height(8.dp))
        content()
    }
}
