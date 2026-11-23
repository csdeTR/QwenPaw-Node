package io.qwenpaw.node.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.qwenpaw.node.ui.shell.AppTab

/** 导航层的动画种类。内容层的展开、错误条等动画不受这里影响。 */
enum class NavMotion {
    TAB_FORWARD,
    TAB_BACK,
    PUSH,
    POP,
    NONE,
}

/**
 * 统一的导航动画规则：只允许整屏水平位移，不混用淡入、缩放或纵向位移。
 *
 * 一级 tab 互切是 260ms 的整屏滑动，方向由底栏顺序决定；
 * 二级页 push 时新页从右侧覆盖，pop 时旧页向右退出、下层页面原地露出。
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

    /** push 时下层页面不动，新页整屏覆盖上来。 */
    fun pushExit(): ExitTransition = ExitTransition.None

    /** pop 时下层页面原地露出，不再反向滑入。 */
    fun popEnter(): EnterTransition = EnterTransition.None

    fun popExit(): ExitTransition =
        slideOutHorizontally(
            animationSpec = tween(PAGE_DURATION_MS, easing = FastOutSlowInEasing),
        ) { it }

    fun transitionEnter(motion: NavMotion, direction: Int): EnterTransition = when (motion) {
        NavMotion.TAB_FORWARD -> tabEnter(1)
        NavMotion.TAB_BACK -> tabEnter(-1)
        NavMotion.PUSH -> pushEnter()
        NavMotion.POP, NavMotion.NONE -> EnterTransition.None
    }

    fun transitionExit(motion: NavMotion, direction: Int): ExitTransition = when (motion) {
        NavMotion.TAB_FORWARD -> tabExit(1)
        NavMotion.TAB_BACK -> tabExit(-1)
        // 从二级页回 tab 根时按返回处理：被盖住的 tab 根原地露出。
        NavMotion.PUSH -> pushExit()
        NavMotion.POP, NavMotion.NONE -> ExitTransition.None
    }
}

/** 导航方向只由底栏顺序与页面层级决定，不接受按枚举编号猜测。 */
fun tabDirection(order: List<AppTab>, from: AppTab?, to: AppTab?): Int {
    if (from == null || to == null || from == to) return 1
    val fromIndex = order.indexOf(from)
    val toIndex = order.indexOf(to)
    if (fromIndex < 0 || toIndex < 0) return 1
    return if (toIndex > fromIndex) 1 else -1
}

/** 返回时实际采用的动画：二级页 pop 由 NavController 负责，tab 根回到历史 tab 用反向滑动。 */
@Stable
class AppNavigationMotion {
    var motion by mutableStateOf(NavMotion.PUSH)
        private set

    fun mark(next: NavMotion) {
        motion = next
    }
}