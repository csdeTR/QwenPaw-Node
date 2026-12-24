package io.qwenpaw.node.ui.extensions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.QwenDialog

internal data class ExtensionDetailUi(
    val title: String,
    val subtitle: String? = null,
    val description: String? = null,
    val facts: List<Pair<String, String>> = emptyList(),
    val platformUrl: String? = null,
)

@Composable
internal fun ExtensionDetailDialog(
    detail: ExtensionDetailUi?,
    onDismiss: () -> Unit,
    onOpenDetails: (String) -> Unit,
) {
    if (detail == null) return
    QwenDialog(
        onDismissRequest = onDismiss,
        title = detail.title,
        subtitle = detail.subtitle,
        maxHeight = 520.dp,
        scrollable = true,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_close))
                }
                detail.platformUrl?.let { url ->
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenDetails(url)
                        },
                    ) {
                        Text(stringResource(R.string.extensions_detail_action))
                    }
                }
            }
        },
    ) {
        detail.description?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (detail.facts.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                detail.facts.forEach { (label, value) ->
                    if (value.isNotBlank()) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = value,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(2f),
                            )
                        }
                    }
                }
            }
        }
    }
}
