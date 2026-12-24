package io.qwenpaw.node.ui.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import io.qwenpaw.node.ui.shell.TabSlot

/**
 * 统一的导航动画规则：只允许整屏水平位移，不混用淡入、缩放或纵向位移。
 *
 * 一级 tab 互切是 260ms 的整屏滑动，方向由底栏顺序决定；
 * 二级页 push/pop 同样让两页一起横向移动，旧页不会停在新页下面等动画结束再消失。
 */
object AppTransitions {
    const val TAB_DURATION_MS = 260
    const val PAGE_DURATION_MS = 240
    const val TAB_BAR_HEIGHT_DP = 62

    fun tabEnter(direction: Int): EnterTransition =
        slideInHorizontally(
            animationSpec = tween(TAB_DURATION_MS, easing = FastOutSlowInEasing),
            initialOffsetX = { if (direction < 0) -it else it },
        )

    fun tabExit(direction: Int): ExitTransition =
        slideOutHorizontally(
            animationSpec = tween(TAB_DURATION_MS, easing = FastOutSlowInEasing),
            targetOffsetX = { if (direction < 0) it else -it },
        )

    fun pushEnter(): EnterTransition =
        slideInHorizontally(
            animationSpec = tween(PAGE_DURATION_MS, easing = FastOutSlowInEasing),
        ) { it }

    fun pushExit(): ExitTransition =
        slideOutHorizontally(
            animationSpec = tween(PAGE_DURATION_MS, easing = FastOutSlowInEasing),
        ) { -it }

    fun popEnter(): EnterTransition =
        slideInHorizontally(
            animationSpec = tween(PAGE_DURATION_MS, easing = FastOutSlowInEasing),
        ) { -it }

    fun popExit(): ExitTransition =
        slideOutHorizontally(
            animationSpec = tween(PAGE_DURATION_MS, easing = FastOutSlowInEasing),
        ) { it }

    /** 页内覆盖层的单层进入：只移动上层，下层保持可见。 */
    fun overlayEnter(): ContentTransform =
        pushEnter() togetherWith ExitTransition.None

    /** 页内覆盖层的单层退出：只移动上层，下层保持可见。 */
    fun overlayExit(): ContentTransform =
        EnterTransition.None togetherWith popExit()
}

/**
 * 不进入 NavHost 的页内子页面覆盖层。
 *
 * 必须叠在宿主根 `Box` 的最后一个子节点：底层页面保持组合，只有上层页横向进出；
 * 退出动画期间仍拿到旧目标快照，不会因源状态置空而闪白。覆盖层自己消费触摸，
 * 防止滑动/退出途中点到底层控件。嵌套子页必须各自使用独立的 PageOverlay。
 */
/**
 * 页内覆盖层的活动计数。
 *
 * `AnimatedContent` 在退出动画结束前不会销毁旧内容，因此只有内容层
 * `DisposableEffect` 的 `onDispose` 才是真实的“已经离屏”信号；固定延时在
 * 系统动画时长被放大时会提前解除返回保护。
 */
internal class OverlayActiveCounter(private val onActiveChange: (Boolean) -> Unit) {
    private var active = 0

    fun enter() {
        active += 1
        if (active == 1) onActiveChange(true)
    }

    fun exit() {
        if (active == 0) return
        active -= 1
        if (active == 0) onActiveChange(false)
    }
}

@Composable
fun <T : Any> PageOverlay(
    targetState: T?,
    modifier: Modifier = Modifier,
    contentKey: (T) -> Any? = { it },
    label: String = "page-overlay",
    onActiveChange: (Boolean) -> Unit = {},
    content: @Composable (T) -> Unit,
) {
    val currentOnActiveChange by rememberUpdatedState(onActiveChange)
    val activeCounter = remember {
        OverlayActiveCounter { active -> currentOnActiveChange(active) }
    }
    AnimatedContent(
        targetState = targetState,
        modifier = modifier.fillMaxSize(),
        transitionSpec = {
            if (targetState != null) {
                AppTransitions.overlayEnter().using(null)
            } else {
                AppTransitions.overlayExit().using(null)
            }
        },
        contentKey = { state -> state?.let(contentKey) },
        label = label,
    ) { page ->
        if (page != null) {
            DisposableEffect(page) {
                activeCounter.enter()
                onDispose { activeCounter.exit() }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .semantics { isTraversalGroup = true }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent()
                            }
                        }
                    },
            ) {
                content(page)
            }
        }
    }
}

/** 导航方向只由底栏顺序与页面层级决定，不接受按枚举编号猜测。 */
fun tabDirection(order: List<TabSlot>, from: TabSlot?, to: TabSlot?): Int {
    if (from == null || to == null || from == to) return 1
    val fromIndex = order.indexOf(from)
    val toIndex = order.indexOf(to)
    if (fromIndex < 0 || toIndex < 0) return 1
    return if (toIndex > fromIndex) 1 else -1
}

/**
 * 一次底栏点击的起止快照。
 *
 * 从二级页点底栏时，参与转场的两端都不是 tab 根，但方向仍应按被盖住的 tab
 * 与目标 tab 的底栏顺序决定。快照记录点击瞬间的路由，只在两端与快照完全
 * 对上时生效，避免后续其它跳转误用。
 */
data class TabSwitch(
    val fromRoute: String?,
    val from: TabSlot?,
    val to: TabSlot,
    val targetRoute: String,
)

/** 本次转场是否就是这段底栏点击；是则返回方向，否则返回 null。 */
internal fun tabSwitchDirection(
    snapshot: TabSwitch?,
    initialRoute: String?,
    targetRoute: String?,
    tabs: List<TabSlot>,
): Int? {
    if (snapshot == null || initialRoute == null || targetRoute == null) return null
    if (initialRoute != snapshot.fromRoute || targetRoute != snapshot.targetRoute) return null
    val from = snapshot.from ?: return null
    if (from !in tabs || snapshot.to !in tabs) return null
    return tabDirection(tabs, from, snapshot.to)
}
