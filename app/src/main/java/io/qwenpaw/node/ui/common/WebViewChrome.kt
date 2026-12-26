package io.qwenpaw.node.ui.common

import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.qwenpaw.node.R
import io.qwenpaw.node.data.validateBrowserUrl
import io.qwenpaw.node.ui.design.QwenActionSheet
import io.qwenpaw.node.ui.design.QwenDialog
import io.qwenpaw.node.ui.design.QwenSheetAction
import io.qwenpaw.node.ui.theme.QwenIcons
import kotlin.math.roundToInt

data class WebViewLoadState(
    val loading: Boolean = true,
    val progress: Int = 0,
    val error: String? = null,
)

/** 全屏页面的全局标记：底栏与 tab 根留白据此同步让位。 */
object WebViewFullscreen {
    var active by mutableStateOf(false)
}

@Composable
fun WebViewProgressBar(state: WebViewLoadState, modifier: Modifier = Modifier) {
    if (!state.loading || state.error != null) return
    LinearProgressIndicator(
        progress = { state.progress.coerceIn(0, 100) / 100f },
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun WebViewErrorPane(
    message: String,
    onRetry: () -> Unit,
    onOpenBrowser: (() -> Unit)?,
    modifier: Modifier = Modifier,
    detail: String? = null,
    onBack: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.action_retry))
            }
            if (onOpenBrowser != null) {
                TextButton(onClick = onOpenBrowser) {
                    Text(stringResource(R.string.extensions_pawapp_open_browser))
                }
            }
            if (onBack != null) {
                TextButton(onClick = onBack) {
                    Text(stringResource(R.string.action_back))
                }
            }
        }
    }
}

/** 顶栏右侧的更多入口，只负责打开面板；菜单内容由页面根部的 [WebViewMoreSheet] 渲染。 */
@Composable
fun WebViewMoreButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            imageVector = QwenIcons.moreVertical,
            contentDescription = stringResource(R.string.webview_more_title),
        )
    }
}

/**
 * WebView 页面统一的更多菜单。
 *
 * 刷新始终可用；复制链接与浏览器打开只对 http(s) 地址出现。缩放与全屏
 * 属于页面级状态，由两个宿主页面持有，这里只负责展示与回调。
 */
@Composable
fun WebViewMoreSheet(
    open: Boolean,
    onDismiss: () -> Unit,
    currentUrl: String?,
    onRefresh: () -> Unit,
    onOpenBrowser: ((String) -> Unit)?,
    zoomPercent: Int,
    onZoomPercent: (Int) -> Unit,
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onForceExit: (() -> Unit)? = null,
    capsuleVisible: Boolean? = null,
    onToggleCapsule: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val shareUrl = remember(currentUrl) { validateBrowserUrl(currentUrl).url }
    // 缩放弹窗必须活在菜单的开关之外：点「调整缩放级别」时菜单会先关闭。
    var zoomDialog by remember { mutableStateOf(false) }
    if (!open && !zoomDialog) return

    if (open) {
        QwenActionSheet(
        title = stringResource(R.string.webview_more_title),
        actions = buildList {
            add(
                QwenSheetAction(
                    label = stringResource(R.string.action_refresh),
                    icon = QwenIcons.refresh,
                    onClick = onRefresh,
                ),
            )
            add(
                QwenSheetAction(
                    label = stringResource(R.string.webview_zoom_title),
                    icon = QwenIcons.zoomIn,
                    subtitle = stringResource(R.string.webview_zoom_percent, zoomPercent),
                    onClick = { zoomDialog = true },
                ),
            )
            if (shareUrl != null) {
                add(
                    QwenSheetAction(
                        label = stringResource(R.string.webview_copy_link),
                        icon = QwenIcons.copy,
                        onClick = {
                            clipboard.setText(AnnotatedString(shareUrl))
                            Toast.makeText(context, R.string.webview_link_copied, Toast.LENGTH_SHORT).show()
                        },
                    ),
                )
                if (onOpenBrowser != null) {
                    add(
                        QwenSheetAction(
                            label = stringResource(R.string.webview_open_external),
                            icon = QwenIcons.globe,
                            onClick = { onOpenBrowser(shareUrl) },
                        ),
                    )
                }
            }
            if (capsuleVisible != null && onToggleCapsule != null) {
                add(
                    QwenSheetAction(
                        label = stringResource(R.string.webview_capsule_title),
                        icon = QwenIcons.eye,
                        subtitle = stringResource(
                            if (capsuleVisible) R.string.webview_capsule_shown else R.string.webview_capsule_hidden,
                        ),
                        selected = capsuleVisible,
                        onClick = onToggleCapsule,
                    ),
                )
            }
            add(
                QwenSheetAction(
                    label = stringResource(
                        if (fullscreen) R.string.webview_fullscreen_exit else R.string.webview_fullscreen_enter,
                    ),
                    icon = if (fullscreen) QwenIcons.minimize else QwenIcons.maximize,
                    onClick = onToggleFullscreen,
                ),
            )
            if (onForceExit != null) {
                add(
                    QwenSheetAction(
                        label = stringResource(R.string.webview_force_exit),
                        icon = QwenIcons.close,
                        subtitle = stringResource(R.string.webview_force_exit_subtitle),
                        danger = true,
                        onClick = onForceExit,
                    ),
                )
            }
        },
        onDismiss = onDismiss,
        )
    }

    if (zoomDialog) {
        WebViewZoomDialog(
            percent = zoomPercent,
            onPercentChange = onZoomPercent,
            onDismiss = { zoomDialog = false },
        )
    }
}

