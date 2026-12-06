package io.qwenpaw.node.preview

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.qwenpaw.node.ui.common.LocalSuppressWebEntryDialog
import io.qwenpaw.node.ui.i18n.AppLocale
import io.qwenpaw.node.ui.i18n.Texts
import io.qwenpaw.node.ui.theme.QwenPawTheme
import io.qwenpaw.node.ui.theme.ThemeMode

/** debug 专用页面预览入口；release 变体不编译本文件。 */
class PreviewActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Texts.install(this)
        val initialPage = intent.getStringExtra("page")
        val initialDark = intent.getStringExtra("theme") == "dark"
        val initialScale = intent.getIntExtra("scale", 100).coerceIn(75, 160) / 100f
        setContent {
            var dark by remember { mutableStateOf(initialDark) }
            var scale by remember { mutableStateOf(initialScale) }
            CompositionLocalProvider(LocalSuppressWebEntryDialog provides true) {
                QwenPawTheme(
                    mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT,
                    uiScale = scale,
                ) {
                    PreviewHost(
                        initialPageId = initialPage,
                        dark = dark,
                        onDarkChange = { dark = it },
                        scale = scale,
                        onScaleChange = { scale = it },
                    )
                }
            }
        }
    }
}
