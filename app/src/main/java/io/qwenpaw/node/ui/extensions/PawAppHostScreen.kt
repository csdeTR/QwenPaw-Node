package io.qwenpaw.node.ui.extensions

import android.annotation.SuppressLint
import android.net.http.SslError
import android.webkit.HttpAuthHandler
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.qwenpaw.node.R
import io.qwenpaw.node.data.remote.BasicAuth
import io.qwenpaw.node.ui.common.pageContentInsets
import io.qwenpaw.node.ui.design.QwenTopBar
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * PawApp 端内运行页。
 *
 * Web 控制台的登录门读取 localStorage 中的 `qwenpaw_auth_token`，因此不能只给 URL
 * 加 `?token=`：先用同源页面写入令牌，再跳到应用地址。Basic 反代由 WebView 的
 * HTTP 认证回调处理；两者都不可用时退回系统浏览器。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PawAppHostScreen(
    appId: String,
    appName: String,
    baseUrl: String,
    token: String?,
    basicAuth: BasicAuth?,
    iframeUrl: String?,
    onBack: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    val targetUrl = remember(baseUrl, appId, iframeUrl) {
        iframeUrl?.takeIf { it.isNotBlank() }
            ?: "${baseUrl.trimEnd('/')}/apps/$appId"
    }
    var failed by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var injected by remember { mutableStateOf(false) }

    BackHandler(enabled = webView?.canGoBack() == true) {
        webView?.goBack()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = pageContentInsets(),
        topBar = {
            QwenTopBar(
                title = appName.ifBlank { appId },
                onBack = {
                    if (webView?.canGoBack() == true) webView?.goBack() else onBack()
                },
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (failed) {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.extensions_pawapp_failed),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = {
                        failed = false
                        webView?.reload()
                    }) { Text(stringResource(R.string.action_retry)) }
                    TextButton(onClick = onOpenBrowser) {
                        Text(stringResource(R.string.extensions_pawapp_open_browser))
                    }
                }
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.allowFileAccessFromFileURLs = false
                            settings.allowUniversalAccessFromFileURLs = false
                            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView, url: String?) {
                                    if (!injected && !token.isNullOrBlank() && url?.startsWith(baseUrl) == true) {
                                        injected = true
                                        val tokenJson = Json.encodeToString(String.serializer(), token)
                                        val agentJson = Json.encodeToString(String.serializer(), "")
                                        view.evaluateJavascript(
                                            "localStorage.setItem('qwenpaw_auth_token', $tokenJson);" +
                                                "localStorage.setItem('qwenpaw-agent-storage', $agentJson);",
                                            null,
                                        )
                                        view.loadUrl(targetUrl)
                                    }
                                }

                                override fun onReceivedHttpAuthRequest(
                                    view: WebView,
                                    handler: HttpAuthHandler,
                                    host: String,
                                    realm: String,
                                ) {
                                    if (basicAuth != null) {
                                        handler.proceed(basicAuth.user, basicAuth.password)
                                    } else {
                                        handler.cancel()
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView,
                                    request: WebResourceRequest,
                                    error: WebResourceError,
                                ) {
                                    if (request.isForMainFrame) failed = true
                                }

                                override fun onReceivedSslError(
                                    view: WebView,
                                    handler: SslErrorHandler,
                                    error: SslError,
                                ) {
                                    failed = true
                                    handler.cancel()
                                }
                            }
                            if (token.isNullOrBlank()) loadUrl(targetUrl) else loadUrl("$baseUrl/")
                            webView = this
                        }
                    },
                    update = { webView = it },
                )
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.stopLoading()
            webView?.loadUrl("about:blank")
            webView?.destroy()
            webView = null
        }
    }
}