/** 缩放选择：50%–200%，每档 10%；拖动实时生效，不关闭弹窗。 */
@Composable
fun WebViewZoomDialog(
    percent: Int,
    onPercentChange: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var sliderValue by remember(percent) {
        mutableFloatStateOf(WebViewZoom.clamp(percent).toFloat())
    }
    QwenDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.webview_zoom_title),
        subtitle = stringResource(R.string.webview_zoom_percent, sliderValue.roundToInt()),
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = {
                        sliderValue = WebViewZoom.DEFAULT.toFloat()
                        onPercentChange(WebViewZoom.DEFAULT)
                    },
                ) { Text(stringResource(R.string.webview_zoom_reset)) }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_done))
                }
            }
        },
    ) {
        Slider(
            value = sliderValue,
            onValueChange = { value ->
                val snapped = ((value / WebViewZoom.STEP).roundToInt() * WebViewZoom.STEP)
                    .coerceIn(WebViewZoom.MIN, WebViewZoom.MAX)
                sliderValue = snapped.toFloat()
                onPercentChange(snapped)
            },
            valueRange = WebViewZoom.MIN.toFloat()..WebViewZoom.MAX.toFloat(),
            steps = (WebViewZoom.MAX - WebViewZoom.MIN) / WebViewZoom.STEP - 1,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * 全屏悬浮球。
 *
 * 默认停靠右侧中部、半隐且半透明；拖动时恢复不透明并跟随手指，松手后
 * 距任一边不超过 [dockThreshold] 即吸附该边。单击打开更多菜单。位置按
 * 容器尺寸重新夹取，旋转后不会留在屏幕外。
 */
@Composable
fun WebViewFullscreenBall(
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    dockThreshold: Float = 40f,
) {
    val density = LocalDensity.current
    val radiusPx = with(density) { BALL_SIZE_DP.dp.toPx() / 2f }
    val thresholdPx = with(density) { dockThreshold.dp.toPx() }
    var placement by remember { mutableStateOf<BallPlacement?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var dragging by remember { mutableStateOf(false) }
    var alpha by remember { mutableFloatStateOf(DOCKED_ALPHA) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        LaunchedEffect(widthPx, heightPx) {
            if (widthPx <= 0f || heightPx <= 0f) return@LaunchedEffect
            val previous = placement
            placement = if (previous == null) {
                dockBall(
                    centerX = widthPx,
                    centerY = heightPx / 2f,
                    width = widthPx,
                    height = heightPx,
                    radius = radiusPx,
                    threshold = thresholdPx,
                )
            } else {
                dockBall(
                    centerX = previous.x + radiusPx,
                    centerY = previous.y + radiusPx,
                    width = widthPx,
                    height = heightPx,
                    radius = radiusPx,
                    threshold = thresholdPx,
                )
            }
        }
        // 首帧同步算出停靠位置，避免预览与冷启动的第一帧没有悬浮球。
        val current = placement ?: if (widthPx > 0f && heightPx > 0f) {
            dockBall(
                centerX = widthPx,
                centerY = heightPx / 2f,
                width = widthPx,
                height = heightPx,
                radius = radiusPx,
                threshold = thresholdPx,
            )
        } else {
            return@BoxWithConstraints
        }
        val restingAlpha = if (current.docked) DOCKED_ALPHA else 1f
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (current.x + dragOffset.x).roundToInt(),
                        (current.y + dragOffset.y).roundToInt(),
                    )
                }
                .size(BALL_SIZE_DP.dp)
                .alpha(if (dragging) 1f else restingAlpha)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(2.dp, Color.Black, CircleShape)
                .pointerInput(widthPx, heightPx, radiusPx, thresholdPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val start = placement ?: return@awaitEachGesture
                        var total = Offset.Zero
                        var dragStarted = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.changedToUp()) {
                                change.consume()
                                break
                            }
                            val delta = change.position - change.previousPosition
                            if (delta != Offset.Zero) {
                                if (!dragStarted) {
                                    total += delta
                                    if (total.getDistance() > viewConfiguration.touchSlop) {
                                        dragStarted = true
                                        dragging = true
                                        dragOffset = total
                                    }
                                } else {
                                    change.consume()
                                    dragOffset += delta
                                }
                            }
                        }
                        if (!dragStarted) {
                            onTap()
                        } else {
                            placement = dockBall(
                                centerX = start.x + dragOffset.x + radiusPx,
                                centerY = start.y + dragOffset.y + radiusPx,
                                width = widthPx,
                                height = heightPx,
                                radius = radiusPx,
                                threshold = thresholdPx,
                            )
                        }
                        dragOffset = Offset.Zero
                        dragging = false
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.mipmap.ic_launcher),
                contentDescription = stringResource(R.string.webview_more_title),
                modifier = Modifier.fillMaxSize().padding(4.dp).clip(CircleShape),
            )
        }
    }
}

