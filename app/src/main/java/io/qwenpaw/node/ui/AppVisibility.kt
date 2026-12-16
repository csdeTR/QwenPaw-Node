package io.qwenpaw.node.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 记录当前可见的 Activity 数量。
 *
 * ViewModel 与后台协调器拿不到 Activity 生命周期，用这个轻量计数器判断
 * 「App 是否在前台」，从而决定是否提醒与是否等待隧道闲置。
 */
object AppVisibility {

    @Volatile
    var visibleCount: Int = 0
        private set

    private val _inForeground = MutableStateFlow(false)
    val inForeground: StateFlow<Boolean> = _inForeground.asStateFlow()

    fun onStart() {
        visibleCount++
        _inForeground.value = true
    }

    fun onStop() {
        visibleCount = (visibleCount - 1).coerceAtLeast(0)
        _inForeground.value = visibleCount > 0
    }
}
