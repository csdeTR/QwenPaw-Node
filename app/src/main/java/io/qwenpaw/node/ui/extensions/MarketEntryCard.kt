package io.qwenpaw.node.ui.extensions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.model.PluginMarketEntryDto
import io.qwenpaw.node.data.model.localizedCategory
import io.qwenpaw.node.data.model.localizedDescription
import io.qwenpaw.node.localplugin.index.compareVersions
import io.qwenpaw.node.ui.design.QwenCard
import io.qwenpaw.node.ui.design.QwenActionChip

@Composable
internal fun MarketEntryCard(
    entry: PluginMarketEntryDto,
    languageTag: String,
    installedVersion: String?,
    installing: Boolean,
    onClick: () -> Unit,
    onInstall: () -> Unit,
    onManage: (() -> Unit)? = null,
    installEnabled: Boolean = true,
    infoTags: (@Composable () -> Unit)? = null,
    showCategoryInMeta: Boolean = true,
) {
    val action = when {
        installedVersion == null -> R.string.extensions_plugins_install
        compareVersions(entry.version, installedVersion) > 0 -> R.string.extensions_plugins_update
        else -> null
    }
    QwenCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.displayName.ifBlank { entry.id },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                infoTags?.invoke()
                Text(
                    text = listOf(
                        entry.developer.ifBlank { entry.owner },
                        entry.version,
                        if (showCategoryInMeta) entry.localizedCategory(languageTag) else "",
                    ).filter { it.isNotBlank() }.joinToString("，"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                entry.localizedDescription(languageTag).takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (installing) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            if (action != null) {
                QwenActionChip(
                    text = stringResource(action),
                    onClick = onInstall,
                    enabled = installEnabled && !installing,
                )
            } else {
                Text(
                    text = stringResource(R.string.extensions_plugins_installed_badge),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (onManage != null) {
                    QwenActionChip(
                        text = stringResource(R.string.extensions_plugins_action_manage),
                        onClick = onManage,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
}
