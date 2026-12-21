package io.qwenpaw.node.ui.terminal

/**
 * 终端内容相对 IME 的底部让位。
 *
 * 键盘可见时跟随键盘高度；隐藏时至少让出导航栏。底栏只是一级页的额外高度，
 * 导航栏那段仍由这里统一让出，所以无论是否从底栏入口进入都使用同一基线。
 */
internal fun terminalBottomInset(
    imeBottomPx: Int,
    navigationBarsPx: Int,
): Int {
    val ime = imeBottomPx.coerceAtLeast(0)
    val nav = navigationBarsPx.coerceAtLeast(0)
    return if (ime > 0) maxOf(ime, nav) else nav
}

/**
 * 键盘动画期间键栏相对稳定位置的像素偏移。
 *
 * 终端容器只在动画稳定后改一次高度；键栏靠该偏移逐帧跟随键盘，
 * 收起时为正值（向下滑），展开时为负值（向上滑）。
 */
internal fun terminalKeyBarOffset(
    liveImePx: Int,
    settledImePx: Int,
    navigationBarsPx: Int,
): Int = terminalBottomInset(settledImePx, navigationBarsPx) -
    terminalBottomInset(liveImePx, navigationBarsPx)

/**
 * 稳定后的底部让位里，超出导航栏基线的那部分（即键盘占用的额外高度）。
 * 外层黑色舞台始终铺到导航栏上沿，避免收起键盘过渡时露出页面底色。
 */
internal fun terminalStageExtraInset(
    settledImePx: Int,
    navigationBarsPx: Int,
): Int {
    val nav = navigationBarsPx.coerceAtLeast(0)
    return (terminalBottomInset(settledImePx, nav) - nav).coerceAtLeast(0)
}
