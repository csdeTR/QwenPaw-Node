package io.qwenpaw.node.ui.i18n

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.theme.QwenIcons
import java.util.Locale

/**
 * 全新安装的启动首屏：选择界面语言。
 *
 * 列表来自 [LanguageCatalog]（内置简体中文 + 内置 English + 已装语言包），
 * 按系统语言预选。选前文案随选中项实时切换：内容整体包在预览 Context 里，
 * 无需重建 Activity。
 */
@Composable
fun LanguageGateScreen(onConfirm: (String) -> Unit) {
    val context = LocalContext.current
    val languages = remember { LanguageCatalog.list(context) }
    var selectedTag by rememberSaveable {
        mutableStateOf(
            LanguageCatalog.preselectTag(
                // 系统资源不经过本应用的 Context 包装，才代表真实的系统语言；
                // Locale.getDefault() 会随应用配置变化，不能用。
                systemLanguage = runCatching {
                    android.content.res.Resources.getSystem().configuration.locales[0].language
                }.getOrNull(),
                availableTags = languages.map { it.tag }.toSet(),
            ),
        )
    }
    val previewContext = remember(selectedTag) {
        AppLocale.wrapFor(context, selectedTag)
    }

    CompositionLocalProvider(
        LocalContext provides previewContext,
        LocalResources provides previewContext.resources,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(96.dp))
            Text(
                text = stringResource(R.string.language_gate_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.language_gate_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            io.qwenpaw.node.ui.design.QwenCard {
                Column {
                    languages.forEachIndexed { index, language ->
                        if (index > 0) Divider()
                        val selected = language.tag == selectedTag
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = { selectedTag = language.tag },
                                )
                                .padding(horizontal = 16.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = language.displayName,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Icon(
                                    imageVector = QwenIcons.check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = { onConfirm(selectedTag) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(11.dp),
            ) {
                Text(stringResource(R.string.language_gate_continue))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
