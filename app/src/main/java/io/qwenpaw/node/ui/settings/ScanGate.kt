package io.qwenpaw.node.ui.settings

import java.util.concurrent.atomic.AtomicBoolean

/**
 * 取帧门禁。
 *
 * 相机回调在分析线程，判断必须无状态、可重入；把条件抽出来是为了能用 JVM 单测
 * 覆盖「误识别后关闭弹窗能继续扫」这条关键序列，而不必起 CameraX。
 */
internal object ScanGate {

    fun shouldAnalyze(
        scanActive: AtomicBoolean,
        handledScan: AtomicBoolean,
        processingFrame: AtomicBoolean,
    ): Boolean = scanActive.get() && !handledScan.get() && processingFrame.compareAndSet(false, true)

    /** 弹窗关闭后恢复取景：相机与页面两侧的标志一起复位。 */
    fun resume(handledScan: AtomicBoolean) {
        handledScan.set(false)
    }
}
