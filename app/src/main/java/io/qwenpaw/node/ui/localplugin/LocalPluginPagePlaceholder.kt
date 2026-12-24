package io.qwenpaw.node.ui.localplugin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.qwenpaw.node.R
import io.qwenpaw.node.ui.design.QwenPage

/** 端内插件页面的临时占位；后续替换为真实的 WebView 页面。 */
@Composable
fun LocalPluginPagePlaceholder() {
    QwenPage(verticalArrangement = Arrangement.Center) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.local_plugin_page_placeholder),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
