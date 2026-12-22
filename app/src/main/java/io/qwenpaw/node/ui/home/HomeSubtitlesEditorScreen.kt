package io.qwenpaw.node.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.common.ChoiceDialog
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenTopBar

/** 自定义随机副标题的全屏编辑子页：左侧行号与软换行由同一份文本布局计算。 */
@Composable
fun HomeSubtitlesEditorScreen(
    initialText: String,
    onSave: (String) -> Unit,
    onExit: () -> Unit,
    backEnabled: Boolean = true,
) {
    var draft by rememberSaveable(initialText) { mutableStateOf(initialText) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val dirty = draft != initialText

    fun requestExit() {
        if (dirty) confirmDiscard = true else onExit()
    }

    BackHandler(enabled = backEnabled) { requestExit() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = stringResource(R.string.home_settings_hitokoto_presets_label),
                onBack = ::requestExit,
                action = stringResource(R.string.action_save),
                onAction = { if (dirty) onSave(draft) else onExit() },
            )
        },
    ) { padding ->
        QwenPage(modifier = Modifier.padding(padding)) {
            Text(
                text = stringResource(R.string.home_settings_hitokoto_presets_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
            )
            val scrollState = rememberScrollState()
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val gutterWidth = 44.dp
            val edgePadding = 12.dp
            val editorStyle = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val numberStyle = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            )
            val gutterColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            val dividerColor = MaterialTheme.colorScheme.outlineVariant
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scrollState),
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val gutterPx = with(density) { gutterWidth.toPx() }
                    val edgePx = with(density) { edgePadding.toPx() }
                    val textWidth = (constraints.maxWidth - gutterPx - edgePx).toInt().coerceAtLeast(1)
                    val layout = measurer.measure(
                        text = AnnotatedString(draft),
                        style = editorStyle,
                        constraints = Constraints(maxWidth = textWidth),
                    )
                    Box(modifier = Modifier.fillMaxWidth()) {
                        BasicTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            textStyle = editorStyle,
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = gutterWidth,
                                    top = edgePadding,
                                    end = edgePadding,
                                    bottom = 32.dp,
                                ),
                        )
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val gutter = gutterWidth.toPx()
                            drawRect(color = gutterColor, size = Size(gutter, size.height))
                            drawLine(
                                color = dividerColor,
                                start = Offset(gutter, 0f),
                                end = Offset(gutter, size.height),
                            )
                            val top = edgePadding.toPx()
                            var logicalLine = 0
                            for (lineIndex in 0 until layout.lineCount) {
                                val start = layout.getLineStart(lineIndex)
                                val isLogicalStart = start == 0 ||
                                    (start > 0 && draft.getOrNull(start - 1) == '\n')
                                if (!isLogicalStart) continue
                                logicalLine += 1
                                val number = measurer.measure(logicalLine.toString(), style = numberStyle)
                                val x = gutter - edgePadding.toPx() - number.size.width
                                val y = top + layout.getLineBaseline(lineIndex) - number.getLineBaseline(0)
                                drawText(textLayoutResult = number, topLeft = Offset(x, y))
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDiscard) {
        ChoiceDialog(
            title = stringResource(R.string.common_editor_discard_title),
            message = stringResource(R.string.common_editor_discard_message),
            choices = listOf(stringResource(R.string.common_editor_discard_confirm)),
            onPick = {
                confirmDiscard = false
                onExit()
            },
            onDismiss = { confirmDiscard = false },
            dismissLabel = stringResource(R.string.common_editor_discard_keep),
        )
    }
}
