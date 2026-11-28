package io.qwenpaw.node.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import io.qwenpaw.node.ui.shell.AppTab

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

}

/** 导航方向只由底栏顺序与页面层级决定，不接受按枚举编号猜测。 */
fun tabDirection(order: List<AppTab>, from: AppTab?, to: AppTab?): Int {
    if (from == null || to == null || from == to) return 1
    val fromIndex = order.indexOf(from)
    val toIndex = order.indexOf(to)
    if (fromIndex < 0 || toIndex < 0) return 1
    return if (toIndex > fromIndex) 1 else -1
}