private const val BALL_SIZE_DP = 52
private const val DOCKED_ALPHA = 0.55f

/**
 * 全屏时隐藏状态栏与导航栏，并同步 [WebViewFullscreen]。
 *
 * 退出或页面销毁时恢复系统栏；`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE` 让用户
 * 从边缘上滑仍能临时唤出系统栏，不至于在全屏里失去返回手势。
 */
@Composable
fun WebViewFullscreenEffect(fullscreen: Boolean) {
    val context = LocalContext.current
    DisposableEffect(fullscreen) {
        val window = context.findActivity()?.window
        val controller = window?.let {
            androidx.core.view.WindowCompat.getInsetsController(it, it.decorView)
        }
        if (fullscreen) {
            controller?.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            WebViewFullscreen.active = true
        }
        onDispose {
            controller?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            if (fullscreen) WebViewFullscreen.active = false
        }
    }
}

/** 从任意 Context 找宿主 Activity，用于取 Window 控制系统栏。 */
fun Context.findActivity(): android.app.Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is android.app.Activity) return current
        current = current.baseContext
    }
    return current as? android.app.Activity
}

/**
 * 返回键「按了却没离开页面」的计数。
 *
 * 判定只看两次采样之间的间隔，不猜页面为什么没动：WebView 卡死、页面自己吞掉
 * 历史回退，都会表现为同一个 URL 仍在原页。达到阈值就提示用「强制退出」。
 */
class WebViewBackGuard(
    private val windowMs: Long = 5_000,
    private val threshold: Int = 3,
) {
    private var firstAt = 0L
    private var count = 0

    /** 记一次未离开页面的返回；达到阈值时返回 true 并重新计数。 */
    fun record(now: Long): Boolean {
        if (count == 0 || now - firstAt > windowMs) {
            firstAt = now
            count = 1
            return false
        }
        count += 1
        if (count < threshold) return false
        count = 0
        firstAt = 0
        return true
    }
}

/**
 * PawApp 控制台右上角悬浮胶囊的显示控制。
 *
 * 控制台打包产物把胶囊硬编码在页面里，没有服务端开关与 URL 参数，只能注入 CSS。
 * 类名带构建 hash，末尾的 `bCgHK` 会随版本变化，因此按前缀匹配。
 */
object WebViewCapsule {
    private const val STYLE_ID = "qwenpaw-capsule-style"
    private const val RULE = "[class*=\"floatingCapsule\"]{display:none !important;}"

    fun injectJs(visible: Boolean): String {
        val rule = if (visible) "" else RULE
        return "(function(){try{" +
            "var el=document.getElementById('$STYLE_ID');" +
            "if(!el){el=document.createElement('style');el.id='$STYLE_ID';" +
            "(document.head||document.documentElement).appendChild(el);}" +
            "el.textContent='$rule';return '1';}catch(e){return '0';}})()"
    }
}

/** 按站点记住控制台悬浮胶囊是否显示；默认隐藏。 */
class WebViewCapsulePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("qwenpaw_ui", Context.MODE_PRIVATE)

    fun visible(host: String): Boolean {
        val key = host.trim().lowercase()
        if (key.isEmpty()) return false
        return prefs.getStringSet(KEY, emptySet()).orEmpty().contains(key)
    }

    fun setVisible(host: String, visible: Boolean) {
        val key = host.trim().lowercase()
        if (key.isEmpty()) return
        val next = prefs.getStringSet(KEY, emptySet()).orEmpty().toMutableSet()
        if (visible) next.add(key) else next.remove(key)
        prefs.edit().putStringSet(KEY, next).apply()
    }

    private companion object {
        const val KEY = "pawapp_capsule_sites"
    }
}

