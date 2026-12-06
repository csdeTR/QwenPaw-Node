package io.qwenpaw.node.preview

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenChip
import io.qwenpaw.node.ui.design.QwenPage
import io.qwenpaw.node.ui.design.QwenSectionHeader
import io.qwenpaw.node.ui.design.QwenTextAction
import io.qwenpaw.node.ui.design.QwenTopBar
import kotlin.math.roundToInt

/** debug 页面预览容器：页面列表 + 页面内容 + 悬浮控制台。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewHost(
    initialPageId: String?,
    dark: Boolean,
    onDarkChange: (Boolean) -> Unit,
    scale: Float,
    onScaleChange: (Float) -> Unit,
) {
    val context = LocalContext.current
    val log = remember { PreviewLog(context) }
    var selectedId by rememberSaveable { mutableStateOf(initialPageId.orEmpty()) }
    var sheetOpen by remember { mutableStateOf(false) }
    var resetToken by remember { mutableIntStateOf(0) }
    var narrow by rememberSaveable { mutableStateOf(false) }
    val selected = PreviewCatalog.byId(selectedId)

    BackHandler(enabled = selected != null) { selectedId = "" }

    Box(modifier = Modifier.fillMaxSize()) {
        if (selected == null) {
            PreviewList(
                onPick = {
                    selectedId = it
                    resetToken++
                },
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(
                    modifier = (if (narrow) {
                        Modifier.width(360.dp).fillMaxHeight()
                    } else {
                        Modifier.fillMaxSize()
                    }).clip(RoundedCornerShape(0.dp)),
                ) {
                    key(selected.id, resetToken) { selected.content(log) }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                    .clickable { sheetOpen = true }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "预览",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }

        if (sheetOpen) {
            ModalBottomSheet(onDismissRequest = { sheetOpen = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("预览控制", style = MaterialTheme.typography.titleMedium)
                    selected?.let {
                        Text(it.title, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = it.id,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QwenChip("浅色", selected = !dark, onClick = { onDarkChange(false) })
                        QwenChip("深色", selected = dark, onClick = { onDarkChange(true) })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.85f, 1f, 1.2f).forEach { value ->
                            QwenChip(
                                label = "${(value * 100).roundToInt()}%",
                                selected = kotlin.math.abs(scale - value) < 0.01f,
                                onClick = { onScaleChange(value) },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QwenChip("铺满", selected = !narrow, onClick = { narrow = false })
                        QwenChip("360dp", selected = narrow, onClick = { narrow = true })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QwenTextAction("页面列表", onClick = {
                            selectedId = ""
                            sheetOpen = false
                        })
                        if (selected != null) {
                            QwenTextAction("重置本页", onClick = {
                                resetToken++
                                sheetOpen = false
                            })
                        }
                        QwenTextAction("清空日志", onClick = { log.events.clear() })
                    }
                    QwenSectionHeader("事件日志")
                    if (log.events.isEmpty()) {
                        Text(
                            text = "还没有点击记录",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        log.events.asReversed().forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text = "页面列表",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    PreviewCatalog.cases.groupBy { it.group }.forEach { (group, cases) ->
                        QwenSectionHeader(group)
                        cases.forEach { case ->
                            QwenCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedId = case.id
                                            resetToken++
                                            sheetOpen = false
                                        }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = case.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                        )
                                        Text(
                                            text = case.id,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = "›",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewList(onPick: (String) -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = "页面预览",
                subtitle = "debug only",
                onBack = null,
            )
        },
    ) { padding ->
        QwenPage(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            PreviewCatalog.cases.groupBy { it.group }.forEach { (group, cases) ->
                QwenSectionHeader(group)
                QwenCard {
                    cases.forEachIndexed { index, case ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(case.id) }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = case.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = case.id,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (index != cases.lastIndex) {
                                Text(
                                    text = "›",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
